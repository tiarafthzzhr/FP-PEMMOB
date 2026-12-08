package com.snapmap.app.util

import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.storage.ImageSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tes fungsi murni (tanpa Android): ukuran gambar, normalisasi tag, dan EV. */
class PureLogicTest {

    @Test
    fun fitWithin_scalesLongestSideAndKeepsRatio() {
        assertEquals(1920 to 1440, ImageSizing.fitWithin(4000, 3000, 1920))
        assertEquals(300 to 400, ImageSizing.fitWithin(3000, 4000, 400))
    }

    @Test
    fun fitWithin_doesNotUpscaleSmallImages() {
        assertEquals(800 to 600, ImageSizing.fitWithin(800, 600, 1920))
    }

    @Test
    fun inSampleSize_keepsDecodedImageAtLeastTarget() {
        assertEquals(2, ImageSizing.inSampleSize(4000, 3000, 1920)) // 4000/2 = 2000 ≥ 1920
        assertEquals(1, ImageSizing.inSampleSize(1000, 800, 1920))
    }

    @Test
    fun normalizeTag_lowercasesAndTrims() {
        assertEquals("tempat ibadah", PhotoRepository.normalizeTag("  Tempat   IBADAH "))
    }

    @Test
    fun ev100_sunny16Rule() {
        // "Sunny 16": f/16, 1/100 s, ISO 100 ≈ EV 15 (siang cerah)
        val ev = ExposureUtil.ev100(16f, 1.0 / 100, 100)!!
        assertEquals(14.6, ev, 0.1)
        assertEquals(ExposureUtil.LightLevel.BRIGHT, ExposureUtil.levelFromEv(ev))
    }

    @Test
    fun ev100_missingData_returnsNull() {
        assertNull(ExposureUtil.ev100(null, 0.01, 100))
        assertNull(ExposureUtil.ev100(1.8f, 0.0, 100))
    }
}
