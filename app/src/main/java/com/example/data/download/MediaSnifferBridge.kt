package com.example.data.download

import android.webkit.JavascriptInterface
import java.util.Locale

enum class VideoQualityTier(
    val id: String,
    val shortLabel: String,
    val subtitleLabel: String,
    val defaultExtension: String,
    val defaultMimeType: String,
    val sizeMultiplier: Double,
    val fallbackEstimateBytes: Long
) {
    Q1080P(
        id = DownloadPreferencesStore.QUALITY_1080P,
        shortLabel = "1080p",
        subtitleLabel = "Full HD",
        defaultExtension = ".mp4",
        defaultMimeType = "video/mp4",
        sizeMultiplier = 1.0,
        fallbackEstimateBytes = 48L * 1024L * 1024L
    ),
    Q720P(
        id = DownloadPreferencesStore.QUALITY_720P,
        shortLabel = "720p",
        subtitleLabel = "HD",
        defaultExtension = ".mp4",
        defaultMimeType = "video/mp4",
        sizeMultiplier = 0.50,
        fallbackEstimateBytes = 24L * 1024L * 1024L
    ),
    Q480P(
        id = DownloadPreferencesStore.QUALITY_480P,
        shortLabel = "480p",
        subtitleLabel = "SD",
        defaultExtension = ".mp4",
        defaultMimeType = "video/mp4",
        sizeMultiplier = 0.25,
        fallbackEstimateBytes = 12L * 1024L * 1024L
    ),
    AUDIO_ONLY(
        id = DownloadPreferencesStore.QUALITY_AUDIO_ONLY,
        shortLabel = "Audio Only",
        subtitleLabel = "M4A / MP3",
        defaultExtension = ".m4a",
        defaultMimeType = "audio/mp4",
        sizeMultiplier = 0.085,
        fallbackEstimateBytes = 4L * 1024L * 1024L
    );

    val formatTag: String
        get() = when (this) {
            AUDIO_ONLY -> "M4A Audio"
            else -> "$shortLabel MP4"
        }

    companion object {
        fun fromPreference(pref: String): VideoQualityTier? {
            return when {
                pref.equals(DownloadPreferencesStore.QUALITY_1080P, ignoreCase = true) -> Q1080P
                pref.equals(DownloadPreferencesStore.QUALITY_720P, ignoreCase = true) -> Q720P
                pref.equals(DownloadPreferencesStore.QUALITY_480P, ignoreCase = true) -> Q480P
                pref.equals(DownloadPreferencesStore.QUALITY_AUDIO_ONLY, ignoreCase = true) -> AUDIO_ONLY
                else -> null
            }
        }
    }
}

data class VideoQualityOption(
    val tier: VideoQualityTier,
    val streamUrl: String,
    val mimeType: String,
    val estimatedBytes: Long,
    val isExactVariant: Boolean = false,
    val isAvailable: Boolean = true
) {
    val formattedEstimatedSize: String
        get() {
            val bytes = if (estimatedBytes > 0L) estimatedBytes else tier.fallbackEstimateBytes
            return "~${ApkInstallerHelper.formatFileSize(bytes)}"
        }
}

data class DetectedMediaStream(
    val id: String,
    val url: String,
    val title: String,
    val mimeType: String,
    val resolutionLabel: String = "",
    val sizeBytes: Long = 0L,
    val sourcePageUrl: String = "",
    val detectedAtMs: Long = System.currentTimeMillis()
) {
    val shortBadgeLabel: String
        get() = when {
            resolutionLabel.isNotBlank() -> resolutionLabel
            url.contains("1080", ignoreCase = true) -> "1080p"
            url.contains("720", ignoreCase = true) -> "720p"
            url.contains("480", ignoreCase = true) -> "480p"
            url.contains(".m3u8", ignoreCase = true) -> "HLS"
            url.contains(".webm", ignoreCase = true) -> "WebM"
            else -> "720p"
        }
}

class SilentDownloadJsBridge(
    private val onVideoDetected: (url: String, title: String, mimeType: String, resolution: String) -> Unit,
    private val onBlobDataReady: (requestId: String, fileName: String, mimeType: String, base64Data: String) -> Unit
) {
    @JavascriptInterface
    fun notifyVideoDetected(url: String?, title: String?, mimeType: String?, resolution: String?) {
        val cleanUrl = url?.trim().orEmpty()
        if (cleanUrl.isBlank()) return
        onVideoDetected(
            cleanUrl,
            title?.trim().orEmpty(),
            mimeType?.trim().orEmpty(),
            resolution?.trim().orEmpty()
        )
    }

    @JavascriptInterface
    fun deliverBlobData(requestId: String?, fileName: String?, mimeType: String?, base64Data: String?) {
        val payload = base64Data?.trim().orEmpty()
        if (payload.isBlank()) return
        onBlobDataReady(
            requestId.orEmpty(),
            fileName?.trim().orEmpty(),
            mimeType?.trim().orEmpty(),
            payload
        )
    }
}

object MediaSnifferBridge {
    const val JS_BRIDGE_NAME = "SilentMediaBridge"

    private val MEDIA_EXTENSIONS = listOf(".mp4", ".webm", ".m3u8", ".mpd", ".mov", ".m4v", ".m4a", ".mp3")
    private val QUALITY_SUFFIX_REGEX = Regex("_(1080p|720p|480p|360p|audio)$", RegexOption.IGNORE_CASE)

    fun isDetectableMediaUrl(url: String?, mimeType: String? = null): Boolean {
        val cleanUrl = url?.trim()?.lowercase(Locale.US).orEmpty()
        val cleanMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanMime.startsWith("video/") ||
            cleanMime.contains("mpegurl") ||
            cleanMime.contains("dash+xml")
        ) {
            return true
        }
        if (cleanUrl.isBlank() || cleanUrl.startsWith("javascript:")) return false
        val pathOnly = cleanUrl.substringBefore("?").substringBefore("#")
        return MEDIA_EXTENSIONS.any { ext -> pathOnly.endsWith(ext) } ||
            cleanUrl.contains(".m3u8") ||
            cleanUrl.contains("mime=video")
    }

    fun inferMimeTypeFromUrl(url: String): String {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains(".m3u8") -> "application/vnd.apple.mpegurl"
            lower.contains(".webm") -> "video/webm"
            lower.contains(".mpd") -> "application/dash+xml"
            lower.contains(".mov") -> "video/quicktime"
            lower.contains(".m4a") -> "audio/mp4"
            lower.contains(".mp3") -> "audio/mpeg"
            else -> "video/mp4"
        }
    }

    fun detectTierFromStream(url: String, resolutionLabel: String, mimeType: String? = null): VideoQualityTier {
        val combined = "$resolutionLabel $url ${mimeType.orEmpty()}".lowercase(Locale.US)
        return when {
            combined.contains("audio") ||
                combined.startsWith("audio/") ||
                combined.contains(".m4a") ||
                combined.contains(".mp3") -> VideoQualityTier.AUDIO_ONLY
            combined.contains("1080") || combined.contains("fhd") || combined.contains("fullhd") -> VideoQualityTier.Q1080P
            combined.contains("480") || combined.contains("360") || combined.contains("sd") -> VideoQualityTier.Q480P
            else -> VideoQualityTier.Q720P
        }
    }

    fun highestResolutionLabel(streams: List<DetectedMediaStream>): String {
        if (streams.isEmpty()) return ""
        val tiers = streams.map { detectTierFromStream(it.url, it.resolutionLabel, it.mimeType) }
        return when {
            VideoQualityTier.Q1080P in tiers -> "1080p"
            VideoQualityTier.Q720P in tiers -> "720p"
            VideoQualityTier.Q480P in tiers -> "480p"
            else -> streams.first().shortBadgeLabel
        }
    }

    fun buildQualityOptionsForStreams(
        pageStreams: List<DetectedMediaStream>,
        primaryUrl: String,
        primaryMime: String?,
        primarySizeBytes: Long,
        primaryResolutionLabel: String
    ): List<VideoQualityOption> {
        val allStreams = buildList {
            if (primaryUrl.isNotBlank()) {
                add(
                    DetectedMediaStream(
                        id = "primary",
                        url = primaryUrl,
                        title = "",
                        mimeType = primaryMime ?: inferMimeTypeFromUrl(primaryUrl),
                        resolutionLabel = primaryResolutionLabel,
                        sizeBytes = primarySizeBytes
                    )
                )
            }
            addAll(pageStreams)
        }.distinctBy { it.url }

        val byTier = mutableMapOf<VideoQualityTier, DetectedMediaStream>()
        allStreams.forEach { stream ->
            val tier = detectTierFromStream(stream.url, stream.resolutionLabel, stream.mimeType)
            if (!byTier.containsKey(tier)) {
                byTier[tier] = stream
            }
        }

        val hasMultipleVideoVariants = byTier.keys.count { it != VideoQualityTier.AUDIO_ONLY } > 1
        val detectedPrimaryTier = detectTierFromStream(primaryUrl, primaryResolutionLabel, primaryMime)
        val anchorVideoStream = byTier[detectedPrimaryTier]
            ?: allStreams.firstOrNull()
            ?: DetectedMediaStream(
                id = "anchor",
                url = primaryUrl,
                title = "",
                mimeType = primaryMime ?: "video/mp4",
                resolutionLabel = primaryResolutionLabel,
                sizeBytes = primarySizeBytes
            )

        val baseline1080Bytes = when {
            (byTier[VideoQualityTier.Q1080P]?.sizeBytes ?: 0L) > 0L -> byTier[VideoQualityTier.Q1080P]!!.sizeBytes
            primarySizeBytes > 0L -> (primarySizeBytes / detectedPrimaryTier.sizeMultiplier).toLong().coerceAtLeast(1024L)
            else -> VideoQualityTier.Q1080P.fallbackEstimateBytes
        }

        return VideoQualityTier.entries.map { tier ->
            val exact = byTier[tier]
            if (exact != null) {
                val estBytes = if (exact.sizeBytes > 0L) exact.sizeBytes else (baseline1080Bytes * tier.sizeMultiplier).toLong()
                VideoQualityOption(
                    tier = tier,
                    streamUrl = exact.url,
                    mimeType = exact.mimeType.ifBlank { tier.defaultMimeType },
                    estimatedBytes = estBytes,
                    isExactVariant = true,
                    isAvailable = true
                )
            } else if (tier == VideoQualityTier.AUDIO_ONLY) {
                val estAudioBytes = (baseline1080Bytes * tier.sizeMultiplier).toLong().coerceAtLeast(1024L)
                VideoQualityOption(
                    tier = tier,
                    streamUrl = anchorVideoStream.url,
                    mimeType = VideoQualityTier.AUDIO_ONLY.defaultMimeType,
                    estimatedBytes = estAudioBytes,
                    isExactVariant = false,
                    isAvailable = true
                )
            } else {
                val available = if (hasMultipleVideoVariants) false else (tier == detectedPrimaryTier)
                VideoQualityOption(
                    tier = tier,
                    streamUrl = anchorVideoStream.url,
                    mimeType = tier.defaultMimeType,
                    estimatedBytes = (baseline1080Bytes * tier.sizeMultiplier).toLong(),
                    isExactVariant = false,
                    isAvailable = available
                )
            }
        }
    }

    fun selectDefaultOption(
        options: List<VideoQualityOption>,
        preferredQuality: String
    ): VideoQualityOption? {
        if (options.isEmpty()) return null
        val targetTier = VideoQualityTier.fromPreference(preferredQuality)
        if (targetTier != null) {
            options.firstOrNull { it.tier == targetTier && it.isAvailable }?.let { return it }
        }
        return options.firstOrNull { it.isAvailable && it.tier != VideoQualityTier.AUDIO_ONLY }
            ?: options.firstOrNull { it.isAvailable }
            ?: options.first()
    }

    fun applyQualityToFileName(fileName: String, tier: VideoQualityTier): String {
        val clean = fileName.trim().ifBlank { "silent_video" }
        val dotIndex = clean.lastIndexOf('.')
        val rawStem = if (dotIndex > 0) clean.substring(0, dotIndex) else clean
        val normalizedStem = rawStem.replace(QUALITY_SUFFIX_REGEX, "").ifBlank { "silent_video" }
        val suffix = when (tier) {
            VideoQualityTier.Q1080P -> "_1080p"
            VideoQualityTier.Q720P -> "_720p"
            VideoQualityTier.Q480P -> "_480p"
            VideoQualityTier.AUDIO_ONLY -> "_audio"
        }
        val ext = tier.defaultExtension
        return "$normalizedStem$suffix$ext"
    }

    fun parseHlsMasterVariants(masterUrl: String, playlistText: String): List<DetectedMediaStream> {
        val lines = playlistText.lines()
        val results = mutableListOf<DetectedMediaStream>()
        var pendingRes = ""
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val resMatch = Regex("RESOLUTION=\\d+x(\\d+)", RegexOption.IGNORE_CASE).find(trimmed)
                val height = resMatch?.groupValues?.get(1)?.toIntOrNull()
                pendingRes = when {
                    height == null -> ""
                    height >= 1000 -> "1080p"
                    height >= 700 -> "720p"
                    else -> "480p"
                }
            } else if (trimmed.isNotBlank() && !trimmed.startsWith("#")) {
                val resolvedUrl = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                    trimmed
                } else {
                    runCatching {
                        java.net.URI(masterUrl).resolve(trimmed).toString()
                    }.getOrDefault(trimmed)
                }
                results.add(
                    DetectedMediaStream(
                        id = resolvedUrl.hashCode().toString(),
                        url = resolvedUrl,
                        title = "HLS Stream",
                        mimeType = "application/vnd.apple.mpegurl",
                        resolutionLabel = pendingRes.ifBlank { detectTierFromStream(resolvedUrl, "").shortLabel }
                    )
                )
                pendingRes = ""
            }
        }
        return results.distinctBy { it.url }
    }

    val VIDEO_SNIFFER_JS = """
        (function() {
            if (window.__silentMediaSnifferInstalled) {
                if (typeof window.__silentScanVideos === 'function') window.__silentScanVideos();
                return;
            }
            window.__silentMediaSnifferInstalled = true;
            var seen = {};
            function report(src, title, mime, width, height, explicitRes) {
                if (!src || src.indexOf('javascript:') === 0) return;
                if (seen[src]) return;
                seen[src] = true;
                var res = explicitRes || ((width && height && width > 0 && height > 0) ? (height + 'p') : '');
                var resolvedTitle = title || document.title || 'Page Video';
                if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.notifyVideoDetected) {
                    window.$JS_BRIDGE_NAME.notifyVideoDetected(src, resolvedTitle, mime || '', res);
                }
            }
            window.__silentScanVideos = function() {
                try {
                    var videos = document.querySelectorAll('video');
                    for (var i = 0; i < videos.length; i++) {
                        var v = videos[i];
                        var w = v.videoWidth || 0;
                        var h = v.videoHeight || 0;
                        var label = v.getAttribute('title') || v.getAttribute('aria-label') || document.title || '';
                        if (v.currentSrc) {
                            report(v.currentSrc, label, '', w, h, '');
                        }
                        if (v.src) {
                            report(v.src, label, '', w, h, '');
                        }
                        var sources = v.querySelectorAll('source');
                        for (var j = 0; j < sources.length; j++) {
                            var s = sources[j];
                            if (s && s.src) {
                                var attrRes = s.getAttribute('res') || s.getAttribute('data-res') || s.getAttribute('label') || s.getAttribute('size') || '';
                                report(s.src, label, s.type || '', w, h, attrRes);
                            }
                        }
                    }
                } catch (e) {}
            };
            window.__silentScanVideos();
            try {
                var observer = new MutationObserver(function() {
                    window.__silentScanVideos();
                });
                if (document.documentElement) {
                    observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
                }
            } catch (e) {}
            document.addEventListener('play', function() { window.__silentScanVideos(); }, true);
        })();
    """.trimIndent()

    fun buildBlobFetchScript(
        blobUrl: String,
        suggestedFileName: String,
        fallbackMimeType: String,
        requestId: String
    ): String {
        val escapedUrl = escapeJsString(blobUrl)
        val escapedName = escapeJsString(suggestedFileName)
        val escapedMime = escapeJsString(fallbackMimeType)
        val escapedId = escapeJsString(requestId)
        return """
            (function() {
                try {
                    var u = "$escapedUrl";
                    var reqId = "$escapedId";
                    var fname = "$escapedName";
                    var fmime = "$escapedMime";
                    if (u.indexOf("data:") === 0) {
                        var comma = u.indexOf(",");
                        if (comma !== -1 && window.$JS_BRIDGE_NAME) {
                            var meta = u.substring(5, comma);
                            var mime = meta.split(";")[0] || fmime;
                            var b64 = u.substring(comma + 1);
                            window.$JS_BRIDGE_NAME.deliverBlobData(reqId, fname, mime, b64);
                        }
                        return;
                    }
                    fetch(u).then(function(resp) {
                        return resp.blob();
                    }).then(function(blob) {
                        var reader = new FileReader();
                        reader.onloadend = function() {
                            var result = reader.result || "";
                            var idx = result.indexOf(",");
                            if (idx !== -1 && window.$JS_BRIDGE_NAME) {
                                window.$JS_BRIDGE_NAME.deliverBlobData(
                                    reqId,
                                    fname,
                                    blob.type || fmime || "application/octet-stream",
                                    result.substring(idx + 1)
                                );
                            }
                        };
                        reader.readAsDataURL(blob);
                    }).catch(function() {});
                } catch (e) {}
            })();
        """.trimIndent()
    }

    private fun escapeJsString(input: String): String {
        return input
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "")
            .replace("\r", "")
    }
}
