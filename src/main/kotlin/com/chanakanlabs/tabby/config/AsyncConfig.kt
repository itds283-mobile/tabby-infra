package com.chanakanlabs.tabby.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.security.task.DelegatingSecurityContextAsyncTaskExecutor
import java.util.concurrent.Executor

@Configuration
class AsyncConfig {
    @Bean(name = ["imageProcessingExecutor"])
    fun imageProcessingExecutor(): Executor {
        val executor = ThreadPoolTaskExecutor()
        executor.corePoolSize = 2
        executor.maxPoolSize = 4
        executor.queueCapacity = 16
        executor.setThreadNamePrefix("image-processing-")
        executor.initialize()
        // Propagate Spring Security context to the async thread
        return DelegatingSecurityContextAsyncTaskExecutor(executor)
    }
}