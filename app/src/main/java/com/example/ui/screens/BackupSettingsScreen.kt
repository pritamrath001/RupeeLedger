package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AppPreferences
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.ui.theme.LocalLedgerColors

private val CoralWarning = Color(0xFFF45B4E)

@Composable
internal fun BackupSettingsScreen(
    preferences: AppPreferences,
    connectedGoogleEmail: String?,
    receiptPhotoCount: Int,
    onBack: () -> Unit,
    onConnectGoogleForBackup: () -> Unit,
    onRegisterBackupEmail: (String) -> Unit,
    onClearRegisteredEmail: () -> Unit,
    onToggleGoogleAutoBackup: (Boolean) -> Unit,
    onBackupToCloudNow: () -> Unit,
    onRestoreFromCloudNow: () -> Unit,
    onBackupToGoogleDrive: () -> Unit = {},
    onRestoreFromGoogleDrive: () -> Unit = {},
    onDisconnectGoogleAccount: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onExportFormattedJson: () -> Unit = {},
    onRestoreJsonBackup: () -> Unit,
    onExportBackupToEmail: () -> Unit,
    onExportExcelCsv: () -> Unit,
    onImportExcelCsv: () -> Unit,
    onExportPhotoFiles: () -> Unit,
    onImportPhotoFiles: () -> Unit,
    onCompleteReset: () -> Unit,
    onResetContentsOnly: () -> Unit
) {
    BackHandler { onBack() }
    val ledgerColors = LocalLedgerColors.current

    var showGoogleBackupDialog by remember { mutableStateOf(false) }
    var showDriveBackupDialog by remember { mutableStateOf(false) }
    var showDeviceBackupDialog by remember { mutableStateOf(false) }
    var showBackupHelpDialog by remember { mutableStateOf(false) }
    var showCompleteResetDialog by remember { mutableStateOf(false) }
    var showContentsResetDialog by remember { mutableStateOf(false) }

    val effectiveEmail = connectedGoogleEmail?.takeIf { it.isNotBlank() }
        ?: preferences.registeredBackupEmail.takeIf { it.isNotBlank() }
    val googleStatusLabel = if (effectiveEmail != null && preferences.googleAutoBackupEnabled) "On" else "Off"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Exact Screenshot Top Bar: ← Backup
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("backup_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Backup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // Offline Double-Entry CSV & JSON Export/Import Section
            item {
                RealbyteSettingSectionHeader("Offline Ledger Export / Import (CSV & JSON)")
                RealbyteSettingRow(
                    title = "Export Double-Entry Ledger (.csv)",
                    value = "Accounts & Entries",
                    testTag = "backup_export_excel",
                    onClick = onExportExcelCsv
                )
                RealbyteSettingRow(
                    title = "Import Ledger / CSV File (.csv)",
                    value = "CSV",
                    testTag = "backup_import_excel",
                    onClick = onImportExcelCsv
                )
                RealbyteSettingRow(
                    title = "Export Formatted Ledger (.json)",
                    value = "JSON",
                    testTag = "backup_export_formatted_json",
                    onClick = onExportFormattedJson
                )
                RealbyteSettingRow(
                    title = "Import Ledger / Backup (.json)",
                    value = "JSON",
                    testTag = "backup_import_formatted_json",
                    onClick = onRestoreJsonBackup
                )
            }

            // Cloud & Encrypted Backup Section
            item {
                RealbyteSettingSectionHeader("Cloud & Encrypted Backup")
                RealbyteSettingRow(
                    title = "Google Drive Backup & Restore",
                    value = "Drive",
                    testTag = "backup_google_drive_row",
                    onClick = { showDriveBackupDialog = true }
                )
                RealbyteSettingRow(
                    title = "Email cloud backup",
                    value = googleStatusLabel,
                    testTag = "backup_google_auto",
                    onClick = { showGoogleBackupDialog = true }
                )
                RealbyteSettingRow(
                    title = "Encrypted backup/restore on device",
                    testTag = "backup_on_device",
                    onClick = { showDeviceBackupDialog = true }
                )
                RealbyteSettingRow(
                    title = "Export backup files to e-mail",
                    testTag = "backup_export_email",
                    onClick = onExportBackupToEmail
                )
                RealbyteSettingRow(
                    title = "Export Photo Files",
                    value = if (receiptPhotoCount > 0) "$receiptPhotoCount" else "",
                    testTag = "backup_export_photos",
                    onClick = onExportPhotoFiles
                )
                RealbyteSettingRow(
                    title = "Import Photo Files",
                    testTag = "backup_import_photos",
                    onClick = onImportPhotoFiles
                )
                RealbyteSettingRow(
                    title = "Help (backup/restore)",
                    testTag = "backup_help_row",
                    onClick = { showBackupHelpDialog = true }
                )
            }

            // Reset Section Header & 2 Reset Options (Exact Screenshot Match)
            item {
                RealbyteSettingSectionHeader("Reset")
            }
            item {
                RealbyteSettingRow(
                    title = "A complete reset",
                    testTag = "backup_complete_reset",
                    onClick = { showCompleteResetDialog = true }
                )
                RealbyteSettingRow(
                    title = "Reset contents only (Others remain)",
                    testTag = "backup_reset_contents",
                    onClick = { showContentsResetDialog = true }
                )
            }
        }
    }

    // 1. Email Cloud Automated Backup Dialog
    if (showGoogleBackupDialog) {
        var manualEmail by remember(preferences.registeredBackupEmail) {
            mutableStateOf(preferences.registeredBackupEmail)
        }
        var manualEmailError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showGoogleBackupDialog = false },
            title = { Text("Email Cloud Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (connectedGoogleEmail != null) {
                        Text(
                            text = "Signed-in Email Account:\n$connectedGoogleEmail",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "All your entries, accounts, categories, and budgets stay backed up under this email and restore automatically on any phone you sign into.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (preferences.lastCloudBackupMillis > 0L) {
                            Text(
                                text = "Last cloud sync: ${LedgerDateUtils.formatDateOnly(preferences.lastCloudBackupMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Automatic Email Cloud Backup", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = preferences.googleAutoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    onToggleGoogleAutoBackup(enabled)
                                    if (enabled) onBackupToCloudNow()
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    showGoogleBackupDialog = false
                                    onBackupToCloudNow()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Backup Now") }
                            OutlinedButton(
                                onClick = {
                                    showGoogleBackupDialog = false
                                    onRestoreFromCloudNow()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Restore Now") }
                        }
                        TextButton(
                            onClick = {
                                showGoogleBackupDialog = false
                                onDisconnectGoogleAccount()
                            },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("sign_out_switch_email_button")
                        ) {
                            Text("Sign Out / Switch Email", color = CoralWarning)
                        }
                    } else {
                        Text(
                            text = "Register an Email ID below for e-mail backup exports, or sign in with your Email & Password to enable automatic multi-device cloud backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = manualEmail,
                            onValueChange = {
                                manualEmail = it
                                manualEmailError = null
                            },
                            label = { Text("Email ID") },
                            placeholder = { Text("example@gmail.com") },
                            singleLine = true,
                            isError = manualEmailError != null,
                            supportingText = manualEmailError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val cleaned = manualEmail.trim()
                                if (cleaned.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(cleaned).matches()) {
                                    manualEmailError = "Enter a valid email address"
                                } else {
                                    showGoogleBackupDialog = false
                                    onRegisterBackupEmail(cleaned)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Email ID")
                        }
                        if (preferences.registeredBackupEmail.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    showGoogleBackupDialog = false
                                    onClearRegisteredEmail()
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Remove Email ID", color = CoralWarning)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoogleBackupDialog = false }) { Text("Close") }
            }
        )
    }

    // 1b. Google Drive Backup & Restore Dialog (drive.file OAuth scope)
    if (showDriveBackupDialog) {
        AlertDialog(
            onDismissRequest = { showDriveBackupDialog = false },
            title = { Text("Google Drive Backup & Restore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Save your complete RupeeLedger & Khata Book backup directly to your Google Drive (${com.example.data.util.GoogleDriveBackupManager.BACKUP_FILE_NAME}) using private app-file access (drive.file), and restore it anytime on any Android device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showDriveBackupDialog = false
                            onBackupToGoogleDrive()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_backup_now_btn")
                    ) {
                        Text("Back Up to Google Drive")
                    }
                    OutlinedButton(
                        onClick = {
                            showDriveBackupDialog = false
                            onRestoreFromGoogleDrive()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_restore_now_btn")
                    ) {
                        Text("Restore from Google Drive")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDriveBackupDialog = false }) { Text("Close") }
            }
        )
    }

    // 2. Backup/Restore on Device Dialog
    if (showDeviceBackupDialog) {
        AlertDialog(
            onDismissRequest = { showDeviceBackupDialog = false },
            title = { Text("Backup/restore on device") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Save an AES-256 encrypted JSON backup or a formatted plaintext JSON archive (all accounts, categories, budgets, repeat rules & double-entry transactions) to your phone storage, or import any previously saved .json file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showDeviceBackupDialog = false
                            onExportJsonBackup()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_json_row")
                    ) {
                        Text("Create Encrypted Backup (.json)")
                    }
                    OutlinedButton(
                        onClick = {
                            showDeviceBackupDialog = false
                            onExportFormattedJson()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_formatted_json_dialog_row")
                    ) {
                        Text("Export Formatted Ledger (.json)")
                    }
                    OutlinedButton(
                        onClick = {
                            showDeviceBackupDialog = false
                            onRestoreJsonBackup()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_json_row")
                    ) {
                        Text("Import / Restore JSON File")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeviceBackupDialog = false }) { Text("Close") }
            }
        )
    }

    // 3. Help (backup/restore) Dialog
    if (showBackupHelpDialog) {
        AlertDialog(
            onDismissRequest = { showBackupHelpDialog = false },
            title = { Text("Help (backup/restore)") },
            text = {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("• Double-Entry CSV Export/Import: Exports all Accounts (groups, balances, notes) and Double-Entry Transactions (Debit & Credit sides) in a single Excel-ready UTF-8 CSV, and imports full ledger or spreadsheet CSVs back.", style = MaterialTheme.typography.bodySmall)
                    Text("• Formatted JSON Export/Import: Saves a human-readable indented .json archive of all accounts, transactions, categories, budgets, and recurring rules for offline record-keeping, and imports either formatted or encrypted JSON files.", style = MaterialTheme.typography.bodySmall)
                    Text("• Encrypted Device & E-mail Backup: Saves an AES-256-GCM encrypted .json file to phone storage or opens Gmail/Email so you can send a protected copy to yourself.", style = MaterialTheme.typography.bodySmall)
                    Text("• Export / Import Photo Files: Packages all your attached receipt photos into a single .zip file so you can move receipts to a new device.", style = MaterialTheme.typography.bodySmall)
                    Text("• Email Cloud Backup: Every entry, account, category, budget, and repeat rule automatically syncs to your signed-in email so you can restore everything anytime on any phone.", style = MaterialTheme.typography.bodySmall)
                    Text("• Reset Options: 'Reset contents only' clears transactions and zeros balances while keeping your accounts & categories. 'A complete reset' restores the app to a fresh starter state.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showBackupHelpDialog = false }) { Text("Got it") }
            }
        )
    }

    // 4. A Complete Reset Confirmation Dialog
    if (showCompleteResetDialog) {
        AlertDialog(
            onDismissRequest = { showCompleteResetDialog = false },
            title = { Text("A complete reset") },
            text = {
                Text(
                    text = "This will permanently delete ALL transactions, custom accounts, categories, subcategories, budgets, repeat rules, and receipt photos, and restore default starter accounts and categories. Create a backup first if you need your data.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCompleteResetDialog = false
                        onCompleteReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralWarning, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_complete_reset")
                ) { Text("Reset Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showCompleteResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    // 5. Reset Contents Only Confirmation Dialog
    if (showContentsResetDialog) {
        AlertDialog(
            onDismissRequest = { showContentsResetDialog = false },
            title = { Text("Reset contents only") },
            text = {
                Text(
                    text = "This will delete all Transactions, Budgets, and Repeat rules and reset every account balance to ${CurrencyFormatter.symbol}0. Your custom Accounts, Categories, Subcategories, and Settings will remain untouched.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showContentsResetDialog = false
                        onResetContentsOnly()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralWarning, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_contents_reset")
                ) { Text("Clear Contents") }
            },
            dismissButton = {
                TextButton(onClick = { showContentsResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}
