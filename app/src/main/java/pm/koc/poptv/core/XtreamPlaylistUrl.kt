package pm.koc.poptv.core

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** A recognized Xtream playlist endpoint, independent of Android and the API client. */
internal class XtreamPlaylistUrl(
    val baseUrl: String,
    val username: String,
    val password: String,
    val liveExtension: String,
) {
    fun xmltvUrl(): String =
        "${baseUrl}xmltv.php?username=${query(username)}&password=${query(password)}"

    companion object {
        // Match the complete endpoint, including optional deployment prefix and trailing slash.
        private val playlistPath = Regex("^(.*)/playlist/([^/]+)/([^/]+)/(m3u_plus|m3u)/?$", RegexOption.IGNORE_CASE)
        private val streamPath = Regex("^(.*)/(live|movie|movies|series|timeshift)/([^/]+)/([^/]+)/([^/]+)$", RegexOption.IGNORE_CASE)

        fun parse(raw: String): XtreamPlaylistUrl? {
            val url = raw.trim()
            if (!UrlUtils.isValidHttpUrl(url)) return null
            val uri = URI(url)
            if (uri.rawUserInfo != null) return null
            val path = uri.rawPath ?: return null
            val params = UrlUtils.queryParams(url)
            val prefix: String
            val username: String
            val password: String
            if (path.endsWith("/get.php", ignoreCase = true)) {
                prefix = path.dropLast("get.php".length)
                username = params["username"] ?: return null
                password = params["password"] ?: return null
            } else {
                val match = playlistPath.matchEntire(path) ?: return null
                prefix = match.groupValues[1] + "/"
                username = decodeSegment(match.groupValues[2])
                password = decodeSegment(match.groupValues[3])
            }
            if (username.isBlank() || password.isBlank() ||
                username.any { it.isISOControl() } || password.any { it.isISOControl() }) return null
            val output = params["output"]?.lowercase()
            return XtreamPlaylistUrl(
                baseUrl = "${uri.scheme}://${uri.rawAuthority}$prefix",
                username = username,
                password = password,
                liveExtension = if (output == "m3u8" || output == "hls") "m3u8" else "ts",
            )
        }

        /** URL path segments use percent encoding; unlike query values, '+' is literal. */
        fun decodeSegment(value: String): String =
            runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)

        /** Mask raw path segments, even for short or percent-encoded credentials. */
        fun redactPath(path: String): String {
            val playlist = playlistPath.matchEntire(path)
            if (playlist != null) return mask(path, playlist, 2, 3)
            val stream = streamPath.matchEntire(path)
            if (stream != null) return mask(path, stream, 3, 4)
            return path
        }

        private fun mask(path: String, match: MatchResult, user: Int, pass: Int): String =
            path.replaceRange(match.groups[pass]!!.range, "***")
                .replaceRange(match.groups[user]!!.range, "***")

        private fun query(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
