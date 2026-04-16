package com.chanakanlabs.tabby.config

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Min
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties(prefix = "cloudflare.r2")
data class CloudflareR2Properties(
    val enabled: Boolean = false,

    val endpoint: String = "",

    val bucket: String = "",

    val accessKeyId: String = "",

    val secretAccessKey: String = "",

    val publicBaseUrl: String? = null,

    @field:Min(1)
    val avatarMaxDimension: Int = 512,

    @field:DecimalMin(value = "0.0", inclusive = false)
    @field:DecimalMax(value = "1.0")
    val avatarJpegQuality: Double = 0.82,

    @field:Min(1)
    val receiptMaxLongestSide: Int = 1920,

    @field:Min(1)
    val presignDurationMinutes: Long = 60,

    val region: String = "auto",
) {
    val isConfigured: Boolean
        get() = enabled &&
            endpoint.isNotBlank() &&
            bucket.isNotBlank() &&
            accessKeyId.isNotBlank() &&
            secretAccessKey.isNotBlank()
}