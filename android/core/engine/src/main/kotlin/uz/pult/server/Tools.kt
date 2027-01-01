package uz.pult.server

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Internet vositalari: ob-havo, valyuta, yangilik, Vikipediya, manzil. Hammasi kalitsiz, bepul xizmatlar. */
class Tools(private val sites: Sites = Sites()) {

    data class Sites(
        val weather: String = "https://api.open-meteo.com/v1/forecast",
        val geocode: String = "https://geocoding-api.open-meteo.com/v1/search",
        val currency: String = "https://cbu.uz/uz/arkhiv-kursov-valyut/json/",
        val news: String = "https://www.gazeta.uz/oz/rss/",
        val wiki: String = "https://uz.wikipedia.org/w/api.php",
        val reverse: String = "https://nominatim.openstreetmap.org/reverse",
    )

    // ---------------- ob-havo ----------------

    private class City(val name: String, val lat: String, val lon: String)

    private fun degrees(v: Double): String {
        val n = Math.rint(v).toLong()
        return if (n > 0) "+$n" else n.toString()
    }

    private fun city(name: String): City {
        CITIES[norm(name)]?.let { return it }
        val g = Net.json(sites.geocode, listOf("name" to name, "count" to "1", "language" to "en", "format" to "json"))
        val r = g.at("results").at(0) ?: throw ToolError("shahar topilmadi: $name")
        val lat = r.at("latitude").double()
        val lon = r.at("longitude").double()
        if (lat == null || lon == null) throw ToolError("shahar topilmadi: $name")
        return City(r.at("name").text() ?: name, lat.toString(), lon.toString())
    }

    fun weather(arg: String): String {
        val c = city(arg.trim().ifEmpty { "Toshkent" })
        val d = Net.json(
            sites.weather, listOf(
                "latitude" to c.lat, "longitude" to c.lon, "timezone" to "auto", "forecast_days" to "3", "wind_speed_unit" to "ms",
                "current" to "temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code",
                "daily" to "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max",
            )
        )
        val now = d.at("current")
        val day = d.at("daily")
        fun bad(): Nothing = throw ToolError("ob-havo javobini o'qib bo'lmadi")
        fun sky(code: Any?): String = code.double()?.toInt()?.let { SKY[it] } ?: "?"
        val out = ArrayList<String>()
        out.add("${c.name}: ${degrees(now.at("temperature_2m").double() ?: bad())}, ${sky(now.at("weather_code"))}")
        out.add(
            "Seziladi: ${degrees(now.at("apparent_temperature").double() ?: bad())}, " +
                "namlik ${(now.at("relative_humidity_2m").double() ?: bad()).toInt()}%, " +
                "shamol ${Math.rint(now.at("wind_speed_10m").double() ?: bad()).toLong()} m/s"
        )
        for ((i, name) in listOf("Bugun", "Ertaga", "Indinga").withIndex()) {
            val low = day.at("temperature_2m_min").at(i).double() ?: bad()
            val high = day.at("temperature_2m_max").at(i).double() ?: bad()
            val wet = day.at("precipitation_probability_max").at(i).double()?.toInt() ?: 0
            out.add("$name: ${degrees(low)}..${degrees(high)}, ${sky(day.at("weather_code").at(i))}" + if (wet > 0) ", yog'in $wet%" else "")
        }
        return out.joinToString("\n")
    }

    // ---------------- valyuta (Markaziy bank) ----------------

    private class Rate(val som: BigDecimal, val diff: String)

    fun currency(arg: String): String {
        val data = Net.json(sites.currency).items()
        val rates = HashMap<String, Rate>()
        val date = data.at(0).at("Date").text()
        for (x in data.orEmpty()) {
            val code = x.at("Ccy").text() ?: continue
            val rate = x.at("Rate")?.toString()?.toBigDecimalOrNull() ?: continue
            val nominal = x.at("Nominal")?.toString()?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE
            rates[code] = Rate(rate.divide(nominal, MC), x.at("Diff")?.toString().orEmpty())
        }
        if (date == null || rates.isEmpty()) throw ToolError("kurs javobini o'qib bo'lmadi")
        val q = norm(arg)
        if (q.isEmpty()) {
            val out = arrayListOf("Markaziy bank, $date:")
            for (k in listOf("USD", "EUR", "RUB", "KZT")) {
                val r = rates[k] ?: continue
                out.add("$k: ${money(r.som)} so'm (${if (r.diff.startsWith("-")) r.diff else "+" + r.diff})")
            }
            return out.joinToString("\n")
        }
        val m = ASK.find(q) ?: throw ToolError("masalan: 100 usd yoki 500000 som usd")
        val amount = m.groupValues[1].replace(" ", "").replace(",", ".").ifEmpty { "1" }.toBigDecimalOrNull() ?: throw ToolError("son noto'g'ri")
        val from = m.groupValues[2]
        val to = m.groupValues[3].ifEmpty { if (from in SOM) "usd" else "som" }
        fun rate(code: String): BigDecimal =
            if (code in SOM) BigDecimal.ONE else rates[code.uppercase()]?.som ?: throw ToolError("valyuta topilmadi: ${code.uppercase()}")
        fun name(code: String): String = if (code in SOM) "so'm" else code.uppercase()
        val total = amount.multiply(rate(from), MC).divide(rate(to), MC)
        return "${money(amount)} ${name(from)} = ${money(total)} ${name(to)}\n(Markaziy bank kursi, $date)"
    }

    /** 1234567.8 -> "1 234 567.80", butun son - kasrsiz. */
    private fun money(d: BigDecimal): String {
        val t = d.setScale(2, RoundingMode.HALF_EVEN).toPlainString()
        val whole = thousands(t.substringBefore('.').removePrefix("-"))
        return (if (t.startsWith("-")) "-" else "") + whole + if (t.endsWith(".00")) "" else "." + t.substringAfter('.')
    }

    // ---------------- yangiliklar, Vikipediya, manzil ----------------

    fun news(url: String?): String {
        val to = url?.takeIf { it.isNotBlank() } ?: sites.news
        val text = Net.text(to)
        if (!FEED.containsMatchIn(text.take(2000))) throw ToolError("yangiliklarni o'qib bo'lmadi")
        val titles = feedItems(to, text).map { it.title }.filter { it.isNotEmpty() }.take(8)
        if (titles.isEmpty()) throw ToolError("yangilik topilmadi")
        return titles.joinToString("\n") { "- $it" }
    }

    fun wiki(arg: String): String {
        val q = arg.trim()
        if (q.isEmpty()) throw ToolError("nima qidiraylik?")
        val d = Net.json(
            sites.wiki, listOf(
                "action" to "query", "generator" to "search", "gsrsearch" to q, "gsrlimit" to "1", "prop" to "extracts",
                "exintro" to "1", "explaintext" to "1", "exlimit" to "1", "format" to "json",
            )
        )
        val page = (d.at("query").at("pages") as? Map<*, *>)?.values?.firstOrNull() ?: throw ToolError("Vikipediyada topilmadi: $q")
        var text = oneLine(page.at("extract").text().orEmpty())
        if (text.length > 900) text = text.take(900).substringBeforeLast(' ') + "..."
        return page.at("title").text().orEmpty() + "\n" + text.ifEmpty { "(matn yo'q)" }
    }

    /** Koordinata -> o'qiladigan manzil. Topilmasa bo'sh. */
    fun address(lat: String, lon: String): String = try {
        Net.json(sites.reverse, listOf("lat" to lat, "lon" to lon, "format" to "json", "zoom" to "18")).at("display_name").text().orEmpty()
    } catch (e: ToolError) {
        ""
    }

    companion object {
        private val MC = MathContext(28, RoundingMode.HALF_EVEN)
        private val SOM = setOf("som", "uzs", "sum")
        private val ASK = Regex("^([0-9 .,]*)([a-z]+)(?: +([a-z]+))?$")

        /** Nokia va telefon ro'yxatida ko'rinadigan shaharlar. */
        private val CITIES: Map<String, City> = listOf(
            City("Farg'ona", "40.384", "71.784"), City("Toshkent", "41.311", "69.280"), City("Andijon", "40.783", "72.344"),
            City("Namangan", "40.998", "71.673"), City("Samarqand", "39.654", "66.960"), City("Buxoro", "39.775", "64.428"),
            City("Navoiy", "40.084", "65.379"), City("Qarshi", "38.861", "65.785"), City("Termiz", "37.224", "67.278"),
            City("Urganch", "41.550", "60.633"), City("Nukus", "42.461", "59.617"), City("Jizzax", "40.116", "67.842"),
            City("Guliston", "40.490", "68.784"), City("Qo'qon", "40.529", "70.943"), City("Marg'ilon", "40.471", "71.725"),
        ).associateBy { norm(it.name) }

        private val SKY = mapOf(
            0 to "ochiq", 1 to "asosan ochiq", 2 to "biroz bulutli", 3 to "bulutli", 45 to "tuman", 48 to "qirovli tuman",
            51 to "mayda yomg'ir", 53 to "mayda yomg'ir", 55 to "mayda yomg'ir", 56 to "muzli yomg'ir", 57 to "muzli yomg'ir",
            61 to "yengil yomg'ir", 63 to "yomg'ir", 65 to "kuchli yomg'ir", 66 to "muzli yomg'ir", 67 to "muzli yomg'ir",
            71 to "yengil qor", 73 to "qor", 75 to "kuchli qor", 77 to "qor donalari", 80 to "jala", 81 to "jala", 82 to "kuchli jala",
            85 to "qor yog'ishi", 86 to "kuchli qor", 95 to "momaqaldiroq", 96 to "do'l, momaqaldiroq", 99 to "do'l, momaqaldiroq",
        )
    }
}
