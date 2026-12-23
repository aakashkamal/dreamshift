package dev.taskdesk.mobile.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import dev.taskdesk.mobile.Pairing
import dev.taskdesk.mobile.api.Api
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A phone saves an upright photo turned, with its turn in the file (EXIF): it shows upright. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UprightPictureTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** An 80 x 60 JPEG, red on the left and blue on the right. EXIF turn 6 makes it 60 x 80, red on top. */
    private fun photo(turn: Int): ByteArray {
        val pixels = IntArray(80 * 60) { if (it % 80 < 40) Color.RED else Color.BLUE }
        val jpeg = ByteArrayOutputStream()
            .also { Bitmap.createBitmap(pixels, 80, 60, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val exif = "Exif".toByteArray() + byteArrayOf(0, 0, 0x4D, 0x4D, 0, 0x2A, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, turn.toByte(), 0, 0, 0, 0, 0, 0)
        val header = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, (exif.size + 2).toByte())
        return jpeg.copyOfRange(0, 2) + header + exif + jpeg.copyOfRange(2, jpeg.size)
    }

    private fun assertRedOnTop(b: Bitmap) {
        assertEquals("60x80", "${b.width}x${b.height}")
        val (top, bottom) = b.getPixel(30, 10) to b.getPixel(30, 70)
        assertTrue("red on top", Color.red(top) > 200 && Color.blue(top) < 60)
        assertTrue("blue below", Color.blue(bottom) > 200 && Color.red(bottom) < 60)
    }

    @Test fun aChatPhotoShowsUpright() {
        val path = "/uploads/photo.jpg"
        // The file as MediaLoader keeps it after the download.
        val name = MessageDigest.getInstance("SHA-256").digest("path:$path".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        File(ctx.cacheDir, "media").apply { mkdirs() }.resolve("$name.jpg").writeBytes(photo(turn = 6))
        assertRedOnTop(runBlocking { MediaLoader(Api(Pairing.demo), ctx.cacheDir).image(path) }!!.asAndroidBitmap())
    }

    @Test fun aPickedPictureIsUpright() {
        fun read(name: String, bytes: ByteArray, sample: Int = 1): Bitmap? {
            val uri = Uri.fromFile(File(ctx.cacheDir, name).apply { writeBytes(bytes) })
            return uprightPicture(ImageDecoder.createSource(ctx.contentResolver, uri), { ctx.contentResolver.openInputStream(uri) }) { _, _ -> sample }
        }
        assertRedOnTop(read("turned.jpg", photo(turn = 6))!!)
        read("plain.jpg", photo(turn = 1))!!.let { assertEquals("80x60", "${it.width}x${it.height}") }
        read("half.jpg", photo(turn = 6), sample = 2)!!.let { assertEquals("30x40", "${it.width}x${it.height}") }
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        read("clear.png", png.toByteArray())!!.let { assertEquals("a PNG keeps its size and its clear parts", "80x60 0", "${it.width}x${it.height} ${it.getPixel(5, 5)}") }
        assertNull("no image", read("note.jpg", "not a picture".toByteArray()))
    }
}
