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

        val video = Clip(
            content = "",
            source = Clip.SOURCE_PHONE,
            type = Clip.TYPE_VIDEO,
            fileName = "vid_test.mp4",
            mimeType = "video/mp4",
            width = 1080,
            height = 1920,
            durationMs = 12_345L,
            sizeBytes = 2_000_000L,
        )
        assertTrue(video.isVideo)
        assertFalse(video.isImage)
        assertTrue(video.isFromPhone)
    }

    @Test
    fun recognizesImageAndVideoSignatures() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertTrue(ClipMedia.looksLikeImage(png))
        assertFalse(ClipMedia.looksLikeVideo(png))

        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(ClipMedia.looksLikeImage(jpeg))

        val mp4 = "0000ftypisom".toByteArray(Charsets.US_ASCII)
        assertTrue(ClipMedia.looksLikeVideo(mp4))
        assertFalse(ClipMedia.looksLikeImage(mp4))

        val heic = "0000ftypheic".toByteArray(Charsets.US_ASCII)
        assertTrue(ClipMedia.looksLikeImage(heic))
        assertFalse(ClipMedia.looksLikeVideo(heic))

        val webm = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(ClipMedia.looksLikeVideo(webm))

        val avi = "RIFF0000AVI ".toByteArray(Charsets.US_ASCII)
        assertTrue(ClipMedia.looksLikeVideo(avi))
    }
}
