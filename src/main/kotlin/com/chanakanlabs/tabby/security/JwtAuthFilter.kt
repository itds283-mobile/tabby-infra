package com.chanakanlabs.tabby.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class JwtAuthFilter(
    private val tokenProvider: JwtTokenProvider,
    private val environment: Environment,
) : OncePerRequestFilter() {

    private val logger = LoggerFactory.getLogger(JwtAuthFilter::class.java)
    private val productionProfiles = Profiles.of("production", "prod")
    private val securityContextRepository = RequestAttributeSecurityContextRepository()

    private fun isDevelopmentEnvironment(): Boolean {
        return !environment.acceptsProfiles(productionProfiles)
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val normalized = normalizedRequestPath(request)
        val requestUri = request.requestURI
        return normalized == "/health" || requestUri == "/health" || requestUri == "/api/health"
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        try {
            val jwt = getJwtFromRequest(request)

            if (jwt == null) {
                if (isDevelopmentEnvironment()) {
                    logger.warn(
                        "JWT missing for {} {} from {}",
                        request.method,
                        request.requestURI,
                        request.remoteAddr,
                    )
                }
            } else if (tokenProvider.validateToken(jwt)) {
                val userId = tokenProvider.getUserIdFromToken(jwt)
                val email = tokenProvider.getEmailFromToken(jwt)

                val principal = UserPrincipal(userId, email)
                val authentication = UsernamePasswordAuthenticationToken(principal, null, emptyList())
                authentication.details = WebAuthenticationDetailsSource().buildDetails(request)

                val securityContext: SecurityContext = SecurityContextHolder.createEmptyContext()
                securityContext.authentication = authentication
                SecurityContextHolder.setContext(securityContext)
                securityContextRepository.saveContext(securityContext, request, response)

                if (isDevelopmentEnvironment()) {
                    logger.info(
                        "JWT accepted for {} {} from {} as userId={} email={}",
                        request.method,
                        request.requestURI,
                        request.remoteAddr,
                        userId,
                        email,
                    )
                }
            } else if (isDevelopmentEnvironment()) {
                logger.warn(
                    "JWT rejected for {} {} from {} (token preview={})",
                    request.method,
                    request.requestURI,
                    request.remoteAddr,
                    jwt.tokenPreview(),
                )
            }
        } catch (ex: Exception) {
            logger.error(
                "Could not set user authentication in security context for ${request.method} ${request.requestURI} from ${request.remoteAddr}",
                ex,
            )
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

    private fun getJwtFromRequest(request: HttpServletRequest): String? {
        val bearerToken = request.getHeader("Authorization")
        if (bearerToken != null && bearerToken.startsWith("Bearer ") && bearerToken.length > 7) {
            return bearerToken.substring(7)
        }
        return null
    }

    private fun String.tokenPreview(): String {
        val normalized = trim()
        if (normalized.isEmpty()) {
            return "empty"
        }

        if (normalized.length <= 16) {
            return normalized
        }

        return "${normalized.take(6)}...${normalized.takeLast(4)}"
    }
}

data class UserPrincipal(
    val userId: String,
    val email: String
)
