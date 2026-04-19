package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.BackendHealthResponse
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Hidden
@RestController
@RequestMapping("/health")
class HealthController {

    @GetMapping
    fun health(): BackendHealthResponse {
        return BackendHealthResponse()
    }
}