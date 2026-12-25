package com.expnso.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expnso.app.app
import com.expnso.app.data.FRONT_SLOTS
import com.expnso.app.popup.PopupLauncher
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Which of the phone's permissions are on right now. */
data class Access(val sms: Boolean, val listener: Boolean, val notify: Boolean, val popup: Boolean, val battery: Boolean) {
    val canDetect get() = sms || listener
    val complete get() = sms && listener && notify && popup

    companion object {
        fun of(context: Context) = Access(
            sms = context.has(Manifest.permission.RECEIVE_SMS) && context.has(Manifest.permission.READ_SMS),
            listener = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context),
            notify = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            popup = Settings.canDrawOverlays(context),
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        )

        private fun Context.has(permission: String) = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}

private const val TEST_DELAY = 5_000L

/** Opens the "display over other apps" page. */
fun Context.askForPopup() = startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", packageName, null)))

@Composable
fun SettingsScreen(state: UiState, model: MainViewModel, modifier: Modifier) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(Access.of(context)) }
    LifecycleResumeEffect(Unit) { access = Access.of(context); onPauseOrDispose { } }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }

    val askPermissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { access = Access.of(context) }
    val saveCsv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { it?.let(model::exportCsv) }
    val saveBackup = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(model::exportBackup) }
    val openBackup = rememberLauncherForActivityResult(OpenDocument()) { restoreFrom = it }
    val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    LazyColumn(modifier, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(title = "Payment detection") {
                AccessRow("SMS", "Catches bank messages about UPI, card and cash withdrawals.", access.sms) {
                    askPermissions.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
                }
                AccessRow(
                    "Payment app notifications",
                    "Reads GPay, PhonePe, Paytm, CRED, bank app and Gmail bank alerts. Needed for small payments, as banks are ending SMS for them.",
                    access.listener,
                ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                AccessRow("Alerts", "Lets SpendBit ask for a category and warn you about budgets.", access.notify) {
                    if (Build.VERSION.SDK_INT >= 33) askPermissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) else context.startActivity(appInfo)
                }
                AccessRow("Pop-up card", "Shows a card over any app right after you pay. Without it you only get a notification. Choose SpendBit in the list, then allow it.", access.popup) {
                    context.askForPopup()
                }
                if (access.popup) {
                    TextButton({
                        Toast.makeText(context, "Open another app now. The card comes in 5 seconds.", Toast.LENGTH_LONG).show()
                        context.app.scope.launch { delay(TEST_DELAY); context.app.popup.show(PopupLauncher.SAMPLE) }
                    }) { Text("Test the pop-up card") }
                }
                AccessRow("Run in background", "Set battery use to Unrestricted so the phone does not stop SpendBit.", access.battery) { context.startActivity(appInfo) }
                Hint("Switch greyed out? Open App info, tap ⋮ at the top right, then Allow restricted settings.")
                TextButton({ context.startActivity(appInfo) }) { Text("Open App info") }
            }
        }
        item { FrontCategoriesCard(state, onChange = model.settings::setFrontCategories) }
        item {
            SectionCard(title = "Past payments") {
                Hint("Add payments from SMS you already have. Ones already in SpendBit are skipped.")
                Button({ model.importSms(90) }, enabled = access.sms) { Text("Import last 3 months") }
            }
        }
        item {
            val autoFile by model.settings.autoFile.collectAsStateWithLifecycle()
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Don't ask for known shops", style = MaterialTheme.typography.bodyLarge)
                        Hint("Uses the category you chose last time.")
                    }
                    Switch(autoFile, model.settings::setAutoFile)
                }
            }
        }
        item {
            SectionCard(title = "Your data") {
                Hint("Everything stays on this phone, and SpendBit has no internet access. Save a backup now and then, because uninstalling deletes the data.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ saveBackup.launch("spendbit-backup-${LocalDate.now()}.json") }) { Text("Back up") }
                    OutlinedButton({ openBackup.launch(arrayOf("*/*")) }) { Text("Restore") }
                }
                OutlinedButton({ saveCsv.launch("spendbit-${LocalDate.now()}.csv") }) { Text("Export for Excel") }
            }
        }
    }

    restoreFrom?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreFrom = null },
            title = { Text("Replace everything?") },
            text = { Text("The backup replaces all payments, categories and budgets now in SpendBit.") },
            confirmButton = { TextButton({ model.restoreBackup(uri); restoreFrom = null }) { Text("Replace") } },
            dismissButton = { TextButton({ restoreFrom = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrontCategoriesCard(state: UiState, onChange: (List<Long>) -> Unit) {
    val front = state.front.map { it.id }
    SectionCard(title = "Front categories") {
        Hint(
            if (front.size < FRONT_SLOTS) "Pick up to $FRONT_SLOTS, in the order you want them."
            else "Shown first for every payment. Tap one to remove it, then pick another. Notifications show the first 3.",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (state.front + state.categories.filterNot { it.id in front }).forEach { c ->
                val place = front.indexOf(c.id)
                FilterChip(
                    selected = place >= 0, enabled = place >= 0 || front.size < FRONT_SLOTS,
                    onClick = { onChange(if (place >= 0) front - c.id else front + c.id) },
                    label = { Text("${if (place >= 0) "${place + 1}. " else ""}${c.emoji} ${c.name}") },
                )
            }
        }
    }
}

@Composable
private fun AccessRow(title: String, why: String, on: Boolean, onAllow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Hint(why)
        }
        if (on) Icon(Icons.Default.Check, "On", tint = MaterialTheme.colorScheme.primary) else Button(onAllow) { Text("Allow") }
    }
}
