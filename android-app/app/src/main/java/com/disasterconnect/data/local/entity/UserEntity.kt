package com.disasterconnect.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val email: String,
    val phone: String?,
    val role: UserRole,
    @ColumnInfo(name = "is_approved")
    val isApproved: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: String
) {
    fun toDomain(): User = User(
        id = id,
        name = name,
        email = email,
        phone = phone,
        role = role,
        isApproved = isApproved,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(user: User): UserEntity = UserEntity(
            id = user.id,
            name = user.name,
            email = user.email,
            phone = user.phone,
            role = user.role,
            isApproved = user.isApproved,
            createdAt = user.createdAt
        )
    }
}
