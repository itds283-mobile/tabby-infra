package com.chanakanlabs.tabby.service

import com.chanakanlabs.tabby.dto.CreateFriendRequest
import com.chanakanlabs.tabby.dto.FriendCreateResponseDto
import com.chanakanlabs.tabby.dto.FriendDto
import com.chanakanlabs.tabby.dto.FriendRequestActionResponseDto
import com.chanakanlabs.tabby.dto.FriendRequestDto
import com.chanakanlabs.tabby.entity.FriendRequest
import com.chanakanlabs.tabby.entity.Friendship
import com.chanakanlabs.tabby.entity.User
import com.chanakanlabs.tabby.exception.ConflictException
import com.chanakanlabs.tabby.exception.NotFoundException
import com.chanakanlabs.tabby.exception.UnauthorizedException
import com.chanakanlabs.tabby.repository.FriendRequestRepository
import com.chanakanlabs.tabby.repository.FriendshipRepository
import com.chanakanlabs.tabby.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class FriendService(
    private val userRepository: UserRepository,
    private val friendshipRepository: FriendshipRepository,
    private val friendRequestRepository: FriendRequestRepository,
) {

    @Transactional(readOnly = true)
    fun getFriends(userId: String): List<FriendDto> {
        val userUuid = UUID.fromString(userId)
        return friendshipRepository.findByUserId(userUuid)
            .sortedByDescending { it.createdAt }
            .map { toFriendDto(it) }
    }

    @Transactional(readOnly = true)
    fun getIncomingRequests(userId: String): List<FriendRequestDto> {
        val userUuid = UUID.fromString(userId)
        return friendRequestRepository.findByRequesteeIdOrderByCreatedAtDesc(userUuid)
            .map { toFriendRequestDto(it) }
    }

    @Transactional(readOnly = true)
    fun getOutgoingRequests(userId: String): List<FriendRequestDto> {
        val userUuid = UUID.fromString(userId)
        return friendRequestRepository.findByRequesterIdOrderByCreatedAtDesc(userUuid)
            .map { toFriendRequestDto(it) }
    }

    @Transactional
    fun addFriend(userId: String, request: CreateFriendRequest): FriendCreateResponseDto {
        val user = loadUser(userId)
        val normalizedName = request.friendName.trim()
        val normalizedEmail = request.friendEmail?.trim()?.lowercase()?.takeUnless { it.isBlank() }

        if (normalizedName.isBlank()) {
            throw ConflictException("Friend name is required")
        }

        if (normalizedEmail != null && normalizedEmail.equals(user.email, ignoreCase = true)) {
            throw ConflictException("You cannot add yourself as a friend")
        }

        val matchedUser = normalizedEmail?.let { userRepository.findByEmail(it) }
        if (matchedUser != null && matchedUser.id != user.id) {
            friendRequestRepository.findByRequesterIdAndRequesteeId(matchedUser.id!!, user.id!!)?.let {
                return acceptRequest(user, it)
            }

            if (friendRequestRepository.existsByRequesterIdAndRequesteeId(user.id!!, matchedUser.id!!)) {
                throw ConflictException("Friend request already exists")
            }

            if (friendshipRepository.existsByUserIdAndFriendUserId(user.id!!, matchedUser.id.toString())) {
                throw ConflictException("Friend already exists")
            }

            val requestEntity = FriendRequest().apply {
                requester = user
                requestee = matchedUser
            }

            val savedRequest = friendRequestRepository.save(requestEntity)
            return FriendCreateResponseDto(
                request = toFriendRequestDto(savedRequest),
            )
        }

        if (normalizedEmail != null && friendshipRepository.existsByUserIdAndFriendEmailIgnoreCase(user.id!!, normalizedEmail)) {
            throw ConflictException("Friend already exists")
        }

        if (normalizedEmail == null && friendshipRepository.existsByUserIdAndFriendNameIgnoreCase(user.id!!, normalizedName)) {
            throw ConflictException("Friend already exists")
        }

        val friendship = Friendship().apply {
            this.user = user
            friendUserId = matchedUser?.id?.toString()
            friendEmail = normalizedEmail ?: matchedUser?.email
            friendName = normalizedName
        }

        val savedFriendship = friendshipRepository.save(friendship)
        return FriendCreateResponseDto(friend = toFriendDto(savedFriendship))
    }

    @Transactional
    fun acceptRequest(userId: String, requestId: String): FriendRequestActionResponseDto {
        val userUuid = UUID.fromString(userId)
        val requestUuid = UUID.fromString(requestId)
        val request = friendRequestRepository.findByIdAndRequesteeId(requestUuid, userUuid)
            ?: throw NotFoundException("Friend request not found")

        val requester = request.requester
        val requestee = request.requestee
        val requesteeId = requestee.id ?: throw NotFoundException("Requestee not found")
        val requesterId = requester.id ?: throw NotFoundException("Requester not found")

        val created = mutableListOf<Friendship>()

        if (!friendshipRepository.existsByUserIdAndFriendUserId(requesteeId, requesterId.toString())) {
            created += friendshipRepository.save(
                Friendship().apply {
                    user = requestee
                    friendUserId = requesterId.toString()
                    friendEmail = requester.email
                    friendName = displayName(requester)
                }
            )
        }

        if (!friendshipRepository.existsByUserIdAndFriendUserId(requesterId, requesteeId.toString())) {
            created += friendshipRepository.save(
                Friendship().apply {
                    user = requester
                    friendUserId = requesteeId.toString()
                    friendEmail = requestee.email
                    friendName = displayName(requestee)
                }
            )
        }

        friendRequestRepository.delete(request)

        return FriendRequestActionResponseDto(
            requestId = requestUuid,
            accepted = true,
            friendshipsCreated = created.size,
        )
    }

    @Transactional
    fun declineRequest(userId: String, requestId: String): FriendRequestActionResponseDto {
        val userUuid = UUID.fromString(userId)
        val requestUuid = UUID.fromString(requestId)
        val request = friendRequestRepository.findByIdAndRequesteeId(requestUuid, userUuid)
            ?: throw NotFoundException("Friend request not found")

        friendRequestRepository.delete(request)
        return FriendRequestActionResponseDto(
            requestId = requestUuid,
            accepted = false,
            friendshipsCreated = 0,
        )
    }

    @Transactional
    fun linkContactsToUser(user: User) {
        val userId = user.id ?: return
        val email = user.email.trim().lowercase()

        val matches = friendshipRepository.findByFriendEmailIgnoreCase(email)
            .filter { it.friendUserId == null }
            .filter { friendship -> friendship.user.id != userId }

        if (matches.isEmpty()) {
            return
        }

        matches.forEach { it.friendUserId = userId.toString() }
        friendshipRepository.saveAll(matches)
    }

    private fun acceptRequest(user: User, request: FriendRequest): FriendCreateResponseDto {
        val requestDto = toFriendRequestDto(request)
        acceptRequest(user.id?.toString() ?: throw UnauthorizedException("User session is no longer valid."), request.id.toString())
        val requester = request.requester
        val requesterId = requester.id
        val requesterFriendship = requesterId?.let { id ->
            friendshipRepository.findByUserIdAndFriendUserId(id, user.id!!.toString())
        }

        return FriendCreateResponseDto(
            friend = requesterFriendship?.let { toFriendDto(it) },
            request = requestDto,
        )
    }

    private fun toFriendDto(friendship: Friendship): FriendDto {
        val id = friendship.id ?: throw NotFoundException("Friendship not found")
        val friendUserId = friendship.friendUserId?.let(UUID::fromString)
        return FriendDto(
            id = id,
            friendUserId = friendUserId,
            friendName = friendship.friendName,
            friendEmail = friendship.friendEmail,
            linked = friendUserId != null,
            createdAt = friendship.createdAt,
        )
    }

    private fun toFriendRequestDto(request: FriendRequest): FriendRequestDto {
        val id = request.id ?: throw NotFoundException("Friend request not found")
        val requesterId = request.requester.id ?: throw NotFoundException("Requester not found")
        val requesteeId = request.requestee.id ?: throw NotFoundException("Requestee not found")
        return FriendRequestDto(
            id = id,
            requesterUserId = requesterId,
            requesterName = displayName(request.requester),
            requesterEmail = request.requester.email,
            requesteeUserId = requesteeId,
            requesteeName = displayName(request.requestee),
            createdAt = request.createdAt,
        )
    }

    private fun displayName(user: User): String {
        return user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: user.fullName
    }

    private fun loadUser(userId: String): User {
        val userUuid = UUID.fromString(userId)
        return userRepository.findById(userUuid)
            .orElseThrow { UnauthorizedException("User session is no longer valid.") }
    }
}