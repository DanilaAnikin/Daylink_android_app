package com.daylink.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class User(
    @PrimaryKey val id: Int = 1, // Single user for now
    val username: String,
    val password: String, // In production, this would be hashed
    val isLoggedIn: Boolean = false,
    val rememberMe: Boolean = false,
    val appVersion: String = "" // Track app version for update detection
)