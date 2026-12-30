@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.openchat.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.openchat.app.*
import kotlinx.coroutines.launch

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

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            navigationIcon = {
                IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            },
            title = { Text(vm.title(room)) },
        )
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (room.description.isNotEmpty()) Text(room.description)
            if (!isDm) {
                Button({ inviting = true }, Modifier.fillMaxWidth()) { Text("Invite someone") }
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

    if (inviting) TextDialog(
        "Invite to ${room.name}", "Their username", confirm = "Invite", maxLength = 20,
        onDismiss = { inviting = false },
    ) { name ->
        inviting = false
        val myName = vm.me?.username ?: return@TextDialog
        scope.launch {
            runCatching {
                val user = Repo.findUser(name)
                Repo.errors.tryEmit(
                    when {
                        user == null -> "No user called $name"
                        user.id in room.members -> "$name is already here"
                        user.id in room.banned -> "$name was removed from this chat"
                        else -> {
                            Repo.invite(room, user, myName)
                            "Invite sent to $name"
                        }
                    }
                )
            }.onFailure { Repo.errors.tryEmit("Couldn't invite $name") }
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
