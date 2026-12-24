package com.hephaestus.app.data.compress

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.Mp4LocationData
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.hephaestus.app.data.FileCategory
import com.hephaestus.app.data.FileEntry
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class VideoPlan(
    override val file: FileEntry,
    val source: VideoInfo,
    /** Set when the video is scaled down. */
    val outShortSide: Int?,
    val videoBitrate: Int,
    val hevc: Boolean,
    override val estimatedBytes: Long,
) : CompressionPlan {
    override val extension = "mp4"
    override val skipReason: String? = null
    override val summary = "${outShortSide ?: source.shortSide}p · ${if (hevc) "H.265" else "H.264"}"

    override suspend fun compress(context: Context, dest: File, onProgress: (Float) -> Unit) =
        VideoCompressor.compress(context, this, dest, onProgress)
}

class VideoInfo(
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val videoMime: String,
    val videoBitrate: Long,
    val audioBitrate: Long,
    val frameRate: Int,
    val audioTracks: Int,
    val subtitleTracks: Int,
) {
    val shortSide: Int get() = minOf(width, height)
}

/**
 * Re-encodes videos with the phone's own encoder (Media3 Transformer): H.265 where there is
 * a hardware encoder for it, otherwise H.264. The sound is copied across untouched.
 */
@OptIn(UnstableApi::class)
object VideoCompressor {
    private val supported = setOf("mp4", "m4v", "mov", "3gp", "mkv", "webm")

    fun isSupported(file: FileEntry): Boolean =
        file.category == FileCategory.VIDEO && file.name.substringAfterLast('.', "").lowercase() in supported

    fun plan(file: FileEntry, preset: CompressionPreset): CompressionPlan {
        val info = runCatching { probe(file.path) }.getOrNull()
            ?: return SkippedPlan(file, "Can't read this video")
        // The output holds one sound track and no subtitles; don't silently drop the others.
        if (info.audioTracks > 1) return SkippedPlan(file, "Has several audio tracks")
        if (info.subtitleTracks > 0) return SkippedPlan(file, "Has subtitles that would be lost")

        val outShortSide = preset.maxVideoShortSide?.takeIf { it < info.shortSide }
        val scale = (outShortSide ?: info.shortSide).toDouble() / info.shortSide
        val hevc = hasHardwareHevc((info.width * scale).toInt(), (info.height * scale).toInt())
        val bitrate = targetBitrate(info, outShortSide ?: info.shortSide, preset.videoBitrateFactor, hevc)
        val estimate = (bitrate + info.audioBitrate) * info.durationMs / 8000
        // Encoders tend to overshoot at the lowest bitrate, so ask for a clearer win there.
        val worthIt = if (bitrate == MIN_BITRATE) WORTH_IT_AT_MINIMUM else Compressors.WORTH_IT
        if (estimate > file.size * worthIt) return SkippedPlan(file, "Already small")
        return VideoPlan(file, info, outShortSide, bitrate.toInt(), hevc, estimate)
    }

    /**
     * The preset's share of the original bitrate, capped at what the output resolution needs
     * (so 4K scaled to 1080p doesn't keep a 4K-sized bitrate).
     */
    internal fun targetBitrate(info: VideoInfo, outShortSide: Int, factor: Double, hevc: Boolean): Long {
        var ceiling = when {
            outShortSide <= 480 -> 1_500_000.0
            outShortSide <= 720 -> 4_000_000.0
            outShortSide <= 1080 -> 8_000_000.0
            outShortSide <= 1440 -> 14_000_000.0
            else -> 24_000_000.0
        }
        if (hevc) ceiling *= HEVC_SAVING
        if (info.frameRate > 40) ceiling *= 1.5
        var share = info.videoBitrate * factor
        // H.264 needs more bits than the H.265 original for the same quality.
        if (!hevc && info.videoMime == MimeTypes.VIDEO_H265) share /= HEVC_SAVING
        return minOf(share, ceiling).toLong().coerceAtLeast(MIN_BITRATE)
    }

    suspend fun compress(context: Context, plan: VideoPlan, dest: File, onProgress: (Float) -> Unit) {
        // Transformer has to be created, polled and cancelled on one looper thread.
        withContext(Dispatchers.Main) { export(context, plan, dest, onProgress) }
        withContext(Dispatchers.IO) {
            verify(plan.source, dest)
            val recorded = runCatching { Mp4Dates.read(File(plan.file.path)) }.getOrNull() ?: plan.file.modified
            runCatching { Mp4Dates.write(dest, recorded) }
            dest.setLastModified(plan.file.modified)
        }
    }

    private suspend fun export(context: Context, plan: VideoPlan, dest: File, onProgress: (Float) -> Unit): Unit = coroutineScope {
        val location = withContext(Dispatchers.IO) { recordedLocation(plan.file.path) }
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(plan.videoBitrate).build())
            .build()
        val effects = plan.outShortSide?.let { listOf<Effect>(Presentation.createForShortSide(it)) }.orEmpty()
        val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(File(plan.file.path))))
            .setEffects(Effects(emptyList(), effects))
            .build()
        val builder = Transformer.Builder(context)
            .setVideoMimeType(if (plan.hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
            .setEncoderFactory(encoderFactory)
            .setMuxerFactory(InAppMp4Muxer.Factory { entries -> location?.let { entries += it } })

        lateinit var transformer: Transformer
        val poll = launch(start = CoroutineStart.LAZY) {
            val holder = ProgressHolder()
            while (true) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                delay(PROGRESS_INTERVAL_MS)
            }
        }
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                transformer = builder.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) =
                        continuation.resume(Unit)

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) =
                        continuation.resumeWithException(exportException)
                }).build()
                transformer.start(item, dest.path)
                poll.start()
            }
        } catch (e: CancellationException) {
            transformer.cancel()
            throw e
        } finally {
            poll.cancel()
        }
    }

    /** Refuses a copy that is cut short or lost its sound: the original may be deleted for it. */
    private fun verify(source: VideoInfo, dest: File) {
        val out = checkNotNull(runCatching { probe(dest.path) }.getOrNull()) { "The copy can't be played" }
        val allowed = maxOf(1000L, source.durationMs / 50)
        check(abs(out.durationMs - source.durationMs) <= allowed) { "The copy came out incomplete" }
        check(out.audioTracks == source.audioTracks) { "The copy lost its sound" }
    }

    fun probe(path: String): VideoInfo? {
        var width = 0
        var height = 0
        var mime: String? = null
        var frameRate = 30
        var durationUs = 0L
        var audioTracks = 0
        var audioBitrate = 0L
        var subtitles = 0
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (format.containsKey(MediaFormat.KEY_DURATION)) durationUs = maxOf(durationUs, format.getLong(MediaFormat.KEY_DURATION))
                when {
                    trackMime.startsWith("video/") && mime == null -> {
                        mime = trackMime
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                        if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) frameRate = format.getInteger(MediaFormat.KEY_FRAME_RATE)
                    }
                    trackMime.startsWith("audio/") -> {
                        audioTracks++
                        audioBitrate += if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            format.getInteger(MediaFormat.KEY_BIT_RATE).toLong()
                        } else {
                            DEFAULT_AUDIO_BITRATE
                        }
                    }
                    trackMime.startsWith("text/") || trackMime == "application/x-subrip" -> subtitles++
                }
            }
        } finally {
            extractor.release()
        }
        if (durationUs <= 0) durationUs = containerDurationMs(path) * 1000
        val durationMs = durationUs / 1000
        if (mime == null || width <= 0 || height <= 0 || durationMs <= 0) return null
        val total = File(path).length() * 8000 / durationMs
        return VideoInfo(
            width, height, durationMs, mime, (total - audioBitrate).coerceAtLeast(0),
            audioBitrate, frameRate, audioTracks, subtitles,
        )
    }

    private fun containerDurationMs(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } finally {
            retriever.release()
        }
    }

    /** GPS position in ISO 6709 form, e.g. "-06.2000+106.8000/". */
    private fun recordedLocation(path: String): Mp4LocationData? = runCatching {
        val retriever = MediaMetadataRetriever()
        val text = try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
        } finally {
            retriever.release()
        }
        val (latitude, longitude) = checkNotNull(LOCATION.find(text.orEmpty())).destructured
        Mp4LocationData(latitude.toFloat(), longitude.toFloat())
    }.getOrNull()

    private val LOCATION = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

    /** Software H.265 encoders exist on some phones but are far too slow to use. */
    private fun hasHardwareHevc(width: Int, height: Int): Boolean =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
            codec.isEncoder && isHardware(codec) &&
                codec.supportedTypes.any { it.equals(MimeTypes.VIDEO_H265, ignoreCase = true) } &&
                codec.getCapabilitiesForType(MimeTypes.VIDEO_H265).videoCapabilities?.let {
                    it.isSizeSupported(width and 1.inv(), height and 1.inv()) ||
                        it.isSizeSupported(height and 1.inv(), width and 1.inv())
                } == true
        }

    private fun isHardware(codec: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            codec.isHardwareAccelerated
        } else {
            !codec.name.startsWith("OMX.google.") && !codec.name.startsWith("c2.android.")
        }

    /** H.265 needs roughly this share of H.264's bitrate for the same quality. */
    private const val HEVC_SAVING = 0.6
    private const val MIN_BITRATE = 300_000L
    private const val WORTH_IT_AT_MINIMUM = 0.8
    private const val DEFAULT_AUDIO_BITRATE = 128_000L
    private const val PROGRESS_INTERVAL_MS = 500L
}
