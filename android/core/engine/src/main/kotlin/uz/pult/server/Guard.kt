package uz.pult.server

import java.security.MessageDigest
import java.security.SecureRandom
import uz.pult.engine.PultProtocol

/** Bir martalik kodlar va noto'g'ri PIN urinishlari. */
internal class Guard(private val clock: () -> Long) {
    private val random = SecureRandom()
    private val codes = LinkedHashMap<String, Long>()
    private var fails = 0
    private var lockedUntil = 0L

    @Synchronized
    fun locked(): Boolean = clock() < lockedUntil

    /** PIN almashganda: eski urinishlar unutiladi. */
    @Synchronized
    fun forgive() {
        fails = 0
        lockedUntil = 0L
    }

    @Synchronized
    fun code(): String {
        val now = clock()
        codes.entries.removeAll { now - it.value > TTL }
        while (codes.size >= MAX) codes.remove(codes.keys.first())
        val b = ByteArray(8).also { random.nextBytes(it) }
        val n = b.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        codes[n] = now
        return n
    }

    /** Imzo to'g'rimi. Kod har holda yo'q qilinadi (bir martalik). */
    @Synchronized
    fun check(pin: String, code: String, cmd: String, arg: String, sign: String): Boolean {
        val now = clock()
        if (now < lockedUntil) return false
        val at = codes.remove(code)
        val right = at != null && now - at <= TTL && pin.isNotEmpty() &&
            MessageDigest.isEqual(PultProtocol.sign(pin, code, cmd, arg).toByteArray(), sign.lowercase().toByteArray())
        if (right) {
            fails = 0
        } else if (++fails >= LOCK_AFTER) {
            lockedUntil = now + LOCK
            fails = 0
        }
        return right
    }

    private companion object {
        const val TTL = 120_000L
        const val MAX = 200
        const val LOCK_AFTER = 5
        const val LOCK = 600_000L
    }
}
