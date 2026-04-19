package com.chanakanlabs.tabby.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig(
    private val jwtAuthFilter: JwtAuthFilter,
    private val rateLimitingFilter: RateLimitingFilter,
    private val requestMetadataFilter: RequestMetadataFilter,
    private val environment: Environment,
) {
    private val logger = LoggerFactory.getLogger(SecurityConfig::class.java)
    private val productionProfiles = Profiles.of("production", "prod")

    @Bean
    fun passwordEncoder(): PasswordEncoder {
        return Argon2PasswordEncoder(16, 32, 1, 65536, 3)
    }

    @Bean
    fun filterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .cors { it.configurationSource(corsConfigurationSource()) }
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .securityContext { it.securityContextRepository(RequestAttributeSecurityContextRepository()) }
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint { request, response, authException ->
                    logSecurityRejection("authentication", request, authException)
                    response.sendError(
                        HttpServletResponse.SC_UNAUTHORIZED,
                        clientMessage("Unauthorized", authException.message),
                    )
                }
                exceptions.accessDeniedHandler { request, response, accessDeniedException ->
                    logSecurityRejection("access denied", request, accessDeniedException)
                    response.sendError(
                        HttpServletResponse.SC_FORBIDDEN,
                        clientMessage("Forbidden", accessDeniedException.message),
                    )
                }
            }
            .authorizeHttpRequests { authorize ->
                authorize
                    .requestMatchers("/auth/**").permitAll()
                    .requestMatchers("/guest/**").permitAll()
                    .requestMatchers("/health", "/api/health").permitAll()
                    .requestMatchers("/error").permitAll()
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                    .anyRequest().authenticated()
            }
            .addFilterBefore(requestMetadataFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterAfter(jwtAuthFilter, RequestMetadataFilter::class.java)
            .addFilterAfter(rateLimitingFilter, JwtAuthFilter::class.java)

        return http.build()
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val configuration = CorsConfiguration()
        configuration.allowedOriginPatterns = listOf("*")
        configuration.allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        configuration.allowedHeaders = listOf("*")
        configuration.allowCredentials = true
        
        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", configuration)
        return source
    }

    private fun isDevelopmentEnvironment(): Boolean {
        return !environment.acceptsProfiles(productionProfiles)
    }

    private fun clientMessage(genericMessage: String, detailedMessage: String?): String {
        if (isDevelopmentEnvironment()) {
            val detail = detailedMessage?.trim()
            if (!detail.isNullOrEmpty()) {
                return detail
            }
        }

        return genericMessage
    }

    private fun logSecurityRejection(kind: String, request: HttpServletRequest, ex: Exception) {
        if (!isDevelopmentEnvironment()) return

        val authentication = SecurityContextHolder.getContext().authentication
        val principal = when (val rawPrincipal = authentication?.principal) {
            null -> "-"
            is UserPrincipal -> "UserPrincipal(userId=${rawPrincipal.userId}, email=${rawPrincipal.email})"
            else -> rawPrincipal.toString()
        }
        val authorities = authentication?.authorities
            ?.joinToString(",") { it.authority.orEmpty() }
            ?.takeUnless { it.isBlank() }
            ?: "-"
        val queryString = request.queryString?.let { "?$it" } ?: ""

        logger.warn(
            "Security {} [method={}, path={}{} , remoteAddr={}, authenticated={}, principal={}, authorities={}]: {}",
            kind,
            request.method,
            request.requestURI,
            queryString,
            request.remoteAddr,
            authentication?.isAuthenticated == true,
            principal,
            authorities,
            ex.message,
            ex,
        )
    }
}
