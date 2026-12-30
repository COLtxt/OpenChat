package com.openchat.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class Chat(val roomId: String) : Screen
    data class Info(val roomId: String) : Screen
}

class AppViewModel : ViewModel() {
    var uid by mutableStateOf<String?>(null)
        private set
    var rooms by mutableStateOf<List<Room>>(emptyList())
        private set
    var publicRooms by mutableStateOf<List<Room>>(emptyList())
        private set
    var invites by mutableStateOf<List<Invite>>(emptyList())
        private set
    var blocked by mutableStateOf<Set<String>>(emptySet())
        private set
    val profiles = mutableStateMapOf<String, User>()
    val stack = mutableStateListOf<Screen>(Screen.Home)
    var tab by mutableStateOf(0)

    private val watched = mutableSetOf<String>()
    private var session: CoroutineScope? = null

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val id = auth.currentUser?.uid
        if (id != uid) restart(id)
    }

    init {
        Repo.auth.addAuthStateListener(authListener)
    }

    private fun restart(id: String?) {
        session?.cancel()
        session = null
        watched.clear()
        profiles.clear()
        rooms = emptyList()
        publicRooms = emptyList()
        invites = emptyList()
        blocked = emptySet()
        stack.clear()
        stack.add(Screen.Home)
        tab = 0
        uid = id
        if (id == null) return
        session = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
        watch(id)
        session?.launch { runCatching { Repo.ensureProfile() } }
        collect(Repo.myRooms()) { rooms = it }
        collect(Repo.publicRooms()) { publicRooms = it }
        collect(Repo.invitesFlow()) { invites = it }
        collect(Repo.blockedFlow()) { blocked = it }
    }

    private fun <T> collect(flow: Flow<T>, onEach: (T) -> Unit) {
        session?.launch { flow.collect { onEach(it) } }
    }

    /** Keeps a user's name and picture up to date. Safe to call repeatedly. */
    fun watch(id: String) {
        if (id.isNotEmpty() && watched.add(id)) collect(Repo.userFlow(id)) { profiles[id] = it }
    }

    val me: User? get() = uid?.let { profiles[it] }

    fun title(room: Room): String =
        if (room.type == RoomType.DM) profiles[room.otherMember(uid.orEmpty())]?.username ?: "..."
        else room.name

    fun open(screen: Screen) {
        stack.add(screen)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun home() {
        while (stack.size > 1) back()
    }

    override fun onCleared() {
        Repo.auth.removeAuthStateListener(authListener)
    }
}
