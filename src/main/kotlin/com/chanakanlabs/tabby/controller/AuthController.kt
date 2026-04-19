package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.AuthResponse
import com.chanakanlabs.tabby.dto.GuestMigrateRequest
import com.chanakanlabs.tabby.dto.LoginRequest
import com.chanakanlabs.tabby.dto.RegisterRequest
import com.chanakanlabs.tabby.service.AuthService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.servlet.http.HttpServletRequest
import org.springframework.web.bind.annotation.*

@Tag(name = "Authentication", description = "Endpoints for user registration, login, and guest account migration")
@RestController
@RequestMapping("/auth")
class AuthController(private val authService: AuthService) {

    @Operation(summary = "Register standard user", description = "Registers a new user and returns access token with user profile.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Successful registration"),
        ApiResponse(responseCode = "400", description = "Invalid request payload")
    )
    @PostMapping("/register")
    fun register(@Valid @RequestBody request: RegisterRequest): AuthResponse {
        return authService.register(request)
    }

    @Operation(summary = "Login user", description = "Logs in an existing user and returns access token with user profile.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Successful login"),
        ApiResponse(responseCode = "401", description = "Invalid credentials")
    )
    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        httpRequest: HttpServletRequest,
    ): AuthResponse {
        val remoteKey = httpRequest.getHeader("X-Forwarded-For")
            ?.split(',')
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: httpRequest.remoteAddr
            ?: "unknown"

        return authService.login(request, remoteKey)
    }

    @Operation(summary = "Migrate guest to user", description = "Registers a user and migrates their local guest tabs to the remote server.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Successful migration"),
        ApiResponse(responseCode = "400", description = "Invalid request payload")
    )
    @PostMapping("/guest-migrate")
    fun guestMigrate(@Valid @RequestBody request: GuestMigrateRequest): AuthResponse {
        return authService.guestMigrate(request)
    }
}
