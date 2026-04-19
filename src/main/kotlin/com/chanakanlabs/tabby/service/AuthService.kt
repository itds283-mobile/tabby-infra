package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.*
import com.chanakanlabs.tabby.entity.*
import com.chanakanlabs.tabby.constant.*
import com.chanakanlabs.tabby.exception.ConflictException
import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.TabRepository
import com.chanakanlabs.tabby.repository.UserRepository
import com.chanakanlabs.tabby.security.AuthFailureThrottleService
import com.chanakanlabs.tabby.security.JwtTokenProvider
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.util.UUID

@Service
class AuthService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val jwtTokenProvider: JwtTokenProvider,
    private val tabRepository: TabRepository, // For guest migrate
    private val userProfileService: UserProfileService,
    private val friendService: FriendService,
    private val authFailureThrottleService: AuthFailureThrottleService,
) {

    @Transactional
    fun register(request: RegisterRequest): AuthResponse {
        if (userRepository.findByEmail(request.email) != null) {
            throw ConflictException("Email already in use")
        }

        val user = User().apply {
            email = request.email
            passwordHash = passwordEncoder.encode(request.password)!!
            fullName = request.fullName
            displayName = request.displayName ?: request.fullName
        }
        val savedUser = userRepository.save(user)
        friendService.linkContactsToUser(savedUser)

        return AuthResponse(
            accessToken = jwtTokenProvider.generateToken(savedUser.id.toString(), savedUser.email),
            user = userProfileService.toUserDto(savedUser)
        )
    }

    fun login(request: LoginRequest, remoteKey: String): AuthResponse {
        val blockDecision = authFailureThrottleService.isBlocked(remoteKey)
        if (!blockDecision.allowed) {
            throw UnauthorizedException("Too many failed login attempts. Please try again in ${blockDecision.retryAfterSeconds} seconds.")
        }

        val user = userRepository.findByEmail(request.email)
            ?: run {
                authFailureThrottleService.recordFailedAttempt(remoteKey)
                throw UnauthorizedException("Invalid credentials")
            }

        if (!passwordEncoder.matches(request.password, user.passwordHash)) {
            authFailureThrottleService.recordFailedAttempt(remoteKey)
            throw UnauthorizedException("Invalid credentials")
        }

        authFailureThrottleService.reset(remoteKey)

        return AuthResponse(
            accessToken = jwtTokenProvider.generateToken(user.id.toString(), user.email),
            user = userProfileService.toUserDto(user)
        )
    }

    @Transactional
    fun guestMigrate(request: GuestMigrateRequest): AuthResponse {
        if (userRepository.findByEmail(request.email) != null) {
            throw ConflictException("Email already in use. Guest can only migrate to a fresh account.")
        }

        val user = User().apply {
            email = request.email
            passwordHash = passwordEncoder.encode(request.password)!!
            fullName = request.fullName
            displayName = request.displayName ?: request.fullName
        }
        val savedUser = userRepository.save(user)
        friendService.linkContactsToUser(savedUser)

        request.tabs?.forEach { guestTab ->
            val tab = Tab().apply {
                id = UUID.fromString(guestTab.id)
                this.user = savedUser
                merchantName = guestTab.merchantName
                date = OffsetDateTime.parse(guestTab.date).toLocalDateTime()
                totalBill = guestTab.totalBill
                discountAmount = guestTab.discountAmount
                vatInclusive = guestTab.vatInclusive
                status = if (guestTab.status == "settled") TabStatus.SETTLED else TabStatus.ACTIVE
            }

            guestTab.items.forEach { guestItem ->
                tab.items.add(TabItem().apply {
                    id = UUID.fromString(guestItem.id)
                    this.tab = tab
                    name = guestItem.name
                    price = guestItem.price
                    quantity = guestItem.quantity
                })
            }

            guestTab.participants.forEach { guestParticipant ->
                tab.participants.add(TabParticipant().apply {
                    id = UUID.fromString(guestParticipant.id)
                    this.tab = tab
                    name = guestParticipant.name
                    isMe = guestParticipant.isMe
                    userId = if (guestParticipant.isMe) user.id.toString() else null
                })
            }

            // Simple resolution for Item Splits
            guestTab.splits.forEach { guestSplit ->
                val tabItem = tab.items.find { it.id.toString() == guestSplit.tabItemId }
                val participant = tab.participants.find { it.id.toString() == guestSplit.participantId }
                
                if (tabItem != null && participant != null) {
                    val split = ItemSplit().apply {
                        id = UUID.fromString(guestSplit.id)
                        this.tabItem = tabItem
                        this.participant = participant
                        amount = guestSplit.amount
                    }
                    tabItem.splits.add(split)
                    participant.splits.add(split)
                }
            }
            
            tabRepository.save(tab)
        }

        return AuthResponse(
            accessToken = jwtTokenProvider.generateToken(savedUser.id.toString(), savedUser.email),
            user = userProfileService.toUserDto(savedUser)
        )
    }
}
