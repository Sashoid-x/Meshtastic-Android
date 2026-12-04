/*
 * Copyright (c) 2026 Meshtastic LLC
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
@file:Suppress(
    "MagicNumber",
    "NestedBlockDepth",
    "LoopWithTooManyJumpStatements",
    "ReturnCount",
    "LongMethod",
    "ComplexMethod",
    "TooManyFunctions",
)

package org.meshtastic.core.network.service

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.update

enum class ResolvedMediaType {
    IMAGE,
    AUDIO,
    VIDEO,
}

data class ResolvedMedia(
    val originalUrl: String,
    val mediaUrl: String,
    val type: ResolvedMediaType,
    val title: String? = null,
    val previewUrl: String? = null,
)

object ImageUrlResolver {
    private val logger = Logger.withTag("ImageUrlResolver")
    private val cache = atomic(mapOf<String, String?>())
    private val mediaCache = atomic(mapOf<String, ResolvedMedia?>())
    private const val MAX_CACHE_SIZE = 500
    private const val EVICTION_COUNT = 50
    private const val MAX_REDIRECT_HOPS = 5
    private const val MAX_HTML_BYTES = 65_536
    private const val TIMEOUT_MS = 15_000L

    private val KNOWN_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg", "avif")
    private val KNOWN_AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "opus", "aac", "flac")
    private val KNOWN_VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "mkv", "m4v")
    private val KNOWN_SHORTENER_DOMAINS =
        setOf("clck.ru", "bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rb.gy", "shorturl.at", "vk.cc")

    private val MESHPIC_REGEX =
        Regex("""https?://(?:www\.)?meshpic\.org/(?:image/|i/)?([A-Za-z0-9_-]+)/?""", RegexOption.IGNORE_CASE)
    private val JUNKDATA_REGEX =
        Regex("""https?://(?:www\.)?junkdata\.ru/(?:v/|i/)?([A-Za-z0-9_-]+)/?""", RegexOption.IGNORE_CASE)
    private val MESHFILES_REGEX =
        Regex(
            """https?://(?:www\.)?d\.privatepractice\.app/([A-Za-z0-9_-]{6,64})(?:/preview)?/?""",
            RegexOption.IGNORE_CASE,
        )
    private val IMGBB_VIEWER_REGEX =
        Regex("""https?://(?:www\.)?ibb\.co/([A-Za-z0-9_-]+)(?:/[^\s<>"']*)?""", RegexOption.IGNORE_CASE)
    private val IMGBB_DIRECT_REGEX = Regex("""https?://(?:www\.)?i\.ibb\.co/[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val GENERAL_URL_REGEX = Regex("""https?://[^\s<>"']+[^\s<>"'.,;:!?)]""", RegexOption.IGNORE_CASE)
    private val OG_IMAGE_REGEX =
        Regex(
            """<meta\s+[^>]*?(?:property|name)=["'](?:og:image|twitter:image)["'][^>]*?content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_IMAGE_REVERSE_REGEX =
        Regex(
            """<meta\s+[^>]*?content=["']([^"']+)["'][^>]*?(?:property|name)=["'](?:og:image|twitter:image)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_VIDEO_REGEX =
        Regex(
            """<meta\s+[^>]*?(?:property|name)=["']""" +
                """(?:og:video(?::url|:secure_url)?|twitter:player:stream)["'][^>]*?content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_VIDEO_REVERSE_REGEX =
        Regex(
            """<meta\s+[^>]*?content=["']([^"']+)["'][^>]*?""" +
                """(?:property|name)=["'](?:og:video(?::url|:secure_url)?|twitter:player:stream)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_AUDIO_REGEX =
        Regex(
            """<meta\s+[^>]*?(?:property|name)=["']og:audio(?::url|:secure_url)?["'][^>]*?content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_AUDIO_REVERSE_REGEX =
        Regex(
            """<meta\s+[^>]*?content=["']([^"']+)["'][^>]*?(?:property|name)=["']og:audio(?::url|:secure_url)?["']""",
            RegexOption.IGNORE_CASE,
        )
    private val OG_TITLE_REGEX =
        Regex(
            """<meta\s+[^>]*?(?:property|name)=["'](?:og:title|twitter:title)["'][^>]*?content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
    private val VIDEO_TAG_SRC_REGEX = Regex("""<video[^>]*?\ssrc=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val VIDEO_POSTER_REGEX = Regex("""<video[^>]*?\sposter=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val AUDIO_TAG_SRC_REGEX = Regex("""<audio[^>]*?\ssrc=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val SOURCE_TAG_REGEX = Regex("""<source[^>]*?\ssrc=["']([^"']+)["']([^>]*)>""", RegexOption.IGNORE_CASE)
    private val CONTENT_DISPOSITION_FILENAME_REGEX =
        Regex("""filename\*?=(?:UTF-8'')?["']?([^"';\r\n]+)["']?""", RegexOption.IGNORE_CASE)
    private val EXCLUDED_KEYWORDS = setOf("upload", "static", "privacy", "terms", "favicon", "about", "api")
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val sharedHttpClient by lazy {
        HttpClient {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MS
                connectTimeoutMillis = TIMEOUT_MS
                socketTimeoutMillis = TIMEOUT_MS
            }
        }
    }

    fun extractFirstUrl(text: String): String? {
        val match = GENERAL_URL_REGEX.find(text) ?: return null
        return match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'', '>')
    }

    fun extractAllUrls(text: String): List<String> {
        val matches = GENERAL_URL_REGEX.findAll(text)
        return matches
            .map { match -> match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'', '>') }
            .toList()
    }

    fun isPhotoHostingOrDirectImageUrl(url: String): Boolean {
        if (isKnownPhotoHost(url) || isKnownShortener(url)) return true
        val cleanUrl = url.substringBefore('?').substringBefore('#')
        val ext = cleanUrl.substringAfterLast('.', "").lowercase()
        return ext in KNOWN_IMAGE_EXTENSIONS || ext in KNOWN_AUDIO_EXTENSIONS || ext in KNOWN_VIDEO_EXTENSIONS
    }

    fun isKnownShortener(url: String): Boolean {
        val host =
            url.removePrefix("http://").removePrefix("https://").substringBefore('/').substringBefore(':').lowercase()
        return host in KNOWN_SHORTENER_DOMAINS
    }

    fun isKnownPhotoHost(url: String): Boolean {
        val meshpicId = MESHPIC_REGEX.matchEntire(url)?.groupValues?.getOrNull(1)?.lowercase()
        val junkdataId = JUNKDATA_REGEX.matchEntire(url)?.groupValues?.getOrNull(1)?.lowercase()
        val meshfilesId = MESHFILES_REGEX.matchEntire(url)?.groupValues?.getOrNull(1)?.lowercase()
        val imgbbViewerId = IMGBB_VIEWER_REGEX.matchEntire(url)?.groupValues?.getOrNull(1)?.lowercase()
        val isImgbbDirect = IMGBB_DIRECT_REGEX.matchEntire(url) != null

        val isKnownId =
            (meshpicId ?: junkdataId ?: meshfilesId ?: imgbbViewerId)?.let { it !in EXCLUDED_KEYWORDS } ?: false
        return isImgbbDirect || isKnownId
    }

    @Suppress("ReturnCount")
    fun getFastPathMedia(url: String): ResolvedMedia? {
        if (JUNKDATA_REGEX.matchEntire(url) != null) {
            return null
        }

        val cleanUrl = url.substringBefore('?').substringBefore('#')
        val ext = cleanUrl.substringAfterLast('.', "").lowercase()
        if (ext in KNOWN_AUDIO_EXTENSIONS) {
            return ResolvedMedia(originalUrl = url, mediaUrl = url, type = ResolvedMediaType.AUDIO)
        }
        if (ext in KNOWN_VIDEO_EXTENSIONS) {
            return ResolvedMedia(originalUrl = url, mediaUrl = url, type = ResolvedMediaType.VIDEO)
        }

        val fastImage = getFastPathImageUrl(url) ?: return null
        return ResolvedMedia(originalUrl = url, mediaUrl = fastImage, type = ResolvedMediaType.IMAGE)
    }

    @Suppress("ReturnCount")
    fun getFastPathImageUrl(url: String): String? {
        cache.value[url]?.let {
            return it
        }

        val meshpicMatch = MESHPIC_REGEX.matchEntire(url)
        if (meshpicMatch != null) {
            val id = meshpicMatch.groupValues[1]
            if (id.lowercase() !in EXCLUDED_KEYWORDS) {
                val resolved = "https://meshpic.org/image/$id"
                putInCache(url, resolved)
                return resolved
            }
        }

        val junkdataMatch = JUNKDATA_REGEX.matchEntire(url)
        if (junkdataMatch != null) {
            val id = junkdataMatch.groupValues[1]
            if (id.lowercase() !in EXCLUDED_KEYWORDS) {
                val resolved = "https://junkdata.ru/i/$id"
                putInCache(url, resolved)
                return resolved
            }
        }

        val meshfilesMatch = MESHFILES_REGEX.matchEntire(url)
        if (meshfilesMatch != null) {
            val id = meshfilesMatch.groupValues[1]
            if (id.lowercase() !in EXCLUDED_KEYWORDS) {
                val resolved = "https://d.privatepractice.app/$id"
                putInCache(url, resolved)
                return resolved
            }
        }

        if (IMGBB_DIRECT_REGEX.matchEntire(url) != null) {
            putInCache(url, url)
            return url
        }

        val cleanUrl = url.substringBefore('?').substringBefore('#')
        val ext = cleanUrl.substringAfterLast('.', "").lowercase()
        if (ext in KNOWN_IMAGE_EXTENSIONS) {
            putInCache(url, url)
            return url
        }
        return null
    }

    suspend fun resolveImageUrl(url: String, httpClient: HttpClient = sharedHttpClient): String? {
        getFastPathImageUrl(url)?.let {
            return it
        }
        if (cache.value.containsKey(url)) return cache.value[url]

        if (!SafeUrlValidator.isSafeUrl(url)) {
            putInCache(url, null)
            return null
        }

        val client = httpClient.config {
            followRedirects = false
        }

        return try {
            var currentUrl = url
            var hops = 0

            while (hops < MAX_REDIRECT_HOPS) {
                if (!SafeUrlValidator.isSafeUrl(currentUrl)) {
                    putInCache(url, null)
                    return null
                }

                val headResponse = runCatching {
                    client.head(currentUrl) { header(HttpHeaders.UserAgent, USER_AGENT) }
                }
                    .getOrNull()

                if (headResponse != null && headResponse.status.value in 300..399) {
                    val location = headResponse.headers[HttpHeaders.Location]
                    if (location.isNullOrBlank()) {
                        putInCache(url, null)
                        return null
                    }
                    currentUrl = SafeUrlValidator.resolveRelativeUrl(currentUrl, location)
                    hops++
                    continue
                }

                val headContentType = headResponse?.headers?.get(HttpHeaders.ContentType)?.lowercase()
                if (headContentType != null && headContentType.startsWith("image/")) {
                    putInCache(url, currentUrl)
                    return currentUrl
                }

                // If HTML, check OpenGraph / Twitter meta tags
                val shouldInspectHtml =
                    isKnownPhotoHost(currentUrl) ||
                        isKnownShortener(url) ||
                        (headContentType != null && headContentType.contains("text/html"))

                if (shouldInspectHtml) {
                    val getResponse = runCatching {
                        client.get(currentUrl) {
                            header(HttpHeaders.UserAgent, USER_AGENT)
                            header(HttpHeaders.Range, "bytes=0-$MAX_HTML_BYTES")
                        }
                    }
                        .getOrNull()

                    if (getResponse != null && getResponse.status.value in 300..399) {
                        val location = getResponse.headers[HttpHeaders.Location]
                        if (!location.isNullOrBlank()) {
                            currentUrl = SafeUrlValidator.resolveRelativeUrl(currentUrl, location)
                            hops++
                            continue
                        }
                    }

                    val resolved = inspectHtmlForImage(currentUrl, getResponse)
                    if (resolved != null) {
                        putInCache(url, resolved)
                        return resolved
                    }
                }

                break
            }

            putInCache(url, null)
            null
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.w(e) { "Failed to resolve image URL for $url" }
            putInCache(url, null)
            null
        }
    }

    private suspend fun inspectHtmlForImage(currentUrl: String, response: HttpResponse?): String? {
        if (response == null) return null
        val getContentType = response.headers[HttpHeaders.ContentType]?.lowercase()
        if (getContentType != null && getContentType.startsWith("image/")) {
            return currentUrl
        }
        if (getContentType != null && getContentType.contains("text/html")) {
            val body = runCatching { response.readBoundedText(MAX_HTML_BYTES) }.getOrDefault("")
            val ogMatch = OG_IMAGE_REGEX.find(body) ?: OG_IMAGE_REVERSE_REGEX.find(body)
            val ogImage = ogMatch?.groupValues?.getOrNull(1)
            if (!ogImage.isNullOrBlank()) {
                val resolved = SafeUrlValidator.resolveRelativeUrl(currentUrl, ogImage)
                if (SafeUrlValidator.isSafeUrl(resolved)) {
                    return resolved
                }
            }
        }
        return null
    }

    suspend fun resolveMedia(url: String, httpClient: HttpClient = sharedHttpClient): ResolvedMedia? {
        getFastPathMedia(url)?.let {
            return it
        }
        if (mediaCache.value.containsKey(url)) return mediaCache.value[url]

        if (!SafeUrlValidator.isSafeUrl(url)) {
            putMediaInCache(url, null)
            return null
        }

        val junkdataMatch = JUNKDATA_REGEX.matchEntire(url)
        val junkdataId = junkdataMatch?.groupValues?.getOrNull(1)?.takeIf { it.lowercase() !in EXCLUDED_KEYWORDS }
        val initialProbeUrl = if (junkdataId != null) "https://junkdata.ru/i/$junkdataId" else url
        val fallbackViewerUrl = if (junkdataId != null) "https://junkdata.ru/v/$junkdataId" else null

        val client = httpClient.config {
            followRedirects = false
        }

        return try {
            var currentUrl = initialProbeUrl
            var hops = 0

            while (hops < MAX_REDIRECT_HOPS) {
                if (!SafeUrlValidator.isSafeUrl(currentUrl)) {
                    putMediaInCache(url, null)
                    return null
                }

                val headResponse = runCatching {
                    client.head(currentUrl) { header(HttpHeaders.UserAgent, USER_AGENT) }
                }
                    .getOrNull()

                if (headResponse != null && headResponse.status.value in 300..399) {
                    val location = headResponse.headers[HttpHeaders.Location]
                    if (location.isNullOrBlank()) {
                        putMediaInCache(url, null)
                        return null
                    }
                    currentUrl = SafeUrlValidator.resolveRelativeUrl(currentUrl, location)
                    hops++
                    continue
                }

                detectDirectMediaFromResponse(url, currentUrl, headResponse)?.let { resolved ->
                    putMediaInCache(url, resolved)
                    return resolved
                }

                val headContentType = headResponse?.headers?.get(HttpHeaders.ContentType)?.lowercase()
                val shouldInspectHtml =
                    isKnownPhotoHost(url) ||
                        isKnownPhotoHost(currentUrl) ||
                        isKnownShortener(url) ||
                        (headContentType != null && headContentType.contains("text/html"))

                if (shouldInspectHtml) {
                    val htmlProbeUrl = fallbackViewerUrl ?: currentUrl
                    if (SafeUrlValidator.isSafeUrl(htmlProbeUrl)) {
                        val getResponse = runCatching {
                            client.get(htmlProbeUrl) {
                                header(HttpHeaders.UserAgent, USER_AGENT)
                                header(HttpHeaders.Range, "bytes=0-$MAX_HTML_BYTES")
                            }
                        }
                            .getOrNull()

                        if (getResponse != null && getResponse.status.value in 300..399) {
                            val location = getResponse.headers[HttpHeaders.Location]
                            if (!location.isNullOrBlank()) {
                                currentUrl = SafeUrlValidator.resolveRelativeUrl(htmlProbeUrl, location)
                                hops++
                                continue
                            }
                        }

                        detectDirectMediaFromResponse(url, htmlProbeUrl, getResponse)?.let { resolved ->
                            putMediaInCache(url, resolved)
                            return resolved
                        }

                        inspectHtmlForMedia(url, htmlProbeUrl, getResponse)?.let { resolved ->
                            putMediaInCache(url, resolved)
                            return resolved
                        }
                    }
                }

                break
            }

            putMediaInCache(url, null)
            null
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.w(e) { "Failed to resolve media URL for $url" }
            putMediaInCache(url, null)
            null
        }
    }

    private fun detectDirectMediaFromResponse(
        originalUrl: String,
        currentUrl: String,
        response: HttpResponse?,
    ): ResolvedMedia? {
        if (response == null) return null
        val contentType = response.headers[HttpHeaders.ContentType]?.lowercase()
        val disposition = response.headers[HttpHeaders.ContentDisposition]
        val dispositionFilename = disposition?.let {
            CONTENT_DISPOSITION_FILENAME_REGEX.find(it)?.groupValues?.getOrNull(1)
        }
        val ext = dispositionFilename?.substringAfterLast('.', "")?.lowercase()

        val mediaType =
            when {
                contentType?.startsWith("image/") == true -> ResolvedMediaType.IMAGE
                contentType?.startsWith("audio/") == true -> ResolvedMediaType.AUDIO
                contentType?.startsWith("video/") == true -> ResolvedMediaType.VIDEO
                ext in KNOWN_IMAGE_EXTENSIONS -> ResolvedMediaType.IMAGE
                ext in KNOWN_AUDIO_EXTENSIONS -> ResolvedMediaType.AUDIO
                ext in KNOWN_VIDEO_EXTENSIONS -> ResolvedMediaType.VIDEO
                else -> null
            } ?: return null

        return ResolvedMedia(
            originalUrl = originalUrl,
            mediaUrl = currentUrl,
            type = mediaType,
            title = dispositionFilename,
        )
    }

    private suspend fun inspectHtmlForMedia(
        originalUrl: String,
        currentUrl: String,
        response: HttpResponse?,
    ): ResolvedMedia? {
        if (response == null) return null
        val getContentType = response.headers[HttpHeaders.ContentType]?.lowercase() ?: return null
        if (!getContentType.contains("text/html")) return null

        val body = runCatching { response.readBoundedText(MAX_HTML_BYTES) }.getOrDefault("")
        val title = OG_TITLE_REGEX.find(body)?.groupValues?.getOrNull(1)

        val videoUrl =
            OG_VIDEO_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: OG_VIDEO_REVERSE_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: VIDEO_TAG_SRC_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: SOURCE_TAG_REGEX.findAll(body)
                    .firstOrNull { match ->
                        val src = match.groupValues[1].lowercase()
                        val attrs = match.groupValues[2].lowercase()
                        attrs.contains("video/") ||
                            src.substringBefore('?').substringAfterLast('.', "") in KNOWN_VIDEO_EXTENSIONS
                    }
                    ?.groupValues
                    ?.getOrNull(1)

        if (!videoUrl.isNullOrBlank()) {
            val resolved = SafeUrlValidator.resolveRelativeUrl(currentUrl, videoUrl)
            if (SafeUrlValidator.isSafeUrl(resolved)) {
                val posterOrOgImage =
                    VIDEO_POSTER_REGEX.find(body)?.groupValues?.getOrNull(1)
                        ?: OG_IMAGE_REGEX.find(body)?.groupValues?.getOrNull(1)
                        ?: OG_IMAGE_REVERSE_REGEX.find(body)?.groupValues?.getOrNull(1)
                val resolvedPreview =
                    posterOrOgImage
                        ?.let { SafeUrlValidator.resolveRelativeUrl(currentUrl, it) }
                        ?.takeIf { SafeUrlValidator.isSafeUrl(it) }
                return ResolvedMedia(
                    originalUrl = originalUrl,
                    mediaUrl = resolved,
                    type = ResolvedMediaType.VIDEO,
                    title = title,
                    previewUrl = resolvedPreview,
                )
            }
        }

        val audioUrl =
            OG_AUDIO_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: OG_AUDIO_REVERSE_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: AUDIO_TAG_SRC_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: SOURCE_TAG_REGEX.findAll(body)
                    .firstOrNull { match ->
                        val src = match.groupValues[1].lowercase()
                        val attrs = match.groupValues[2].lowercase()
                        attrs.contains("audio/") ||
                            src.substringBefore('?').substringAfterLast('.', "") in KNOWN_AUDIO_EXTENSIONS
                    }
                    ?.groupValues
                    ?.getOrNull(1)

        if (!audioUrl.isNullOrBlank()) {
            val resolved = SafeUrlValidator.resolveRelativeUrl(currentUrl, audioUrl)
            if (SafeUrlValidator.isSafeUrl(resolved)) {
                return ResolvedMedia(
                    originalUrl = originalUrl,
                    mediaUrl = resolved,
                    type = ResolvedMediaType.AUDIO,
                    title = title,
                )
            }
        }

        val ogMatch = OG_IMAGE_REGEX.find(body) ?: OG_IMAGE_REVERSE_REGEX.find(body)
        val ogImage = ogMatch?.groupValues?.getOrNull(1)
        if (!ogImage.isNullOrBlank()) {
            val resolved = SafeUrlValidator.resolveRelativeUrl(currentUrl, ogImage)
            if (SafeUrlValidator.isSafeUrl(resolved)) {
                return ResolvedMedia(
                    originalUrl = originalUrl,
                    mediaUrl = resolved,
                    type = ResolvedMediaType.IMAGE,
                    title = title,
                )
            }
        }

        return null
    }

    private fun putMediaInCache(url: String, result: ResolvedMedia?) {
        mediaCache.update { current ->
            if (current.size >= MAX_CACHE_SIZE) {
                val pruned =
                    current.entries.drop(current.size - MAX_CACHE_SIZE + EVICTION_COUNT).associate {
                        it.key to it.value
                    }
                pruned + (url to result)
            } else {
                current + (url to result)
            }
        }
    }

    private fun putInCache(url: String, result: String?) {
        cache.update { current ->
            if (current.size >= MAX_CACHE_SIZE) {
                val pruned =
                    current.entries.drop(current.size - MAX_CACHE_SIZE + EVICTION_COUNT).associate {
                        it.key to it.value
                    }
                pruned + (url to result)
            } else {
                current + (url to result)
            }
        }
    }
}
