package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.CreateFriendRequest
import com.chanakanlabs.tabby.dto.FriendCreateResponseDto
import com.chanakanlabs.tabby.dto.FriendDto
import com.chanakanlabs.tabby.dto.FriendRequestActionResponseDto
import com.chanakanlabs.tabby.dto.FriendRequestDto
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.FriendService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Friends", description = "Endpoints for accepted friends and friend requests")
@RestController
@RequestMapping("/users/friends")
class FriendController(private val friendService: FriendService) {

    @GetMapping
    @Operation(summary = "List friends", description = "Returns accepted friends and linked contacts for the authenticated user.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Friends retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun getFriends(@Parameter(hidden = true) @CurrentUser("userId") userId: String): List<FriendDto> {
        return friendService.getFriends(userId)
    }

    @GetMapping("/requests/incoming")
    @Operation(summary = "List incoming friend requests", description = "Returns pending requests received by the authenticated user.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Incoming requests retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun getIncomingRequests(@Parameter(hidden = true) @CurrentUser("userId") userId: String): List<FriendRequestDto> {
        return friendService.getIncomingRequests(userId)
    }

    @GetMapping("/requests/outgoing")
    @Operation(summary = "List outgoing friend requests", description = "Returns pending requests sent by the authenticated user.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Outgoing requests retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun getOutgoingRequests(@Parameter(hidden = true) @CurrentUser("userId") userId: String): List<FriendRequestDto> {
        return friendService.getOutgoingRequests(userId)
    }

    @PostMapping
    @Operation(summary = "Add a friend", description = "Creates a pending request if the person already has an account, otherwise stores a linked contact that can be matched later.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Friend added or request created successfully"),
        ApiResponse(responseCode = "400", description = "Invalid request payload"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication"),
        ApiResponse(responseCode = "409", description = "Friend or request already exists")
    )
    fun addFriend(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @Valid @RequestBody request: CreateFriendRequest,
    ): FriendCreateResponseDto {
        return friendService.addFriend(userId, request)
    }

    @PostMapping("/requests/{requestId}/accept")
    @Operation(summary = "Accept a friend request", description = "Accepts a pending request and creates reciprocal friendships.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Friend request accepted"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication"),
        ApiResponse(responseCode = "404", description = "Friend request not found")
    )
    fun acceptRequest(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable requestId: String,
    ): FriendRequestActionResponseDto {
        return friendService.acceptRequest(userId, requestId)
    }

    @DeleteMapping("/requests/{requestId}")
    @Operation(summary = "Decline a friend request", description = "Removes a pending request without creating friendships.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Friend request declined"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication"),
        ApiResponse(responseCode = "404", description = "Friend request not found")
    )
    fun declineRequest(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable requestId: String,
    ): FriendRequestActionResponseDto {
        return friendService.declineRequest(userId, requestId)
    }
}