package com.chanakanlabs.tabby.entity

import com.chanakanlabs.tabby.dto.ReceiptOcrJobStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "receipt_ocr_jobs")
class ReceiptOcrJob : BaseEntity() {
    @Column(name = "submitted_by_user_id")
    var submittedByUserId: UUID? = null

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    lateinit var status: ReceiptOcrJobStatus

    @Column(name = "status_message", nullable = false)
    lateinit var statusMessage: String

    @Column(name = "error_message")
    var errorMessage: String? = null

    @Column(name = "original_filename", nullable = false)
    lateinit var originalFilename: String

    @Column(name = "content_type", nullable = false)
    lateinit var contentType: String

    @Column(name = "receipt_data_json", columnDefinition = "TEXT")
    var receiptDataJson: String? = null
}