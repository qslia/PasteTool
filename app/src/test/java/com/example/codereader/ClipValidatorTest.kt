package com.example.codereader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipValidatorTest {

    @Test
    fun acceptsMultilineTextAndPreservesIndentation() {
        val result = ClipValidator.validate("  line one\n    indented line\n\nlast line  ")
        assertTrue(result.isValid)
        assertNull(result.error)
        assertEquals("  line one\n    indented line\n\nlast line  ", result.content)
    }

    @Test
    fun normalizesWindowsAndOldMacLineEndings() {
        val result = ClipValidator.validate("first\r\nsecond\rthird")
        assertTrue(result.isValid)
        assertEquals("first\nsecond\nthird", result.content)
    }

    @Test
    fun rejectsMissingOrBlankText() {
        assertEquals("Text is required", ClipValidator.validate(null).error)
        assertEquals("Text is required", ClipValidator.validate("").error)
        assertEquals("Text is required", ClipValidator.validate("  \n\t\n ").error)
        assertFalse(ClipValidator.validate("   ").isValid)
    }

    @Test
    fun rejectsTextOverLimit() {
        val atLimit = "a".repeat(ClipValidator.MAX_CONTENT_LENGTH)
        assertTrue(ClipValidator.validate(atLimit).isValid)

        val tooLong = "a".repeat(ClipValidator.MAX_CONTENT_LENGTH + 1)
        val result = ClipValidator.validate(tooLong)
        assertFalse(result.isValid)
        assertTrue(result.error!!.contains("too long"))
    }

    @Test
    fun clipSourceDirection() {
        assertTrue(Clip(content = "from phone", source = Clip.SOURCE_PHONE).isFromPhone)
        assertFalse(Clip(content = "from web", source = Clip.SOURCE_COMPUTER).isFromPhone)
    }

    @Test
    fun clipTypeFlags() {
        val text = Clip(content = "hello", source = Clip.SOURCE_PHONE)
        assertFalse(text.isImage)
        assertEquals(Clip.TYPE_TEXT, text.type)

        val image = Clip(
            content = "",
            source = Clip.SOURCE_COMPUTER,
            type = Clip.TYPE_IMAGE,
            fileName = "img_test.png",
            mimeType = "image/png",
            width = 100,
            height = 200,
        )
        assertTrue(image.isImage)
        assertFalse(image.isFromPhone)
    }
}
