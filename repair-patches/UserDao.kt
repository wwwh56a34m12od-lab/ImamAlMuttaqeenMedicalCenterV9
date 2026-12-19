package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.AuditLogEntity
import com.imam.muttaqeen.v9.data.local.entity.PermissionEntity
import com.imam.muttaqeen.v9.data.local.entity.RoleEntity
import com.imam.muttaqeen.v9.data.local.entity.RolePermissionEntity
import com.imam.muttaqeen.v9.data.local.entity.UserEntity
import com.imam.muttaqeen.v9.data.local.entity.UserRoleEntity
import com.imam.muttaqeen.v9.data.local.entity.UserSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateUser(user: UserEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRole(role: RoleEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPermission(permission: PermissionEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRolePermission(rp: RolePermissionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserRole(ur: UserRoleEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: UserSessionEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity): Long
    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?
    @Query("UPDATE users SET passwordHash = :passwordHash, mustChangePassword = :mustChangePassword, updatedAt = :updatedAt WHERE id = :userId")
    suspend fun resetUserPassword(userId: Long, passwordHash: String, mustChangePassword: Boolean, updatedAt: Long): Int
    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun getUserById(id: Long): UserEntity?
    @Query("SELECT * FROM users ORDER BY isActive DESC, fullName")
    fun observeUsers(): Flow<List<UserEntity>>
    @Query("SELECT * FROM roles ORDER BY name")
    suspend fun getRoles(): List<RoleEntity>
    @Query("SELECT * FROM permissions ORDER BY code")
    suspend fun getPermissions(): List<PermissionEntity>
    @Query("SELECT p.* FROM permissions p INNER JOIN role_permissions rp ON rp.permissionId = p.id WHERE rp.roleId = :roleId")
    suspend fun getPermissionsForRole(roleId: Long): List<PermissionEntity>
    @Query("SELECT r.* FROM roles r INNER JOIN user_roles ur ON ur.roleId = r.id WHERE ur.userId = :userId")
    suspend fun getRolesForUser(userId: Long): List<RoleEntity>
    @Query("SELECT * FROM user_sessions WHERE userId = :userId AND isActive = 1 ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(userId: Long): UserSessionEntity?
    @Query("UPDATE user_sessions SET isActive = 0 WHERE userId = :userId AND isActive = 1")
    suspend fun endActiveSessions(userId: Long)
    @Query("UPDATE user_sessions SET isActive = 0 WHERE token = :token")
    suspend fun endSessionByToken(token: String)
    @Query("SELECT * FROM user_sessions WHERE token = :token AND isActive = 1 LIMIT 1")
    suspend fun getSessionByToken(token: String): UserSessionEntity?
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentAuditLogs(limit: Int): List<AuditLogEntity>
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>
    @Query("SELECT COUNT(*) FROM users")
    suspend fun countUsers(): Int
    @Transaction
    suspend fun createUserWithRoles(user: UserEntity, roleIds: List<Long>): Long {
        val userId = insertUser(user)
        roleIds.forEach { roleId -> insertUserRole(UserRoleEntity(userId, roleId)) }
        return userId
    }
}
