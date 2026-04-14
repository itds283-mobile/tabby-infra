package com.chanakanlabs.tabby.repository

import com.chanakanlabs.tabby.entity.*
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface UserRepository : JpaRepository<User, UUID> {
    fun findByEmail(email: String): User?
}
