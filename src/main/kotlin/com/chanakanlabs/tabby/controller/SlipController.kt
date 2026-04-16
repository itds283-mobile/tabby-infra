package com.chanakanlabs.tabby.controller

import com.chanakanlabs.tabby.dto.SlipVerificationResponse
import com.chanakanlabs.tabby.service.SlipVerificationService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/slip")
@Tag(name = "Slips", description = "Endpoints for bank slip and QR code verification")
class SlipController(private val slipVerificationService: SlipVerificationService) {

    @PostMapping(
        "/verify",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    @Operation(summary = "Verify bank slip", description = "Upload a payment slip snapshot and extract/verify the transfer details")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Slip verified successfully"),
        ApiResponse(responseCode = "400", description = "Invalid slip or parameters")
    )
    fun verifySlip(@RequestPart("image") file: MultipartFile): SlipVerificationResponse {
        return slipVerificationService.verifySlip(file)
    }
}