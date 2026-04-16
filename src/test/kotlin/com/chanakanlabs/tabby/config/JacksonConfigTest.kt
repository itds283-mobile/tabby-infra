package com.chanakanlabs.tabby.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig
import tools.jackson.databind.ObjectMapper

import com.chanakanlabs.tabby.dto.ReceiptDataDto

@SpringJUnitConfig
@ContextConfiguration(classes = [JacksonConfig::class])
class JacksonConfigTest {

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Test
    fun `object mapper deserializes receipt dto with kotlin defaults`() {
        val json = """
            {
              "merchantName": "Suki Teenoi",
              "date": "2026-03-09",
              "items": [
                {
                  "name": "Pad Thai",
                  "price": 120.50
                }
              ],
              "totalBill": 450.00
            }
        """.trimIndent()

        val receiptData = objectMapper.readValue(json, ReceiptDataDto::class.java)

        assertEquals("Suki Teenoi", receiptData.merchantName)
        assertEquals("2026-03-09", receiptData.date)
        assertEquals(1, receiptData.items.size)
        assertEquals("Pad Thai", receiptData.items[0].name)
        assertEquals(1, receiptData.items[0].quantity)
        assertEquals("120.50", receiptData.items[0].price.toPlainString())
        assertEquals("450.00", receiptData.totalBill.toPlainString())
    }
}