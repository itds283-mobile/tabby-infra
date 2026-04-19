package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.ReceiptOcrJobPayload
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ReceiptOcrJobPayloadRepository : JpaRepository<ReceiptOcrJobPayload, UUID>