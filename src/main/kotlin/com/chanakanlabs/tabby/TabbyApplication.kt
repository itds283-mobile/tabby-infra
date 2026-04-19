package com.chanakanlabs.tabby

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.amqp.rabbit.annotation.EnableRabbit
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
@EnableRabbit
class TabbyApplication

fun main(args: Array<String>) {
	runApplication<TabbyApplication>(*args)
}
