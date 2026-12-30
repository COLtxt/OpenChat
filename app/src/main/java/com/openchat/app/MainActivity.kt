package com.openchat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.openchat.app.ui.AuthScreen
import com.openchat.app.ui.ChatScreen
import com.openchat.app.ui.HomeScreen
import com.openchat.app.ui.OpenchatTheme
import com.openchat.app.ui.RoomInfoScreen
import com.openchat.app.ui.ThemeSetting
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ThemeSetting.load(this)
        setContent {
            OpenchatTheme {
                val vm: AppViewModel = viewModel()
                val snackbar = remember { SnackbarHostState() }
                val owner = LocalLifecycleOwner.current

                LaunchedEffect(Unit) { Repo.errors.collect { snackbar.showSnackbar(it) } }
                // "Online" status: check in once a minute while the app is visible.
                LaunchedEffect(vm.uid, owner) {
                    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (vm.uid != null) {
                            Repo.heartbeat()
                            delay(60_000)
                        }
                    }
                }

                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().imePadding()) {
                        if (vm.uid == null) {
                            AuthScreen()
                        } else {
                            BackHandler(vm.stack.size > 1) { vm.back() }
                            when (val screen = vm.stack.last()) {
                                Screen.Home -> HomeScreen(vm)
                                is Screen.Chat -> ChatScreen(vm, screen.roomId)
                                is Screen.Info -> RoomInfoScreen(vm, screen.roomId)
                            }
                        }
                        SnackbarHost(
                            snackbar,
                            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp),
                        ) { Snackbar { Text(it.visuals.message) } }
                    }
                }
            }
        }
    }
}
