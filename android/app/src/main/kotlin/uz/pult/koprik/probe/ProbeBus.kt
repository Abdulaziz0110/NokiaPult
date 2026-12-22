package uz.pult.koprik.probe

import java.util.concurrent.CompletableFuture

/**
 * Kamera va joylashuv faqat ekranda ko'rinib turgan oynadan ishlaydi (Android qoidasi).
 * Full versiyadagi ProbeActivity ochiladi, natijani shu yerga beradi va yopiladi.
 */
object ProbeBus {
    const val ACTIVITY = "uz.pult.koprik.probe.ProbeActivity"
    const val EXTRA_KIND = "kind"
    const val EXTRA_FRONT = "front"
    const val EXTRA_MAX_W = "maxW"
    const val EXTRA_MAX_H = "maxH"
    const val KIND_CAMERA = "camera"
    const val KIND_LOCATION = "location"

    /** ok=true: text - natija (base64 yoki "lat,lon,aniqlik,yosh"); ok=false: xato matni. */
    data class Result(val ok: Boolean, val text: String)

    private val lock = Any()
    private var pending: CompletableFuture<Result>? = null

    /** Oldingi so'rov tugamagan bo'lsa null. */
    fun begin(): CompletableFuture<Result>? = synchronized(lock) {
        if (pending != null) return null
        CompletableFuture<Result>().also { pending = it }
    }

    fun end(f: CompletableFuture<Result>) = synchronized(lock) {
        if (pending === f) pending = null
    }

    fun complete(r: Result) {
        synchronized(lock) { pending }?.complete(r)
    }

    /** Natija kutilyaptimi (oyna begona tomonidan ochilsa darhol yopiladi). */
    val waiting: Boolean get() = synchronized(lock) { pending != null }
}
