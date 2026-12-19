package bayern.kickner.noggerl.recipe

import bayern.kickner.noggerl.ResultOf2
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PhotosTest {
    /** Left half red, right half blue. */
    private fun twoColors(width: Int, height: Int, type: Int = BufferedImage.TYPE_INT_RGB) = BufferedImage(width, height, type).apply {
        createGraphics().run {
            color = Color.RED
            fillRect(0, 0, width / 2, height)
            color = Color.BLUE
            fillRect(width / 2, 0, width - width / 2, height)
            dispose()
        }
    }

    private fun BufferedImage.encode(format: String) = ByteArrayOutputStream().also { ImageIO.write(this, format, it) }.toByteArray()

    private fun decode(bytes: ByteArray): BufferedImage = ImageIO.read(bytes.inputStream())

    private fun process(bytes: ByteArray) = assertIs<ResultOf2.Success<Photo>>(processPhoto(bytes)).value

    private fun assertColor(expected: Color, image: BufferedImage, x: Int, y: Int) {
        val actual = Color(image.getRGB(x, y))
        val distance = abs(expected.red - actual.red) + abs(expected.green - actual.green) + abs(expected.blue - actual.blue)
        assertTrue(distance < 60, "expected $expected at $x,$y but was $actual")
    }

    /** Puts an EXIF segment that only holds the [orientation] right behind the start of a JPEG. */
    private fun withOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val tiff = ByteBuffer.allocate(26).putShort(0x4D4D).putShort(42).putInt(8).putShort(1)
            .putShort(0x0112).putShort(3).putInt(1).putShort(orientation.toShort()).putShort(0).putInt(0).array()
        val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        return jpeg.copyOf(2) + byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload + jpeg.copyOfRange(2, jpeg.size)
    }

    @Test
    fun `a large photo is scaled down to cover and thumbnail`() {
        val photo = process(twoColors(3200, 1600).encode("png"))
        val cover = decode(photo.cover)
        assertEquals(1600 to 800, cover.width to cover.height)
        val thumbnail = decode(photo.thumbnail)
        assertEquals(480 to 240, thumbnail.width to thumbnail.height)
        assertColor(Color.RED, cover, 100, 400)
        assertColor(Color.BLUE, cover, 1500, 400)
        assertEquals(0xFF.toByte() to 0xD8.toByte(), photo.cover[0] to photo.cover[1])
    }

    /** Read with fewer pixels, which must not show in size or content. */
    @Test
    fun `a very large photo keeps its proportions`() {
        val cover = decode(process(twoColors(8000, 2000).encode("jpg")).cover)
        assertEquals(1600 to 400, cover.width to cover.height)
        assertColor(Color.RED, cover, 780, 200)
        assertColor(Color.BLUE, cover, 820, 200)
    }

    @Test
    fun `a small photo is never enlarged`() {
        val photo = process(twoColors(300, 200).encode("jpg"))
        assertEquals(300, decode(photo.cover).width)
        assertEquals(300, decode(photo.thumbnail).width)
    }

    @Test
    fun `WebP is read`() {
        val cover = decode(process(javaClass.getResourceAsStream("/photos/two-colors.webp")!!.readBytes()).cover)
        assertEquals(640 to 320, cover.width to cover.height)
        assertColor(Color(0xC8202B), cover, 100, 100)
    }

    @Test
    fun `a photo taken with a rotated phone comes out upright`() {
        val cover = decode(process(withOrientation(twoColors(400, 200).encode("jpg"), 6)).cover)
        assertEquals(200 to 400, cover.width to cover.height)
        assertColor(Color.RED, cover, 100, 50)
        assertColor(Color.BLUE, cover, 100, 350)
    }

    @Test
    fun `upside down and the other rotation work as well`() {
        val upsideDown = decode(process(withOrientation(twoColors(400, 200).encode("jpg"), 3)).cover)
        assertColor(Color.BLUE, upsideDown, 50, 100)
        val rotated = decode(process(withOrientation(twoColors(400, 200).encode("jpg"), 8)).cover)
        assertColor(Color.BLUE, rotated, 100, 50)
    }

    @Test
    fun `transparency becomes white`() {
        val cover = decode(process(BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB).encode("png")).cover)
        assertColor(Color.WHITE, cover, 25, 25)
    }

    @Test
    fun `what is no image is refused`() {
        listOf("hello", "", "\u00FF\u00D8\u00FF garbage").forEach {
            assertEquals(ResultOf2.Failure(PhotoError.UNREADABLE), processPhoto(it.toByteArray(Charsets.ISO_8859_1)))
        }
    }

    /** A tiny file can claim a size that would fill the memory. */
    @Test
    fun `a huge image is refused before it is decoded`() {
        val png = twoColors(10, 10).encode("png")
        ByteBuffer.wrap(png).putInt(16, 60_000).putInt(20, 60_000)
        val crc = CRC32().apply { update(png, 12, 17) }
        ByteBuffer.wrap(png).putInt(29, crc.value.toInt())
        assertEquals(ResultOf2.Failure(PhotoError.TOO_LARGE), processPhoto(png))
    }
}
