package com.chanakanlabs.tabby.security

import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

@Service
class RateLimitPolicyService {
    private val limiter = InMemoryRateLimiter()

    fun checkRequest(policyKey: String, strategy: RateLimitStrategy, clientKey: String): RateLimitDecision {
        val scopedKey = "$policyKey:$clientKey"

        return when (strategy) {
            RateLimitStrategy.SLIDING_WINDOW -> limiter.allowSlidingWindow(
                key = scopedKey,
                limit = policyFor(policyKey).limit,
                window = policyFor(policyKey).window,
            )

            RateLimitStrategy.FIXED_WINDOW -> limiter.allowFixedWindow(
                key = scopedKey,
                limit = policyFor(policyKey).limit,
                window = policyFor(policyKey).window,
            )

            RateLimitStrategy.TOKEN_BUCKET -> {
                val policy = policyFor(policyKey)
                limiter.allowTokenBucket(
                    key = scopedKey,
                    capacity = policy.limit,
                    refillTokens = policy.refillTokens,
                    refillPeriod = policy.window,
                )
            }
        }
    }

    private fun policyFor(policyKey: String): Policy {
        return when (policyKey) {
            // Sync
            "sync.pull" -> Policy(limit = 60, window = Duration.ofMinutes(1), refillTokens = 60)
            "sync.push" -> Policy(limit = 30, window = Duration.ofMinutes(1), refillTokens = 30)

            // Expensive authenticated operations
            "tabs.split" -> Policy(limit = 10, window = Duration.ofHours(1), refillTokens = 10)
            "settlements.pay-via-slip" -> Policy(limit = 5, window = Duration.ofHours(1), refillTokens = 5)
            "slip.verify" -> Policy(limit = 5, window = Duration.ofHours(1), refillTokens = 5)
            "receipt.process" -> Policy(limit = 20, window = Duration.ofDays(1), refillTokens = 20)

            // Upload endpoints
            "users.avatar" -> Policy(limit = 10, window = Duration.ofHours(1), refillTokens = 10)
            "tabs.receipt-image" -> Policy(limit = 10, window = Duration.ofHours(1), refillTokens = 10)

            // Public auth anti-farming
            "auth.register" -> Policy(limit = 10, window = Duration.ofHours(1), refillTokens = 10)
            "auth.guest-migrate" -> Policy(limit = 10, window = Duration.ofHours(1), refillTokens = 10)

            // Guest routes
            "guest.receipt.process" -> Policy(limit = 10, window = Duration.ofDays(1), refillTokens = 10)
            "guest.slip.verify" -> Policy(limit = 5, window = Duration.ofHours(1), refillTokens = 5)
            "guest.calculate" -> Policy(limit = 120, window = Duration.ofMinutes(1), refillTokens = 120)

            else -> throw IllegalArgumentException("Unknown policy key: $policyKey")
        }
    }

    private data class Policy(
        val limit: Int,
        val window: Duration,
        val refillTokens: Int,
    )
}

@Service
class AuthFailureThrottleService {
    private val failuresByRemoteKey = ConcurrentHashMap<String, ArrayDeque<Long>>()
    private val maxFailures = 5
    private val window = Duration.ofMinutes(15)

    fun isBlocked(remoteKey: String): RateLimitDecision {
        val nowMillis = Instant.now().toEpochMilli()
        val windowMillis = window.toMillis()
        val queue = failuresByRemoteKey.computeIfAbsent(remoteKey) { ArrayDeque() }

        synchronized(queue) {
            while (queue.isNotEmpty()) {
                val oldest = queue.first()
                if (oldest <= nowMillis - windowMillis) {
                    queue.removeFirst()
                } else {
                    break
                }
            }

            if (queue.size >= maxFailures) {
                val retryAfterMillis = (queue.first() + windowMillis - nowMillis).coerceAtLeast(1)
                val retryAfterSeconds = ((retryAfterMillis + 999) / 1000).coerceAtLeast(1)
                return RateLimitDecision(allowed = false, retryAfterSeconds = retryAfterSeconds)
            }

            return RateLimitDecision(allowed = true, retryAfterSeconds = 0)
        }
    }

    fun recordFailedAttempt(remoteKey: String) {
        val nowMillis = Instant.now().toEpochMilli()
        val queue = failuresByRemoteKey.computeIfAbsent(remoteKey) { ArrayDeque() }
        synchronized(queue) {
            queue.addLast(nowMillis)
        }
    }

    fun reset(remoteKey: String) {
        failuresByRemoteKey.remove(remoteKey)
    }
}
