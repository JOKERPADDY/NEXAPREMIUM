package com.nexapremium.room

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomRepository @Inject constructor() {
    private val _currentRoom = MutableStateFlow<Room?>(null)
    val currentRoom: StateFlow<Room?> = _currentRoom.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    fun createRoom(roomName: String, hostName: String, videoUrl: String): Room {
        val room = Room(
            roomId = "room_${System.currentTimeMillis()}",
            roomName = roomName,
            hostName = hostName,
            currentVideoUrl = videoUrl,
            participants = listOf(Participant("user_1", hostName))
        )
        _currentRoom.value = room
        return room
    }

    fun joinRoom(room: Room, userName: String) {
        val updatedParticipants = room.participants + Participant("user_${System.currentTimeMillis()}", userName)
        _currentRoom.value = room.copy(participants = updatedParticipants)
    }

    fun sendMessage(senderName: String, text: String) {
        val newMsg = ChatMessage(
            messageId = "msg_${System.currentTimeMillis()}",
            senderName = senderName,
            text = text
        )
        _messages.value = _messages.value + newMsg
    }

    fun updatePlaybackState(positionMs: Long, isPlaying: Boolean) {
        _currentRoom.value?.let { room ->
            _currentRoom.value = room.copy(currentPositionMs = positionMs, isPlaying = isPlaying)
        }
    }
}
