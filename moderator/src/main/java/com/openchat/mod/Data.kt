package com.openchat.mod

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

fun DocumentSnapshot.str(key: String) = getString(key).orEmpty()

/** Live results of a query. Null while loading. */
@Composable
fun live(key: Any, query: () -> Query): List<DocumentSnapshot>? {
    var docs by remember(key) { mutableStateOf<List<DocumentSnapshot>?>(null) }
    DisposableEffect(key) {
        val registration = query().addSnapshotListener { snap, error ->
            if (error != null) Log.e("OpenchatMod", "Query failed", error)
            docs = snap?.documents ?: emptyList()
        }
        onDispose { registration.remove() }
    }
    return docs
}

/** One record, read once. Null if missing or not allowed. */
@Composable
fun record(path: String): DocumentSnapshot? {
    var doc by remember(path) { mutableStateOf<DocumentSnapshot?>(null) }
    DisposableEffect(path) {
        var active = true
        db.document(path).get().addOnSuccessListener { if (active && it.exists()) doc = it }
        onDispose { active = false }
    }
    return doc
}

@Composable
fun username(id: String): String = record("users/$id")?.str("username") ?: "..."

// ---- Moderator actions. The Firestore rules decide who may run them. ----

private fun <T> Task<T>.report(done: String, say: (String) -> Unit) {
    addOnSuccessListener { say(done) }
    addOnFailureListener {
        Log.e("OpenchatMod", "Action failed", it)
        say("Not done: ${it.localizedMessage}")
    }
}

fun ban(userId: String, say: (String) -> Unit) {
    db.document("banned/$userId")
        .set(mapOf("by" to auth.currentUser?.uid, "at" to FieldValue.serverTimestamp()))
        .report("User banned", say)
}

fun unban(userId: String, say: (String) -> Unit) {
    db.document("banned/$userId").delete().report("User unbanned", say)
}

fun clearProfile(userId: String, say: (String) -> Unit) {
    db.document("users/$userId").update("avatar", "", "bio", "")
        .report("Picture and bio cleared", say)
}

fun removeMessage(roomId: String, messageId: String, say: (String) -> Unit) {
    val room = db.document("rooms/$roomId")
    val messages = room.collection("messages")
    messages.document(messageId).update(
        "text", "", "image", "", "replyName", "", "replyText", "", "deleted", true,
    ).addOnSuccessListener {
        // Also hide the preview if this was the newest message. Only works for public chatrooms.
        messages.orderBy("createdAt").limitToLast(1).get().addOnSuccessListener { last ->
            if (last.documents.firstOrNull()?.id == messageId) room.update("lastMessage", "Message removed")
        }
    }.report("Message removed", say)
}

fun deleteRoom(roomId: String, say: (String) -> Unit) {
    db.document("rooms/$roomId").delete().report("Chatroom deleted", say)
}

fun dismissReport(reportId: String, say: (String) -> Unit) {
    db.document("reports/$reportId").delete().report("Report closed", say)
}
