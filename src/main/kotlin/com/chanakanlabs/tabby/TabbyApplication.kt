package com.chanakanlabs.tabby

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class TabbyApplication

fun main(args: Array<String>) {
	runApplication<TabbyApplication>(*args)
}
