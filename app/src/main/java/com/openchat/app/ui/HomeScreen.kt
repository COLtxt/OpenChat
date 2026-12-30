@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.openchat.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openchat.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(vm: AppViewModel) {
    var newRoom by remember { mutableStateOf(false) }
    var newDm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val me = vm.uid.orEmpty()
    val visible = vm.rooms.filter { it.type != RoomType.DM || it.otherMember(me) !in vm.blocked }
    val unread = visible.count { it.isUnread(me) }
    val invites = vm.invites.filter { it.fromId !in vm.blocked }
    val titles = listOf("Inbox", "Explore", "Invites", "Profile")
    val icons = listOf(Icons.Filled.Email, Icons.Filled.Search, Icons.Filled.PersonAdd, Icons.Filled.Person)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        titles[vm.tab], fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                actions = {
                    if (vm.tab == 0) IconButton({ newDm = true }) {
                        Icon(Icons.Filled.Edit, "New direct message")
                    }
                },
            )
        },
        floatingActionButton = {
            if (vm.tab < 2) FloatingActionButton({ newRoom = true }) {
                Icon(Icons.Filled.Add, "New chat")
            }
        },
        bottomBar = {
            NavigationBar {
                titles.forEachIndexed { i, title ->
                    val count = when (i) { 0 -> unread; 2 -> invites.size; else -> 0 }
                    NavigationBarItem(
                        selected = vm.tab == i,
                        onClick = { vm.tab = i },
                        label = { Text(title) },
                        icon = {
                            BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) {
                                Icon(icons[i], null)
                            }
                        },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (vm.tab) {
                0 -> Inbox(vm, visible)
                1 -> Explore(vm)
                2 -> Invites(vm, invites)
                else -> Profile(vm)
            }
        }
    }

    if (newRoom) NewRoomDialog(onDismiss = { newRoom = false }) { name, description, type ->
        newRoom = false
        scope.launch {
            runCatching { Repo.createRoom(name, description, type) }
                .onSuccess { vm.open(Screen.Chat(it)) }
                .onFailure { Repo.errors.tryEmit("Couldn't create the chat. Check your connection.") }
        }
    }

    if (newDm) UserPicker(
        "New message", hidden = vm.blocked + me, onDismiss = { newDm = false },
    ) { user ->
        newDm = false
        scope.launch {
            runCatching { Repo.openDm(user.id) }
                .onSuccess { vm.open(Screen.Chat(it)) }
                .onFailure { Repo.errors.tryEmit("Couldn't message ${user.username}") }
        }
    }
}

@Composable
private fun Inbox(vm: AppViewModel, rooms: List<Room>) {
    val me = vm.uid.orEmpty()
    var filter by remember { mutableStateOf("") }
    if (rooms.isEmpty()) {
        EmptyState("No chats yet. Tap + to start one, the pencil to message someone, or look in Explore.")
        return
    }
    Column {
        SearchField(filter, "Search your chats") { filter = it }
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            items(rooms.filter { vm.title(it).contains(filter, ignoreCase = true) }, key = { it.id }) { room ->
                val other = room.otherMember(me)
                if (room.type == RoomType.DM) LaunchedEffect(other) { vm.watch(other) }
                val user = if (room.type == RoomType.DM) vm.profiles[other] else null
                val unread = room.isUnread(me)
                val weight = if (unread) FontWeight.Bold else FontWeight.Normal
                ListItem(
                    modifier = Modifier.clickable { vm.open(Screen.Chat(room.id)) },
                    leadingContent = {
                        Avatar(vm.title(room), user?.avatar ?: room.avatar, online = user?.isOnline == true)
                    },
                    headlineContent = { Text(vm.title(room), fontWeight = weight, maxLines = 1) },
                    supportingContent = {
                        val preview = when {
                            room.lastMessage.isEmpty() -> "No messages yet"
                            room.lastSenderId in vm.blocked -> "Message from a blocked user"
                            room.lastSenderId == me -> "You: ${room.lastMessage}"
                            room.type == RoomType.DM -> room.lastMessage
                            else -> "${room.lastSenderName}: ${room.lastMessage}"
                        }
                        Text(preview, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = weight)
                    },
                    trailingContent = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(shortTime(room.updatedAt))
                            if (unread) Badge(Modifier.padding(top = 4.dp)) { Text("NEW") }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(label) }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
    )
}

@Composable
private fun Explore(vm: AppViewModel) {
    var filter by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val me = vm.uid.orEmpty()
    Column {
        SearchField(filter, "Search public chatrooms") { filter = it }
        val found = vm.publicRooms.filter { it.members.isNotEmpty() && me !in it.banned && it.name.contains(filter, ignoreCase = true) }
        if (found.isEmpty()) EmptyState("No public chatrooms found. Create one with +.")
        LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
            items(found, key = { it.id }) { room ->
                val joined = me in room.members
                ListItem(
                    leadingContent = { Avatar(room.name, room.avatar) },
                    headlineContent = { Text(room.name) },
                    supportingContent = {
                        Text("${room.members.size} members  ${room.description}", maxLines = 2)
                    },
                    trailingContent = {
                        OutlinedButton({
                            if (joined) vm.open(Screen.Chat(room.id)) else scope.launch {
                                runCatching { Repo.joinRoom(room.id) }
                                    .onSuccess { vm.open(Screen.Chat(room.id)) }
                                    .onFailure { Repo.errors.tryEmit("Couldn't join ${room.name}") }
                            }
                        }) { Text(if (joined) "Open" else "Join") }
                    },
                )
            }
        }
    }
}

@Composable
private fun Invites(vm: AppViewModel, invites: List<Invite>) {
    val scope = rememberCoroutineScope()
    if (invites.isEmpty()) {
        EmptyState("No invites right now.")
        return
    }
    LazyColumn {
        items(invites, key = { it.id }) { invite ->
            ListItem(
                leadingContent = { Avatar(invite.roomName, invite.roomAvatar) },
                headlineContent = { Text(invite.roomName) },
                supportingContent = { Text("${invite.fromName} invited you") },
                trailingContent = {
                    Row {
                        IconButton({ Repo.declineInvite(invite) }) { Icon(Icons.Filled.Close, "Decline") }
                        FilledIconButton({
                            scope.launch {
                                runCatching { Repo.acceptInvite(invite) }
                                    .onSuccess { vm.open(Screen.Chat(invite.roomId)) }
                                    .onFailure { Repo.errors.tryEmit("Couldn't join. The invite may be out of date.") }
                            }
                        }) { Icon(Icons.Filled.Check, "Accept") }
                    }
                },
            )
        }
    }
}

@Composable
private fun Profile(vm: AppViewModel) {
    val user = vm.me ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editBio by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val photo = withContext(Dispatchers.IO) { encodePhoto(context, uri, 256, square = true) }
            if (photo == null) Repo.errors.tryEmit("Couldn't read that picture") else Repo.setAvatar(photo)
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.clickable { pick() }) { Avatar(user.username, user.avatar, 128.dp) }
        Text("@${user.username}", style = MaterialTheme.typography.headlineSmall)
        Text(user.bio.ifEmpty { "No bio yet" })
        Button({ pick() }, Modifier.fillMaxWidth()) { Text("Change profile picture") }
        if (user.avatar.isNotEmpty()) TextButton({ Repo.setAvatar("") }) { Text("Remove picture") }
        ThemeChooser()
        OutlinedButton({ editBio = true }, Modifier.fillMaxWidth()) { Text("Edit bio") }
        OutlinedButton({ password = true }, Modifier.fillMaxWidth()) { Text("Change password") }
        OutlinedButton({ Repo.signOut() }, Modifier.fillMaxWidth()) { Text("Log out") }

        if (vm.blocked.isNotEmpty()) {
            Text("Blocked users", style = MaterialTheme.typography.titleMedium)
            vm.blocked.forEach { id ->
                LaunchedEffect(id) { vm.watch(id) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(vm.profiles[id]?.username ?: "...", Modifier.weight(1f))
                    TextButton({ Repo.setBlocked(id, false) }) { Text("Unblock") }
                }
            }
        }
    }

    if (editBio) TextDialog("Bio", "About you", user.bio, "Save", onDismiss = { editBio = false }) {
        Repo.setBio(it)
        editBio = false
    }
    if (password) PasswordDialog { password = false }
}

@Composable
private fun ThemeChooser() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Text("App color", style = MaterialTheme.typography.titleMedium)
        AppColor.entries.forEach { color ->
            Row(
                Modifier.fillMaxWidth().clickable { ThemeSetting.choose(context, color) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(ThemeSetting.current == color, { ThemeSetting.choose(context, color) })
                Text(color.label, Modifier.weight(1f))
                Box(Modifier.size(24.dp).background(color.first, CircleShape))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(24.dp).background(color.second, CircleShape))
            }
        }
    }
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change password") },
        text = {
            Column {
                OutlinedTextField(old, { old = it }, label = { Text("Current password") },
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(new, { new = it }, label = { Text("New password") },
                    visualTransformation = PasswordVisualTransformation())
                if (error.isNotEmpty()) Text(error)
            }
        },
        confirmButton = {
            TextButton({
                if (old.isEmpty() || new.length < 6) error = "New password needs 6+ characters"
                else scope.launch {
                    runCatching { Repo.changePassword(old, new) }
                        .onSuccess { onDismiss() }
                        .onFailure { error = "Check your current password and connection" }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NewRoomDialog(onDismiss: () -> Unit, onCreate: (String, String, RoomType) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(RoomType.PUBLIC) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New chat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(type == RoomType.PUBLIC, { type = RoomType.PUBLIC }, { Text("Chatroom") })
                    FilterChip(type == RoomType.GROUP, { type = RoomType.GROUP }, { Text("Group chat") })
                }
                Text(
                    if (type == RoomType.PUBLIC) "Public. Anyone can find and join it."
                    else "Private. People need an invite.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(description, { description = it.take(150) }, label = { Text("Description (optional)") })
            }
        },
        confirmButton = {
            TextButton({ onCreate(name, description, type) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
