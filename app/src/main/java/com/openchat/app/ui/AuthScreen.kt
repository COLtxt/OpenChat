package com.openchat.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.openchat.app.Repo
import kotlinx.coroutines.launch

@Composable
fun AuthScreen() {
    var creating by rememberSaveable { mutableStateOf(true) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (!Regex("[a-z0-9_]{3,20}").matches(username)) {
            error = "Username: 3-20 letters, numbers or _"
            return
        }
        if (password.length < 6) {
            error = "Password needs at least 6 characters"
            return
        }
        busy = true
        error = ""
        scope.launch {
            try {
                if (creating) Repo.signUp(username, password) else Repo.signIn(username, password)
            } catch (e: Exception) {
                error = when (e) {
                    is FirebaseAuthUserCollisionException -> "That username is taken"
                    is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
                        "Wrong username or password"
                    is FirebaseNetworkException -> "No internet connection"
                    else -> e.localizedMessage ?: "Something went wrong"
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Openchat", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(32.dp))
        OutlinedTextField(
            username, { username = it.lowercase().trim().take(20) },
            Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            password, { password = it },
            Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (error.isNotEmpty()) Text(error, Modifier.padding(top = 12.dp))
        if (creating) {
            Text(
                "Remember your password. There is no email, so it can't be reset.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
        Button({ submit() }, Modifier.fillMaxWidth().height(52.dp), enabled = !busy) {
            Text(if (busy) "Please wait..." else if (creating) "Create account" else "Log in")
        }
        TextButton({ creating = !creating; error = "" }) {
            Text(if (creating) "I already have an account" else "Create a new account")
        }
    }
}
