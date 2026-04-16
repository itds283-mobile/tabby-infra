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
data class LoginRequest(
    @Schema(description = "User's email address", example = "john.doe@example.com")
    @field:Email @field:NotBlank val email: String,
    
    @Schema(description = "User's password", example = "P@ssw0rd123!")
    @field:NotBlank val password: String
)


@Schema(description = "Guest tab item used during migration")
data class GuestTabItemDto(
    @field:NotBlank val id: String,
    @field:NotBlank val name: String,
    val price: BigDecimal,
    val quantity: Int
)


@Schema(description = "Guest tab participant used during migration")
data class GuestTabParticipantDto(
    @field:NotBlank val id: String,
    @field:NotBlank val name: String,
    val isMe: Boolean
)


@Schema(description = "Guest item split used during migration")
data class GuestItemSplitDto(
    @field:NotBlank val id: String,
    @field:NotBlank val tabItemId: String,
    @field:NotBlank val participantId: String,
    val amount: BigDecimal
)


@Schema(description = "Guest tab payload used during account migration")
data class GuestTabDto(
    @field:NotBlank val id: String,
    @field:NotBlank val merchantName: String,
    @field:NotBlank val date: String,
    val totalBill: BigDecimal,
    @Schema(description = "Receipt-level discount amount", example = "50.00")
    val discountAmount: BigDecimal = BigDecimal.ZERO,
    @Schema(description = "Whether VAT is already included in the printed prices", example = "true")
    val vatInclusive: Boolean = true,
    val status: String,
    @field:Valid val items: List<GuestTabItemDto> = emptyList(),
    @field:Valid val participants: List<GuestTabParticipantDto> = emptyList(),
    @field:Valid val splits: List<GuestItemSplitDto> = emptyList()
)


@Schema(description = "Request to migrate a guest account into a registered user")
data class GuestMigrateRequest(
    @field:Email @field:NotBlank val email: String,
    @field:NotBlank @field:Size(min = 8) val password: String,
    @field:NotBlank val fullName: String,
    val displayName: String? = null,
    @field:Valid val tabs: List<GuestTabDto>? = null
)


@Schema(description = "Authentication response containing an access token and user profile")
data class AuthResponse(
    val accessToken: String,
    val user: UserDto
)


@Schema(description = "User profile details")
data class UserDto(
    val id: UUID,
    val email: String,
    val fullName: String,
    val displayName: String?,
    val avatarUrl: String?,
    val createdAt: LocalDateTime,
    @Schema(description = "Total amount split across tabs owned by the user", example = "4250.00", nullable = true)
    val totalSplitAmount: BigDecimal? = null,
    @Schema(description = "Number of friends saved by the user", example = "12", nullable = true)
    val friendsCount: Int? = null
)
