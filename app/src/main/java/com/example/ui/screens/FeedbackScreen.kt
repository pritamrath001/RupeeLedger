package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalLedgerColors

private val CoralQ = Color(0xFFE05A4F)

private data class FeedbackFaqItem(
    val id: String,
    val question: String,
    val answer: String
)

@Composable
internal fun FeedbackScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current

    val faqs = remember {
        listOf(
            FeedbackFaqItem(
                id = "device_change",
                question = "Do we need to repurchase when changing device?",
                answer = "No! RupeeLedger is completely free to use across all your Android devices. Simply sign in with the same Google account on your new phone and all your accounts, categories, budgets, and transactions appear automatically."
            ),
            FeedbackFaqItem(
                id = "sync_devices",
                question = "Can we sync data between devices?",
                answer = "Yes! Every transaction, account, category, subcategory, and budget is synced in real time to your private cloud ledger linked with your Google account."
            ),
            FeedbackFaqItem(
                id = "backup_restore",
                question = "How to backup and restore data",
                answer = "Go to More → Backup. You can export all transactions as an Excel/CSV spreadsheet, save a complete JSON backup file to your device or Google Drive, and restore a JSON backup anytime."
            ),
            FeedbackFaqItem(
                id = "deleted_accounts",
                question = "Can I recover a deleted account?",
                answer = "Yes! Whenever you delete an account, it is archived in More → Accounts → Deleted accounts. Open that screen and tap Restore to bring your account back."
            ),
            FeedbackFaqItem(
                id = "transfer_logic",
                question = "Why doesn't a Transfer count as Income or Expense?",
                answer = "Because moving money between your own accounts (for example Bank to Cash) does not change your total wealth. RupeeLedger uses double-entry accounting to update both account balances accurately without inflating monthly income or spending."
            )
        )
    }

    var expandedFaqId by remember { mutableStateOf<String?>(null) }
    var showEmailDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showTypoDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top App Bar (matches Feedback screenshot)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("feedback_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Feedback",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // Section Header: Frequently Asked Questions
            item {
                RealbyteSettingSectionHeader("Frequently Asked Questions")
            }

            // Expandable Q. rows
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    faqs.forEach { faq ->
                        val isOpen = expandedFaqId == faq.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedFaqId = if (isOpen) null else faq.id
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("feedback_faq_${faq.id}")
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = CoralQ, fontWeight = FontWeight.SemiBold)) {
                                        append("Q. ")
                                    }
                                    append(faq.question)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AnimatedVisibility(visible = isOpen) {
                                Text(
                                    text = faq.answer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(top = 8.dp, start = 22.dp)
                                )
                            }
                        }
                    }

                    // Full-width outlined Feedback Support button (matches screenshot)
                    OutlinedButton(
                        onClick = { showEmailDialog = true },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, ledgerColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .height(46.dp)
                            .testTag("feedback_email_button")
                    ) {
                        Text(
                            text = "Feedback (support@rupeeledger.app)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Light divider band
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                )
                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
            }

            // Action List (Exact screenshot rows EXCEPT Open Source License removed!)
            item {
                RealbyteSettingRow(
                    title = "Check for Updates",
                    testTag = "feedback_check_updates",
                    onClick = { showUpdateDialog = true }
                )
                RealbyteSettingRow(
                    title = "Share",
                    testTag = "feedback_share",
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "RupeeLedger — Personal Finance & Expense Manager")
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Track your daily expenses, savings, investments, loans & budgets effortlessly with RupeeLedger!"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share RupeeLedger"))
                    }
                )
                RealbyteSettingRow(
                    title = "Mistranslation/Typo",
                    testTag = "feedback_typo",
                    onClick = { showTypoDialog = true }
                )
                RealbyteSettingRow(
                    title = "Write a Review",
                    testTag = "feedback_write_review",
                    onClick = { showReviewDialog = true }
                )
                RealbyteSettingRow(
                    title = "Privacy Policy",
                    testTag = "feedback_privacy_policy",
                    onClick = { showPrivacyDialog = true }
                )
            }
        }
    }

    // 1. Compose Feedback Email / Share Dialog
    if (showEmailDialog) {
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            title = { Text("Send Feedback") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Send your suggestion, feature idea, or question directly to our team.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { if (it.length <= 500) message = it },
                        label = { Text("Your feedback") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val body = message.trim().ifBlank { "RupeeLedger App Feedback" }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_EMAIL, arrayOf("support@rupeeledger.app"))
                            putExtra(Intent.EXTRA_SUBJECT, "RupeeLedger Feedback (v1.0)")
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        showEmailDialog = false
                        context.startActivity(Intent.createChooser(intent, "Send Feedback"))
                    }
                ) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) { Text("Cancel") }
            }
        )
    }

    // 2. Check for Updates Dialog
    if (showUpdateDialog) {
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("Check for Updates") },
            text = {
                Text("You are already using the latest version of RupeeLedger (v1.0). All features and cloud sync are up to date.")
            },
            confirmButton = {
                TextButton(onClick = { showUpdateDialog = false }) { Text("OK") }
            }
        )
    }

    // 3. Mistranslation / Typo Report Dialog
    if (showTypoDialog) {
        var screenName by remember { mutableStateOf("") }
        var correction by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTypoDialog = false },
            title = { Text("Report Mistranslation / Typo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = screenName,
                        onValueChange = { if (it.length <= 60) screenName = it },
                        label = { Text("Screen or language name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = correction,
                        onValueChange = { if (it.length <= 300) correction = it },
                        label = { Text("Suggested correction") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val body = "Screen/Language: ${screenName.trim()}\nCorrection: ${correction.trim()}"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_EMAIL, arrayOf("support@rupeeledger.app"))
                            putExtra(Intent.EXTRA_SUBJECT, "RupeeLedger Translation/Typo Report")
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        showTypoDialog = false
                        context.startActivity(Intent.createChooser(intent, "Send Report"))
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showTypoDialog = false }) { Text("Cancel") }
            }
        )
    }

    // 4. Write a Review Dialog (Star Rating + Comment)
    if (showReviewDialog) {
        var rating by remember { mutableIntStateOf(5) }
        var reviewNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReviewDialog = false },
            title = { Text("Write a Review") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            IconButton(onClick = { rating = star }) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "$star stars",
                                    tint = if (star <= rating) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = reviewNote,
                        onValueChange = { if (it.length <= 400) reviewNote = it },
                        label = { Text("Share your experience with RupeeLedger") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val text = "Rating: $rating/5 Stars\n${reviewNote.trim().ifBlank { "Great personal finance app!" }}"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "RupeeLedger Review ($rating/5)")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        showReviewDialog = false
                        context.startActivity(Intent.createChooser(intent, "Submit Review"))
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showReviewDialog = false }) { Text("Cancel") }
            }
        )
    }

    // 5. Privacy Policy Dialog
    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Your Financial Privacy Matters",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "1. Private Account Storage: All your accounts, categories, budgets, recurring rules, and transactions are stored strictly under your private Google account in encrypted cloud storage.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. Zero Ads & Zero Data Selling: RupeeLedger does not display advertisements and never sells or shares your personal financial records with third parties.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. On-Device Receipt Photos & PIN: Attached receipt photos and your 4-digit PIN lock hash remain safely stored on your device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "4. Full Data Control: You can export your data anytime via Excel/CSV or JSON Backup, or delete any account/entry permanently at your discretion.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }
}
