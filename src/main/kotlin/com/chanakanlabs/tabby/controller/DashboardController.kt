package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.DashboardOverviewResponse
import com.chanakanlabs.tabby.security.CurrentUser
import com.chanakanlabs.tabby.service.DashboardService
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "Dashboard", description = "Endpoints for the home screen dashboard overview")
@RestController
@RequestMapping("/dashboard")
class DashboardController(private val dashboardService: DashboardService) {

    @GetMapping("/overview")
    @Operation(
        summary = "Get dashboard overview",
        description = "Returns the authenticated user's total owed/owing amounts and recent tabs"
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Dashboard overview retrieved successfully"),
        ApiResponse(responseCode = "401", description = "Missing or invalid authentication")
    )
    fun getOverview(
        @Parameter(hidden = true) @CurrentUser("userId") userId: String
    ): DashboardOverviewResponse {
        return dashboardService.getOverview(userId)
    }
}
