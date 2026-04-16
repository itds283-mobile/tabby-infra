package com.chanakanlabs.tabby.service

import org.springframework.web.multipart.MultipartFile
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.ConvolveOp
import java.awt.image.Kernel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

internal data class ReceiptImageCandidate(
    val bytes: ByteArray,
    val filename: String,
    val contentType: String,
    val description: String,
)

internal class ReceiptImagePreprocessor {
    fun prepareCandidates(file: MultipartFile): List<ReceiptImageCandidate> {
        val originalFilename = file.originalFilename?.takeIf { it.isNotBlank() } ?: "receipt.jpg"
        return prepareCandidates(file.bytes, originalFilename)
    }

    fun prepareCandidates(bytes: ByteArray, originalFilename: String): List<ReceiptImageCandidate> {
        val originalImage = ImageIO.read(ByteArrayInputStream(bytes))
            ?: return listOf(
                ReceiptImageCandidate(
                    bytes = bytes,
                    filename = originalFilename,
                    contentType = guessContentType(originalFilename),
                    description = "original"
                )
            )

        val workingImage = scaleToWorkingSize(originalImage)
            val grayscale = toGrayscale(workingImage)
            val claheEnhanced = applyClahe(grayscale)
            val sharpened = sharpen(claheEnhanced)
        val binary = majorityFilter(binarizeWithOtsu(sharpened))

        return listOf(
            ReceiptImageCandidate(
                bytes = toPngBytes(binary),
                filename = changeExtension(originalFilename, "png"),
                contentType = "image/png",
                description = "binary-threshold"
            ),
            ReceiptImageCandidate(
                bytes = toPngBytes(sharpened),
                filename = changeExtension(originalFilename, "png"),
                contentType = "image/png",
                    description = "clahe-sharpened"
            ),
            ReceiptImageCandidate(
                bytes = bytes,
                filename = originalFilename,
                contentType = guessContentType(originalFilename),
                description = "original"
            )
        )
    }

    private fun scaleToWorkingSize(source: BufferedImage): BufferedImage {
        val longestSide = max(source.width, source.height)
        if (longestSide <= MAX_LONGEST_SIDE) {
            return source
        }

        val targetLongestSide = MAX_LONGEST_SIDE
        val scale = targetLongestSide.toDouble() / longestSide.toDouble()
        val targetWidth = max(1, (source.width * scale).roundToInt())
        val targetHeight = max(1, (source.height * scale).roundToInt())

        val scaled = BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB)
        val graphics = scaled.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null)
        graphics.dispose()

        return scaled
    }

    private fun toGrayscale(source: BufferedImage): BufferedImage {
        val grayscale = BufferedImage(source.width, source.height, BufferedImage.TYPE_BYTE_GRAY)
        val graphics = grayscale.createGraphics()
        graphics.drawImage(source, 0, 0, null)
        graphics.dispose()
        return grayscale
    }

    private fun applyClahe(source: BufferedImage): BufferedImage {
        val width = source.width
        val height = source.height
        val raster = source.raster
        val tilesX = max(1, ceil(width.toDouble() / CLAHE_TILE_SIZE).toInt())
        val tilesY = max(1, ceil(height.toDouble() / CLAHE_TILE_SIZE).toInt())

        val luts = Array(tilesY) { tileY ->
            Array(tilesX) { tileX ->
                buildClaheLut(raster, tileX, tileY, tilesX, tilesY, width, height)
            }
        }

        val output = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        val outputRaster = output.raster
        val tileWidth = width.toDouble() / tilesX.toDouble()
        val tileHeight = height.toDouble() / tilesY.toDouble()

        for (y in 0 until height) {
            val yPosition = ((y + 0.5) / tileHeight) - 0.5
            val y0 = floor(yPosition).toInt().coerceIn(0, tilesY - 1)
            val y1 = (y0 + 1).coerceAtMost(tilesY - 1)
            val yWeight = (yPosition - y0).coerceIn(0.0, 1.0)

            for (x in 0 until width) {
                val xPosition = ((x + 0.5) / tileWidth) - 0.5
                val x0 = floor(xPosition).toInt().coerceIn(0, tilesX - 1)
                val x1 = (x0 + 1).coerceAtMost(tilesX - 1)
                val xWeight = (xPosition - x0).coerceIn(0.0, 1.0)

                val value = raster.getSample(x, y, 0)
                val topLeft = luts[y0][x0][value]
                val topRight = luts[y0][x1][value]
                val bottomLeft = luts[y1][x0][value]
                val bottomRight = luts[y1][x1][value]

                val top = lerp(topLeft, topRight, xWeight)
                val bottom = lerp(bottomLeft, bottomRight, xWeight)
                val mapped = lerp(top, bottom, yWeight).roundToInt().coerceIn(0, 255)
                outputRaster.setSample(x, y, 0, mapped)
            }
        }

        return output
    }

    private fun buildClaheLut(
        sourceRaster: java.awt.image.Raster,
        tileX: Int,
        tileY: Int,
        tilesX: Int,
        tilesY: Int,
        width: Int,
        height: Int,
    ): IntArray {
        val startX = tileX * width / tilesX
        val endX = if (tileX == tilesX - 1) width else (tileX + 1) * width / tilesX
        val startY = tileY * height / tilesY
        val endY = if (tileY == tilesY - 1) height else (tileY + 1) * height / tilesY

        val histogram = IntArray(GRAYSCALE_LEVELS)
        var tilePixels = 0

        for (y in startY until endY) {
            for (x in startX until endX) {
                histogram[sourceRaster.getSample(x, y, 0)]++
                tilePixels++
            }
        }

        if (tilePixels == 0) {
            return IntArray(GRAYSCALE_LEVELS) { it }
        }

        val clipLimit = max(
            1,
            (tilePixels.toDouble() / GRAYSCALE_LEVELS.toDouble() * CLAHE_CLIP_LIMIT_FACTOR).roundToInt(),
        )

        var excess = 0
        for (index in histogram.indices) {
            if (histogram[index] > clipLimit) {
                excess += histogram[index] - clipLimit
                histogram[index] = clipLimit
            }
        }

        if (excess > 0) {
            val increment = excess / GRAYSCALE_LEVELS
            var remainder = excess % GRAYSCALE_LEVELS

            if (increment > 0) {
                for (index in histogram.indices) {
                    histogram[index] += increment
                }
            }

            var bin = 0
            while (remainder > 0) {
                histogram[bin % GRAYSCALE_LEVELS]++
                remainder--
                bin++
            }
        }

        val lut = IntArray(GRAYSCALE_LEVELS)
        var cumulative = 0
        for (index in histogram.indices) {
            cumulative += histogram[index]
            lut[index] = ((cumulative.toDouble() / tilePixels.toDouble()) * 255.0)
                .roundToInt()
                .coerceIn(0, 255)
        }

        return lut
    }

    private fun sharpen(source: BufferedImage): BufferedImage {
        val kernel = Kernel(
            3,
            3,
            floatArrayOf(
                0f, -1f, 0f,
                -1f, 5f, -1f,
                0f, -1f, 0f,
            )
        )
        val op = ConvolveOp(kernel, ConvolveOp.EDGE_NO_OP, null)
        return op.filter(source, null)
    }

    private fun binarizeWithOtsu(source: BufferedImage): BufferedImage {
        val width = source.width
        val height = source.height
        val raster = source.raster
        val histogram = IntArray(256)

        for (y in 0 until height) {
            for (x in 0 until width) {
                histogram[raster.getSample(x, y, 0)]++
            }
        }

        val threshold = otsuThreshold(histogram, width * height)
        val binary = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        val outputRaster = binary.raster

        for (y in 0 until height) {
            for (x in 0 until width) {
                val value = raster.getSample(x, y, 0)
                outputRaster.setSample(x, y, 0, if (value <= threshold) 0 else 255)
            }
        }

        return binary
    }

    private fun majorityFilter(source: BufferedImage): BufferedImage {
        val width = source.width
        val height = source.height
        val raster = source.raster
        val output = BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY)
        val outputRaster = output.raster

        for (y in 0 until height) {
            for (x in 0 until width) {
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) {
                    outputRaster.setSample(x, y, 0, raster.getSample(x, y, 0))
                    continue
                }

                var blackCount = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (raster.getSample(x + dx, y + dy, 0) < 128) {
                            blackCount++
                        }
                    }
                }

                outputRaster.setSample(x, y, 0, if (blackCount >= 5) 0 else 255)
            }
        }

        return output
    }

    private fun otsuThreshold(histogram: IntArray, totalPixels: Int): Int {
        var sum = 0.0
        for (level in histogram.indices) {
            sum += level * histogram[level].toDouble()
        }

        var sumBackground = 0.0
        var weightBackground = 0.0
        var maxVariance = 0.0
        var threshold = 127

        for (level in histogram.indices) {
            weightBackground += histogram[level]
            if (weightBackground == 0.0) continue

            val weightForeground = totalPixels - weightBackground
            if (weightForeground == 0.0) break

            sumBackground += level * histogram[level].toDouble()
            val meanBackground = sumBackground / weightBackground
            val meanForeground = (sum - sumBackground) / weightForeground
            val betweenClassVariance = weightBackground * weightForeground * (meanBackground - meanForeground).let { it * it }

            if (betweenClassVariance > maxVariance) {
                maxVariance = betweenClassVariance
                threshold = level
            }
        }

        return threshold
    }

    private fun lerp(start: Int, end: Int, weight: Double): Double {
        return start + ((end - start) * weight)
    }

    private fun lerp(start: Double, end: Double, weight: Double): Double {
        return start + ((end - start) * weight)
    }

    private fun toPngBytes(image: BufferedImage): ByteArray {
        val outputStream = ByteArrayOutputStream()
        ImageIO.write(image, "png", outputStream)
        return outputStream.toByteArray()
    }

    private fun changeExtension(filename: String, extension: String): String {
        val baseName = filename.substringBeforeLast('.')
        return if (baseName.isBlank()) {
            "receipt.$extension"
        } else {
            "$baseName.$extension"
        }
    }

    private fun guessContentType(filename: String): String {
        return when (filename.substringAfterLast('.', missingDelimiterValue = "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            else -> "image/jpeg"
        }
    }

    companion object {
        private const val MAX_LONGEST_SIDE = 1920
        private const val CLAHE_TILE_SIZE = 96.0
        private const val CLAHE_CLIP_LIMIT_FACTOR = 2.5
        private const val GRAYSCALE_LEVELS = 256
    }
}