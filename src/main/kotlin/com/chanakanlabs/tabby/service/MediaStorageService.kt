package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.config.CloudflareR2Properties
import com.chanakanlabs.tabby.exception.StorageException
import net.coobird.thumbnailator.Thumbnails
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import software.amazon.awssdk.core.sync.RequestBody
import org.springframework.beans.factory.ObjectProvider
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.imageio.ImageIO

data class StoredMedia(
    val objectKey: String,
    val accessUrl: String,
    val contentType: String,
    val sizeBytes: Long,
    val originalFilename: String,
)

@Service
class MediaStorageService(
    private val r2ClientProvider: ObjectProvider<S3Client>,
    private val r2PresignerProvider: ObjectProvider<S3Presigner>,
    private val r2Properties: CloudflareR2Properties,
) {
    private val logger = LoggerFactory.getLogger(MediaStorageService::class.java)

    fun storeAvatar(userId: UUID, file: MultipartFile): StoredMedia {
        ensureStorageConfigured()

        val bytes = file.bytes
        val image = readImage(bytes)
        val outputFormat = if (image.colorModel.hasAlpha()) "png" else "jpg"
        val outputBytes = normalizeImage(
            image = image,
            maxDimension = r2Properties.avatarMaxDimension,
            outputFormat = outputFormat,
            jpegQuality = r2Properties.avatarJpegQuality,
        )

        return upload(
            prefix = "avatars/$userId",
            bytes = outputBytes,
            contentType = if (outputFormat == "png") "image/png" else "image/jpeg",
            extension = outputFormat,
            originalFilename = file.originalFilename,
        )
    }

    fun storeReceipt(userId: UUID, tabId: UUID, file: MultipartFile): StoredMedia {
        ensureStorageConfigured()

        val bytes = file.bytes
        val image = readImage(bytes)
        val outputBytes = normalizeImage(
            image = image,
            maxDimension = r2Properties.receiptMaxLongestSide,
            outputFormat = "jpg",
            jpegQuality = 0.88,
        )

        return upload(
            prefix = "receipts/$userId/$tabId",
            bytes = outputBytes,
            contentType = "image/jpeg",
            extension = "jpg",
            originalFilename = file.originalFilename,
        )
    }

    fun resolveMediaReference(reference: String?): String? {
        val normalized = reference?.trim()?.takeIf { it.isNotBlank() } ?: return null

        if (normalized.startsWith("http://") || normalized.startsWith("https://")) {
            return normalized
        }

        val publicBaseUrl = r2Properties.publicBaseUrl?.trim()?.takeIf { it.isNotBlank() }
        if (publicBaseUrl != null) {
            return "${publicBaseUrl.trimEnd('/')}/${normalized.trimStart('/')}"
        }

        if (!r2Properties.isConfigured) {
            return null
        }

        return createAccessUrl(normalized)
    }

    private fun upload(
        prefix: String,
        bytes: ByteArray,
        contentType: String,
        extension: String,
        originalFilename: String?,
    ): StoredMedia {
        ensureStorageConfigured()
        val r2Client = r2ClientProvider.ifAvailable
            ?: throw StorageException("Cloudflare R2 client is not available.")

        val objectKey = buildObjectKey(prefix, extension)

        try {
            val request = PutObjectRequest.builder()
                .bucket(r2Properties.bucket)
                .key(objectKey)
                .contentType(contentType)
                .contentLength(bytes.size.toLong())
                .metadata(
                    buildMap {
                        if (!originalFilename.isNullOrBlank()) {
                            put("original-filename", originalFilename)
                        }
                    },
                )
                .build()

            r2Client.putObject(request, RequestBody.fromBytes(bytes))

            return StoredMedia(
                objectKey = objectKey,
                accessUrl = createAccessUrl(objectKey),
                contentType = contentType,
                sizeBytes = bytes.size.toLong(),
                originalFilename = originalFilename?.takeIf { it.isNotBlank() } ?: objectKey.substringAfterLast('/'),
            )
        } catch (ex: ResponseStatusException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to upload media to R2 [key={}]", objectKey, ex)
            throw StorageException("Failed to upload media to Cloudflare R2", ex)
        }
    }

    private fun createAccessUrl(objectKey: String): String {
        val publicBaseUrl = r2Properties.publicBaseUrl?.trim()?.takeIf { it.isNotBlank() }
        if (publicBaseUrl != null) {
            return "${publicBaseUrl.trimEnd('/')}/${objectKey.trimStart('/')}"
        }

        if (!r2Properties.isConfigured) {
            return objectKey
        }

        val r2Presigner = r2PresignerProvider.ifAvailable
            ?: throw StorageException("Cloudflare R2 presigner is not available.")

        val request = GetObjectRequest.builder()
            .bucket(r2Properties.bucket)
            .key(objectKey)
            .build()

        val presignRequest = GetObjectPresignRequest.builder()
            .signatureDuration(Duration.ofMinutes(r2Properties.presignDurationMinutes))
            .getObjectRequest(request)
            .build()

        return r2Presigner.presignGetObject(presignRequest).url().toString()
    }

    private fun ensureStorageConfigured() {
        if (!r2Properties.isConfigured) {
            throw StorageException(
                "Cloudflare R2 is not configured. Set CF_R2_ENDPOINT, CF_R2_BUCKET, CF_R2_ACCESS_KEY_ID, and CF_R2_SECRET_ACCESS_KEY.",
            )
        }
    }

    private fun buildObjectKey(prefix: String, extension: String): String {
        val timestamp = Instant.now().toEpochMilli()
        return "$prefix/$timestamp-${UUID.randomUUID()}.$extension"
    }

    private fun normalizeImage(
        image: BufferedImage,
        maxDimension: Int,
        outputFormat: String,
        jpegQuality: Double,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val thumbnailBuilder = Thumbnails.of(image)
            .size(maxDimension, maxDimension)
            .outputFormat(outputFormat)

        if (outputFormat == "jpg") {
            thumbnailBuilder.outputQuality(jpegQuality)
        }

        thumbnailBuilder.toOutputStream(output)
        return output.toByteArray()
    }

    private fun readImage(bytes: ByteArray): BufferedImage {
        return ImageIO.read(ByteArrayInputStream(bytes))
            ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file is not a supported image")
    }
}