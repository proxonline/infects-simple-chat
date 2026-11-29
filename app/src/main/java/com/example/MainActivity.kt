package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ThemeId
import com.example.data.model.UiState
import com.example.ui.components.AmbientBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainShell
import com.example.ui.screens.attemptSilentGoogleSignIn
import com.example.ui.screens.signOutUser
import com.example.ui.theme.ItaliannoFontFamily
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.ui.theme.SimpleChatTheme
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.ChatDetailViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check synchronously before any Firebase or ViewModel access
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val authFlow = remember {
                callbackFlow<FirebaseUser?> {
                    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                        trySend(firebaseAuth.currentUser)
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    awaitClose { Firebase.auth.removeAuthStateListener(listener) }
                }
            }
            val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }
            var silentSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

            LaunchedEffect(Unit) {
                if (!silentSignInChecked) {
                    attemptSilentGoogleSignIn(context, credentialManager, scope) {
                        silentSignInChecked = true
                    }
                }
            }

            if (!silentSignInChecked) {
                SimpleChatTheme {
                    StartupSplashScreen(subtitle = "Restoring encrypted session…")
                }
            } else if (currentUser == null) {
                SimpleChatTheme {
                    AuthScreen(onAuthSuccess = { /* AuthStateListener drives navigation */ })
                }
            } else {
                val signedInUser = currentUser!!
                key(signedInUser.uid) {
                    val mainViewModel: MainViewModel = viewModel(
                        key = "main_${signedInUser.uid}",
                        factory = MainViewModel.provideFactory(applicationContext, signedInUser.uid),
                    )
                    val chatDetailViewModel: ChatDetailViewModel = viewModel(
                        key = "chat_${signedInUser.uid}",
                        factory = ChatDetailViewModel.provideFactory(applicationContext, signedInUser.uid),
                    )
                    val aiViewModel: AiViewModel = viewModel(
                        key = "ai_${signedInUser.uid}",
                        factory = AiViewModel.provideFactory(),
                    )

                    val bootstrapReady by mainViewModel.bootstrapReady.collectAsStateWithLifecycle()
                    val bootstrapError by mainViewModel.bootstrapError.collectAsStateWithLifecycle()
                    val privateUserState by mainViewModel.privateUserState.collectAsStateWithLifecycle()

                    val appearance = (privateUserState as? UiState.Success)?.data?.settings?.appearance
                    val themeId = ThemeId.fromId(appearance?.theme)
                    val fontSizeKey = appearance?.fontSize ?: "medium"

                    LaunchedEffect(signedInUser.uid) {
                        mainViewModel.bootstrap(applicationContext)
                    }

                    val lifecycleOwner = LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, bootstrapReady) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (bootstrapReady) {
                                when (event) {
                                    Lifecycle.Event.ON_RESUME -> mainViewModel.setPresence("online")
                                    Lifecycle.Event.ON_STOP -> mainViewModel.setPresence("away")
                                    else -> Unit
                                }
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    SimpleChatTheme(themeId = themeId, fontSizeKey = fontSizeKey) {
                        when {
                            !bootstrapError.isNullOrBlank() && !bootstrapReady -> {
                                BootstrapErrorScreen(
                                    error = bootstrapError.orEmpty(),
                                    onRetry = { mainViewModel.bootstrap(applicationContext) },
                                    onSignOut = { signOutUser(context, scope) },
                                )
                            }
                            !bootstrapReady -> {
                                StartupSplashScreen(subtitle = "Initializing E2EE keys & workspace…")
                            }
                            else -> {
                                MainShell(
                                    mainViewModel = mainViewModel,
                                    chatDetailViewModel = chatDetailViewModel,
                                    aiViewModel = aiViewModel,
                                    onSignOut = { signOutUser(context, scope) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupSplashScreen(subtitle: String) {
    val palette = LocalSimpleChatPalette.current
    AmbientBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.accentSoft,
                    border = BorderStroke(1.dp, palette.glassBorder),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.padding(18.dp).size(34.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Atelier Edition",
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = ItaliannoFontFamily,
                    color = palette.accent,
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayLarge,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(18.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = palette.accent,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun BootstrapErrorScreen(
    error: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    AmbientBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                elevated = true,
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Connection Issue", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Retry")
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.textPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Switch Account")
                    }
                }
            }
        }
    }
}
