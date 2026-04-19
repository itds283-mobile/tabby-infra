package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.*
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.*
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestTemplate
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.util.Base64

@Service
class SlipVerificationService(
    private val objectMapper: ObjectMapper,
    private val concurrencyGuardService: ConcurrencyGuardService,
    @Value("\${rdcw.client-id}") private val clientId: String,
    @Value("\${rdcw.client-secret}") private val clientSecret: String,
    @Value("\${rdcw.base-url:https://suba.rdcw.co.th/v2}") private val baseUrl: String,
    @Value("\${tabby.rate-limit.rdcw.max-concurrent:4}") private val rdcwMaxConcurrent: Int,
) {
    private val logger = LoggerFactory.getLogger(SlipVerificationService::class.java)
    private val restTemplate = RestTemplate()

    fun verifySlip(file: MultipartFile): SlipVerificationResponse {
        return concurrencyGuardService.withGlobalPermitOrNull("rdcw.verify", rdcwMaxConcurrent) {
            logger.info("Verifying slip via RDCW API — file size: {} bytes, type: {}", file.size, file.contentType)

            try {
                val headers = HttpHeaders().apply {
                    val credentials = Base64.getEncoder().encodeToString("$clientId:$clientSecret".toByteArray())
                    set(HttpHeaders.AUTHORIZATION, "Basic $credentials")
                    contentType = MediaType.parseMediaType(file.contentType ?: "image/jpeg")
                }

                val request = HttpEntity(file.bytes, headers)

                val response = restTemplate.exchange(
                    "$baseUrl/inquiry",
                    HttpMethod.POST,
                    request,
                    String::class.java,
                )

                val responseBody = response.body
                if (responseBody.isNullOrBlank()) {
                    logger.warn("RDCW API returned empty response")
                    return@withGlobalPermitOrNull SlipVerificationResponse(
                        success = false,
                        message = "Slip verification returned no data",
                    )
                }

                val json = objectMapper.readTree(responseBody)

                // Check if this is an error response (errors have a "code" field)
                if (json.has("code")) {
                    val code = json.get("code")?.asInt()
                    val message = json.get("message")?.asText() ?: "Unknown error"
                    logger.warn("RDCW API error — code: {}, message: {}", code, message)
                    return@withGlobalPermitOrNull SlipVerificationResponse(
                        success = false,
                        message = "Slip could not be verified.",
                    )
                }

                // Parse successful response
                val data = parseVerificationData(json)

                logger.info("Slip verified successfully — transRef: {}", data.transRef)
                return@withGlobalPermitOrNull SlipVerificationResponse(
                    success = true,
                    message = "Slip verified successfully",
                    data = data,
                )

            } catch (e: org.springframework.web.client.HttpClientErrorException) {
                val errorBody = e.responseBodyAsString
                logger.error("RDCW HTTP Error {}: {}", e.statusCode, errorBody, e)

                return@withGlobalPermitOrNull SlipVerificationResponse(
                    success = false,
                    message = "Slip could not be verified.",
                )
            } catch (e: Exception) {
                logger.error("Slip verification failed unexpectedly", e)
                return@withGlobalPermitOrNull SlipVerificationResponse(
                    success = false,
                    message = "Slip verification is currently unavailable. Please try again.",
                )
            }
        } ?: throw ResponseStatusException(
            HttpStatus.TOO_MANY_REQUESTS,
            "Slip verification is busy. Please try again shortly.",
        )
    }

    private fun parseVerificationData(json: JsonNode): SlipVerificationData {
        val data = json.get("data") ?: json

        return SlipVerificationData(
            sendingBank = data.textOrNull("sendingBank"),
            receivingBank = data.textOrNull("receivingBank"),
            transRef = data.textOrNull("transRef"),
            date = data.textOrNull("date"),
            amount = data.decimalOrNull("amount"),
            sender = data.get("sender")?.let { parsePartyInfo(it) },
            receiver = data.get("receiver")?.let { parsePartyInfo(it) },
        )
    }

    private fun parsePartyInfo(node: JsonNode): SlipPartyInfo {
        return SlipPartyInfo(
            displayName = node.textOrNull("displayName"),
            name = node.textOrNull("name"),
            proxy = node.get("proxy")?.let {
                SlipProxyInfo(
                    type = it.textOrNull("type"),
                    value = it.textOrNull("value"),
                )
            },
            account = node.get("account")?.let {
                SlipAccountInfo(
                    type = it.textOrNull("type"),
                    value = it.textOrNull("value"),
                )
            },
        )
    }

    private fun JsonNode.textOrNull(field: String): String? {
        return this.get(field)?.takeIf { !it.isNull }?.asText()
    }

    private fun JsonNode.decimalOrNull(field: String): BigDecimal? {
        val node = this.get(field) ?: return null
        if (node.isNull) return null
        return try { BigDecimal(node.asText()) } catch (_: Exception) { null }
    }
}