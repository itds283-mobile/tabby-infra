package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.SyncPullRequest
import com.chanakanlabs.tabby.dto.SyncPullResponse
import com.chanakanlabs.tabby.dto.SyncPushRequest
import com.chanakanlabs.tabby.dto.SyncPushResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.SyncService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

@Tag(name = "Sync", description = "Endpoints for offline-first data synchronization")
@RestController
@RequestMapping("/sync")
class SyncController(private val syncService: SyncService) {

    @Operation(summary = "Push changes", description = "Push generated actions to server")
    @PostMapping("/push")
    fun push(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @Valid @RequestBody request: SyncPushRequest
    ): SyncPushResponse {
        return syncService.push(userId, request)
    }

    @Operation(summary = "Pull changes", description = "Pull latest server changes")
    @PostMapping("/pull")
    fun pull(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @Valid @RequestBody request: SyncPullRequest
    ): SyncPullResponse {
        return syncService.pull(userId, request.lastSyncTimestamp)
    }
}
