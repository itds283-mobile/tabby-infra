package com.chanakanlabs.tabby.security

import java.time.Duration
import java.time.Instant
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

enum class RateLimitStrategy {
    SLIDING_WINDOW,
    FIXED_WINDOW,
    TOKEN_BUCKET,
}

data class RateLimitDecision(
    val allowed: Boolean,
    val retryAfterSeconds: Long,
)

class InMemoryRateLimiter {
    private val slidingWindowStates = ConcurrentHashMap<String, SlidingWindowState>()
    private val fixedWindowStates = ConcurrentHashMap<String, FixedWindowState>()
    private val tokenBucketStates = ConcurrentHashMap<String, TokenBucketState>()

    fun allowSlidingWindow(key: String, limit: Int, window: Duration): RateLimitDecision {
        val nowMillis = Instant.now().toEpochMilli()
        val windowMillis = window.toMillis()
        val state = slidingWindowStates.computeIfAbsent(key) { SlidingWindowState() }

        synchronized(state) {
            while (state.requestTimestamps.isNotEmpty()) {
                val oldest = state.requestTimestamps.first()
                if (oldest <= nowMillis - windowMillis) {
                    state.requestTimestamps.removeFirst()
                } else {
                    break
                }
            }

            if (state.requestTimestamps.size >= limit) {
                val oldest = state.requestTimestamps.first()
                val retryAfterMillis = (oldest + windowMillis - nowMillis).coerceAtLeast(1)
                return RateLimitDecision(
                    allowed = false,
                    retryAfterSeconds = millisToRetryAfterSeconds(retryAfterMillis),
                )
            }

            state.requestTimestamps.addLast(nowMillis)
            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
    }

    fun allowFixedWindow(key: String, limit: Int, window: Duration): RateLimitDecision {
        val nowMillis = Instant.now().toEpochMilli()
        val windowMillis = window.toMillis()
        val state = fixedWindowStates.computeIfAbsent(key) { FixedWindowState(0, nowMillis) }

        synchronized(state) {
            val elapsed = nowMillis - state.windowStartMillis
            if (elapsed >= windowMillis) {
                state.windowStartMillis = nowMillis
                state.count = 0
            }

            if (state.count >= limit) {
                val retryAfterMillis = (windowMillis - (nowMillis - state.windowStartMillis)).coerceAtLeast(1)
                return RateLimitDecision(
                    allowed = false,
                    retryAfterSeconds = millisToRetryAfterSeconds(retryAfterMillis),
                )
            }

            state.count += 1
            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
    }

    fun allowTokenBucket(
        key: String,
        capacity: Int,
        refillTokens: Int,
        refillPeriod: Duration,
        requestedTokens: Int = 1,
    ): RateLimitDecision {
        val nowMillis = Instant.now().toEpochMilli()
        val periodMillis = refillPeriod.toMillis().coerceAtLeast(1)
        val state = tokenBucketStates.computeIfAbsent(key) {
            TokenBucketState(capacity.toDouble(), nowMillis)
        }

        synchronized(state) {
            val elapsedMillis = (nowMillis - state.lastRefillAtMillis).coerceAtLeast(0)
            val refillRate = refillTokens.toDouble() / periodMillis.toDouble()
            val replenishedTokens = elapsedMillis * refillRate
            state.tokens = (state.tokens + replenishedTokens).coerceAtMost(capacity.toDouble())
            state.lastRefillAtMillis = nowMillis

            if (state.tokens < requestedTokens.toDouble()) {
                val missingTokens = requestedTokens.toDouble() - state.tokens
                val millisUntilNextToken = (missingTokens / refillRate).toLong().coerceAtLeast(1)
                return RateLimitDecision(
                    allowed = false,
                    retryAfterSeconds = millisToRetryAfterSeconds(millisUntilNextToken),
                )
            }

            state.tokens -= requestedTokens.toDouble()
            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
    }

    private fun millisToRetryAfterSeconds(millis: Long): Long {
        return ((millis + 999) / 1000).coerceAtLeast(1)
    }

    private class SlidingWindowState {
        val requestTimestamps: ArrayDeque<Long> = ArrayDeque()
    }

    private data class FixedWindowState(
        var count: Int,
        var windowStartMillis: Long,
    )

    private data class TokenBucketState(
        var tokens: Double,
        var lastRefillAtMillis: Long,
    )
}
