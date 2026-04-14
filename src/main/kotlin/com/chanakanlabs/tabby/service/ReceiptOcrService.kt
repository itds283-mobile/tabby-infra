package com.chanakanlabs.tabby.service

import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.chanakanlabs.tabby.dto.ReceiptDataDto
import com.chanakanlabs.tabby.dto.ReceiptProcessResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.RestTemplate
import org.springframework.web.client.postForEntity
import org.springframework.web.multipart.MultipartFile

@Service
class ReceiptOcrService(
    @Value("\${opentyphoon.api-key}") private val apiKey: String,
    @Value("\${opentyphoon.base-url}") private val baseUrl: String
) {
    private val logger = LoggerFactory.getLogger(ReceiptOcrService::class.java)
    private val restTemplate = RestTemplate()
    private val objectMapper = ObjectMapper()

    fun processReceipt(file: MultipartFile): ReceiptProcessResponse {
        logger.info("Receipt OCR processing requested using OpenTyphoon API")

        // Step 1: Request text extraction via OCR model
        val extractedText = performOcr(file)
        
        if (extractedText.isNullOrBlank()) {
            logger.warn("Extracted text was null or blank")
            throw org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, 
                "Failed to extract text from the receipt image."
            )
        }

        logger.debug("Successfully extracted OCR text: \n$extractedText")

        // Step 2: Format the text properly relying on an LLM
        val formattedData = formatReceiptData(extractedText)

        return ReceiptProcessResponse(
            success = true,
            message = "Receipt processed successfully.",
            data = formattedData
        )
    }

    private fun performOcr(file: MultipartFile): String? {
        val resolvedBaseUrl = if (!baseUrl.startsWith("http")) "https://$baseUrl" else baseUrl
        val url = "$resolvedBaseUrl/ocr"
        logger.info("Performing OCR to URL: {}", url)
        
        val headers = HttpHeaders()
        headers.contentType = MediaType.MULTIPART_FORM_DATA
        headers.setBearerAuth(apiKey)

        val fileResource = object : ByteArrayResource(file.bytes) {
            override fun getFilename(): String {
                return file.originalFilename ?: "receipt.jpg"
            }
        }

        val body: MultiValueMap<String, Any> = LinkedMultiValueMap()
        body.add("file", fileResource)
        body.add("model", "typhoon-ocr")
        body.add("task_type", "default")
        body.add("max_tokens", "16384")
        body.add("temperature", "0.1")
        body.add("top_p", "0.6")
        body.add("repetition_penalty", "1.2")

        val requestEntity = HttpEntity(body, headers)
        val response = restTemplate.postForEntity(url, requestEntity, String::class.java)

        if (response.statusCode == HttpStatus.OK && response.body != null) {
            val rootNode = objectMapper.readTree(response.body)
            val resultsNode = rootNode.path("results")

            if (resultsNode.isArray) {
                val extractedTexts = mutableListOf<String>()
                for (pageResult in resultsNode) {
                    if (pageResult.path("success").asBoolean()) {
                        val messageNode = pageResult.path("message")
                        val choicesNode = messageNode.path("choices")
                        
                        if (choicesNode.isArray && !choicesNode.isEmpty) {
                            var contentString = choicesNode.get(0).path("message").path("content").asText()
                            
                            // Check if the output string is structured JSON from the model
                            try {
                                val parsedContent = objectMapper.readTree(contentString)
                                if (parsedContent.has("natural_text")) {
                                    contentString = parsedContent.get("natural_text").asText()
                                }
                            } catch (e: Exception) {
                                // Content isn't JSON, leave it as plain string
                            }
                            
                            extractedTexts.add(contentString)
                        }
                    } else {
                        logger.error("OCR page failed: ${pageResult.path("error").asText()}")
                    }
                }
                return extractedTexts.joinToString("\n")
            }
        }
        
        return null
    }

    private fun formatReceiptData(extractedText: String): ReceiptDataDto {
        val resolvedBaseUrl = if (!baseUrl.startsWith("http")) "https://$baseUrl" else baseUrl
        val url = "$resolvedBaseUrl/chat/completions"
        logger.info("Performing Receipt Format to URL: {}", url)

        val headers = HttpHeaders()
        headers.contentType = MediaType.APPLICATION_JSON
        headers.setBearerAuth(apiKey)

        val systemPrompt = """
            You are a JSON parsing assistant. Extract receipt details from the provided Thai/English text. 
            Return ONLY a valid JSON object. Do not include markdown code blocks. 
            The required format is:
            {
                "merchantName": "String",
                "date": "YYYY-MM-DD",
                "items": [
                    { "name": "String", "price": 0.0, "quantity": 1 }
                ],
                "totalBill": 0.0
            }
        """.trimIndent()

        val requestBody = TyphoonChatRequest(
            model = "typhoon-v2.1-12b-instruct",
            messages = listOf(
                TyphoonMessage("system", systemPrompt),
                TyphoonMessage("user", "Here is the raw extracted text:\n\n$extractedText")
            ),
            temperature = 0.1,
            maxTokens = 4096
        )

        val requestEntity = HttpEntity(requestBody, headers)
        val response = restTemplate.postForEntity<String>(url, requestEntity)

        if (response.statusCode == HttpStatus.OK && response.body != null) {
            val rootNode = objectMapper.readTree(response.body)
            var generatedJsonString = rootNode.path("choices").get(0).path("message").path("content").asText().trim()
            
            // Clean up any accidental markdown blocks that the LLM may drop
            if (generatedJsonString.startsWith("```json", ignoreCase = true)) {
                generatedJsonString = generatedJsonString.substringAfter("```json").substringAfter("```JSON")
            }
            if (generatedJsonString.startsWith("```")) {
                generatedJsonString = generatedJsonString.substringAfter("```")
            }
            if (generatedJsonString.endsWith("```")) {
                generatedJsonString = generatedJsonString.substringBeforeLast("```")
            }

            return objectMapper.readValue(generatedJsonString.trim(), ReceiptDataDto::class.java)
        }

        throw RuntimeException("Failed to format receipt data, HTTP ${response.statusCode}")
    }
}

private data class TyphoonChatRequest(
    val model: String,
    val messages: List<TyphoonMessage>,
    val temperature: Double,
    @JsonProperty("max_tokens") val maxTokens: Int,
)

private data class TyphoonMessage(
    val role: String,
    val content: String,
)