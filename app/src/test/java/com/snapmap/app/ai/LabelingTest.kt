package com.snapmap.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelingTest {

    @Test
    fun translator_hasAtLeast40Labels() {
        assertTrue(LabelTranslator.size >= 40)
        assertEquals("bangunan", LabelTranslator.translate("Building"))
        assertEquals("selfie stick", LabelTranslator.translate("Selfie Stick")) // tidak ada di kamus → tetap
    }

    @Test
    fun selectTags_filtersSortsAndLimits() {
        val labels = listOf(
            "Sky" to 0.95f, "Building" to 0.9f, "Cloud" to 0.85f, "Tree" to 0.8f,
            "Road" to 0.75f, "Car" to 0.72f, "Person" to 0.5f,
        )
        val tags = ImageLabelerHelper.selectTags(labels)
        assertEquals(5, tags.size)
        assertEquals(listOf("langit", "bangunan", "awan", "pohon", "jalan"), tags.map { it.name })
        assertTrue(tags.all { it.isAiGenerated })
    }

    @Test
    fun selectTags_dropsDuplicatesAfterTranslation() {
        val tags = ImageLabelerHelper.selectTags(listOf("Street" to 0.9f, "street" to 0.8f))
        assertEquals(1, tags.size)
    }
}
