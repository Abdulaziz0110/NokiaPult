package uz.pult.server

/** Foydalanuvchiga (Nokia yoki telefon ekranida) ko'rsatiladigan xato. */
open class ToolError(message: String) : Exception(message) {
    val text: String get() = message.orEmpty()
}

/** Ketma-ket bo'shliqlarni (qator o'tishi bilan) bitta bo'shliqqa aylantiradi, chetlariga tegmaydi. */
internal fun squeeze(s: String): String {
    val sb = StringBuilder(s.length)
    var space = false
    for (c in s) {
        if (c.isWhitespace()) {
            if (!space) sb.append(' ')
            space = true
        } else {
            sb.append(c)
            space = false
        }
    }
    return sb.toString()
}

/** Bitta qator: bo'shliqlar siqilgan, chetlari kesilgan. */
internal fun oneLine(s: String): String = squeeze(s).trim()

/** Nokia dan keladigan erkin matn: boshqaruv belgilarisiz, 300 tagacha. */
internal fun isText(s: String): Boolean = s.length <= 300 && s.none { it < ' ' || it == '\u007f' }

/** O'zbekcha harflarni solishtirish uchun: apostroflarsiz kichik harf (Farg'ona, Farg`ona -> fargona). */
internal fun norm(s: String): String =
    s.filter { it !in "'`\u2018\u2019\u02bb\u02bc" }.trim().lowercase()

/** 1234567 -> "1 234 567" (butun qism matni). */
internal fun thousands(digits: String): String {
    val sb = StringBuilder()
    for ((i, c) in digits.withIndex()) {
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append(' ')
        sb.append(c)
    }
    return sb.toString()
}
