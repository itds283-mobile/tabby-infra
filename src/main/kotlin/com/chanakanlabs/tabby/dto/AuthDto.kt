package com.chanakanlabs.tabby.dto

import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Schema(description = "Request object for user registration")

@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class RegisterRequest(
    @Schema(description = "User's email address", example = "john.doe@example.com")
    @field:Email @field:NotBlank val email: String,
    
    @Schema(description = "User's password (min 8 characters)", example = "P@ssw0rd123!")
    @field:NotBlank @field:Size(min = 8) val password: String,
    
    @Schema(description = "User's full name", example = "John Doe")
    @field:NotBlank val fullName: String,
    
    @Schema(description = "Optional display name", example = "Johnny", nullable = true)
    val displayName: String? = null
)

@Schema(description = "Request object for user login")

@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class LoginRequest(
    @Schema(description = "User's email address", example = "john.doe@example.com")
    @field:Email @field:NotBlank val email: String,
    
    @Schema(description = "User's password", example = "P@ssw0rd123!")
    @field:NotBlank val password: String
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestTabItemDto(
    @field:NotBlank val id: String,
    @field:NotBlank val name: String,
    val price: BigDecimal,
    val quantity: Int
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestTabParticipantDto(
    @field:NotBlank val id: String,
    @field:NotBlank val name: String,
    val isMe: Boolean
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestItemSplitDto(
    @field:NotBlank val id: String,
    @field:NotBlank val tabItemId: String,
    @field:NotBlank val participantId: String,
    val amount: BigDecimal
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestTabDto(
    @field:NotBlank val id: String,
    @field:NotBlank val merchantName: String,
    @field:NotBlank val date: String,
    val totalBill: BigDecimal,
    val status: String,
    @field:Valid val items: List<GuestTabItemDto> = emptyList(),
    @field:Valid val participants: List<GuestTabParticipantDto> = emptyList(),
    @field:Valid val splits: List<GuestItemSplitDto> = emptyList()
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class GuestMigrateRequest(
    @field:Email @field:NotBlank val email: String,
    @field:NotBlank @field:Size(min = 8) val password: String,
    @field:NotBlank val fullName: String,
    val displayName: String? = null,
    @field:Valid val tabs: List<GuestTabDto>? = null
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class AuthResponse(
    val accessToken: String,
    val user: UserDto
)


@io.swagger.v3.oas.annotations.media.Schema(description = "Data Transfer Object")
data class UserDto(
    val id: UUID,
    val email: String,
    val fullName: String,
    val displayName: String?,
    val avatarUrl: String?,
    val createdAt: LocalDateTime
)
