package com.nexapremium.room.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nexapremium.room.ChatMessage
import com.nexapremium.room.Room
import com.nexapremium.room.RoomRepository

@Composable
fun WatchPartyScreen(
    roomRepository: RoomRepository,
    userName: String,
    onBack: () -> Unit
) {
    val room by roomRepository.currentRoom.collectAsState()
    val messages by roomRepository.messages.collectAsState()
    var inputMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) {
                Text("Leave Room")
            }
            Text(
                text = room?.roomName ?: "Co-Watching Room",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = "Participants: ${room?.participants?.size ?: 0}",
                color = Color.LightGray
            )
        }

        // Mock Player View Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(Color.DarkGray),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Co-Watching Player Sync Active\nPlaying: ${room?.currentVideoUrl ?: "None"}",
                color = Color.White
            )
        }

        // Chat Section
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Text(
                            text = "${msg.senderName}: ",
                            color = Color.Cyan,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = msg.text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputMessage,
                    onValueChange = { inputMessage = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Say something...") }
                )
                Button(onClick = {
                    if (inputMessage.isNotBlank()) {
                        roomRepository.sendMessage(userName, inputMessage)
                        inputMessage = ""
                    }
                }) {
                    Text("Send")
                }
            }
        }
    }
}
