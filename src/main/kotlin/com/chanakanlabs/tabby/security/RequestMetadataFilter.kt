package com.chanakanlabs.tabby.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class RequestMetadataFilter : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val previousTraceId = MDC.get(TRACE_ID_KEY)
        val previousAppVersion = MDC.get(APP_VERSION_KEY)
        val previousClientOs = MDC.get(CLIENT_OS_KEY)

        val incomingTraceId = extractTraceId(request.getHeader(TRACEPARENT_HEADER))
        val appVersion = request.getHeader(APP_VERSION_HEADER).normalizedHeaderValue()
        val clientOs = request.getHeader(CLIENT_OS_HEADER).normalizedHeaderValue()

        if (previousTraceId.isNullOrBlank() && incomingTraceId != null) {
            MDC.put(TRACE_ID_KEY, incomingTraceId)
        }
        MDC.put(APP_VERSION_KEY, appVersion)
        MDC.put(CLIENT_OS_KEY, clientOs)

        try {
            filterChain.doFilter(request, response)
        } finally {
            restoreMdcValue(TRACE_ID_KEY, previousTraceId)
            restoreMdcValue(APP_VERSION_KEY, previousAppVersion)
            restoreMdcValue(CLIENT_OS_KEY, previousClientOs)
        }
    }

    private fun String?.normalizedHeaderValue(): String {
        return this?.trim().takeUnless { it.isNullOrBlank() } ?: "unknown"
    }

    private fun extractTraceId(traceparent: String?): String? {
        val value = traceparent?.trim().orEmpty()
        if (value.isEmpty()) {
            return null
        }

        val parts = value.split('-', limit = 4)
        if (parts.size != 4) {
            return null
        }

        val traceId = parts[1].lowercase()
        if (!TRACE_ID_REGEX.matches(traceId) || traceId.all { it == '0' }) {
            return null
        }

        return traceId
    }

    private fun restoreMdcValue(key: String, previousValue: String?) {
        if (previousValue == null) {
            MDC.remove(key)
        } else {
            MDC.put(key, previousValue)
        }
    }

    companion object {
        private const val TRACEPARENT_HEADER = "traceparent"
        private const val APP_VERSION_HEADER = "X-App-Version"
        private const val CLIENT_OS_HEADER = "X-Client-OS"
        private const val TRACE_ID_KEY = "traceId"
        private const val APP_VERSION_KEY = "appVersion"
        private const val CLIENT_OS_KEY = "clientOs"
        private val TRACE_ID_REGEX = Regex("^[0-9a-f]{32}$")
    }
}