@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.openchat.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.openchat.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

@Composable
fun ChatScreen(vm: AppViewModel, roomId: String) {
    val room = vm.rooms.firstOrNull { it.id == roomId }
    var seen by remember(roomId) { mutableStateOf(false) }
    LaunchedEffect(room == null) {
        if (room != null) seen = true else if (seen) vm.home() // removed from the room
    }
    if (room == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val me = vm.uid.orEmpty()
    var limit by remember(roomId) { mutableStateOf(50L) }
    var loaded by remember(roomId) { mutableStateOf<List<Message>>(emptyList()) }
    LaunchedEffect(roomId, limit) { Repo.messagesFlow(roomId, limit).collect { loaded = it } }

    var search by remember { mutableStateOf<String?>(null) }
    val messages = loaded.filter {
        it.senderId !in vm.blocked && (search.isNullOrBlank() || it.text.contains(search!!, ignoreCase = true))
    }

    var text by remember(roomId) { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var editing by remember { mutableStateOf<Message?>(null) }
    var selected by remember { mutableStateOf<Message?>(null) }
    var lastTyping by remember { mutableStateOf(0L) }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); delay(2000) } }

    val otherId = room.otherMember(me)
    if (room.type == RoomType.DM) LaunchedEffect(otherId) { vm.watch(otherId) }
    val other = if (room.type == RoomType.DM) vm.profiles[otherId] else null
    val blockedDm = room.type == RoomType.DM && otherId in vm.blocked

    // Only mark as read while the screen is actually in front of the user.
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(resumed, room.updatedAt) {
        val read = room.lastRead[me]
        if (resumed && (read == null || room.updatedAt?.after(read) == true)) Repo.markRead(roomId)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(loaded.lastOrNull()?.id) {
        if (messages.isNotEmpty()) listState.scrollToItem(0)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        val name = vm.me?.username
        if (uri != null && name != null) scope.launch {
            val photo = withContext(Dispatchers.IO) { encodePhoto(context, uri, 720, square = false) }
            if (photo == null || photo.length >= 700_000) Repo.errors.tryEmit("Couldn't send that picture")
            else {
                Repo.send(roomId, name, "", photo, replyTo)
                replyTo = null
            }
        }
    }

    fun submit() {
        val body = text.trim()
        val name = vm.me?.username ?: return
        if (body.isEmpty()) return
        val edit = editing
        if (edit != null) Repo.editMessage(roomId, edit.id, body, edit.id == loaded.lastOrNull()?.id)
        else Repo.send(roomId, name, body, "", replyTo)
        text = ""
        editing = null
        replyTo = null
        lastTyping = 0
    }

    val typing = room.typing.filter { (id, at) ->
        id != me && id !in vm.blocked && tick - at.time < 6000
    }.keys
    typing.forEach { id -> LaunchedEffect(id) { vm.watch(id) } }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            navigationIcon = {
                IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            },
            title = {
                val query = search
                if (query != null) {
                    TextField(query, { search = it }, placeholder = { Text("Search loaded messages") }, singleLine = true)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(vm.title(room), other?.avatar ?: room.avatar, 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(vm.title(room), maxLines = 1, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                typing.isNotEmpty() ->
                                    typing.joinToString { vm.profiles[it]?.username ?: "Someone" } + " typing..."
                                room.type == RoomType.DM -> if (other?.isOnline == true) "Online" else
                                    other?.lastActive?.let { "Last seen ${shortTime(it)}" }.orEmpty()
                                else -> "${room.members.size} members"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    }
                }
            },
            actions = {
                IconButton({ search = if (search == null) "" else null }) {
                    Icon(if (search == null) Icons.Filled.Search else Icons.Filled.Close, "Search")
                }
                IconButton({ vm.open(Screen.Info(roomId)) }) { Icon(Icons.Filled.Info, "Chat details") }
            },
        )
        HorizontalDivider()

        val reversed = messages.asReversed()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(reversed, key = { _, m -> m.id }) { index, m ->
                val mine = m.senderId == me
                LaunchedEffect(m.senderId) { vm.watch(m.senderId) }
                var receipt = ""
                if (index == 0 && mine && m.createdAt != null) {
                    val readers = room.lastRead.count { (id, at) -> id != me && !at.before(m.createdAt) }
                    if (readers > 0) receipt = if (room.type == RoomType.DM) "Seen" else "Seen by $readers"
                }
                MessageBubble(vm, m, mine, showSender = !mine && room.type != RoomType.DM, receipt) {
                    if (!m.deleted) selected = m
                }
            }
            if (loaded.size >= limit) item {
                TextButton({ limit += 50 }, Modifier.fillMaxWidth()) { Text("Load earlier messages") }
            }
        }

        val banner = editing?.let { "Editing message" } ?: replyTo?.let { "Replying to ${it.senderName}" }
        if (banner != null) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(banner, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                IconButton({
                    if (editing != null) text = ""
                    editing = null
                    replyTo = null
                }) { Icon(Icons.Filled.Close, "Cancel") }
            }
        }

        if (blockedDm) {
            TextButton({ Repo.setBlocked(otherId, false) }, Modifier.fillMaxWidth()) {
                Text("You blocked this user. Tap to unblock.")
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
                IconButton({ picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Filled.Image, "Send a photo")
                }
                OutlinedTextField(
                    text,
                    {
                        text = it.take(2000)
                        val now = System.currentTimeMillis()
                        if (it.isNotEmpty() && now - lastTyping > 4000) {
                            lastTyping = now
                            Repo.setTyping(roomId)
                        }
                    },
                    Modifier.weight(1f),
                    placeholder = { Text("Message") },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 5,
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton({ submit() }, enabled = text.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send")
                }
            }
        }
    }

    selected?.let { m ->
        val clipboard = LocalClipboardManager.current
        fun done() { selected = null }
        ModalBottomSheet(onDismissRequest = { done() }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                EMOJIS.forEach { emoji ->
                    TextButton({
                        Repo.react(roomId, m.id, if (m.reactions[me] == emoji) null else emoji)
                        done()
                    }) { Text(emoji, style = MaterialTheme.typography.headlineSmall) }
                }
            }
            @Composable
            fun Action(label: String, onClick: () -> Unit) {
                ListItem(
                    headlineContent = { Text(label) },
                    modifier = Modifier.clickable { onClick(); done() },
                )
            }
            Action("Reply") { replyTo = m; editing = null }
            if (m.text.isNotEmpty()) Action("Copy") { clipboard.setText(AnnotatedString(m.text)) }
            if (m.senderId == me) {
                if (m.image.isEmpty()) Action("Edit") { editing = m; replyTo = null; text = m.text }
                Action("Delete for everyone") {
                    Repo.deleteMessage(roomId, m.id, m.id == loaded.lastOrNull()?.id)
                }
            } else {
                Action("Report") {
                    Repo.reportMessage(roomId, m)
                    Repo.errors.tryEmit("Message reported")
                }
                Action("Block ${m.senderName}") { Repo.setBlocked(m.senderId, true) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MessageBubble(
    vm: AppViewModel,
    m: Message,
    mine: Boolean,
    showSender: Boolean,
    receipt: String,
    onLongPress: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val image = rememberImage(m.image)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (showSender) {
            Avatar(m.senderName, vm.profiles[m.senderId]?.avatar.orEmpty(), 32.dp)
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Surface(
                color = if (mine) colors.primary else colors.surfaceVariant,
                contentColor = if (mine) colors.onPrimary else colors.onSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 280.dp).combinedClickable(onClick = {}, onLongClick = onLongPress),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    if (showSender) Text(m.senderName, fontWeight = FontWeight.Bold)
                    if (m.replyName.isNotEmpty()) {
                        Text(
                            "↪ ${m.replyName}: ${m.replyText}",
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            maxLines = 2,
                        )
                    }
                    if (image != null) {
                        Image(image, "Photo", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    }
                    if (m.deleted) Text("Message deleted", fontStyle = FontStyle.Italic)
                    else if (m.text.isNotEmpty()) Text(m.text)
                }
            }
            if (m.reactions.isNotEmpty() && !m.deleted) {
                Text(m.reactions.values.groupingBy { it }.eachCount()
                    .entries.joinToString("  ") { "${it.key} ${it.value}" })
            }
            Text(
                listOf(shortTime(m.createdAt), if (m.edited && !m.deleted) "edited" else "", receipt)
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
