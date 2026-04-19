package com.chanakanlabs.tabby.exception

import com.chanakanlabs.tabby.security.UserPrincipal
import io.micrometer.tracing.Tracer
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.persistence.EntityExistsException
import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.beans.factory.ObjectProvider
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.dao.CannotAcquireLockException
import org.springframework.dao.PessimisticLockingFailureException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@Schema(description = "Standard error response returned by the API")
data class ErrorResponse(
    @field:Schema(description = "HTTP status code associated with the error", example = "404")
    val statusCode: Int,
    @field:Schema(description = "Human-readable error message shown to the client", example = "Not Found")
    val message: String,
    @field:Schema(description = "Canonical error label", example = "Not Found")
    val error: String,
    @field:Schema(description = "Trace identifier used to correlate logs and backend requests", example = "4bf92f3577b34da6a3ce929d0e0e4736", nullable = true)
    val traceId: String? = null,
    @field:Schema(description = "Unique identifier for this error instance", example = "7d6ef8da-5ad0-4d29-b01f-2f0c39b54812", nullable = true)
    val errorId: String? = null,
)

class NotFoundException(message: String) : RuntimeException(message)
class ConflictException(message: String) : RuntimeException(message)
class UnauthorizedException(message: String) : RuntimeException(message)
class ForbiddenException(message: String? = null) : RuntimeException(message ?: "Forbidden")
class BadRequestException(message: String) : RuntimeException(message)
class StorageException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

@RestControllerAdvice
class GlobalExceptionHandler(
    private val environment: Environment,
    private val tracerProvider: ObjectProvider<Tracer>,
) {

    private data class ErrorReferenceIds(
        val traceId: String?,
        val errorId: String,
    )

    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
    private val productionProfiles = Profiles.of("production", "prod")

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

    private fun currentTraceId(): String? {
        return MDC.get("traceId")?.takeUnless { it.isBlank() }
            ?: tracerProvider.getIfAvailable()?.currentSpan()?.context()?.traceId()?.takeUnless { it.isBlank() }
    }

    private fun shouldExposeReferenceIds(statusCode: Int): Boolean {
        return statusCode >= HttpStatus.INTERNAL_SERVER_ERROR.value()
    }

    private fun errorReferenceIds(): ErrorReferenceIds {
        return ErrorReferenceIds(
            traceId = currentTraceId(),
            errorId = UUID.randomUUID().toString(),
        )
    }

    private fun requestSummary(request: HttpServletRequest): String {
        val queryString = request.queryString?.let { "?$it" } ?: ""
        return "${request.method} ${request.requestURI}$queryString from ${request.remoteAddr}"
    }

    private fun authenticationSummary(): String {
        val authentication = SecurityContextHolder.getContext().authentication ?: return "authentication=null"
        val principal = when (val rawPrincipal = authentication.principal) {
            is UserPrincipal -> "UserPrincipal(userId=${rawPrincipal.userId}, email=${rawPrincipal.email})"
            null -> "-"
            else -> rawPrincipal.toString()
        }
        val authorities = authentication.authorities
            .joinToString(",") { it.authority.orEmpty() }
            .takeUnless { it.isBlank() }
            ?: "-"

        return "authenticated=${authentication.isAuthenticated}, principal=$principal, authorities=$authorities"
    }

    private fun errorResponse(
        statusCode: Int,
        genericMessage: String,
        detailedMessage: String?,
        error: String,
        referenceIds: ErrorReferenceIds,
    ): ErrorResponse {
        val exposeReferenceIds = shouldExposeReferenceIds(statusCode)
        return ErrorResponse(
            statusCode = statusCode,
            message = clientMessage(genericMessage, detailedMessage),
            error = error,
            traceId = if (exposeReferenceIds) referenceIds.traceId else null,
            errorId = if (exposeReferenceIds) referenceIds.errorId else null,
        )
    }

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(404, "Not Found", ex.message, "Not Found", referenceIds)
        logger.warn("Not found [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", ex.message)
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(response)
    }

    @ExceptionHandler(ConflictException::class)
    fun handleConflict(ex: ConflictException): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(409, "Conflict", ex.message, "Conflict", referenceIds)
        logger.warn("Conflict [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", ex.message)
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(response)
    }

    @ExceptionHandler(
        ObjectOptimisticLockingFailureException::class,
        PessimisticLockingFailureException::class,
        CannotAcquireLockException::class,
        EntityExistsException::class,
    )
    fun handleConcurrentUpdate(ex: Exception): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(
            409,
            "Data changed concurrently. Please retry.",
            ex.message,
            "Conflict",
            referenceIds,
        )
        logger.warn(
            "Concurrent update conflict [errorId={}, traceId={}]: {}",
            referenceIds.errorId,
            referenceIds.traceId ?: "-",
            ex.message,
        )
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(response)
    }

    @ExceptionHandler(UnauthorizedException::class, AuthenticationException::class)
    fun handleUnauthorized(ex: Exception): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(401, "Unauthorized", ex.message, "Unauthorized", referenceIds)
        logger.warn("Unauthorized [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", ex.message)
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(response)
    }
    
    @ExceptionHandler(ForbiddenException::class, AccessDeniedException::class)
    fun handleForbidden(ex: Exception, request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(403, "Forbidden", ex.message, "Forbidden", referenceIds)
        if (isDevelopmentEnvironment()) {
            logger.warn(
                "Forbidden [errorId={}, traceId={}, request={}, {}]: {}",
                referenceIds.errorId,
                referenceIds.traceId ?: "-",
                requestSummary(request),
                authenticationSummary(),
                ex.message,
                ex,
            )
        } else {
            logger.warn("Forbidden [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", ex.message)
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(response)
    }

    @ExceptionHandler(StorageException::class)
    fun handleStorage(ex: StorageException): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(502, "Bad Gateway", ex.message, "Bad Gateway", referenceIds)
        logger.error(
            "Storage failure [errorId={}, traceId={}]",
            referenceIds.errorId,
            referenceIds.traceId ?: "-",
            ex,
        )
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
            .body(response)
    }

    @ExceptionHandler(ResponseStatusException::class)
    fun handleResponseStatus(ex: ResponseStatusException): ResponseEntity<ErrorResponse> {
        val status = HttpStatus.valueOf(ex.statusCode.value())
        val referenceIds = errorReferenceIds()
        val response = errorResponse(
            status.value(),
            status.reasonPhrase,
            ex.reason ?: ex.message,
            status.reasonPhrase,
            referenceIds,
        )
        val detailedMessage = ex.reason ?: ex.message

        logger.warn(
            "Response status exception [errorId={}, traceId={}]: {}",
            referenceIds.errorId,
            referenceIds.traceId ?: "-",
            detailedMessage,
        )

        return ResponseEntity.status(status)
            .body(response)
    }

    @ExceptionHandler(BadRequestException::class)
    fun handleBadRequest(ex: BadRequestException): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(400, "Bad Request", ex.message, "Bad Request", referenceIds)
        logger.warn("Bad request [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", ex.message)
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(response)
    }

    @ExceptionHandler(NumberFormatException::class)
    fun handleNumberFormat(ex: NumberFormatException): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(400, "Invalid numeric value in request", ex.message, "Bad Request", referenceIds)
        logger.warn(
            "Invalid numeric input [errorId={}, traceId={}]: {}",
            referenceIds.errorId,
            referenceIds.traceId ?: "-",
            ex.message,
        )
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(response)
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> {
        val messages = ex.bindingResult.fieldErrors.map { fieldError ->
            "${fieldError.field} ${fieldError.defaultMessage ?: "is invalid"}"
        }
        val referenceIds = errorReferenceIds()
        val response = errorResponse(400, "Validation failed", messages.joinToString("; "), "Bad Request", referenceIds)
        logger.warn("Validation failed [errorId={}, traceId={}]: {}", referenceIds.errorId, referenceIds.traceId ?: "-", messages)
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(response)
    }
    
    @ExceptionHandler(Exception::class)
    fun handleGeneric(ex: Exception): ResponseEntity<ErrorResponse> {
        val referenceIds = errorReferenceIds()
        val response = errorResponse(500, "Internal server error", ex.message, "Internal Server Error", referenceIds)
        logger.error(
            "Unhandled exception occurred [errorId={}, traceId={}]",
            referenceIds.errorId,
            referenceIds.traceId ?: "-",
            ex,
        )
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(response)
    }
}
