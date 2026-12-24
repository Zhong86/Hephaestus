package com.hephaestus.app.data.compress

import org.junit.Assert.assertEquals
import org.junit.Test

class TargetBitrateTest {
    private fun info(bitrate: Long, mime: String = "video/avc", fps: Int = 30) =
        VideoInfo(3840, 2160, 60_000, mime, bitrate, 128_000, fps, 1, 0)

    private fun target(info: VideoInfo, shortSide: Int, factor: Double, hevc: Boolean) =
        VideoCompressor.targetBitrate(info, shortSide, factor, hevc)

    @Test
    fun `takes the preset's share of the original`() =
        assertEquals(5_000_000, target(info(10_000_000), 1080, 0.5, hevc = false))

    @Test
    fun `caps 4K footage at what the smaller output needs`() {
        assertEquals(8_000_000, target(info(50_000_000), 1080, 0.5, hevc = false))
        assertEquals(4_800_000, target(info(50_000_000), 1080, 0.5, hevc = true))
        assertEquals(12_000_000, target(info(50_000_000, fps = 60), 1080, 0.5, hevc = false))
    }

    @Test
    fun `gives H264 more bits when the original is H265`() =
        assertEquals(5_000_000, target(info(6_000_000, "video/hevc"), 1080, 0.5, hevc = false))

    @Test
    fun `never asks for less than encoders can manage`() =
        assertEquals(300_000, target(info(430_000), 720, 0.3, hevc = true))
}
