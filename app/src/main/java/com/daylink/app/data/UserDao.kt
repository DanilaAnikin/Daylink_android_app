package com.daylink.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE id = 1 LIMIT 1")
    suspend fun getUser(): User?
    
    @Query("SELECT * FROM users WHERE id = 1 LIMIT 1")
    fun getUserFlow(): Flow<User?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User)
    
    @Update
    suspend fun updateUser(user: User)
    
    @Query("UPDATE users SET username = :username WHERE id = 1")
    suspend fun updateUsername(username: String)
    
    @Query("UPDATE users SET password = :password WHERE id = 1")
    suspend fun updatePassword(password: String)
    
    @Query("UPDATE users SET isLoggedIn = :isLoggedIn WHERE id = 1")
    suspend fun updateLoginStatus(isLoggedIn: Boolean)
    
    @Query("UPDATE users SET rememberMe = :rememberMe WHERE id = 1")
    suspend fun updateRememberMe(rememberMe: Boolean)
    
    @Query("UPDATE users SET appVersion = :appVersion WHERE id = 1")
    suspend fun updateAppVersion(appVersion: String)
    
    @Query("DELETE FROM users")
    suspend fun clearUsers()
}