package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.SplitTabRequest
import com.chanakanlabs.tabby.dto.TabResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.TabService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

@Tag(name = "Tabs", description = "Endpoints for managing tabs")
@RestController
@RequestMapping("/tabs")
class TabController(private val tabService: TabService) {

    @Operation(summary = "Split a tab", description = "Split an existing tab between participants")
    @PostMapping("/{id}/split")
    fun splitTab(
        @CurrentUser("userId") userId: String,
        @PathVariable id: String,
        @Valid @RequestBody request: SplitTabRequest
    ): TabResponse {
        return tabService.splitTab(userId, id, request)
    }
}
