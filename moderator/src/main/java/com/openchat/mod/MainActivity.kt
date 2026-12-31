@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.openchat.mod

import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) {
                darkColorScheme(
                    primary = Color.White, onPrimary = Color.Black, background = Color.Black,
                    surface = Color.Black, secondaryContainer = Color.DarkGray,
                )
            } else {
                lightColorScheme(
                    primary = Color.Black, onPrimary = Color.White, background = Color.White,
                    surface = Color.White, secondaryContainer = Color.LightGray,
                )
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding()) { Root() }
                }
            }
        }
    }
}

@Composable
private fun Root() {
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    val id = uid
    if (id == null) {
        Login()
        return
    }

    // null = still checking
    var allowed by remember(id) { mutableStateOf<Boolean?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(id, attempt) {
        db.document("moderators/$id").get()
            .addOnSuccessListener { allowed = it.exists() }
            .addOnFailureListener { allowed = false }
    }
    when (allowed) {
        true -> Home()
        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        false -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
            Text("This account isn't a moderator, or you're offline.")
            Spacer(Modifier.height(16.dp))
            Button({ allowed = null; attempt++ }, Modifier.fillMaxWidth()) { Text("Try again") }
            OutlinedButton({ auth.signOut() }, Modifier.fillMaxWidth()) { Text("Log out") }
        }
    }
}

@Composable
private fun Login() {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.weight(1f))
        Text("Openchat Mod", style = MaterialTheme.typography.headlineLarge)
        Text("Log in with your normal Openchat account.")
        OutlinedTextField(
            name, { name = it.lowercase().trim() }, Modifier.fillMaxWidth(),
            label = { Text("Username") }, singleLine = true,
        )
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(),
            label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (error.isNotEmpty()) Text(error)
        Button(
            {
                auth.signInWithEmailAndPassword("$name@chatroom.example.com", password)
                    .addOnFailureListener { error = "Couldn't log in. Check your details and connection." }
            },
            Modifier.fillMaxWidth(),
            enabled = name.isNotEmpty() && password.isNotEmpty(),
        ) { Text("Log in") }
        Spacer(Modifier.weight(1f))
    }
}

/** A thing the moderator can do, shown after tapping an item. */
private class Action(val label: String, val run: () -> Unit)

@Composable
private fun ActionDialog(title: String, actions: List<Action>, onClose: () -> Unit) {
    var confirming by remember { mutableStateOf<Action?>(null) }
    val chosen = confirming
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(chosen?.let { "${it.label}?" } ?: title) },
        text = {
            if (chosen == null) Column {
                actions.forEach { action ->
                    TextButton({ confirming = action }, Modifier.fillMaxWidth()) { Text(action.label) }
                }
            }
        },
        confirmButton = {
            if (chosen != null) TextButton({ chosen.run(); onClose() }) { Text("Yes") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
private fun Home() {
    val context = LocalContext.current
    val say: (String) -> Unit = { Toast.makeText(context.applicationContext, it, Toast.LENGTH_SHORT).show() }
    var tab by remember { mutableStateOf(0) }
    var openRoom by remember { mutableStateOf<DocumentSnapshot?>(null) }

    val room = openRoom
    if (room != null) {
        BackHandler { openRoom = null }
        RoomScreen(room, say) { openRoom = null }
        return
    }
    Column {
        TopAppBar(
            title = { Text("Openchat Mod") },
            actions = { TextButton({ auth.signOut() }) { Text("Log out") } },
        )
        TabRow(tab) {
            listOf("Reports", "Chatrooms", "Users").forEachIndexed { index, label ->
                Tab(tab == index, { tab = index }, text = { Text(label) })
            }
        }
        when (tab) {
            0 -> Reports(say)
            1 -> Rooms { openRoom = it }
            else -> Users(say)
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(32.dp))
}

@Composable
private fun Photo(base64: String) {
    val image = remember(base64) {
        runCatching {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (image != null) Image(image, "Photo", Modifier.heightIn(max = 240.dp))
}

@Composable
private fun Reports(say: (String) -> Unit) {
    val reports = live("reports") {
        db.collection("reports").orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
    } ?: return Note("Loading...")
    if (reports.isEmpty()) return Note("No reports.")
    var selected by remember { mutableStateOf<DocumentSnapshot?>(null) }
    LazyColumn {
        items(reports, key = { it.id }) { report ->
            // Photos can only be shown for public chatrooms.
            val original = record("rooms/${report.str("roomId")}/messages/${report.str("messageId")}")
            ListItem(
                modifier = Modifier.clickable { selected = report },
                overlineContent = { Text("Reported by ${username(report.str("reporterId"))}") },
                headlineContent = { Text(username(report.str("senderId"))) },
                supportingContent = {
                    Column {
                        Text(report.str("text").ifEmpty { "(photo)" })
                        original?.str("image")?.takeIf { it.isNotEmpty() }?.let { Photo(it) }
                        if (original?.getBoolean("deleted") == true) Text("Already removed")
                    }
                },
            )
            HorizontalDivider()
        }
    }
    selected?.let { report ->
        ActionDialog(
            "Report",
            listOf(
                Action("Remove message") { removeMessage(report.str("roomId"), report.str("messageId"), say) },
                Action("Ban sender") { ban(report.str("senderId"), say) },
                Action("Close report") { dismissReport(report.id, say) },
            ),
        ) { selected = null }
    }
}

@Composable
private fun Rooms(onOpen: (DocumentSnapshot) -> Unit) {
    val rooms = live("rooms") { db.collection("rooms").whereEqualTo("type", "PUBLIC").limit(200) }
        ?: return Note("Loading...")
    if (rooms.isEmpty()) return Note("No public chatrooms.")
    LazyColumn {
        items(rooms.sortedBy { it.str("name").lowercase() }, key = { it.id }) { room ->
            ListItem(
                modifier = Modifier.clickable { onOpen(room) },
                headlineContent = { Text(room.str("name")) },
                supportingContent = { Text(room.str("description"), maxLines = 2) },
            )
        }
    }
}

@Composable
private fun RoomScreen(room: DocumentSnapshot, say: (String) -> Unit, onClose: () -> Unit) {
    val messages = live(room.id) {
        db.collection("rooms/${room.id}/messages").orderBy("createdAt").limitToLast(100)
    }
    var selected by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var deleting by remember { mutableStateOf(false) }
    Column {
        TopAppBar(
            title = { Text(room.str("name"), maxLines = 1) },
            navigationIcon = { TextButton(onClose) { Text("Back") } },
            actions = { TextButton({ deleting = true }) { Text("Delete room") } },
        )
        if (messages == null) Note("Loading...") else if (messages.isEmpty()) Note("No messages.")
        LazyColumn(reverseLayout = true) {
            items(messages.orEmpty().asReversed(), key = { it.id }) { message ->
                val deleted = message.getBoolean("deleted") == true
                ListItem(
                    modifier = Modifier.clickable { selected = message },
                    headlineContent = { Text(message.str("senderName")) },
                    supportingContent = {
                        Column {
                            if (deleted) Text("Message deleted") else {
                                if (message.str("text").isNotEmpty()) Text(message.str("text"))
                                if (message.str("image").isNotEmpty()) Photo(message.str("image"))
                            }
                        }
                    },
                )
            }
        }
    }
    selected?.let { message ->
        val sender = message.str("senderId")
        ActionDialog(
            message.str("senderName"),
            listOf(
                Action("Remove message") { removeMessage(room.id, message.id, say) },
                Action("Ban sender") { ban(sender, say) },
                Action("Clear their picture and bio") { clearProfile(sender, say) },
            ),
        ) { selected = null }
    }
    if (deleting) ActionDialog(
        room.str("name"),
        listOf(Action("Delete this chatroom") { deleteRoom(room.id, say); onClose() }),
    ) { deleting = false }
}

@Composable
private fun Users(say: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
    val users = live(search) {
        db.collection("users").orderBy("username").startAt(search).endAt(search + "\uf8ff").limit(100)
    }
    val banned = live("banned") { db.collection("banned") }.orEmpty().map { it.id }.toSet()

    Column {
        OutlinedTextField(
            search, { search = it.lowercase().trim() },
            Modifier.fillMaxWidth().padding(16.dp),
            label = { Text("Search username") }, singleLine = true,
        )
        if (users == null) Note("Loading...") else if (users.isEmpty()) Note("No users found.")
        LazyColumn {
            // With an empty search, banned users are listed first so they're easy to find.
            if (search.isEmpty()) items(banned.toList(), key = { "banned_$it" }) { id ->
                val name = username(id)
                ListItem(
                    modifier = Modifier.clickable { selected = id to name },
                    headlineContent = { Text(name) },
                    supportingContent = { Text("BANNED") },
                )
            }
            items(users.orEmpty().filter { search.isNotEmpty() || it.id !in banned }, key = { it.id }) { user ->
                ListItem(
                    modifier = Modifier.clickable { selected = user.id to user.str("username") },
                    headlineContent = { Text(user.str("username")) },
                    supportingContent = { Text(if (user.id in banned) "BANNED" else user.str("bio")) },
                )
            }
        }
    }
    selected?.let { (id, name) ->
        ActionDialog(
            name,
            listOf(
                if (id in banned) Action("Unban") { unban(id, say) } else Action("Ban") { ban(id, say) },
                Action("Clear their picture and bio") { clearProfile(id, say) },
            ),
        ) { selected = null }
    }
}
