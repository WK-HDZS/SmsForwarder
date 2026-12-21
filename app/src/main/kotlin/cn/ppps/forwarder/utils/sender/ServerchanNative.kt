package cn.ppps.forwarder.utils.sender

import android.os.Build

/**
 * JNI bridge to the Rust core in `rust-core/`.
 *
 * The library is loaded lazily and any load failure leaves the Kotlin
 * implementation in charge. On Android the native library is the primary
 * path; JVM unit tests and non-ARM devices keep using the fallback.
 */
internal object ServerchanNative {

    private val loaded: Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        try {
            System.loadLibrary("smsforwarder_core")
            true
        } catch (t: Throwable) {
            false
        }
    } else {
        // Rust std is built for Android API 21+; keep the Kotlin path on 19-20.
        false
    }

    val isAvailable: Boolean
        get() = loaded

    @JvmStatic
    external fun buildRequestUrl(rawSendKey: String): String

    @JvmStatic
    external fun redactRequestUrl(requestUrl: String): String

    @JvmStatic
    external fun isSupportedSenderType(type: Int): Boolean
}
