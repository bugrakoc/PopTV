package pm.koc.poptv.core

import java.net.URI
import java.net.URLDecoder

/** URL helpers that never need Android classes (so they are unit-testable). */
object UrlUtils {

    private val credentialParams = setOf("username", "password", "user", "pass", "pwd", "token")

    /** True for absolute http(s) URLs with a host. */
    fun isValidHttpUrl(raw: String): Boolean {
        val url = raw.trim()
        if (url.isEmpty() || url.any { it.isWhitespace() }) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        return !uri.host.isNullOrBlank()
    }

    /** Query parameters (decoded); later duplicates win. Returns empty on malformed input. */
    fun queryParams(url: String): Map<String, String> {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val k = part.substringBefore('=')
            val v = part.substringAfter('=', "")
            out[decode(k).lowercase()] = decode(v)
        }
        return out
    }

    /** Credential-like values from query parameters and recognized Xtream playlist paths. */
    fun credentials(playlistUrl: String): Set<String> = buildSet {
        addAll(queryParams(playlistUrl).filterKeys { it in credentialParams }.values.filter { it.length >= 2 })
        XtreamPlaylistUrl.parse(playlistUrl)?.let {
            if (it.username.length >= 2) add(it.username)
            if (it.password.length >= 2) add(it.password)
        }
    }

    /** Masks raw credential fields rather than replacing decoded values (which may not occur literally). */
    fun redact(url: String): String {
        val trimmed = url.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
        val out = if (uri != null && uri.rawAuthority != null) {
            val authority = uri.rawAuthority
            val safeAuthority = if (uri.rawUserInfo != null) "***@" + authority.substringAfterLast('@') else authority
            buildString {
                append(uri.scheme).append("://").append(safeAuthority)
                append(XtreamPlaylistUrl.redactPath(uri.rawPath.orEmpty()))
                uri.rawQuery?.let { append('?').append(it) }
                uri.rawFragment?.let { append('#').append(it) }
            }
        } else trimmed
        return Regex("([?&])([^=&#]+)=([^&#]*)").replace(out) { match ->
            if (decode(match.groupValues[2]).lowercase() in credentialParams) {
                "${match.groupValues[1]}${match.groupValues[2]}=***"
            } else match.value
        }
    }

    /** Derives the matching XMLTV endpoint from either supported Xtream playlist URL. */
    fun xtreamXmltvUrl(playlistUrl: String): String? = XtreamPlaylistUrl.parse(playlistUrl)?.xmltvUrl()

    /** Lower-cased file extension of the URL path ("mkv", "ts", "m3u8"), or "" when there is none. */
    fun extension(url: String): String {
        val path = pathOf(url)
        val last = path.substringAfterLast('/')
        val dot = last.lastIndexOf('.')
        if (dot <= 0 || dot == last.length - 1) return ""
        val ext = last.substring(dot + 1).lowercase()
        return if (ext.length <= 5 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    /** Path part of a URL without scheme, host, query and fragment. Tolerates malformed URLs. */
    fun pathOf(url: String): String {
        val noFragment = url.substringBefore('#').substringBefore('?')
        val afterScheme = noFragment.substringAfter("://", noFragment)
        val slash = afterScheme.indexOf('/')
        return if (slash < 0) "" else afterScheme.substring(slash)
    }

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
