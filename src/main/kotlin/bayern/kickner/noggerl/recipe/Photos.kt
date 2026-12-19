package bayern.kickner.noggerl.recipe

import bayern.kickner.noggerl.ResultOf2
import com.twelvemonkeys.imageio.metadata.CompoundDirectory
import com.twelvemonkeys.imageio.metadata.jpeg.JPEG
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegmentUtil
import com.twelvemonkeys.imageio.metadata.tiff.TIFF
import com.twelvemonkeys.imageio.metadata.tiff.TIFFReader
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.ImageWriter
import kotlin.math.max

/** Longest edge of the photo on the recipe page. */
private const val COVER_EDGE = 1600

/** Longest edge of the photo on a card. */
private const val THUMBNAIL_EDGE = 480

private const val JPEG_QUALITY = 0.85f

/** Bigger images would need hundreds of megabytes once decoded. */
private const val MAX_PIXELS = 50_000_000L

/** Why an upload is no usable photo. */
enum class PhotoError {
    /** No image, broken, or a format that cannot be read such as HEIC. */
    UNREADABLE,

    /** More pixels than anybody needs. */
    TOO_LARGE,
}

/**
 * Turns an uploaded JPEG, PNG or WebP into the two JPEG files of a recipe: upright, without transparency and scaled
 * down, never up. The original is not kept.
 */
fun processPhoto(bytes: ByteArray): ResultOf2<Photo, PhotoError> = runCatching {
    val decoded = when (val result = decode(bytes)) {
        is ResultOf2.Success -> result.value
        is ResultOf2.Failure -> return result
    }
    val cover = scaleDown(upright(onWhite(decoded), orientationOf(bytes)), COVER_EDGE)
    ResultOf2.Success(Photo(cover = jpeg(cover), thumbnail = jpeg(scaleDown(cover, THUMBNAIL_EDGE))))
}.getOrElse { ResultOf2.Failure(PhotoError.UNREADABLE) }

/**
 * Decodes [bytes]. Of a very large photo only every second or third pixel is kept, still at least twice what is needed:
 * 48 megapixels from a phone would otherwise take hundreds of megabytes. The size is checked before decoding.
 */
private fun decode(bytes: ByteArray): ResultOf2<BufferedImage, PhotoError> = ImageIO.createImageInputStream(bytes.inputStream()).use { input ->
    val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return ResultOf2.Failure(PhotoError.UNREADABLE)
    reader.input = input
    try {
        val width = reader.getWidth(0)
        val height = reader.getHeight(0)
        if (width.toLong() * height > MAX_PIXELS) return ResultOf2.Failure(PhotoError.TOO_LARGE)
        val step = max(1, max(width, height) / (2 * COVER_EDGE))
        ResultOf2.Success(reader.read(0, reader.defaultReadParam.apply { setSourceSubsampling(step, step, 0, 0) }))
    } finally {
        reader.dispose()
    }
}

private fun onWhite(image: BufferedImage) = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB).apply {
    val graphics = createGraphics()
    graphics.drawImage(image, 0, 0, Color.WHITE, null)
    graphics.dispose()
}

/** The EXIF orientation of a JPEG from 1 to 8. Phones store photos as the sensor sees them and only note the rotation. */
private fun orientationOf(bytes: ByteArray): Int = runCatching {
    val segment = ImageIO.createImageInputStream(bytes.inputStream()).use { JPEGSegmentUtil.readSegments(it, JPEG.APP1, "Exif") }.first()
    val exif = segment.data().apply { read() }
    val directory = TIFFReader().read(ImageIO.createImageInputStream(exif))
    val entries = if (directory is CompoundDirectory) directory.getDirectory(0) else directory
    (entries.getEntryById(TIFF.TAG_ORIENTATION).value as Number).toInt()
}.getOrDefault(1)

private fun upright(image: BufferedImage, orientation: Int): BufferedImage {
    val width = image.width.toDouble()
    val height = image.height.toDouble()
    // Each matrix maps a pixel of the stored image to its place in the upright one, in the order of the EXIF standard
    val transform = when (orientation) {
        2 -> AffineTransform(-1.0, 0.0, 0.0, 1.0, width, 0.0)
        3 -> AffineTransform(-1.0, 0.0, 0.0, -1.0, width, height)
        4 -> AffineTransform(1.0, 0.0, 0.0, -1.0, 0.0, height)
        5 -> AffineTransform(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
        6 -> AffineTransform(0.0, 1.0, -1.0, 0.0, height, 0.0)
        7 -> AffineTransform(0.0, -1.0, -1.0, 0.0, height, width)
        8 -> AffineTransform(0.0, -1.0, 1.0, 0.0, 0.0, width)
        else -> return image
    }
    val swapped = orientation >= 5
    val result = BufferedImage(if (swapped) image.height else image.width, if (swapped) image.width else image.height, BufferedImage.TYPE_INT_RGB)
    val graphics = result.createGraphics()
    graphics.drawImage(image, transform, null)
    graphics.dispose()
    return result
}

/** Halves the image until one last step is left. A single big step would skip pixels and look grainy. */
private fun scaleDown(image: BufferedImage, edge: Int): BufferedImage {
    val longest = max(image.width, image.height)
    if (longest <= edge) return image
    val next = max(edge, longest / 2)
    val width = max(1, Math.round(image.width * next.toDouble() / longest).toInt())
    val height = max(1, Math.round(image.height * next.toDouble() / longest).toInt())
    val scaled = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = scaled.createGraphics()
    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    graphics.drawImage(image, 0, 0, width, height, null)
    graphics.dispose()
    return scaleDown(scaled, edge)
}

private fun jpeg(image: BufferedImage): ByteArray {
    val writer: ImageWriter = ImageIO.getImageWritersByFormatName("jpeg").next()
    val parameters = writer.defaultWriteParam.apply {
        compressionMode = ImageWriteParam.MODE_EXPLICIT
        compressionQuality = JPEG_QUALITY
    }
    val bytes = ByteArrayOutputStream()
    ImageIO.createImageOutputStream(bytes).use { output ->
        writer.output = output
        writer.write(null, IIOImage(image, null, null), parameters)
    }
    writer.dispose()
    return bytes.toByteArray()
}
