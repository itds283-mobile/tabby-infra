package com.chanakanlabs.tabby.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@Component
class RateLimitingFilter : OncePerRequestFilter() {

    // Simple in-memory naive rate limiter
    // Key: IP Address -> Pair<Count, WindowStartTimestamp>
    private val rateLimits = ConcurrentHashMap<String, Pair<Int, Instant>>()
    private val MAX_REQUESTS_PER_MINUTE = 5
    private val WINDOW_SIZE_SECONDS = 60L

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val path = request.requestURI
        
        // Only apply rate limiting to guest endpoints
        if (path.startsWith("/guest/")) {
            val ip = request.remoteAddr ?: "unknown"
            val now = Instant.now()
            
            rateLimits.compute(ip) { _, current ->
                if (current == null || current.second.plusSeconds(WINDOW_SIZE_SECONDS).isBefore(now)) {
                    // Start new window
                    Pair(1, now)
                } else if (current.first >= MAX_REQUESTS_PER_MINUTE) {
                    // Limit exceeded, keep the same window
                    Pair(current.first + 1, current.second)
                } else {
                    // Increment count
                    Pair(current.first + 1, current.second)
                }
            }

            val currentLimit = rateLimits[ip]
            if (currentLimit != null && currentLimit.first > MAX_REQUESTS_PER_MINUTE) {
                response.status = HttpStatus.TOO_MANY_REQUESTS.value()
                response.writer.write("{\"error\": \"Rate limit exceeded. Guest actions are limited to $MAX_REQUESTS_PER_MINUTE requests per minute.\"}")
                response.contentType = "application/json"
                return
            }
        }
        
        filterChain.doFilter(request, response)
    }
}