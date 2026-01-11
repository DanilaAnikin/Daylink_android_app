package com.daylink.app.data.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * DAO for User entity (T012)
 *
 * Implements:
 * - getUserById(): Fetch user by ID
 * - searchUsers(): Search by username/email with active filter (FR-061)
 * - insertUser(): Insert or replace user
 * - insertUsers(): Batch insert
 * - deleteStaleUsers(): Cache cleanup
 */
@Dao
interface UserDao {
    /**
     * Get user by ID
     */
    @Query("SELECT * FROM chat_users WHERE id = :userId")
    suspend fun getUserById(userId: String): User?

    /**
     * Search users by username or email
     *
     * FR-061: WHERE isActive = true filters out deleted users
     * Results limited to 10 and ordered by most recently cached
     */
    @Query("""
        SELECT * FROM chat_users
        WHERE (username LIKE '%' || :query || '%' OR email LIKE '%' || :query || '%')
        AND is_active = 1
        ORDER BY cached_at DESC
        LIMIT 10
    """)
    suspend fun searchUsers(query: String): List<User>

    /**
     * Insert or replace user (caching)
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User)

    /**
     * Batch insert users
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<User>)

    /**
     * Delete users cached before expiry time (24-hour TTL)
     *
     * @param expiryTime Timestamp before which users should be deleted
     */
    @Query("DELETE FROM chat_users WHERE cached_at < :expiryTime")
    suspend fun deleteStaleUsers(expiryTime: Long)
}
