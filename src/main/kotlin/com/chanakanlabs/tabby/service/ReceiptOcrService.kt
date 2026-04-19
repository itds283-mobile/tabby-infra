package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.ReceiptDataDto
import com.chanakanlabs.tabby.dto.ReceiptProcessResponse
import com.chanakanlabs.tabby.config.OpenTyphoonProperties
import org.slf4j.LoggerFactory
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.util.MultiValueMap
import org.springframework.web.client.RestTemplate
import org.springframework.web.client.HttpStatusCodeException
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.postForEntity
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal

@Service
class ReceiptOcrService(
    private val openTyphoonProperties: OpenTyphoonProperties,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(ReceiptOcrService::class.java)
    private val restTemplate = RestTemplate()
    private val receiptImagePreprocessor = ReceiptImagePreprocessor()

    fun processReceipt(file: MultipartFile): ReceiptProcessResponse {
        val originalFilename = file.originalFilename?.takeIf { it.isNotBlank() } ?: "receipt.jpg"
        return processReceipt(
            imageBytes = file.bytes,
            originalFilename = originalFilename,
        )
    }

    fun processReceipt(
        imageBytes: ByteArray,
        originalFilename: String,
        onProgress: ((String) -> Unit)? = null,
    ): ReceiptProcessResponse {
        logger.info("Receipt OCR processing requested using OpenTyphoon API")

        onProgress?.invoke("Performing OCR.")
        val extractedText = performOcr(imageBytes, originalFilename)
        
        if (extractedText.isNullOrBlank()) {
            logger.warn("Extracted text was null or blank")
            throw org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, 
                "Failed to extract text from the receipt image."
            )
        }

        logger.debug("Successfully extracted OCR text: \n{}", extractedText)

        onProgress?.invoke("Formatting receipt data.")
        val formattedData = formatReceiptData(extractedText)

        return ReceiptProcessResponse(
            success = true,
            message = "Receipt processed successfully.",
            data = formattedData
        )
    }

    private fun performOcr(imageBytes: ByteArray, originalFilename: String): String? {
        val candidates = receiptImagePreprocessor.prepareCandidates(imageBytes, originalFilename)
        var lastExtractedText: String? = null

        candidates.forEachIndexed { index, candidate ->
            logger.info(
                "Performing OCR attempt {} using {} receipt image variant",
                index + 1,
                candidate.description,
            )

            val extractedText = performOcr(candidate)
            if (!extractedText.isNullOrBlank()) {
                lastExtractedText = extractedText
                if (looksLikeUsefulReceiptText(extractedText)) {
                    return extractedText
                }
            }
        }

        return lastExtractedText
    }

    private fun performOcr(candidate: ReceiptImageCandidate): String? {
        val baseUrl = openTyphoonProperties.baseUrl
        val resolvedBaseUrl = if (!baseUrl.startsWith("http")) "https://$baseUrl" else baseUrl
        val url = "$resolvedBaseUrl/ocr"
        logger.info("Performing OCR to URL: {}", url)

        val headers = HttpHeaders()
        headers.contentType = MediaType.MULTIPART_FORM_DATA
        headers.setBearerAuth(openTyphoonProperties.apiKey)

        val fileResource = object : ByteArrayResource(candidate.bytes) {
            override fun getFilename(): String {
                return candidate.filename
            }
        }

        val filePartHeaders = HttpHeaders()
        filePartHeaders.contentType = MediaType.parseMediaType(candidate.contentType)
        filePartHeaders.contentDisposition = ContentDisposition.formData()
            .name("file")
            .filename(candidate.filename)
            .build()

        val body: MultiValueMap<String, Any> = LinkedMultiValueMap()
        body.add("file", HttpEntity(fileResource, filePartHeaders))
        body.add("model", "typhoon-ocr")
        body.add("task_type", "default")
        body.add("max_tokens", "16384")
        body.add("temperature", "0.1")
        body.add("top_p", "0.6")
        body.add("repetition_penalty", "1.2")

        val requestEntity = HttpEntity(body, headers)
        val response = postForEntityWithLogging(
            url = url,
            requestEntity = requestEntity,
            phase = "OCR",
        )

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
                            var contentString = choicesNode.get(0).path("message").path("content").asString()

                            // Check if the output string is structured JSON from the model
                            try {
                                val parsedContent = objectMapper.readTree(contentString)
                                if (parsedContent.has("natural_text")) {
                                    contentString = parsedContent.get("natural_text").asString()
                                }
                            } catch (e: Exception) {
                                // Content isn't JSON, leave it as plain string
                            }

                            extractedTexts.add(contentString)
                        }
                    } else {
                        logger.error("OCR page failed: {}", pageResult.path("error").asString())
                    }
                }
                return extractedTexts.joinToString("\n")
            }
        }

        return null
    }

    private fun looksLikeUsefulReceiptText(text: String): Boolean {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.length >= 24) {
            return true
        }

        val alphanumericCount = normalized.count { it.isLetterOrDigit() }
        val lineCount = text.lineSequence().count { it.isNotBlank() }

        return alphanumericCount >= 12 || (lineCount >= 2 && normalized.length >= 12)
    }

    private fun formatReceiptData(extractedText: String): ReceiptDataDto {
        val baseUrl = openTyphoonProperties.baseUrl
        val resolvedBaseUrl = if (!baseUrl.startsWith("http")) "https://$baseUrl" else baseUrl
        val url = "$resolvedBaseUrl/chat/completions"
        logger.info("Performing Receipt Format to URL: {}", url)

        val headers = HttpHeaders()
        headers.contentType = MediaType.APPLICATION_JSON
        headers.setBearerAuth(openTyphoonProperties.apiKey)

        val systemPrompt = """
            You are a JSON parsing assistant. Extract receipt details from the provided Thai/English text. 
            Return ONLY a valid JSON object. Do not include markdown code blocks. 
            The required format is:
            {
                "merchantName": "String",
                "date": "YYYY-MM-DD",
                "items": [
                    { "name": "String", "price": 0.0, "discountAmount": 0.0, "quantity": 1 }
                ],
                "taxAmount": 0.0,
                "vatInclusive": true,
                "serviceChargeAmount": 0.0,
                "discountAmount": 0.0,
                "totalBill": 0.0
            }
            Rules:
            - `price` must be the total line price for the item, not the per-unit amount.
            - If an item line has its own discount, set `discountAmount` to the amount deducted from that line and keep `price` as the net line total after discount.
            - `quantity` must be the number of units bought on that line item.
            - Some receipts print the item name and the line total on one row, then put quantity and unit price on the next row. Treat those rows as one item, not two.
            - When this pattern appears, use the first row's amount as the line `price` and the next row's quantity as `quantity`.
            - If the receipt shows a repeated item or a line with multiple units, keep one item entry and increase `quantity` instead of duplicating the item.
            - If the receipt shows both a unit price and a line total, use the line total in `price`.
            - If the receipt only shows a unit price, multiply it by the quantity to produce `price`.
            - Do not split one menu entry into multiple JSON items just because the receipt wrapped it across multiple printed lines.
            - Extract tax/VAT lines into `taxAmount` and service charge lines into `serviceChargeAmount`.
            - Add `vatInclusive: true` when the receipt says `VAT INCLUDED`, `VAT INCLUSIVE`, `INC VAT`, or similar and VAT is already included in the printed prices.
            - Add `vatInclusive: false` when the receipt says `VAT EXCLUDED`, `VAT EXCLUSIVE`, `EX VAT`, or similar and VAT is added on top.
            - Default `vatInclusive` to `true` if the receipt does not make the VAT mode explicit.
            - Extract receipt-wide discounts, coupons, and promo reductions into `discountAmount`.
            - If a discount clearly applies to a specific item, keep it on that item's `discountAmount` instead of the top-level receipt discount.
            - If tax or service charge is printed as a percentage, convert it to the absolute amount in the receipt currency.
            - Keep `totalBill` as the final amount due printed on the receipt.
            - If `vatInclusive` is true, do not add VAT again when deriving `totalBill` from `VATable` or base amounts.
            - `VATable`, `Vatable`, or `taxable base` lines are the pre-VAT base amount, not the final total.
            - If the receipt prints both `VATable` and `VAT`, do not assume `VATable + VAT` is the total unless the receipt explicitly prints that as the total amount due.
            - Prefer the printed `Grand Total`, `Total`, or payment amount as `totalBill`.
            - Ignore subtotal, payment method, and separator lines unless they clearly belong to an item.
            - A discount printed in the subtotal / total block, such as `Special Disc`, `Discount`, `Coupon`, `Promo`, or `Voucher`, is always a receipt-level discount. Do not place it in an item's `discountAmount`, even if there is only one item on the receipt.
            - Never duplicate the same discount in both an item `discountAmount` and the top-level `discountAmount`.

            Example:
            Input layout:
            Fried Rice                120.00
                                    2 x 60.00
            Output:
            {
                "merchantName": "...",
                "date": "YYYY-MM-DD",
                "items": [
                    { "name": "Fried Rice", "price": 120.00, "discountAmount": 0.00, "quantity": 2 }
                ],
                "taxAmount": 0.00,
                "serviceChargeAmount": 0.00,
                "discountAmount": 0.00,
                "totalBill": 120.00
            }
        """.trimIndent()

        val requestBody = TyphoonChatRequest(
            model = "typhoon-v2.5-30b-a3b-instruct",
            messages = listOf(
                TyphoonMessage("system", systemPrompt),
                TyphoonMessage("user", "Here is the raw extracted text:\n\n$extractedText")
            ),
            temperature = 0.1,
            max_tokens = 4096
        )

        val requestEntity = HttpEntity(requestBody, headers)
        val response = postForEntityWithLogging(
            url = url,
            requestEntity = requestEntity,
            phase = "receipt formatting",
        )

        if (response.statusCode == HttpStatus.OK && response.body != null) {
            val rootNode = objectMapper.readTree(response.body)
            var generatedJsonString = rootNode.path("choices").get(0).path("message").path("content").asString().trim()
            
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

            val parsedReceiptData = objectMapper.readValue(generatedJsonString.trim(), ReceiptDataDto::class.java)
            return normalizeReceiptData(extractedText, parsedReceiptData)
        }

        throw RuntimeException("Failed to format receipt data, HTTP ${response.statusCode}")
    }

    private fun postForEntityWithLogging(
        url: String,
        requestEntity: HttpEntity<*>,
        phase: String,
    ): org.springframework.http.ResponseEntity<String> {
        try {
            return restTemplate.postForEntity(url, requestEntity, String::class.java)
        } catch (ex: HttpStatusCodeException) {
            logger.error(
                "Receipt {} request failed with HTTP {} for {}. Response body: {}",
                phase,
                ex.statusCode.value(),
                url,
                ex.responseBodyAsString,
                ex,
            )
            throw ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Receipt $phase failed with upstream HTTP ${ex.statusCode.value()}",
                ex,
            )
        } catch (ex: ResourceAccessException) {
            logger.error(
                "Receipt {} request could not reach {}",
                phase,
                url,
                ex,
            )
            throw ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Receipt $phase could not reach upstream provider",
                ex,
            )
        }
    }

    private fun normalizeReceiptData(
        extractedText: String,
        receiptData: ReceiptDataDto,
    ): ReceiptDataDto {
        var normalizedReceiptData = receiptData

        detectVatInclusive(extractedText)?.let { detectedVatInclusive ->
            if (normalizedReceiptData.vatInclusive != detectedVatInclusive) {
                normalizedReceiptData = normalizedReceiptData.copy(vatInclusive = detectedVatInclusive)
            }
        }

        if (normalizedReceiptData.discountAmount > BigDecimal.ZERO) {
            return normalizedReceiptData
        }

        if (normalizedReceiptData.items.size != 1) {
            return normalizedReceiptData
        }

        val item = normalizedReceiptData.items.first()
        if (item.discountAmount <= BigDecimal.ZERO) {
            return normalizedReceiptData
        }

        if (!looksLikeReceiptLevelDiscount(extractedText)) {
            return normalizedReceiptData
        }

        logger.info(
            "Normalizing subtotal-block discount into receipt-level discount for {}",
            normalizedReceiptData.merchantName,
        )

        return normalizedReceiptData.copy(
            items = normalizedReceiptData.items.map { currentItem ->
                if (currentItem.discountAmount > BigDecimal.ZERO) {
                    currentItem.copy(discountAmount = BigDecimal.ZERO)
                } else {
                    currentItem
                }
            },
            discountAmount = item.discountAmount,
        )
    }

    private fun detectVatInclusive(extractedText: String): Boolean? {
        val normalizedText = extractedText.lowercase().replace(Regex("\\s+"), " ")
        val inclusivePatterns = listOf(
            "vat included",
            "vat inclusive",
            "inc vat",
            "vat incl",
        )
        val exclusivePatterns = listOf(
            "vat excluded",
            "vat exclusive",
            "ex vat",
            "vat excl",
        )

        if (inclusivePatterns.any { normalizedText.contains(it) }) {
            return true
        }

        if (exclusivePatterns.any { normalizedText.contains(it) }) {
            return false
        }

        return null
    }

    private fun looksLikeReceiptLevelDiscount(extractedText: String): Boolean {
        val normalizedText = extractedText.lowercase()
        val subtotalIndex = normalizedText.indexOf("subtotal").takeIf { it >= 0 }
            ?: normalizedText.indexOf("sub total").takeIf { it >= 0 }

        if (subtotalIndex == null) {
            return false
        }

        val receiptDiscountKeywords = listOf(
            "special disc",
            "discount",
            "coupon",
            "promo",
            "voucher",
            "ส่วนลด",
            "ลดราคา",
        )

        return receiptDiscountKeywords.any { keyword ->
            val keywordIndex = normalizedText.indexOf(keyword)
            keywordIndex >= 0 && keywordIndex > subtotalIndex
        }
    }
}

private data class TyphoonChatRequest(
    val model: String,
    val messages: List<TyphoonMessage>,
    val temperature: Double,
    val max_tokens: Int,
)

private data class TyphoonMessage(
    val role: String,
    val content: String,
)