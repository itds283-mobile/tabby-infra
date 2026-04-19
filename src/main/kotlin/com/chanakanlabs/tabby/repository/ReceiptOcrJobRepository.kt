package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.ReceiptOcrJob
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ReceiptOcrJobRepository : JpaRepository<ReceiptOcrJob, UUID> {
    fun findByIdAndSubmittedByUserId(id: UUID, submittedByUserId: UUID): ReceiptOcrJob?

    fun findByIdAndSubmittedByUserIdIsNull(id: UUID): ReceiptOcrJob?
}