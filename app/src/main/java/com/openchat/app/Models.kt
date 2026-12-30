package com.openchat.app

import java.util.Date

data class User(
    val id: String = "",
    val username: String = "",
    val bio: String = "",
    val avatar: String = "",
    val lastActive: Date? = null,
) {
    val isOnline: Boolean
        get() = lastActive != null && System.currentTimeMillis() - lastActive.time < 150_000
}

enum class RoomType { PUBLIC, GROUP, DM }

data class Room(
    val id: String,
    val name: String,
    val description: String,
    val type: RoomType,
    val ownerId: String,
    val members: List<String>,
    val banned: List<String>,
    val lastMessage: String,
    val lastSenderId: String,
    val lastSenderName: String,
    val updatedAt: Date?,
    val typing: Map<String, Date>,
    val lastRead: Map<String, Date>,
    val avatar: String = "",
) {
    fun otherMember(me: String) = members.firstOrNull { it != me } ?: me

    fun isUnread(me: String): Boolean {
        if (lastSenderId.isEmpty() || lastSenderId == me) return false
        val read = lastRead[me] ?: return true
        return updatedAt != null && updatedAt.after(read)
    }
}

data class Message(
    val id: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val image: String,
    val replyName: String,
    val replyText: String,
    val reactions: Map<String, String>,
    val edited: Boolean,
    val deleted: Boolean,
    val createdAt: Date?,
)

data class Invite(
    val id: String,
    val roomId: String,
    val roomName: String,
    val fromId: String,
    val fromName: String,
    val roomAvatar: String = "",
)
