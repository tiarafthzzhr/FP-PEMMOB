package com.snapmap.app.ai

import com.snapmap.app.domain.model.CaptionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiParsingTest {

    @Test
    fun parseCaption_stripsCodeFences() {
        val raw = "```json\n{\"title\": \"Senja di Kota Lama\", \"note\": \"Langit oranye.\"}\n```"
        val c = AiRepository.parseCaption(raw)!!
        assertEquals("Senja di Kota Lama", c.title)
        assertEquals("Langit oranye.", c.note)
    }

    @Test
    fun parseCaption_plainTextBecomesNote() {
        val c = AiRepository.parseCaption("Foto yang indah di Surabaya.")!!
        assertEquals("", c.title)
        assertEquals("Foto yang indah di Surabaya.", c.note)
    }

    @Test
    fun parseCaption_emptyFieldsReturnsNull() {
        assertNull(AiRepository.parseCaption("{\"title\": \"\", \"note\": \"\"}"))
    }

    @Test
    fun parseField_summaryWithSurroundingText() {
        val raw = "Berikut hasilnya: {\"summary\": \"Perjalanan seru.\"} semoga suka"
        assertEquals("Perjalanan seru.", AiRepository.parseField(raw, "summary"))
    }

    @Test
    fun mapHttp_codes() {
        assertEquals(AiError.INVALID_KEY, AiRepository.mapHttp(403))
        assertEquals(AiError.RATE_LIMIT, AiRepository.mapHttp(429))
        assertEquals(AiError.UNKNOWN, AiRepository.mapHttp(500))
    }

    @Test
    fun captionPrompt_includesLandmarksAndStyle() {
        val prompt = PromptBuilder.caption(
            CaptionContext("Jl. Rajawali", listOf("Jembatan Merah"), "Sabtu", "45° Timur Laut", "senang", listOf("bangunan"), null),
            CaptionStyle.SUROBOYOAN,
        )
        assertTrue(prompt.contains("Jembatan Merah"))
        assertTrue(prompt.contains("Suroboyoan"))
        assertTrue(prompt.contains("\"title\""))
    }
}
