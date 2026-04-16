package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.constant.TabStatus
import com.chanakanlabs.tabby.dto.SplitTabRequest
import com.chanakanlabs.tabby.dto.TabResponse
import com.chanakanlabs.tabby.dto.TabSummaryResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.DashboardService
import com.chanakanlabs.tabby.service.TabService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.bind.annotation.*

@Tag(name = "Tabs", description = "Endpoints for managing tabs")
@RestController
@RequestMapping("/tabs")
class TabController(
    private val tabService: TabService,
    private val dashboardService: DashboardService,
) {

    @GetMapping
    @Operation(summary = "List tabs", description = "Retrieve all tabs for the authenticated user, optionally filtered by status")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Tabs retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun listTabs(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @RequestParam(required = false) status: TabStatus?
    ): List<TabSummaryResponse> {
        return dashboardService.listTabs(userId, status)
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get tab detail", description = "Retrieve full details for a single tab")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Tab retrieved successfully"),
        ApiResponse(responseCode = "404", description = "Tab not found")
    )
    fun getTab(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String,
        @PathVariable id: String
    ): TabResponse {
        return tabService.getTabDetail(userId, id)
    }

    @Operation(summary = "Split a tab", description = "Split an existing tab between participants")
    @PostMapping("/{id}/split")
    fun splitTab(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @PathVariable id: String,
        @Valid @RequestBody request: SplitTabRequest
    ): TabResponse {
        return tabService.splitTab(userId, id, request)
    }

    @PutMapping(
        "/{id}/receipt-image",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Update tab receipt image", description = "Stores the tab receipt image in Cloudflare R2 and links the stored object back to the tab record.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Receipt image updated successfully"),
        ApiResponse(responseCode = "400", description = "Invalid file or parameters"),
        ApiResponse(responseCode = "403", description = "User not authorized"),
        ApiResponse(responseCode = "404", description = "Tab not found")
    )
    fun updateReceiptImage(
        @Parameter(hidden = true)
        @CurrentUser("userId") userId: String,
        @PathVariable id: String,
        @RequestPart("image") file: MultipartFile
    ): TabResponse {
        return tabService.updateReceiptImage(userId, id, file)
    }
}
