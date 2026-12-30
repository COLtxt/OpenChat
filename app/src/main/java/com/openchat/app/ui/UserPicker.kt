package com.openchat.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.openchat.app.Repo
import com.openchat.app.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** A searchable list of every user. [note] returns a reason when someone can't be picked. */
@Composable
fun UserPicker(
    title: String,
    hidden: Set<String>,
    note: (User) -> String? = { null },
    onDismiss: () -> Unit,
    onPick: (User) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf(50L) }
    var users by remember { mutableStateOf<List<User>?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(query, limit) {
        delay(250) // wait for typing to pause
        try {
            users = Repo.searchUsers(query, limit)
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    query,
                    { query = it.lowercase().trim().take(20); limit = 50; users = null },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text("Search username") },
                    singleLine = true,
                )
                val found = users?.filter { it.id !in hidden }
                LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                    if (failed) item { EmptyState("Couldn't load users. Check your connection.") }
                    else if (found == null) item { EmptyState("Searching...") }
                    else if (found.isEmpty()) item { EmptyState("No users found") }
                    items(found.orEmpty(), key = { it.id }) { user ->
                        val reason = note(user)
                        ListItem(
                            modifier = Modifier.clickable(enabled = reason == null) { onPick(user) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Avatar(user.username, user.avatar, 40.dp, user.isOnline) },
                            headlineContent = { Text(user.username) },
                            supportingContent = { Text(reason ?: user.bio, maxLines = 1) },
                        )
                    }
                    if ((users?.size ?: 0) >= limit) item {
                        TextButton({ limit += 50 }, Modifier.fillMaxWidth()) { Text("Show more") }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
