package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

data class BackendHealthResponse(
    @field:Schema(description = "Health status for the public backend probe", example = "ok")
    val status: String = "ok",
    @field:Schema(description = "Timestamp when the health check was generated", example = "2026-04-19T05:34:33")
    val checkedAt: LocalDateTime = LocalDateTime.now(),
)