package com.chanakanlabs.tabby.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class ReceiptImagePreprocessorTest {
    private val preprocessor = ReceiptImagePreprocessor()

    @Test
    fun `binary preprocessing keeps text-like shapes and collapses the background`() {
        val image = BufferedImage(500, 220, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, image.width, image.height)

        graphics.color = Color(235, 235, 235)
        graphics.fillRect(0, 0, image.width / 2, image.height)

        graphics.color = Color.BLACK
        graphics.font = Font("SansSerif", Font.BOLD, 44)
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.drawString("Pad Thai", 40, 95)
        graphics.drawString("120.00", 340, 95)
        graphics.dispose()

        val bytes = toPngBytes(image)
        val candidates = preprocessor.prepareCandidates(bytes, "receipt.jpg")

        assertTrue(candidates.isNotEmpty())
        assertEquals("image/png", candidates.first().contentType)

        val binaryImage = ImageIO.read(ByteArrayInputStream(candidates.first().bytes))
        require(binaryImage != null)
    assertEquals(image.width, binaryImage.width)
    assertEquals(image.height, binaryImage.height)

        val uniqueValues = mutableSetOf<Int>()
        var darkPixels = 0
        var whitePixels = 0

        for (y in 0 until binaryImage.height) {
            for (x in 0 until binaryImage.width) {
                val value = binaryImage.raster.getSample(x, y, 0)
                uniqueValues.add(value)
                if (value < 128) {
                    darkPixels++
                } else {
                    whitePixels++
                }
            }
        }

        assertTrue(uniqueValues.size <= 3)
        assertTrue(darkPixels > 500, "Expected the text area to remain visible after binarization")
        assertTrue(whitePixels > darkPixels, "Expected receipt background to stay mostly white")
    }

    @Test
    fun `large receipts are downscaled before preprocessing`() {
        val image = BufferedImage(4000, 3000, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.color = Color.BLACK
        graphics.font = Font("SansSerif", Font.BOLD, 72)
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.drawString("Large Receipt", 120, 220)
        graphics.dispose()

        val bytes = toPngBytes(image)
        val candidates = preprocessor.prepareCandidates(bytes, "receipt.jpg")

        val binaryImage = ImageIO.read(ByteArrayInputStream(candidates.first().bytes))
        require(binaryImage != null)

        assertTrue(binaryImage.width <= 1920)
        assertTrue(binaryImage.height < image.height)
    }

    @Test
    fun `invalid image bytes fall back to original payload`() {
        val bytes = "not-an-image".toByteArray()

        val candidates = preprocessor.prepareCandidates(bytes, "receipt.jpg")

        assertEquals(1, candidates.size)
        assertEquals("original", candidates.first().description)
        assertEquals(bytes.toList(), candidates.first().bytes.toList())
    }

    private fun toPngBytes(image: BufferedImage): ByteArray {
        val outputStream = ByteArrayOutputStream()
        ImageIO.write(image, "png", outputStream)
        return outputStream.toByteArray()
    }
}