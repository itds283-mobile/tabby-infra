package com.chanakanlabs.tabby.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "receipt_ocr_job_payloads")
class ReceiptOcrJobPayload {
    @Id
    @Column(name = "job_id", nullable = false, updatable = false)
    var jobId: UUID? = null

    @Column(name = "image_bytes", nullable = false, columnDefinition = "BYTEA")
    lateinit var imageBytes: ByteArray
}