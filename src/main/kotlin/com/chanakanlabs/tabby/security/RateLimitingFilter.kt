package com.chanakanlabs.tabby.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class RateLimitingFilter(
    private val rateLimitPolicyService: RateLimitPolicyService,
) : OncePerRequestFilter() {

    private val routePolicies = listOf(
        RouteRatePolicy("POST", Regex("^/sync/pull$"), "sync.pull", RateLimitStrategy.SLIDING_WINDOW, KeyScope.USER_OR_IP),
        RouteRatePolicy("POST", Regex("^/sync/push$"), "sync.push", RateLimitStrategy.SLIDING_WINDOW, KeyScope.USER_OR_IP),

        RouteRatePolicy("POST", Regex("^/tabs/[^/]+/split$"), "tabs.split", RateLimitStrategy.TOKEN_BUCKET, KeyScope.USER_OR_IP),
        RouteRatePolicy("POST", Regex("^/settlements/[^/]+/pay-via-slip$"), "settlements.pay-via-slip", RateLimitStrategy.TOKEN_BUCKET, KeyScope.USER_OR_IP),
        RouteRatePolicy("POST", Regex("^/slip/verify$"), "slip.verify", RateLimitStrategy.TOKEN_BUCKET, KeyScope.USER_OR_IP),
        RouteRatePolicy("POST", Regex("^/receipt/process$"), "receipt.process", RateLimitStrategy.TOKEN_BUCKET, KeyScope.USER_OR_IP),

        RouteRatePolicy("PUT", Regex("^/users/me/avatar$"), "users.avatar", RateLimitStrategy.FIXED_WINDOW, KeyScope.USER_OR_IP),
        RouteRatePolicy("PUT", Regex("^/tabs/[^/]+/receipt-image$"), "tabs.receipt-image", RateLimitStrategy.FIXED_WINDOW, KeyScope.USER_OR_IP),

        RouteRatePolicy("POST", Regex("^/auth/register$"), "auth.register", RateLimitStrategy.FIXED_WINDOW, KeyScope.IP_ONLY),
        RouteRatePolicy("POST", Regex("^/auth/guest-migrate$"), "auth.guest-migrate", RateLimitStrategy.FIXED_WINDOW, KeyScope.IP_ONLY),

        RouteRatePolicy("POST", Regex("^/guest/receipt/process$"), "guest.receipt.process", RateLimitStrategy.TOKEN_BUCKET, KeyScope.IP_ONLY),
        RouteRatePolicy("POST", Regex("^/guest/slip/verify$"), "guest.slip.verify", RateLimitStrategy.TOKEN_BUCKET, KeyScope.IP_ONLY),
        RouteRatePolicy("POST", Regex("^/guest/calculate$"), "guest.calculate", RateLimitStrategy.SLIDING_WINDOW, KeyScope.IP_ONLY),
    )

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val path = normalizedRequestPath(request)
        val method = request.method.uppercase()
        val matchingPolicy = routePolicies.firstOrNull { policy ->
            policy.method == method && policy.pathPattern.matches(path)
        }

        if (matchingPolicy != null) {
            val clientKey = resolveClientKey(request, matchingPolicy.keyScope)
            val decision = rateLimitPolicyService.checkRequest(
                policyKey = matchingPolicy.policyKey,
                strategy = matchingPolicy.strategy,
                clientKey = clientKey,
            )

            if (!decision.allowed) {
                response.status = HttpStatus.TOO_MANY_REQUESTS.value()
                response.contentType = "application/json"
                response.setHeader("Retry-After", decision.retryAfterSeconds.toString())
                response.writer.write("{\"error\":\"Rate limit exceeded. Please retry later.\"}")
                return
            }
        }

        filterChain.doFilter(request, response)
    }

    private fun normalizedRequestPath(request: HttpServletRequest): String {
        val contextPath = request.contextPath.orEmpty()
        val requestUri = request.requestURI

        if (contextPath.isNotEmpty() && requestUri.startsWith(contextPath)) {
            val normalized = requestUri.removePrefix(contextPath)
            return normalized.ifBlank { "/" }
        }

        return requestUri
    }

    private fun resolveClientKey(request: HttpServletRequest, keyScope: KeyScope): String {
        val ip = request.forwardedForIpOrRemoteAddr()
        if (keyScope == KeyScope.IP_ONLY) {
            return ip
        }

        val principal = SecurityContextHolder.getContext().authentication?.principal as? UserPrincipal
        return principal?.userId ?: ip
    }

    private fun HttpServletRequest.forwardedForIpOrRemoteAddr(): String {
        val forwarded = this.getHeader("X-Forwarded-For")
            ?.split(',')
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return forwarded ?: this.remoteAddr ?: "unknown"
    }

    private data class RouteRatePolicy(
        val method: String,
        val pathPattern: Regex,
        val policyKey: String,
        val strategy: RateLimitStrategy,
        val keyScope: KeyScope,
    )

    private enum class KeyScope {
        USER_OR_IP,
        IP_ONLY,
    }
}