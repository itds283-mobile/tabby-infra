package com.chanakanlabs.tabby.config

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties(prefix = "jwt")
data class JwtProperties(
    @field:NotBlank
    val secret: String,

    @field:Min(1)
    val expiration: Long,
)

@Validated
@ConfigurationProperties(prefix = "opentyphoon")
data class OpenTyphoonProperties(
    @field:NotBlank
    val apiKey: String,

    @field:NotBlank
    val baseUrl: String,
)