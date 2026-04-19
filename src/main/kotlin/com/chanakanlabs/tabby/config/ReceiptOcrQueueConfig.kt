package com.chanakanlabs.tabby.config

import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.DirectExchange
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.QueueBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ReceiptOcrQueueConfig {
    companion object {
        const val QUEUE_NAME = "receipt.ocr.jobs"
        const val EXCHANGE_NAME = "receipt.ocr.exchange"
        const val ROUTING_KEY = "receipt.ocr.process"
    }

    @Bean
    fun receiptOcrQueue(): Queue {
        return QueueBuilder.durable(QUEUE_NAME).build()
    }

    @Bean
    fun receiptOcrExchange(): DirectExchange {
        return DirectExchange(EXCHANGE_NAME)
    }

    @Bean
    fun receiptOcrBinding(
        receiptOcrQueue: Queue,
        receiptOcrExchange: DirectExchange,
    ): Binding {
        return BindingBuilder.bind(receiptOcrQueue)
            .to(receiptOcrExchange)
            .with(ROUTING_KEY)
    }
}