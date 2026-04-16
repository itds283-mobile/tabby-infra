package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

@Schema(description = "Request payload for updating the authenticated user's profile")
data class UpdateProfileRequest(
    @field:Schema(description = "User's full name", example = "John Doe")
    @field:NotBlank
    val fullName: String,

    @field:Schema(description = "Optional display name", example = "Johnny", nullable = true)
    @field:Size(max = 100)
    val displayName: String? = null
)