package com.nexapremium.room

data class Room(
    val roomId: String,
    val roomName: String,
    val hostName: String,
    val currentVideoUrl: String,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val participants: List<Participant> = emptyList()
)

data class Participant(
    val userId: String,
    val userName: String,
    val avatarUrl: String = ""
)

data class ChatMessage(
    val messageId: String,
    val senderName: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)
