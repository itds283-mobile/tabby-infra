package com.chanakanlabs.tabby.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal

@Schema(description = "Detailed data extracted from a verified bank transfer slip")
data class SlipVerificationData(
    @field:Schema(description = "Sender's name from the slip", example = "John Doe", nullable = true)
    val sendingBank: String? = null,
    @field:Schema(description = "Receiver's name from the slip", example = "Jane Creditor", nullable = true)
    val receivingBank: String? = null,
    @field:Schema(description = "Transaction reference code", nullable = true)
    val transRef: String? = null,
    @field:Schema(description = "Transfer date", nullable = true)
    val date: String? = null,
    @field:Schema(description = "Verified transfer amount", nullable = true)
    val amount: BigDecimal? = null,
    @field:Schema(description = "Sender account details", nullable = true)
    val sender: SlipPartyInfo? = null,
    @field:Schema(description = "Receiver account details", nullable = true)
    val receiver: SlipPartyInfo? = null,
)

@Schema(description = "Information about a transfer party (sender or receiver)")
data class SlipPartyInfo(
    @field:Schema(description = "Display name", nullable = true)
    val displayName: String? = null,
    @field:Schema(description = "Account name", nullable = true)
    val name: String? = null,
    @field:Schema(description = "Proxy or account information", nullable = true)
    val proxy: SlipProxyInfo? = null,
    @field:Schema(description = "Account information", nullable = true)
    val account: SlipAccountInfo? = null,
)

@Schema(description = "Proxy information for a transfer party")
data class SlipProxyInfo(
    @field:Schema(description = "Proxy type", nullable = true)
    val type: String? = null,
    @field:Schema(description = "Proxy value", nullable = true)
    val value: String? = null,
)

@Schema(description = "Account information for a transfer party")
data class SlipAccountInfo(
    @field:Schema(description = "Account type", nullable = true)
    val type: String? = null,
    @field:Schema(description = "Account value/number", nullable = true)
    val value: String? = null,
)

@Schema(description = "Response from bank slip verification")
data class SlipVerificationResponse(
    @field:Schema(description = "Whether verification was successful")
    val success: Boolean,
    @field:Schema(description = "Human-readable result message", example = "Slip verified successfully")
    val message: String,
    @field:Schema(description = "Extracted transaction data (present only on success)", nullable = true)
    val data: SlipVerificationData? = null,
)
