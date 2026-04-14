package com.chanakanlabs.tabby.entity

import jakarta.persistence.*

@Entity
@Table(name = "users")
class User : BaseEntity() {
    
    @Column(unique = true, nullable = false)
    lateinit var email: String

    @Column(name = "password_hash", nullable = false)
    lateinit var passwordHash: String

    @Column(name = "full_name", nullable = false)
    lateinit var fullName: String

    @Column(name = "display_name")
    var displayName: String? = null

    @Column(name = "avatar_url")
    var avatarUrl: String? = null

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], orphanRemoval = true)
    var tabs: MutableList<Tab> = mutableListOf()

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], orphanRemoval = true)
    var paymentMethods: MutableList<PaymentMethod> = mutableListOf()

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], orphanRemoval = true)
    var friendships: MutableList<Friendship> = mutableListOf()
}
