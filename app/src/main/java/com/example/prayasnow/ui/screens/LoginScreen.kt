package com.example.prayasnow.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.prayasnow.R
import com.example.prayasnow.viewmodel.AuthViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    authViewModel: AuthViewModel,
    onNavigateToHome: () -> Unit
) {
    val context = LocalContext.current
    val authState by authViewModel.authState.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isSignUp by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showForgotPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var forgotPasswordEmail by rememberSaveable { mutableStateOf("") }
    var forgotPasswordMessage by remember { mutableStateOf<String?>(null) }

    val isLoading = authState.isLoading

    LaunchedEffect(authState.isLoggedIn) {
        if (authState.isLoggedIn) {
            onNavigateToHome()
        }
    }

    // The dialog reports its own request's outcome; auth errors raised while it is
    // closed belong to the form.
    LaunchedEffect(authState.error, authState.notice) {
        val message = authState.notice ?: authState.error
        if (message != null && showForgotPasswordDialog) {
            forgotPasswordMessage = message
        }
    }

    // Google Sign In launcher
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            val account = task.getResult(ApiException::class.java)
            account.idToken?.let { token ->
                coroutineScope.launch {
                    validationError = null
                    authViewModel.signInWithGoogle(token)
                }
            }
        } catch (e: ApiException) {
            validationError = context.getString(R.string.login_google_failed, e.message)
        }
    }

    // Start Google Sign In
    fun startGoogleSignIn() {
        // Generated by the google-services plugin from the OAuth web client in
        // google-services.json, so the app and Firebase always agree on the audience.
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        val googleSignInClient = GoogleSignIn.getClient(context, gso)
        googleSignInLauncher.launch(googleSignInClient.signInIntent)
    }

    fun onSubmit() {
        if (isSignUp) {
            when {
                name.isBlank() -> {
                    validationError = context.getString(R.string.login_name_required)
                    return
                }
                !email.contains("@") -> {
                    validationError = context.getString(R.string.login_email_required)
                    return
                }
                password.length < 6 -> {
                    validationError = context.getString(R.string.login_password_length)
                    return
                }
            }
            validationError = null
            authViewModel.signUp(email.trim(), password, name.trim())
        } else {
            when {
                !email.contains("@") -> {
                    validationError = context.getString(R.string.login_email_required)
                    return
                }
                password.isBlank() -> {
                    validationError = context.getString(R.string.login_password_required)
                    return
                }
            }
            validationError = null
            authViewModel.signIn(email.trim(), password)
        }
    }

    val shownError = validationError ?: authState.error
    val emailIsInvalid = email.isNotBlank() && !email.contains("@")
    val passwordIsTooShort = isSignUp && password.isNotEmpty() && password.length < 6

    // Closing the dialog also clears the auth notice/error it produced; otherwise the
    // reset-sent notice stays on the login form and hides the next error behind it.
    fun dismissForgotDialog() {
        showForgotPasswordDialog = false
        authViewModel.clearMessages()
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { dismissForgotDialog() },
            title = { Text(stringResource(R.string.login_reset_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.login_reset_message))
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = forgotPasswordEmail,
                        onValueChange = {
                            forgotPasswordEmail = it
                            forgotPasswordMessage = null
                        },
                        label = { Text(stringResource(R.string.login_email)) },
                        singleLine = true,
                        isError = forgotPasswordEmail.isNotBlank() &&
                            !forgotPasswordEmail.contains("@"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    forgotPasswordMessage?.let { message ->
                        Text(
                            text = message,
                            color = if (authState.error != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!forgotPasswordEmail.contains("@")) {
                            forgotPasswordMessage = context.getString(R.string.login_email_invalid)
                        } else {
                            forgotPasswordMessage = null
                            authViewModel.resetPassword(forgotPasswordEmail.trim())
                        }
                    },
                    enabled = !isLoading
                ) {
                    Text(stringResource(R.string.action_send_link))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissForgotDialog() },
                    enabled = !isLoading
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // The only place the app is named before you have an account, so unlike the
            // decorative copy in the top bar this one is labelled.
            Image(
                painter = painterResource(R.drawable.ic_prayasnow_logo),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = if (isSignUp) {
                    stringResource(R.string.login_create_title)
                } else {
                    stringResource(R.string.login_welcome_title)
                },
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isSignUp) {
                    stringResource(R.string.login_create_subtitle)
                } else {
                    stringResource(R.string.login_welcome_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (authState.accountDeleted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.login_account_deleted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            if (isSignUp) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.login_full_name)) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.login_email)) },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                isError = emailIsInvalid,
                supportingText = {
                    if (emailIsInvalid) Text(stringResource(R.string.login_email_hint))
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.login_password)) },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Default.VisibilityOff
                            else Icons.Default.Visibility,
                            contentDescription = if (passwordVisible) {
                                stringResource(R.string.cd_hide_password)
                            } else {
                                stringResource(R.string.cd_show_password)
                            }
                        )
                    }
                },
                isError = passwordIsTooShort,
                supportingText = {
                    if (passwordIsTooShort) Text(stringResource(R.string.login_password_hint))
                },
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier.fillMaxWidth()
            )

            shownError?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onSubmit() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        if (isSignUp) stringResource(R.string.login_sign_up)
                        else stringResource(R.string.login_sign_in)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { startGoogleSignIn() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                enabled = !isLoading
            ) {
                Text(stringResource(R.string.login_google))
            }

            if (!isSignUp) {
                TextButton(
                    onClick = {
                        authViewModel.clearMessages()
                        forgotPasswordEmail = email
                        forgotPasswordMessage = null
                        showForgotPasswordDialog = true
                    },
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        stringResource(R.string.login_forgot),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = TextDecoration.Underline
                        )
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    text = if (isSignUp) {
                        stringResource(R.string.login_have_account)
                    } else {
                        stringResource(R.string.login_new_user)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                TextButton(
                    onClick = {
                        isSignUp = !isSignUp
                        validationError = null
                        authViewModel.clearMessages()
                    }
                ) {
                    Text(
                        if (isSignUp) stringResource(R.string.login_sign_in)
                        else stringResource(R.string.login_create_account),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                }
            }
        }
    }
}