package com.chanakanlabs.tabby.security

import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.UserRepository
import org.springframework.core.MethodParameter
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class CurrentUser(val property: String = "")

@Component
class CurrentUserArgumentResolver(
    private val userRepository: UserRepository,
) : HandlerMethodArgumentResolver {

    override fun supportsParameter(parameter: MethodParameter): Boolean {
        return parameter.hasParameterAnnotation(CurrentUser::class.java)
    }

    override fun resolveArgument(
        parameter: MethodParameter,
        mavContainer: ModelAndViewContainer?,
        webRequest: NativeWebRequest,
        binderFactory: WebDataBinderFactory?
    ): Any? {
        val authentication = SecurityContextHolder.getContext().authentication

        if (authentication == null || !authentication.isAuthenticated || authentication.principal !is UserPrincipal) {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.")
        }

        val principal = authentication.principal as UserPrincipal
        val userUuid = runCatching { UUID.fromString(principal.userId) }
            .getOrElse { throw UnauthorizedException("User session is no longer valid.") }

        if (!userRepository.existsById(userUuid)) {
            throw UnauthorizedException("User session is no longer valid.")
        }

        val annotation = parameter.getParameterAnnotation(CurrentUser::class.java)

        return when (annotation?.property) {
            "userId" -> principal.userId
            "email" -> principal.email
            else -> principal
        }
    }
}
