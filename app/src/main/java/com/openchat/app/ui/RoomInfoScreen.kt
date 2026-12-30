@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.openchat.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.openchat.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RoomInfoScreen(vm: AppViewModel, roomId: String) {
    val room = vm.rooms.firstOrNull { it.id == roomId }
    if (room == null) {
        LaunchedEffect(Unit) { vm.home() }
        return
    }
    val me = vm.uid.orEmpty()
    val isDm = room.type == RoomType.DM
    val isOwner = room.ownerId == me && !isDm
    var inviting by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val photo = withContext(Dispatchers.IO) { encodePhoto(context, uri, 256, square = true) }
            if (photo == null) Repo.errors.tryEmit("Couldn't read that picture")
            else Repo.setRoomAvatar(roomId, photo)
        }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            navigationIcon = {
                IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            },
            title = { Text(vm.title(room)) },
        )
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isDm) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Avatar(room.name, room.avatar, 96.dp)
                }
            }
            if (room.description.isNotEmpty()) Text(room.description)
            if (!isDm) {
                Button({ inviting = true }, Modifier.fillMaxWidth()) { Text("Invite someone") }
                if (isOwner) OutlinedButton(
                    { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                    Modifier.fillMaxWidth(),
                ) { Text("Change chat picture") }
                if (isOwner && room.avatar.isNotEmpty()) {
                    TextButton({ Repo.setRoomAvatar(roomId, "") }) { Text("Remove chat picture") }
                }
                if (isOwner) OutlinedButton({ renaming = true }, Modifier.fillMaxWidth()) { Text("Rename chat") }
                OutlinedButton({ leaving = true }, Modifier.fillMaxWidth()) { Text("Leave chat") }
            }
        }
        Text("Members", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        LazyColumn {
            items(room.members, key = { it }) { id ->
                LaunchedEffect(id) { vm.watch(id) }
                val user = vm.profiles[id]
                val name = user?.username ?: "..."
                ListItem(
                    leadingContent = { Avatar(name, user?.avatar.orEmpty(), online = user?.isOnline == true) },
                    headlineContent = { Text(if (id == me) "$name (you)" else name) },
                    supportingContent = {
                        Text(if (id == room.ownerId && !isDm) "Owner" else user?.bio.orEmpty(), maxLines = 1)
                    },
                    trailingContent = {
                        if (id != me) Row {
                            val blocked = id in vm.blocked
                            TextButton({ Repo.setBlocked(id, !blocked) }) { Text(if (blocked) "Unblock" else "Block") }
                            if (isOwner) TextButton({ Repo.removeMember(roomId, id) }) { Text("Remove") }
                        }
                    },
                )
            }
        }
    }

    if (inviting) UserPicker(
        "Invite to ${room.name}",
        hidden = vm.blocked + me,
        note = {
            when (it.id) {
                in room.members -> "Already in this chat"
                in room.banned -> "Removed from this chat"
                else -> null
            }
        },
        onDismiss = { inviting = false },
    ) { user ->
        inviting = false
        val myName = vm.me?.username ?: return@UserPicker
        scope.launch {
            runCatching { Repo.invite(room, user, myName) }
                .onSuccess { Repo.errors.tryEmit("Invite sent to ${user.username}") }
                .onFailure { Repo.errors.tryEmit("Couldn't invite ${user.username}") }
        }
    }

    if (renaming) TextDialog(
        "Rename chat", "Name", room.name, "Save", maxLength = 40, onDismiss = { renaming = false },
    ) { name ->
        if (name.isNotEmpty()) Repo.editRoom(roomId, name, room.description)
        renaming = false
    }

    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Leave ${room.name}?") },
        text = { Text("You can rejoin a public chatroom. A group chat needs a new invite.") },
        confirmButton = {
            TextButton({
                leaving = false
                vm.home()
                Repo.leaveRoom(room)
            }) { Text("Leave") }
        },
        dismissButton = { TextButton({ leaving = false }) { Text("Cancel") } },
    )
}
