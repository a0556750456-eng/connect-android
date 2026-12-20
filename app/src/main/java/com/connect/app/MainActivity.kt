package com.connect.app

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.connect.app.ui.theme.ConnectTheme
import com.connect.app.data.AuthRepository
import com.connect.app.data.AppPreferences
import com.connect.app.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch
import me.pushy.sdk.Pushy

class MainActivity : ComponentActivity() {
    private var darkTheme by mutableStateOf(false)
    private var passwordRecoveryRequested by mutableStateOf(false)
    var pendingPushIntent by mutableStateOf<Intent?>(null)
        private set
    var pendingGroupInviteToken by mutableStateOf<String?>(null)
        private set

    fun consumeGroupInviteIntent() {
        pendingGroupInviteToken = null
    }

    fun consumePushIntent() {
        pendingPushIntent = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        darkTheme = AppPreferences.isDarkTheme(this)
        runCatching { Pushy.listen(this) }
        handleAuthDeepLink(intent)
        pendingPushIntent = intent.takeIf { it.getStringExtra("push_type") != null }
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ConnectTheme(darkTheme = darkTheme) {
                    ConnectApp(
                        passwordRecoveryRequested = passwordRecoveryRequested,
                        onRecoveryCompleted = { passwordRecoveryRequested = false },
                        onDarkThemeChange = { enabled ->
                            darkTheme = enabled
                            AppPreferences.setDarkTheme(this@MainActivity, enabled)
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { Pushy.listen(this) }
        handleAuthDeepLink(intent)
        pendingPushIntent = intent.takeIf { it.getStringExtra("push_type") != null }
    }

    private fun handleAuthDeepLink(intent: Intent) {
        val uri = intent.data
        if (uri?.scheme == "connect" && uri.host == "group-invite") {
            pendingGroupInviteToken = uri.lastPathSegment?.takeIf { it.matches(Regex("^[a-fA-F0-9]{64}$")) }
        }
        val fragmentType = uri?.fragment
            ?.split("&")
            ?.firstOrNull { it.substringBefore("=") == "type" }
            ?.substringAfter("=", "")
            ?.let(Uri::decode)
        val linkType = uri?.getQueryParameter("type") ?: fragmentType
        passwordRecoveryRequested = linkType == "recovery"
        if (SupabaseProvider.isConfigured && uri?.host == "login-callback") {
            SupabaseProvider.client.handleDeeplinks(intent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectApp(
    passwordRecoveryRequested: Boolean,
    onRecoveryCompleted: () -> Unit,
    onDarkThemeChange: (Boolean) -> Unit
) {
    val repository = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    var signedInEmail by remember { mutableStateOf<String?>(null) }
    var checkingSession by remember { mutableStateOf(true) }
    val context = LocalContext.current
    var showNotificationPermissionDialog by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { showNotificationPermissionDialog = false }

    LaunchedEffect(signedInEmail) {
        if (signedInEmail != null) {
            // Register both Pushy and FCM tokens whenever a signed-in session is
            // restored or a user signs in. Without this, the backend has no
            // delivery address for this installation while the app is closed.
            PushTokenSync.sync(context)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                showNotificationPermissionDialog = true
            }
        }
    }

    if (showNotificationPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationPermissionDialog = false },
            title = { Text("הפעלת התראות") },
            text = { Text("כדי לקבל הודעות ושיחות גם כשהאפליקציה סגורה, צריך לאפשר ל-Connect להציג התראות.") },
            confirmButton = {
                TextButton(onClick = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("אישור התראות") }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationPermissionDialog = false }) { Text("אחר כך") }
            }
        )
    }

    LaunchedEffect(passwordRecoveryRequested) {
        if (passwordRecoveryRequested) checkingSession = true
    }

    LaunchedEffect(Unit) {
        if (!SupabaseProvider.isConfigured) {
            checkingSession = false
            return@LaunchedEffect
        }

        // Wait for Supabase Auth to finish restoring its saved session before
        // deciding whether to show the login screen. A one-time synchronous
        // currentEmail() check can run too early and look like a logout.
        SupabaseProvider.client.auth.sessionStatus.collect { status ->
            when (status) {
                is SessionStatus.Authenticated -> {
                    signedInEmail = status.session.user?.email
                    checkingSession = false
                }
                SessionStatus.Initializing -> {
                    // Keep an already authenticated screen visible on resume.
                    if (signedInEmail == null) checkingSession = true
                }
                is SessionStatus.NotAuthenticated -> {
                    signedInEmail = null
                    checkingSession = false
                }
                is SessionStatus.RefreshFailure -> {
                    // A temporary network/refresh failure is not a user sign-out.
                    signedInEmail = repository.currentEmail()
                    checkingSession = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("קונקט", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background
        ) {
            when {
                !SupabaseProvider.isConfigured -> ConfigurationNotice()
                passwordRecoveryRequested && checkingSession -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
                passwordRecoveryRequested -> PasswordRecoveryScreen(
                    onPasswordUpdated = {
                        signedInEmail = repository.currentEmail()
                        onRecoveryCompleted()
                    }
                )
                checkingSession -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
                signedInEmail != null -> SignedInHome(
                    email = signedInEmail.orEmpty(),
                    onDarkThemeChange = onDarkThemeChange,
                    onSignOut = {
                        scope.launch {
                            runCatching { repository.signOut() }
                            signedInEmail = null
                        }
                    }
                )
                else -> AuthScreen(
                    onAuthenticated = { signedInEmail = repository.currentEmail() }
                )
            }
        }
    }
}

@Composable
private fun ConfigurationNotice() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Connect מתחברת לשרת", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("כדי להפעיל הרשמה והתחברות, יש להוסיף את כתובת Supabase ואת המפתח הציבורי לקובץ local.properties. אין להכניס למאגר מפתח secret או service_role.")
    }
}

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val repository = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var showForgotPassword by remember { mutableStateOf(false) }
    var recoveryEmail by remember { mutableStateOf("") }
    var recoveryBusy by remember { mutableStateOf(false) }
    var recoveryMessage by remember { mutableStateOf<String?>(null) }

    if (showForgotPassword) {
        AlertDialog(
            onDismissRequest = { if (!recoveryBusy) showForgotPassword = false },
            title = { Text("איפוס סיסמה") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("נשלח קישור לאיפוס סיסמה אם קיימת כתובת חשבון מתאימה.")
                    OutlinedTextField(
                        value = recoveryEmail,
                        onValueChange = { recoveryEmail = it; recoveryMessage = null },
                        label = { Text("כתובת אימייל") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    recoveryMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !recoveryBusy && recoveryEmail.contains("@"),
                    onClick = {
                        scope.launch {
                            recoveryBusy = true
                            recoveryMessage = null
                            try {
                                repository.sendPasswordResetEmail(recoveryEmail)
                                recoveryMessage = "אם קיים חשבון עם הכתובת הזאת, נשלח אליו קישור. בדוק גם בתיקיית הספאם."
                            } catch (error: Exception) {
                                recoveryMessage = error.message?.take(180) ?: "לא ניתן לשלוח כרגע קישור איפוס."
                            } finally {
                                recoveryBusy = false
                            }
                        }
                    }
                ) { Text(if (recoveryBusy) "שולח..." else "שליחת קישור") }
            },
            dismissButton = {
                TextButton(enabled = !recoveryBusy, onClick = { showForgotPassword = false }) {
                    Text("סגירה")
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (isRegister) "פתיחת חשבון חדש" else "טוב לראות אותך",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isRegister) "יוצרים חשבון כדי להתחיל לדבר" else "מתחברים לחשבון Connect",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(24.dp))

        if (isRegister) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it; message = null },
                label = { Text("שם לתצוגה") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it.removePrefix("@").lowercase(); message = null },
                label = { Text("שם משתמש ייחודי") },
                supportingText = { Text("3–24 תווים באנגלית, מספרים או קו תחתון. חייב להיות פנוי.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; message = null },
            label = { Text("כתובת אימייל") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; message = null },
            label = { Text("סיסמה") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        if (!isRegister) {
            TextButton(
                enabled = !busy,
                onClick = {
                    recoveryEmail = email
                    recoveryMessage = null
                    showForgotPassword = true
                }
            ) { Text("שכחת סיסמה?") }
        }
        Spacer(Modifier.height(18.dp))

        Button(
            onClick = {
                val cleanUsername = username.trim().removePrefix("@").lowercase()
                val valid = email.contains("@") && password.length >= 8 &&
                    (!isRegister || (displayName.isNotBlank() && cleanUsername.matches(Regex("^[a-z0-9_]{3,24}$"))))
                if (!valid) {
                    message = if (isRegister && !cleanUsername.matches(Regex("^[a-z0-9_]{3,24}$"))) {
                        "שם המשתמש חייב להכיל 3–24 תווים באנגלית, מספרים או קו תחתון."
                    } else {
                        "בדוק את הפרטים. הסיסמה צריכה להכיל לפחות 8 תווים."
                    }
                    isError = true
                } else {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            if (isRegister) {
                                repository.signUp(displayName, cleanUsername, email, password)
                                if (repository.hasSession()) {
                                    onAuthenticated()
                                } else {
                                    message = "החשבון נוצר, אבל לא נפתחה התחברות אוטומטית. אפשר לנסות להתחבר עם כתובת האימייל והסיסמה."
                                    isError = false
                                }
                            } else {
                                repository.signIn(email, password)
                                onAuthenticated()
                            }
                        } catch (error: Exception) {
                            val details = error.message.orEmpty()
                            message = if (
                                details.contains("duplicate", ignoreCase = true) ||
                                details.contains("profiles_username_ci_unique", ignoreCase = true) ||
                                details.contains("unique constraint", ignoreCase = true)
                            ) {
                                "שם המשתמש כבר תפוס. בחר שם משתמש אחר."
                            } else {
                                details.take(220).ifBlank { "לא הצלחנו להשלים את הפעולה. נסה שוב." }
                            }
                            isError = true
                        } finally {
                            busy = false
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (busy) CircularProgressIndicator()
            else Text(if (isRegister) "יצירת חשבון" else "התחברות")
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    try {
                        repository.signInWithGoogle()
                        message = "נפתח מסך Google. לאחר האישור תחזור לכאן אוטומטית."
                        isError = false
                    } catch (error: Exception) {
                        message = error.message?.take(220) ?: "לא הצלחנו להתחבר באמצעות Google. נסה שוב."
                        isError = true
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("המשך באמצעות Google")
        }

        TextButton(
            onClick = {
                isRegister = !isRegister
                message = null
            },
            enabled = !busy
        ) {
            Text(if (isRegister) "כבר יש לך חשבון? להתחברות" else "אין לך חשבון? הרשמה")
        }

        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                it,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun PasswordRecoveryScreen(onPasswordUpdated: () -> Unit) {
    val repository = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("בחירת סיסמה חדשה", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("הקישור אומת. בחר סיסמה חדשה לחשבון שלך.")
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it; message = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            label = { Text("סיסמה חדשה") }
        )
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it; message = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            label = { Text("אימות סיסמה חדשה") }
        )
        Button(
            enabled = !busy && newPassword.length >= 8 && newPassword == confirmPassword,
            onClick = {
                scope.launch {
                    busy = true
                    message = null
                    try {
                        repository.updatePasswordAfterRecovery(newPassword)
                        isError = false
                        message = "הסיסמה עודכנה בהצלחה."
                        onPasswordUpdated()
                    } catch (error: Exception) {
                        isError = true
                        message = error.message?.take(180) ?: "עדכון הסיסמה נכשל. בקש קישור חדש ונסה שוב."
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            if (busy) CircularProgressIndicator() else Text("שמירת סיסמה חדשה")
        }
        if (newPassword.isNotEmpty() && newPassword.length < 8) {
            Text("הסיסמה צריכה להכיל לפחות 8 תווים.", color = MaterialTheme.colorScheme.error)
        } else if (confirmPassword.isNotEmpty() && newPassword != confirmPassword) {
            Text("הסיסמאות אינן תואמות.", color = MaterialTheme.colorScheme.error)
        }
        message?.let {
            Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SignedInHome(email: String, onDarkThemeChange: (Boolean) -> Unit, onSignOut: () -> Unit) {
    com.connect.app.ui.PeopleScreen(onDarkThemeChange = onDarkThemeChange, onSignOut = onSignOut)
}
