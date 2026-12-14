package com.notestudio.app.ui.settings

import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notestudio.app.NoteStudioApp
import com.notestudio.app.ads.Ads
import com.notestudio.app.data.Backup
import com.notestudio.app.data.BackupException
import com.notestudio.app.data.prefs.Appearance
import com.notestudio.app.data.prefs.NoteFont
import com.notestudio.app.data.prefs.RETENTION_CHOICES
import com.notestudio.app.data.prefs.TEXT_SCALES
import com.notestudio.app.data.prefs.ThemeMode
import com.notestudio.app.reminders.Reminders
import com.notestudio.app.security.AUTO_LOCK_CHOICES
import com.notestudio.app.security.isValidPin
import com.notestudio.app.ui.components.card
import com.notestudio.app.ui.premium.status
import com.notestudio.app.ui.security.biometricAvailable
import com.notestudio.app.ui.security.rememberPinGuard
import com.notestudio.app.ui.theme.LocalAppColors
import com.notestudio.app.ui.theme.LocalAppearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate

private const val MIN_PASSWORD = 6

@Composable
fun SettingsScreen(insets: PaddingValues, onTrash: () -> Unit, onPremium: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as NoteStudioApp
    val appLock = app.appLock
    val settings by appLock.settings.collectAsStateWithLifecycle()
    val lock = settings ?: return
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val look = LocalAppearance.current
    fun change(transform: (Appearance) -> Appearance) {
        app.scope.launch { app.appearance.change(transform) }
    }
    val guard = rememberPinGuard()
    val plan by app.billing.plan.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    // Uris as text, so they survive rotation. Passwords are deliberately not saved.
    var exportTo by rememberSaveable { mutableStateOf<String?>(null) }
    var needsPassword by rememberSaveable { mutableStateOf(false) }
    var restoreFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var settingPin by rememberSaveable { mutableStateOf(false) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.scope.launch {
            val private = app.repository.hasPrivateContent()
            withContext(Dispatchers.Main) {
                needsPassword = private
                exportTo = uri.toString()
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.scope.report(app) {
            val copy = copyToCache(app, uri)
            if (Backup.isEncrypted(copy)) {
                withContext(Dispatchers.Main) { restoreFrom = copy.path }
            } else {
                restore(app, copy, null)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = insets.calculateBottomPadding())
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text("Settings", color = colors.heading, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Make Note Studio yours", color = colors.muted, fontSize = 14.sp)

        Section("Premium") {
            Item("👑", "Premium", plan?.status, chevron = true, onClick = onPremium)
            if (Ads.hasPrivacyOptions) {
                Divider()
                Item("🛡️", "Ad privacy choices") { activity?.let(Ads::showPrivacyOptions) }
            }
        }

        Section("Appearance") {
            Choice("Theme", ThemeMode.entries.map { it to it.label }, look.theme) { pick -> change { it.copy(theme = pick) } }
            Choice("Text size", TEXT_SCALES, look.textScale) { pick -> change { it.copy(textScale = pick) } }
            Choice("Font", NoteFont.entries.map { it to it.label }, look.font) { pick -> change { it.copy(font = pick) } }
        }

        Section("Security", "A forgotten PIN cannot be recovered, and private notes cannot be opened without it.") {
            Item("🔑", if (lock.hasPin) "Change PIN" else "Set PIN", if (lock.hasPin) "PIN is on" else "Needed to lock notes") {
                guard { settingPin = true }
            }
            if (lock.hasPin) {
                Divider()
                Toggle("🔒", "Lock the app", lock.appLock) { on -> guard { scope.launch { appLock.setAppLock(on) } } }
                if (biometricAvailable(context)) {
                    Divider()
                    Toggle("👆", "Unlock with fingerprint or face", lock.biometric) { on ->
                        guard { scope.launch { appLock.setBiometric(on) } }
                    }
                }
                Divider()
                Choice(
                    "Lock again after leaving the app",
                    AUTO_LOCK_CHOICES.map { (seconds, label) -> seconds to label.removePrefix("After ") },
                    lock.timeoutSeconds,
                ) { pick -> guard { scope.launch { appLock.setTimeout(pick) } } }
                Divider()
                Item("🗝️", "Remove PIN", danger = true) {
                    guard {
                        scope.launch {
                            if (app.repository.hasPrivateContent()) {
                                toast(app, "Unlock your private notes and folders first")
                            } else {
                                appLock.removePin()
                            }
                        }
                    }
                }
            }
        }

        Section("Backup", "Restoring only adds. Notes already here are never replaced.") {
            Item("📤", "Export backup", "Save everything to one file") {
                guard { create.launch("NoteStudio-${LocalDate.now()}.zip") }
            }
            Divider()
            Item("📥", "Restore backup", "Add notes from a file") {
                open.launch(arrayOf("application/zip", "application/octet-stream"))
            }
        }

        Section("Notes", "Older deleted notes are removed for good when the app starts.") {
            Item("🗑️", "Recently deleted", chevron = true, onClick = onTrash)
            Divider()
            Choice("Keep deleted notes for", RETENTION_CHOICES, look.retentionDays) { pick ->
                change { it.copy(retentionDays = pick) }
            }
        }
    }

    if (settingPin) {
        PinDialog(
            onSave = { pin ->
                settingPin = false
                scope.launch { appLock.setPin(pin) }
            },
            onDismiss = { settingPin = false },
        )
    }
    exportTo?.let { target ->
        val uri = Uri.parse(target)
        PasswordDialog(
            title = "Protect the backup",
            hint = if (needsPassword) "Needed, because you have private notes." else "Leave empty for a backup anyone can read.",
            confirm = true,
            required = needsPassword,
            onSave = { password ->
                exportTo = null
                app.scope.report(app) { export(app, uri, password.ifEmpty { null }) }
            },
            onDismiss = {
                exportTo = null
                discard(app, uri)
            },
        )
    }
    restoreFrom?.let { path ->
        PasswordDialog(
            title = "Backup password",
            hint = "This backup is encrypted.",
            confirm = false,
            required = true,
            onSave = { password ->
                restoreFrom = null
                app.scope.report(app) { restore(app, File(path), password) }
            },
            onDismiss = {
                restoreFrom = null
                File(path).delete()
            },
        )
    }
}

private suspend fun toast(app: NoteStudioApp, message: String) = withContext(Dispatchers.Main) {
    Toast.makeText(app, message, Toast.LENGTH_LONG).show()
}

/** Runs backup work outside the screen, so rotating cannot cancel it, and says why it failed. */
private fun CoroutineScope.report(app: NoteStudioApp, work: suspend () -> Unit) = launch(Dispatchers.IO) {
    try {
        work()
    } catch (e: BackupException) {
        toast(app, e.message.orEmpty())
    } catch (e: IOException) {
        toast(app, "The file could not be read or written")
    } catch (e: GeneralSecurityException) {
        toast(app, "Some private data could not be decrypted")
    } catch (e: SecurityException) {
        toast(app, "No permission to use that file")
    }
}

private fun discard(app: NoteStudioApp, uri: Uri) {
    try {
        DocumentsContract.deleteDocument(app.contentResolver, uri)
    } catch (e: IOException) {
        Toast.makeText(app, "An empty backup file was left behind", Toast.LENGTH_SHORT).show()
    } catch (e: RuntimeException) {
        // Providers that cannot delete throw different runtime errors.
        Toast.makeText(app, "An empty backup file was left behind", Toast.LENGTH_SHORT).show()
    }
}

private suspend fun export(app: NoteStudioApp, uri: Uri, password: String?) {
    var done = false
    try {
        val snapshot = app.repository.snapshot()
        val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write")
        out.use { Backup.write(snapshot, it, password) }
        done = true
        toast(app, "Backup saved: ${snapshot.notes.size} notes")
    } finally {
        if (!done) withContext(Dispatchers.Main) { discard(app, uri) }
    }
}

private fun copyToCache(app: NoteStudioApp, uri: Uri): File {
    val copy = File(app.cacheDir, "restore.zip")
    val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read")
    input.use { source -> copy.outputStream().use { source.copyTo(it) } }
    return copy
}

private suspend fun restore(app: NoteStudioApp, file: File, password: String?) {
    try {
        val summary = Backup.read(file, password) { snapshot ->
            val private = snapshot.notes.any { it.note.isLocked } || snapshot.folders.any { it.isLocked }
            if (private && app.appLock.settings.value?.hasPin != true) {
                throw BackupException("This backup has private notes. Set a PIN first, then restore.")
            }
            app.repository.merge(snapshot)
        }
        summary.reminders.forEach { (id, at) -> Reminders.schedule(app, id, at) }
        toast(app, "Restored: ${summary.added} added, ${summary.copied} as copies, ${summary.skipped} already here")
    } finally {
        file.delete()
    }
}

/** A titled card; [note] explains it underneath. */
@Composable
private fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalAppColors.current
    Text(
        title,
        Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
        color = colors.accent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
    )
    Column(Modifier.fillMaxWidth().card(40, colors.card, colors.cardBorder).padding(vertical = 4.dp), content = content)
    if (note != null) {
        Text(note, Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp), color = colors.muted, fontSize = 12.sp)
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = LocalAppColors.current.cardBorder)

@Composable
private fun SettingRow(icon: String, title: String, subtitle: String?, modifier: Modifier, danger: Boolean, end: @Composable () -> Unit) {
    val colors = LocalAppColors.current
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.navSelected)
                // Decoration only, so screen readers skip it.
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { Text(icon, fontSize = 18.sp) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                title,
                color = if (danger) MaterialTheme.colorScheme.error else colors.heading,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) Text(subtitle, color = colors.muted, fontSize = 13.sp)
        }
        end()
    }
}

@Composable
private fun Item(
    icon: String,
    title: String,
    subtitle: String? = null,
    chevron: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) = SettingRow(icon, title, subtitle, Modifier.clickable(role = Role.Button, onClick = onClick), danger) {
    if (chevron) Text("›", color = LocalAppColors.current.muted, fontSize = 22.sp)
}

@Composable
private fun Toggle(icon: String, title: String, on: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(icon, title, null, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), danger = false) {
        // The whole row is the control.
        Switch(on, onCheckedChange = null)
    }

/** One of a few values, as equal segments. */
@Composable
private fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val colors = LocalAppColors.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, color = colors.heading, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.background)
                .padding(4.dp)
                .selectableGroup(),
        ) {
            options.forEach { (value, name) ->
                val chosen = value == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (chosen) colors.fab else Color.Transparent)
                        .selectable(chosen, role = Role.RadioButton) { onPick(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name,
                        color = if (chosen) Color.White else colors.muted,
                        fontSize = 13.sp,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("4 to 8 digits. It cannot be recovered if you forget it.")
                SecretField(pin, "PIN", KeyboardType.NumberPassword) { pin = it.filter(Char::isDigit).take(8) }
                SecretField(again, "Repeat PIN", KeyboardType.NumberPassword) { again = it.filter(Char::isDigit).take(8) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin) }, enabled = isValidPin(pin) && pin == again) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordDialog(
    title: String,
    hint: String,
    confirm: Boolean,
    required: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    // A new password must be long enough and typed twice; an old one is whatever it was.
    val valid = when {
        !confirm -> password.isNotEmpty()
        password.isEmpty() -> !required && again.isEmpty()
        else -> password.length >= MIN_PASSWORD && password == again
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint)
                SecretField(password, "Password", KeyboardType.Password) { password = it }
                if (confirm) {
                    SecretField(again, "Repeat password", KeyboardType.Password) { again = it }
                    Text("At least $MIN_PASSWORD characters. Without it the backup cannot be opened.", fontSize = 13.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(password) }, enabled = valid) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SecretField(value: String, label: String, type: KeyboardType, onChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )
}
