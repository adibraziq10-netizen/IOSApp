package com.adib.iosify

/**
 * Thin JNI bridge. The keyboard remains usable if the native library
 * is unavailable; RustEngine transparently falls back to Kotlin.
 */
internal class RustCoreBridge {
    external fun nativeCorrectWord(input: String): String
    external fun nativeSuggestWords(prefix: String): String
}

internal object RustEngine {
    private val bridge: RustCoreBridge?
    val isNativeAvailable: Boolean

    init {
        var loaded: RustCoreBridge? = null
        var available = false
        try {
            System.loadLibrary("iosify_rust")
            loaded = RustCoreBridge()
            available = true
        } catch (_: UnsatisfiedLinkError) {
            // Keep the keyboard operational with its Kotlin fallback.
        } catch (_: SecurityException) {
            // Native loading can be unavailable on restricted devices.
        }
        bridge = loaded
        isNativeAvailable = available
    }

    fun correctWord(input: String, fallback: String): String {
        return try {
            bridge?.nativeCorrectWord(input)?.takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun suggestWords(prefix: String): List<String> {
        if (prefix.isBlank()) return emptyList()
        return try {
            bridge?.nativeSuggestWords(prefix)
                ?.split('\u001f')
                ?.filter { it.isNotBlank() }
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
