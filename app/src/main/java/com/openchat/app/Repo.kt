package com.openchat.app

import android.util.Log
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** All Firebase access lives here. */
object Repo {
    /** Firebase Auth wants an email, so usernames are mapped to a hidden one. */
    private const val EMAIL_DOMAIN = "@chatroom.example.com"

    val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    val errors = MutableSharedFlow<String>(extraBufferCapacity = 5)

    private val uid: String get() = auth.currentUser?.uid.orEmpty()
    private val users get() = db.collection("users")
    private val rooms get() = db.collection("rooms")
    private val invites get() = db.collection("invites")
    private fun settings(id: String) = users.document(id).collection("private").document("settings")
    private fun messages(roomId: String) = rooms.document(roomId).collection("messages")
    private fun now() = FieldValue.serverTimestamp()

    private fun report(e: Exception) {
        Log.e("Openchat", "Firestore error", e)
        errors.tryEmit(e.localizedMessage ?: "Something went wrong")
    }

    // ---- Account ----

    // NonCancellable: the login screen disappears as soon as Auth succeeds,
    // and that must not cancel saving the profile.
    suspend fun signUp(username: String, password: String) = withContext(NonCancellable) {
        auth.createUserWithEmailAndPassword(username + EMAIL_DOMAIN, password).await()
        ensureProfile()
    }

    suspend fun signIn(username: String, password: String) {
        auth.signInWithEmailAndPassword(username + EMAIL_DOMAIN, password).await()
    }

    /** Creates the profile if it is missing, for example after an interrupted sign-up. */
    suspend fun ensureProfile() {
        val username = auth.currentUser?.email?.substringBefore('@') ?: return
        val doc = users.document(uid)
        if (!doc.get().await().exists()) {
            doc.set(
                mapOf("username" to username, "bio" to "", "avatar" to "", "lastActive" to now())
            ).await()
        }
    }

    fun signOut() = auth.signOut()

    suspend fun changePassword(old: String, new: String) {
        val user = auth.currentUser ?: return
        val email = user.email ?: return
        user.reauthenticate(EmailAuthProvider.getCredential(email, old)).await()
        user.updatePassword(new).await()
    }

    fun setAvatar(base64: String) {
        users.document(uid).update("avatar", base64).addOnFailureListener(::report)
    }

    fun setBio(bio: String) {
        users.document(uid).update("bio", bio.take(150)).addOnFailureListener(::report)
    }

    fun heartbeat() {
        if (uid.isNotEmpty()) users.document(uid).update("lastActive", now())
    }

    /** Everyone whose username starts with [prefix], in alphabetical order. */
    suspend fun searchUsers(prefix: String, limit: Long): List<User> =
        users.orderBy("username").startAt(prefix).endAt(prefix + "\uf8ff").limit(limit)
            .get().await().documents.map { it.toUser() }

    // ---- Blocking and reporting ----

    fun setBlocked(userId: String, blocked: Boolean) {
        val change = if (blocked) FieldValue.arrayUnion(userId) else FieldValue.arrayRemove(userId)
        settings(uid).set(mapOf("blocked" to change), SetOptions.merge())
            .addOnFailureListener(::report)
    }

    fun reportMessage(roomId: String, m: Message) {
        db.collection("reports").add(
            mapOf(
                "reporterId" to uid, "roomId" to roomId, "messageId" to m.id,
                "senderId" to m.senderId, "text" to m.text, "createdAt" to now(),
            )
        ).addOnFailureListener(::report)
    }

    // ---- Live data ----

    fun userFlow(id: String): Flow<User> = callbackFlow {
        val reg = users.document(id).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) trySend(snap.toUser())
        }
        awaitClose { reg.remove() }
    }

    fun blockedFlow(): Flow<Set<String>> = callbackFlow {
        val reg = settings(uid).addSnapshotListener { snap, e ->
            if (e != null) report(e)
            val list = snap?.get("blocked") as? List<*>
            trySend(list?.filterIsInstance<String>()?.toSet() ?: emptySet())
        }
        awaitClose { reg.remove() }
    }

    private fun roomsFlow(query: Query): Flow<List<Room>> = callbackFlow {
        val reg = query.addSnapshotListener { snap, e ->
            if (e != null) report(e)
            if (snap != null) {
                trySend(snap.documents.map { it.toRoom() }
                    .sortedByDescending { it.updatedAt?.time ?: 0L })
            }
        }
        awaitClose { reg.remove() }
    }

    fun myRooms() = roomsFlow(rooms.whereArrayContains("members", uid))
    fun publicRooms() = roomsFlow(rooms.whereEqualTo("type", "PUBLIC").limit(100))

    fun invitesFlow(): Flow<List<Invite>> = callbackFlow {
        val reg = invites.whereEqualTo("toId", uid).addSnapshotListener { snap, e ->
            if (e != null) report(e)
            if (snap != null) trySend(snap.documents.map {
                Invite(it.id, it.str("roomId"), it.str("roomName"), it.str("fromId"), it.str("fromName"), it.str("roomAvatar"))
            })
        }
        awaitClose { reg.remove() }
    }

    fun messagesFlow(roomId: String, limit: Long): Flow<List<Message>> = callbackFlow {
        val reg = messages(roomId).orderBy("createdAt").limitToLast(limit)
            .addSnapshotListener { snap, e ->
                // Being removed from a room ends the listener with PERMISSION_DENIED.
                if (e != null && e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) report(e)
                if (snap != null) trySend(snap.documents.map { it.toMessage() })
            }
        awaitClose { reg.remove() }
    }

    // ---- Rooms ----

    private fun newRoom(name: String, description: String, type: RoomType, members: List<String>) =
        mapOf(
            "name" to name, "avatar" to "", "description" to description, "type" to type.name,
            "ownerId" to uid, "members" to members, "banned" to emptyList<String>(),
            "lastMessage" to "", "lastSenderId" to "", "lastSenderName" to "",
            "updatedAt" to now(), "createdAt" to now(),
            "typing" to emptyMap<String, Any>(), "lastRead" to emptyMap<String, Any>(),
        )

    suspend fun createRoom(name: String, description: String, type: RoomType): String {
        val doc = rooms.document()
        doc.set(newRoom(name.trim(), description.trim(), type, listOf(uid))).await()
        return doc.id
    }

    suspend fun openDm(otherId: String): String {
        val pair = listOf(uid, otherId).sorted()
        val doc = rooms.document("dm_${pair[0]}_${pair[1]}")
        if (!doc.get().await().exists()) doc.set(newRoom("", "", RoomType.DM, pair)).await()
        return doc.id
    }

    suspend fun joinRoom(roomId: String) {
        rooms.document(roomId).update("members", FieldValue.arrayUnion(uid)).await()
    }

    fun leaveRoom(room: Room) {
        val changes = mutableMapOf<String, Any>("members" to FieldValue.arrayRemove(uid))
        if (room.ownerId == uid) {
            room.members.firstOrNull { it != uid }?.let { changes["ownerId"] = it }
        }
        rooms.document(room.id).update(changes).addOnFailureListener(::report)
    }

    fun removeMember(roomId: String, userId: String) {
        rooms.document(roomId).update(
            "members", FieldValue.arrayRemove(userId), "banned", FieldValue.arrayUnion(userId)
        ).addOnFailureListener(::report)
    }

    fun setRoomAvatar(roomId: String, base64: String) {
        rooms.document(roomId).update("avatar", base64).addOnFailureListener(::report)
    }

    fun editRoom(roomId: String, name: String, description: String) {
        rooms.document(roomId).update("name", name.trim(), "description", description.trim())
            .addOnFailureListener(::report)
    }

    // ---- Invites ----

    suspend fun invite(room: Room, to: User, myName: String) {
        invites.document("${room.id}_${to.id}").set(
            mapOf(
                "roomId" to room.id, "roomName" to room.name, "roomAvatar" to room.avatar, "toId" to to.id,
                "fromId" to uid, "fromName" to myName, "createdAt" to now(),
            )
        ).await()
    }

    suspend fun acceptInvite(invite: Invite) {
        db.batch()
            .update(rooms.document(invite.roomId), "members", FieldValue.arrayUnion(uid))
            .delete(invites.document(invite.id))
            .commit().await()
    }

    fun declineInvite(invite: Invite) {
        invites.document(invite.id).delete().addOnFailureListener(::report)
    }

    // ---- Messages ----
    // Writes are not awaited, so they queue up while the phone is offline.

    fun send(roomId: String, myName: String, text: String, image: String, replyTo: Message?) {
        val message = mapOf(
            "senderId" to uid, "senderName" to myName, "text" to text, "image" to image,
            "replyName" to (replyTo?.senderName ?: ""),
            "replyText" to (replyTo?.let { it.text.ifEmpty { "Photo" }.take(120) } ?: ""),
            "reactions" to emptyMap<String, String>(), "edited" to false, "deleted" to false,
            "createdAt" to now(),
        )
        db.batch()
            .set(messages(roomId).document(), message)
            .update(
                rooms.document(roomId),
                mapOf(
                    "lastMessage" to text.ifEmpty { "Photo" }.take(120),
                    "lastSenderId" to uid, "lastSenderName" to myName, "updatedAt" to now(),
                    "typing.$uid" to FieldValue.delete(), "lastRead.$uid" to now(),
                )
            )
            .commit().addOnFailureListener(::report)
    }

    fun editMessage(roomId: String, id: String, text: String, isLatest: Boolean) {
        messages(roomId).document(id).update("text", text, "edited", true)
            .addOnFailureListener(::report)
        if (isLatest) rooms.document(roomId).update("lastMessage", text.take(120))
    }

    fun deleteMessage(roomId: String, id: String, isLatest: Boolean) {
        messages(roomId).document(id)
            .update("text", "", "image", "", "replyName", "", "replyText", "", "deleted", true)
            .addOnFailureListener(::report)
        if (isLatest) rooms.document(roomId).update("lastMessage", "Message deleted")
    }

    fun react(roomId: String, id: String, emoji: String?) {
        messages(roomId).document(id).update("reactions.$uid", emoji ?: FieldValue.delete())
            .addOnFailureListener(::report)
    }

    fun setTyping(roomId: String) {
        rooms.document(roomId).update("typing.$uid", now())
    }

    fun markRead(roomId: String) {
        rooms.document(roomId).update("lastRead.$uid", now())
    }

    // ---- Parsing ----

    private fun DocumentSnapshot.str(key: String) = getString(key).orEmpty()

    private fun DocumentSnapshot.strings(key: String) =
        (get(key) as? List<*>)?.filterIsInstance<String>() ?: emptyList()

    private fun DocumentSnapshot.dates(key: String) =
        (get(key, ESTIMATE) as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
            val time = (v as? com.google.firebase.Timestamp)?.toDate()
            if (k is String && time != null) k to time else null
        }?.toMap() ?: emptyMap()

    private fun DocumentSnapshot.toUser() =
        User(id, str("username"), str("bio"), str("avatar"), getDate("lastActive", ESTIMATE))

    private fun DocumentSnapshot.toRoom() = Room(
        id, str("name"), str("description"),
        RoomType.entries.firstOrNull { it.name == str("type") } ?: RoomType.GROUP,
        str("ownerId"), strings("members"), strings("banned"), str("lastMessage"),
        str("lastSenderId"), str("lastSenderName"), getDate("updatedAt", ESTIMATE),
        dates("typing"), dates("lastRead"), str("avatar"),
    )

    private fun DocumentSnapshot.toMessage() = Message(
        id, str("senderId"), str("senderName"), str("text"), str("image"),
        str("replyName"), str("replyText"),
        (get("reactions") as? Map<*, *>)?.entries
            ?.associate { it.key.toString() to it.value.toString() } ?: emptyMap(),
        getBoolean("edited") == true, getBoolean("deleted") == true,
        getDate("createdAt", ESTIMATE),
    )
}
