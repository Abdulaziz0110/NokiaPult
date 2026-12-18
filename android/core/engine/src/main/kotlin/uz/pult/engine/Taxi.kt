package uz.pult.engine

data class TaxiPlace(val name: String, val lat: String, val lon: String)

data class TaxiRequest(val place: TaxiPlace, val tariff: String)

/**
 * Yandex Go buyurtmasi uchun sof mantiq: saqlangan manzillar, rasmiy havola, "Заказать" tugmasini topish.
 * Havola formati: https://3.redirect.appmetrica.yandex.com/route?end-lat=..&end-lon=..&tariffClass=..
 *   &appmetrica_tracking_id=1178268795219780156 (Yandex Go hujjati).
 */
object Taxi {
    const val PACKAGE = "ru.yandex.taxi"
    const val DEFAULT_TARIFF = "econom"
    private const val TRACKING_ID = "1178268795219780156"

    val TARIFFS = listOf("econom", "business", "comfortplus", "minivan", "vip", "express", "courier")

    /** Buyurtma tugmasining mumkin bo'lgan yozuvlari (ilova tili va versiyasiga qarab). */
    val ORDER_TEXTS = listOf(
        "Заказать", "Заказать такси", "Вызвать такси", "Вызвать",
        "Buyurtma berish", "Buyurtma qilish", "Chaqirish", "Order", "Order taxi", "Request",
    )

    private val COORD = Regex("^-?\\d{1,3}(\\.\\d{1,8})?$")

    /** "uy=40.3864,71.7864" (har qatorda bittadan). Noto'g'ri qatorlar tashlanadi. */
    fun parsePlaces(text: String): List<TaxiPlace> {
        val out = ArrayList<TaxiPlace>()
        for (raw in text.split('\n', ';')) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val sep = line.indexOfFirst { it == '=' || it == ':' }
            if (sep <= 0) continue
            val name = line.substring(0, sep).trim().lowercase()
            val coords = line.substring(sep + 1).split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            if (name.isEmpty() || coords.size != 2) continue
            val (lat, lon) = coords
            if (!COORD.matches(lat) || !COORD.matches(lon)) continue
            val la = lat.toDoubleOrNull() ?: continue
            val lo = lon.toDoubleOrNull() ?: continue
            if (la !in -90.0..90.0 || lo !in -180.0..180.0) continue
            if (out.none { it.name == name }) out.add(TaxiPlace(name, lat, lon))
        }
        return out
    }

    /** "uy" yoki "uy business" -> so'rov. Manzil topilmasa null. */
    fun parseRequest(arg: String, places: List<TaxiPlace>): TaxiRequest? {
        val parts = arg.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val hasTariff = parts.size > 1 && parts.last() in TARIFFS
        val tariff = if (hasTariff) parts.last() else DEFAULT_TARIFF
        val name = (if (hasTariff) parts.dropLast(1) else parts).joinToString(" ")
        val place = places.firstOrNull { it.name == name } ?: return null
        return TaxiRequest(place, tariff)
    }

    fun link(r: TaxiRequest): String =
        "https://3.redirect.appmetrica.yandex.com/route?end-lat=${r.place.lat}&end-lon=${r.place.lon}" +
            "&tariffClass=${r.tariff}&ref=nokiapult&appmetrica_tracking_id=$TRACKING_ID"

    /** Ekrandagi buyurtma tugmasi indeksi (-1 - yo'q). Faqat bosiladigan va aynan mos yozuv. */
    fun findOrderButton(items: List<ScreenItem>): Int {
        for (t in ORDER_TEXTS) {
            val i = items.indexOfFirst { it.clickable && it.text.equals(t, ignoreCase = true) }
            if (i >= 0) return i
        }
        return -1
    }

    /** Narx/tarif/vaqt ko'rinadigan qatorlar (Nokia ga qisqa xulosa uchun). */
    fun summary(items: List<ScreenItem>, max: Int = 8): List<String> =
        items.map { it.text }
            .filter { t -> t.any { it.isDigit() } || ORDER_TEXTS.any { o -> t.equals(o, ignoreCase = true) } }
            .take(max)
}
