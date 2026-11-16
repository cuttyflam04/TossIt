package app.tossit

import app.tossit.crop.CropOutput
import app.tossit.crop.CropResult
import app.tossit.crop.CropStore
import app.tossit.crop.OutFormat
import app.tossit.crop.cropOutput
import app.tossit.crop.replaceWithCrop
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CropReplaceTest {
    private class FakeStore(
        val allowed: Boolean = true,
        val trashOk: Boolean = true,
        val writeOk: Boolean = true,
    ) : CropStore<String> {
        val log = mutableListOf<String>()
        override suspend fun canWriteIn(item: String) = allowed.also { log += "canWriteIn" }
        override suspend fun trash(item: String) = trashOk.also { log += "trash" }
        override suspend fun untrash(item: String) = true.also { log += "untrash" }
        override suspend fun write(original: String, bytes: ByteArray, out: CropOutput): String? {
            log += "write"
            return if (writeOk) "crop" else null
        }
    }

    private val out = CropOutput("a.jpg", "image/jpeg", OutFormat.JPEG)
    private fun run(store: FakeStore, bytes: ByteArray? = byteArrayOf(1)) =
        runBlocking { replaceWithCrop(store, "original", out) { bytes.also { store.log += "encode" } } }

    @Test
    fun output_formats() {
        assertEquals(CropOutput("a.jpg", "image/jpeg", OutFormat.JPEG), cropOutput("a.jpg", "image/jpeg"))
        assertEquals(CropOutput("b.png", "image/png", OutFormat.PNG), cropOutput("b.png", "image/png"))
        assertEquals(CropOutput("c.webp", "image/webp", OutFormat.WEBP), cropOutput("c.webp", "image/webp"))
        assertEquals(CropOutput("d.jpg", "image/jpeg", OutFormat.JPEG), cropOutput("d.heic", "image/heic"))
        assertEquals(CropOutput("e.jpg", "image/jpeg", OutFormat.JPEG), cropOutput("e", "image/bmp"))
    }

    @Test
    fun notAllowed_touchesNothing() {
        val s = FakeStore(allowed = false)
        assertEquals(CropResult.NotAllowed, run(s))
        assertEquals(listOf("canWriteIn"), s.log)
    }

    @Test
    fun encodeFails_touchesNothing() {
        val s = FakeStore()
        assertEquals(CropResult.Failed, run(s, bytes = null))
        assertEquals(listOf("canWriteIn", "encode"), s.log)
    }

    @Test
    fun trashRefused_failsWithoutWrite() {
        val s = FakeStore(trashOk = false)
        assertEquals(CropResult.Failed, run(s))
        assertEquals(listOf("canWriteIn", "encode", "trash"), s.log)
    }

    @Test
    fun writeFails_restoresOriginal() {
        val s = FakeStore(writeOk = false)
        assertEquals(CropResult.Failed, run(s))
        assertEquals(listOf("canWriteIn", "encode", "trash", "write", "untrash"), s.log)
    }

    @Test
    fun success() {
        val s = FakeStore()
        assertEquals(CropResult.Done("crop"), run(s))
        assertEquals(listOf("canWriteIn", "encode", "trash", "write"), s.log)
    }
}
