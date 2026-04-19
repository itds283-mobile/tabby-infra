package com.chanakanlabs.tabby.service

import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

@Service
class ConcurrencyGuardService {
    private val perKeySemaphores = ConcurrentHashMap<String, Semaphore>()
    private val globalSemaphores = ConcurrentHashMap<String, Semaphore>()

    fun <T> withPerKeyPermitOrNull(key: String, maxPermits: Int, block: () -> T): T? {
        val semaphore = perKeySemaphores.computeIfAbsent(key) {
            Semaphore(maxPermits, true)
        }

        if (!semaphore.tryAcquire()) {
            return null
        }

        return try {
            block()
        } finally {
            semaphore.release()
        }
    }

    fun <T> withGlobalPermitOrNull(name: String, maxPermits: Int, block: () -> T): T? {
        val semaphore = globalSemaphores.computeIfAbsent(name) {
            Semaphore(maxPermits, true)
        }

        if (!semaphore.tryAcquire()) {
            return null
        }

        return try {
            block()
        } finally {
            semaphore.release()
        }
    }
}
