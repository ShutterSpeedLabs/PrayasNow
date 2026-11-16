package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.AppLanguage
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.StatTile
import app.shutterspeedlabs.prayasnow.ui.formatDate
import app.shutterspeedlabs.prayasnow.viewmodel.AuthState
import app.shutterspeedlabs.prayasnow.viewmodel.AuthViewModel
import app.shutterspeedlabs.prayasnow.viewmodel.ProfileViewModel

@Composable
fun ProfileScreen(
    authViewModel: AuthViewModel,
    onOpenBookmarks: () -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenReminders: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val authState by authViewModel.authState.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val language by viewModel.language.collectAsState()

    var showEditName by rememberSaveable { mutableStateOf(false) }
    var showSignOut by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }

    if (showEditName) {
        EditNameDialog(
            initialName = authState.user?.displayName.orEmpty(),
            initialAlias = authState.user?.alias.orEmpty(),
            onSave = { name, alias ->
                showEditName = false
                authViewModel.updateUserProfile(name, alias = alias)
            },
            onDismiss = { showEditName = false }
        )
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            title = { Text(stringResource(R.string.profile_sign_out_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showSignOut = false
                    authViewModel.signOut()
                }) { Text(stringResource(R.string.action_sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { showSignOut = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDelete) {
        DeleteAccountDialog(
            state = authState,
            onConfirm = { password -> authViewModel.deleteAccount(password) },
            onDismiss = {
                showDelete = false
                authViewModel.clearDeleteError()
            }
        )
    }

    if (showLanguage) {
        LanguageDialog(
            selected = language,
            onSelect = { chosen ->
                viewModel.setLanguage(chosen)
                showLanguage = false
            },
            onDismiss = { showLanguage = false }
        )
    }

    Scaffold(
        topBar = { AppTopBar(title = stringResource(R.string.profile_title)) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ProfileHeader(
                    state = authState,
                    onEditName = { showEditName = true }
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        value = "${stats.testsAttempted}",
                        label = stringResource(R.string.profile_tests_label),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = "${stats.averagePercent}%",
                        label = stringResource(R.string.profile_average_label),
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = "${stats.streakDays}",
                        label = stringResource(R.string.profile_streak_label),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.profile_menu_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            item {
                MenuRow(
                    icon = Icons.Default.BookmarkBorder,
                    title = stringResource(R.string.bookmarks_title),
                    subtitle = stringResource(R.string.profile_bookmarks_count, stats.bookmarked),
                    onClick = onOpenBookmarks
                )
            }
            item {
                MenuRow(
                    icon = Icons.Default.ErrorOutline,
                    title = stringResource(R.string.mistakes_title),
                    subtitle = stringResource(R.string.profile_mistakes_subtitle),
                    onClick = onOpenMistakes
                )
            }
            if (authState.isAdmin) {
                item {
                    MenuRow(
                        icon = Icons.Default.AdminPanelSettings,
                        title = stringResource(R.string.admin_title),
                        subtitle = stringResource(R.string.profile_admin_subtitle),
                        onClick = onOpenAdmin
                    )
                }
            }
            item {
                MenuRow(
                    icon = Icons.Default.Notifications,
                    title = stringResource(R.string.reminders_title),
                    subtitle = stringResource(R.string.profile_reminders_subtitle),
                    onClick = onOpenReminders
                )
            }
            item {
                MenuRow(
                    icon = Icons.Default.PrivacyTip,
                    title = stringResource(R.string.profile_privacy),
                    subtitle = stringResource(R.string.profile_privacy_subtitle),
                    onClick = onOpenPrivacy
                )
            }
            item {
                MenuRow(
                    icon = Icons.Default.Language,
                    title = stringResource(R.string.profile_language),
                    subtitle = stringResource(
                        if (language == AppLanguage.HINDI) R.string.language_hindi
                        else R.string.language_english
                    ),
                    onClick = { showLanguage = true }
                )
            }
            item {
                MenuRow(
                    icon = Icons.Default.Logout,
                    title = stringResource(R.string.action_sign_out),
                    subtitle = null,
                    onClick = { showSignOut = true }
                )
            }
            item {
                MenuRow(
                    icon = Icons.Default.DeleteForever,
                    title = stringResource(R.string.profile_delete_account),
                    subtitle = stringResource(R.string.profile_delete_subtitle),
                    onClick = { showDelete = true },
                    danger = true
                )
            }
            item {
                Text(
                    text = stringResource(R.string.profile_version),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileHeader(state: AuthState, onEditName: () -> Unit) {
    val user = state.user
    val name = user?.displayName?.takeIf { it.isNotBlank() }
        ?: user?.username?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.profile_user_fallback)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = name.take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            // Default 48dp touch target; the 18dp icon alone keeps it visually small.
            IconButton(onClick = onEditName) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(R.string.profile_edit_name),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = user?.email.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Shown because it is what strangers see: a handle you cannot find on your own
        // screen is a handle you cannot vouch for.
        user?.alias?.takeIf { it.isNotBlank() }?.let { alias ->
            Text(
                text = stringResource(R.string.profile_alias_on_board, alias),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        user?.createdAt?.takeIf { it > 0 }?.let { createdAt ->
            Text(
                text = stringResource(R.string.profile_member_since, formatDate(createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        state.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    danger: Boolean = false
) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (danger) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditNameDialog(
    initialName: String,
    initialAlias: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var alias by rememberSaveable { mutableStateOf(initialAlias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_edit_name)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.profile_display_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it.take(24) },
                    label = { Text(stringResource(R.string.profile_alias_label)) },
                    supportingText = {
                        Text(stringResource(R.string.profile_alias_hint))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim(), alias.trim()) },
                enabled = name.isNotBlank() && alias.isNotBlank()
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun LanguageDialog(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_dialog_title)) },
        text = {
            Column {
                AppLanguage.entries.forEach { entry ->
                    Surface(
                        onClick = { onSelect(entry) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = entry == selected,
                                onClick = { onSelect(entry) }
                            )
                            Text(
                                text = stringResource(
                                    if (entry == AppLanguage.HINDI) R.string.language_hindi
                                    else R.string.language_english
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
private fun DeleteAccountDialog(
    state: AuthState,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    // Plain remember: a password must never be written to the saved-instance-state
    // bundle.
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!state.isDeleting) onDismiss() },
        title = { Text(stringResource(R.string.profile_delete_title)) },
        text = {
            Column {
                Text(stringResource(R.string.profile_delete_message))
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.profile_delete_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                if (state.isPasswordAccount) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.login_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    )
                }
                state.deleteError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password.takeIf { it.isNotBlank() }) },
                enabled = !state.isDeleting &&
                    (!state.isPasswordAccount || password.isNotBlank())
            ) {
                if (state.isDeleting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        stringResource(R.string.profile_delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isDeleting) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
