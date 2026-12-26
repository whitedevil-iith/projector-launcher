package dev.glasshome

import java.net.URLEncoder

/** Address and ad-blocking rules. Plain Kotlin, so they can be tested without a device. */
object Web {
    private val scheme = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    private val host = Regex("^([\\p{L}\\p{N}]([\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?\\.)+\\p{L}{2,}(:\\d{1,5})?([/?#]\\S*)?$")
    private val local = Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d{1,5})?([/?#]\\S*)?$")

    /** What was typed, as an address to open: a site if it looks like one, otherwise a search.
     * DuckDuckGo, because Google often answers this browser with a captcha. */
    fun address(typed: String): String? {
        val t = typed.trim()
        return when {
            t.isEmpty() -> null
            scheme.matches(t) -> t
            local.matches(t) -> "http://$t"
            host.matches(t) -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + URLEncoder.encode(t, "UTF-8")
        }
    }

    fun blocked(host: String?, list: Set<String>): Boolean {
        var h = host?.lowercase() ?: return false
        while (true) {
            if (h in list) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
        }
    }
}
