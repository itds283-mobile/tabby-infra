package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import java.time.LocalDateTime
import java.util.UUID

@Schema(description = "Request to add a friend by name and optional email")
data class CreateFriendRequest(
    @field:Schema(description = "Display name for the contact", example = "Oil")
    @field:NotBlank
    val friendName: String,

    @field:Schema(description = "Email address used to link the contact if the person has an account", example = "oil@example.com", nullable = true)
    @field:Email
    val friendEmail: String? = null,
)

@Schema(description = "Accepted friend or linked contact")
data class FriendDto(
    @field:Schema(description = "Friendship identifier", example = "2d7f2de8-1b20-4f41-8f25-b3a1a2e7b8ab")
    val id: UUID,
    @field:Schema(description = "Linked user identifier if the friend has an account", example = "3d7c2e8c-3b66-4dbb-8d15-4c9ed0d0a0af", nullable = true)
    val friendUserId: UUID? = null,
    @field:Schema(description = "Name shown in the contact list", example = "Oil")
    val friendName: String,
    @field:Schema(description = "Email used for eventual account linking", example = "oil@example.com", nullable = true)
    val friendEmail: String? = null,
    @field:Schema(description = "Whether the contact is linked to a real account", example = "true")
    val linked: Boolean,
    @field:Schema(description = "When the friendship was created", example = "2026-04-15T09:41:00", nullable = true)
    val createdAt: LocalDateTime? = null,
)

@Schema(description = "Incoming or outgoing friend request")
data class FriendRequestDto(
    @field:Schema(description = "Friend request identifier", example = "8d2f7b49-a6e2-4d3f-b9ed-4f7c9e4d2b37")
    val id: UUID,
    @field:Schema(description = "Requester user identifier", example = "f7e2f8e6-6d2a-4b1b-95e8-9d20f5e4c4a8")
    val requesterUserId: UUID,
    @field:Schema(description = "Requester display name", example = "Suki Teenoi")
    val requesterName: String,
    @field:Schema(description = "Requester email", example = "suki@example.com", nullable = true)
    val requesterEmail: String? = null,
    @field:Schema(description = "Requestee user identifier", example = "b85be4ad-f2b9-4bb5-87d3-7f258f6ebd4e")
    val requesteeUserId: UUID,
    @field:Schema(description = "Requestee display name", example = "Me")
    val requesteeName: String,
    @field:Schema(description = "When the request was created", example = "2026-04-15T09:41:00", nullable = true)
    val createdAt: LocalDateTime? = null,
)

@Schema(description = "Outcome of creating a friend")
data class FriendCreateResponseDto(
    @field:Schema(description = "Created accepted contact when no account exists yet", nullable = true)
    val friend: FriendDto? = null,
    @field:Schema(description = "Pending request created for an existing user", nullable = true)
    val request: FriendRequestDto? = null,
)

@Schema(description = "Outcome of accepting or declining a request")
data class FriendRequestActionResponseDto(
    @field:Schema(description = "Request identifier", example = "8d2f7b49-a6e2-4d3f-b9ed-4f7c9e4d2b37")
    val requestId: UUID,
    @field:Schema(description = "Whether the request was accepted", example = "true")
    val accepted: Boolean,
    @field:Schema(description = "Number of friendship rows created as a result of the action", example = "2")
    val friendshipsCreated: Int,
)