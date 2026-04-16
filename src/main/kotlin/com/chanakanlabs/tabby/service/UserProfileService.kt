package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.UpdateProfileRequest
import com.chanakanlabs.tabby.dto.UserDto
import com.chanakanlabs.tabby.entity.User
import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.FriendshipRepository
import com.chanakanlabs.tabby.repository.TabRepository
import com.chanakanlabs.tabby.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.math.BigDecimal
import java.util.UUID

@Service
class UserProfileService(
    private val userRepository: UserRepository,
    private val tabRepository: TabRepository,
    private val friendshipRepository: FriendshipRepository,
    private val mediaStorageService: MediaStorageService
) {

    @Transactional(readOnly = true)
    fun getCurrentUserProfile(userId: String): UserDto {
        val user = loadUser(userId)
        return toUserDto(user)
    }

    @Transactional
    fun updateCurrentUserProfile(userId: String, request: UpdateProfileRequest): UserDto {
        val user = loadUser(userId)
        val normalizedFullName = request.fullName.trim()
        val normalizedDisplayName = request.displayName?.trim()

        user.fullName = normalizedFullName
        user.displayName = if (normalizedDisplayName.isNullOrBlank()) normalizedFullName else normalizedDisplayName

        return toUserDto(userRepository.save(user))
    }

    @Transactional
    fun updateCurrentUserAvatar(userId: String, file: MultipartFile): UserDto {
        val user = loadUser(userId)
        val storedMedia = mediaStorageService.storeAvatar(user.id ?: throw UnauthorizedException("User session is no longer valid."), file)

        user.avatarUrl = storedMedia.objectKey

        return toUserDto(userRepository.save(user))
    }

    @Transactional(readOnly = true)
    fun toUserDto(user: User): UserDto {
        val userId = user.id ?: throw UnauthorizedException("User session is no longer valid.")
        val totalSplitAmount = tabRepository.findByUserId(userId)
            .fold(BigDecimal.ZERO) { acc, tab -> acc.add(tab.totalBill) }
        val friendsCount = friendshipRepository.countByUserId(userId).toInt()

        return UserDto(
            id = userId,
            email = user.email,
            fullName = user.fullName,
            displayName = user.displayName,
            avatarUrl = mediaStorageService.resolveMediaReference(user.avatarUrl),
            createdAt = user.createdAt ?: throw UnauthorizedException("User session is no longer valid."),
            totalSplitAmount = totalSplitAmount,
            friendsCount = friendsCount
        )
    }

    private fun loadUser(userId: String): User {
        val userUuid = UUID.fromString(userId)
        return userRepository.findById(userUuid)
            .orElseThrow { UnauthorizedException("User session is no longer valid.") }
    }
}