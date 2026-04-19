package com.chanakanlabs.tabby.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ConcurrencyGuardServiceTest {

    @Test
    fun `withPerKeyPermitOrNull returns null when permits are saturated`() {
        val guard = ConcurrencyGuardService()
        val pool = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)

        try {
            val first = pool.submit<String?> {
                guard.withPerKeyPermitOrNull("split:user-1", maxPermits = 1) {
                    entered.countDown()
                    release.await(2, TimeUnit.SECONDS)
                    "first"
                }
            }

            entered.await(1, TimeUnit.SECONDS)

            val second = pool.submit<String?> {
                guard.withPerKeyPermitOrNull("split:user-1", maxPermits = 1) {
                    "second"
                }
            }

            assertNull(second.get(1, TimeUnit.SECONDS))

            release.countDown()
            assertEquals("first", first.get(2, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `withGlobalPermitOrNull returns null when permits are saturated`() {
        val guard = ConcurrencyGuardService()
        val pool = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)

        try {
            val first = pool.submit<String?> {
                guard.withGlobalPermitOrNull("rdcw.verify", maxPermits = 1) {
                    entered.countDown()
                    release.await(2, TimeUnit.SECONDS)
                    "first"
                }
            }

            entered.await(1, TimeUnit.SECONDS)

            val second = pool.submit<String?> {
                guard.withGlobalPermitOrNull("rdcw.verify", maxPermits = 1) {
                    "second"
                }
            }

            assertNull(second.get(1, TimeUnit.SECONDS))

            release.countDown()
            assertEquals("first", first.get(2, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }
    }
}