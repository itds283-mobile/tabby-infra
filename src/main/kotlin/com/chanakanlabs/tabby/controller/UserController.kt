package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.UpdateProfileRequest
import com.chanakanlabs.tabby.dto.UserDto
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.UserProfileService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@Tag(name = "Users", description = "Endpoints for the authenticated user's profile")
@RestController
@RequestMapping("/users")
class UserController(private val userProfileService: UserProfileService) {

    @GetMapping("/me")
    @Operation(summary = "Get current user profile", description = "Returns the authenticated user's profile and summary stats.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Profile retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun getCurrentUserProfile(@Parameter(hidden = true) @CurrentUser("userId") userId: String): UserDto {
        return userProfileService.getCurrentUserProfile(userId)
    }

    @PutMapping("/me")
    @Operation(summary = "Update current user profile", description = "Updates the authenticated user's full name and display name.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Profile updated successfully"),
        ApiResponse(responseCode = "400", description = "Invalid request payload"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun updateCurrentUserProfile(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @Valid @RequestBody request: UpdateProfileRequest
    ): UserDto {
        return userProfileService.updateCurrentUserProfile(userId, request)
    }

    @PutMapping(
        "/me/avatar",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Update current user avatar", description = "Normalizes the uploaded avatar image, stores it in Cloudflare R2, and persists the media reference on the user profile.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Avatar updated successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun updateCurrentUserAvatar(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @RequestPart("image") file: MultipartFile
    ): UserDto {
        return userProfileService.updateCurrentUserAvatar(userId, file)
    }
}