package com.daylink.app.data.local.enums

/**
 * Delivery status for chat messages
 * Feature 096: Android Chat Frontend - T002
 */
enum class MessageDeliveryStatus {
    PENDING,    // Local, not yet sent
    SENDING,    // Upload in progress
    SENT,       // Confirmed by homeserver
    DELIVERED,  // Received by recipients
    FAILED      // Send failed after retries
}
