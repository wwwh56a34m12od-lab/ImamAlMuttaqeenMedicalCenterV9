package com.imam.muttaqeen.v9.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users", indices = [Index(value = ["username"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val username: String,
    val passwordHash: String,
    val fullName: String,
    val roleId: Long? = null,
    val isActive: Boolean = true,
    val mustChangePassword: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "roles")
data class RoleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String? = null,
    val isSystem: Boolean = false,
)

@Entity(tableName = "permissions")
data class PermissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val nameAr: String,
    val nameEn: String,
)

@Entity(
    tableName = "role_permissions",
    primaryKeys = ["roleId", "permissionId"],
    foreignKeys = [
        ForeignKey(entity = RoleEntity::class, parentColumns = ["id"], childColumns = ["roleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PermissionEntity::class, parentColumns = ["id"], childColumns = ["permissionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["permissionId"])],
)
data class RolePermissionEntity(
    val roleId: Long,
    val permissionId: Long,
)

@Entity(
    tableName = "user_roles",
    primaryKeys = ["userId", "roleId"],
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = RoleEntity::class, parentColumns = ["id"], childColumns = ["roleId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["roleId"])],
)
data class UserRoleEntity(
    val userId: Long,
    val roleId: Long,
)

@Entity(tableName = "user_sessions", indices = [Index(value = ["userId"])])
data class UserSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val token: String,
    val startedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long,
    val isActive: Boolean = true,
    val deviceInfo: String? = null,
)

@Entity(tableName = "audit_logs", indices = [Index(value = ["userId"]), Index(value = ["action"])])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long? = null,
    val action: String,
    val entityType: String? = null,
    val entityId: Long? = null,
    val details: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)