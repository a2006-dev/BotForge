package com.ajx.botforge.qq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUploadTest {

    private val MB = 1024L * 1024L


    @Test
    fun inferType_png_isImage() {
        assertEquals(FileType.IMAGE, MediaUpload.inferFileType("a.png", null))
    }

    @Test
    fun inferType_uppercaseMp4_isVideo() {
        assertEquals(FileType.VIDEO, MediaUpload.inferFileType("a.MP4", null))
    }

    @Test
    fun inferType_voiceFormats_isVoice() {
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("a.ogg", null))
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("a.wav", null))
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("a.silk", null))
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("a.mp3", null))
        assertEquals("audio/ogg", MediaUpload.inferMime("a.ogg"))
    }

    @Test
    fun checkSize_voiceUsesVoiceLimit() {
        assertNull(MediaUpload.checkSize(FileType.VOICE, 1L * MB))
        assertNotNull(MediaUpload.checkSize(FileType.VOICE, 3L * MB))
    }

    @Test
    fun inferType_unknownExtension_isFile() {
        assertEquals(FileType.FILE, MediaUpload.inferFileType("a.unknownext", null))
    }

    @Test
    fun inferType_withoutExtension_fallsBackToMime() {
        assertEquals(FileType.IMAGE, MediaUpload.inferFileType("noext", "image/png"))
        assertEquals(FileType.VIDEO, MediaUpload.inferFileType("noext", "video/mp4"))
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("noext", "audio/silk"))
        assertEquals(FileType.FILE, MediaUpload.inferFileType("noext", "application/octet-stream"))
    }

    @Test
    fun inferType_withDirectoryPath_isCorrect() {
        assertEquals(FileType.IMAGE, MediaUpload.inferFileType("/tmp/x.y/a.jpeg", null))
        assertEquals(FileType.VOICE, MediaUpload.inferFileType("C:\\rec\\v.silk", null))
    }

    @Test
    fun fileType_codes_matchContract() {
        assertEquals(1, FileType.IMAGE.code)
        assertEquals(2, FileType.VIDEO.code)
        assertEquals(3, FileType.VOICE.code)
        assertEquals(4, FileType.FILE.code)
    }


    @Test
    fun inferMime_coversCommonExtensions() {
        assertEquals("image/png", MediaUpload.inferMime("a.png"))
        assertEquals("image/jpeg", MediaUpload.inferMime("a.jpg"))
        assertEquals("image/jpeg", MediaUpload.inferMime("a.JPEG"))
        assertEquals("image/gif", MediaUpload.inferMime("a.gif"))
        assertEquals("image/webp", MediaUpload.inferMime("a.webp"))
        assertEquals("video/mp4", MediaUpload.inferMime("a.mp4"))
        assertEquals("text/plain", MediaUpload.inferMime("a.txt"))
        assertEquals("application/json", MediaUpload.inferMime("a.json"))
        assertEquals("application/zip", MediaUpload.inferMime("a.zip"))
    }

    @Test
    fun inferMime_unknown_fallsBackToOctetStream() {
        assertEquals("application/octet-stream", MediaUpload.inferMime("a.unknownext"))
        assertEquals("application/octet-stream", MediaUpload.inferMime("noext"))
    }


    @Test
    fun checkSize_imageBoundary() {
        assertNull(MediaUpload.checkSize(FileType.IMAGE, 10L * MB))
        assertNull(MediaUpload.checkSize(FileType.IMAGE, 10L * MB - 1))
        assertNotNull(MediaUpload.checkSize(FileType.IMAGE, 10L * MB + 1))
        assertNotNull(MediaUpload.checkSize(FileType.IMAGE, 11L * MB))
    }

    @Test
    fun checkSize_allTypesAtOwnLimit() {
        assertNull(MediaUpload.checkSize(FileType.VIDEO, 30L * MB))
        assertNotNull(MediaUpload.checkSize(FileType.VIDEO, 30L * MB + 1))
        assertNull(MediaUpload.checkSize(FileType.VOICE, 2L * MB))
        assertNotNull(MediaUpload.checkSize(FileType.VOICE, 2L * MB + 1))
        assertNull(MediaUpload.checkSize(FileType.FILE, 100L * MB))
        assertNotNull(MediaUpload.checkSize(FileType.FILE, 100L * MB + 1))
    }

    @Test
    fun checkSize_emptyOrNegative_isRejected() {
        assertNotNull(MediaUpload.checkSize(FileType.IMAGE, 0L))
        assertNotNull(MediaUpload.checkSize(FileType.FILE, -1L))
    }

    @Test
    fun checkSize_reason_isReadableChinese() {
        val reason = MediaUpload.checkSize(FileType.IMAGE, 11L * MB)
        assertNotNull(reason)
        assertTrue(reason!!.contains("图片"))
        assertTrue(reason.contains("11.0MB"))
        assertTrue(reason.contains("10.0MB"))
    }

    @Test
    fun limitOf_matchesDeclaredCeilings() {
        assertEquals(10L * MB, MediaUpload.limitOf(FileType.IMAGE))
        assertEquals(30L * MB, MediaUpload.limitOf(FileType.VIDEO))
        assertEquals(2L * MB, MediaUpload.limitOf(FileType.VOICE))
        assertEquals(100L * MB, MediaUpload.limitOf(FileType.FILE))
    }


    @Test
    fun sanitize_traversal_isNeutralized() {
        val out = MediaUpload.sanitizeFileName("../../etc/passwd")
        assertEquals("passwd", out)
        assertTrue(!out.contains("/"))
        assertTrue(!out.contains(".."))
    }

    @Test
    fun sanitize_backslashPath_isFlattened() {
        val out = MediaUpload.sanitizeFileName("..\\..\\windows\\evil.exe")
        assertEquals("evil.exe", out)
        assertTrue(!out.contains("\\"))
        assertTrue(!out.contains(".."))
    }

    @Test
    fun sanitize_embeddedDotDot_isRemoved() {
        assertEquals("ab.png", MediaUpload.sanitizeFileName("a..b.png"))
    }

    @Test
    fun sanitize_tooLong_isTruncatedKeepingExtension() {
        val longName = "a".repeat(200) + ".png"
        val out = MediaUpload.sanitizeFileName(longName)
        assertTrue(out.length <= MediaUpload.MAX_NAME_LEN)
        assertTrue(out.endsWith(".png"))
    }

    @Test
    fun sanitize_tooLongWithoutExtension_isTruncated() {
        val out = MediaUpload.sanitizeFileName("b".repeat(200))
        assertEquals(MediaUpload.MAX_NAME_LEN, out.length)
    }

    @Test
    fun sanitize_emptyOrDirty_fallsBackToPlaceholder() {
        assertEquals("file", MediaUpload.sanitizeFileName(""))
        assertEquals("file", MediaUpload.sanitizeFileName("/"))
        assertEquals("file", MediaUpload.sanitizeFileName("\n\t "))
    }

    @Test
    fun sanitize_onlyDots_fallsBackToPlaceholder() {
        assertEquals("file", MediaUpload.sanitizeFileName("."))
        assertEquals("file", MediaUpload.sanitizeFileName(".."))
        assertEquals("file", MediaUpload.sanitizeFileName("..."))
        assertEquals("file", MediaUpload.sanitizeFileName("....."))
    }

    @Test
    fun sanitize_normalName_isPreserved() {
        assertEquals("我的 图片-1.png", MediaUpload.sanitizeFileName("我的 图片-1.png"))
    }
}
