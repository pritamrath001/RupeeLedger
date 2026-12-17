package com.example.ui.screens

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import com.example.data.model.KhataPartyType
import com.example.data.model.Account
import com.example.data.util.CurrencyFormatter
import com.example.data.util.LedgerDateUtils
import com.example.data.util.ReceiptStorage
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import kotlin.math.abs

data class KhataPartySummary(
    val party: KhataParty,
    val entries: List<KhataEntry>,
    val totalGavePaise: Long,
    val totalGotPaise: Long,
    val netBalancePaise: Long,
    val lastActivityMillis: Long
) {
    val isOverdue: Boolean
        get() {
            val due = party.dueDateMillis ?: return false
            return netBalancePaise > 0L && LedgerDateUtils.endOfDayMillis(due) < System.currentTimeMillis()
        }
}

fun buildKhataReminderMessage(
    partyName: String,
    netBalancePaise: Long,
    dueDateMillis: Long?
): String {
    val amountText = CurrencyFormatter.formatInr(abs(netBalancePaise))
    val dueLine = if (dueDateMillis != null) {
        " (Due: ${LedgerDateUtils.formatDateOnly(dueDateMillis)})"
    } else {
        ""
    }
    return if (netBalancePaise >= 0L) {
        "Namaste $partyName, gentle reminder: a balance of $amountText is pending towards your Khata account$dueLine. Please pay at your convenience. Thank you!"
    } else {
        "Namaste $partyName, update from my Khata ledger: your credit balance of $amountText is recorded$dueLine. Thank you!"
    }
}

fun launchKhataDialer(
    context: Context,
    phone: String,
    onSuppressNextRelock: () -> Unit
) {
    val digits = phone.filter { it.isDigit() || it == '+' }
    if (digits.isBlank()) {
        Toast.makeText(context, "Add a phone number for this party first", Toast.LENGTH_SHORT).show()
        return
    }
    onSuppressNextRelock()
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "Phone dialer unavailable", Toast.LENGTH_SHORT).show()
    }
}

fun launchKhataShareReminder(
    context: Context,
    party: KhataParty,
    netBalancePaise: Long,
    onSuppressNextRelock: () -> Unit,
    onReminded: () -> Unit
) {
    val msg = buildKhataReminderMessage(party.name, netBalancePaise, party.dueDateMillis)
    onSuppressNextRelock()
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Payment Reminder • ${party.name}")
        putExtra(Intent.EXTRA_TEXT, msg)
    }
    val chooser = Intent.createChooser(shareIntent, "Send Payment Reminder")
    runCatching {
        context.startActivity(chooser)
        onReminded()
    }.onFailure {
        Toast.makeText(context, "No sharing app found", Toast.LENGTH_SHORT).show()
    }
}

fun launchKhataSmsReminder(
    context: Context,
    party: KhataParty,
    netBalancePaise: Long,
    onSuppressNextRelock: () -> Unit,
    onReminded: () -> Unit
) {
    val digits = party.phone.filter { it.isDigit() || it == '+' }
    if (digits.isBlank()) {
        launchKhataShareReminder(context, party, netBalancePaise, onSuppressNextRelock, onReminded)
        return
    }
    val msg = buildKhataReminderMessage(party.name, netBalancePaise, party.dueDateMillis)
    onSuppressNextRelock()
    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits")).apply {
        putExtra("sms_body", msg)
    }
    runCatching {
        context.startActivity(smsIntent)
        onReminded()
    }.onFailure {
        launchKhataShareReminder(context, party, netBalancePaise, onSuppressNextRelock, onReminded)
    }
}

fun showKhataDatePicker(
    context: Context,
    initialMillis: Long,
    onSuppressNextRelock: () -> Unit,
    onPicked: (Long) -> Unit
) {
    val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
    onSuppressNextRelock()
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            onPicked(LedgerDateUtils.millisForDate(year, month + 1, dayOfMonth))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

@Composable
fun KhataPartyEditorDialog(
    existing: KhataParty?,
    defaultPartyType: KhataPartyType,
    onDismiss: () -> Unit,
    onSave: (party: KhataParty, openingAmountPaise: Long, openingType: KhataEntryType) -> Unit,
    onDelete: ((KhataParty) -> Unit)? = null,
    onSuppressNextRelock: () -> Unit = {}
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var partyType by remember(existing, defaultPartyType) {
        mutableStateOf(existing?.partyKind ?: defaultPartyType)
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var dueDateMillis by remember(existing) { mutableStateOf(existing?.dueDateMillis) }
    var openingAmountText by remember(existing) { mutableStateOf("") }
    var openingEntryType by remember(existing) {
        mutableStateOf(
            if (defaultPartyType == KhataPartyType.CUSTOMER) KhataEntryType.YOU_GAVE
            else KhataEntryType.YOU_GOT
        )
    }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Add Khata Party" else "Edit ${existing.name}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KhataPartyType.entries.forEach { kind ->
                        val selected = partyType == kind
                        FilterChip(
                            selected = selected,
                            onClick = { partyType = kind },
                            label = { Text(kind.label, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("khata_party_type_${kind.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("${partyType.label} Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("khata_party_name_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(20) },
                    label = { Text("Mobile Number (for Call & Reminder)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("khata_party_phone_input")
                )

                if (existing == null) {
                    OutlinedTextField(
                        value = openingAmountText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) openingAmountText = clean
                        },
                        label = { Text("Opening Balance (Optional • ${CurrencyFormatter.symbol})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val parsedOpening = openingAmountText.toDoubleOrNull() ?: 0.0
                    if (parsedOpening > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = openingEntryType == KhataEntryType.YOU_GAVE,
                                onClick = { openingEntryType = KhataEntryType.YOU_GAVE },
                                label = { Text("You Gave (Get)", color = ledgerColors.expense) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = openingEntryType == KhataEntryType.YOU_GOT,
                                onClick = { openingEntryType = KhataEntryType.YOU_GOT },
                                label = { Text("You Got (Give)", color = ledgerColors.positive) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showKhataDatePicker(
                                context = context,
                                initialMillis = dueDateMillis ?: (System.currentTimeMillis() + 7L * 86_400_000L),
                                onSuppressNextRelock = onSuppressNextRelock,
                                onPicked = { dueDateMillis = it }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = dueDateMillis?.let { "Due: ${LedgerDateUtils.formatDateOnly(it)}" }
                                ?: "Set Collection Due Date",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (dueDateMillis != null) {
                        IconButton(onClick = { dueDateMillis = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear due date")
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Address / GST / Note (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ledgerColors.expense),
                        border = BorderStroke(1.dp, ledgerColors.expense.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("khata_delete_party_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Party & Entries")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isBlank()) return@Button
                    val openingPaise = openingAmountText.toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?.let { CurrencyFormatter.rupeesToPaise(it) }
                        ?: 0L
                    val target = (existing ?: KhataParty()).copy(
                        name = trimmed,
                        phone = phone.trim(),
                        partyType = partyType.name,
                        note = note.trim(),
                        dueDateMillis = dueDateMillis
                    )
                    onSave(target, openingPaise, openingEntryType)
                },
                enabled = name.trim().isNotBlank(),
                modifier = Modifier.testTag("khata_save_party_btn")
            ) {
                Text(if (existing == null) "Save Party" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text("This removes ${existing.name} and all their Khata entries permanently.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(existing)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.expense)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun KhataEntryEditorDialog(
    party: KhataParty,
    existing: KhataEntry?,
    initialEntryType: KhataEntryType,
    initialAmountPaise: Long = 0L,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (entry: KhataEntry, alsoRecordAccountId: String?) -> Unit,
    onDelete: ((KhataEntry) -> Unit)? = null,
    onSuppressNextRelock: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current

    var entryType by remember(existing, initialEntryType) {
        mutableStateOf(existing?.khataEntryType ?: initialEntryType)
    }
    var amountText by remember(existing, initialAmountPaise) {
        mutableStateOf(
            when {
                existing != null && existing.amountPaise > 0L -> CurrencyFormatter.paiseToInputString(existing.amountPaise)
                initialAmountPaise > 0L -> CurrencyFormatter.paiseToInputString(initialAmountPaise)
                else -> ""
            }
        )
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var billNumber by remember(existing) { mutableStateOf(existing?.billNumber.orEmpty()) }
    var paymentMode by remember(existing) { mutableStateOf(existing?.paymentMode?.ifBlank { "Udhar / Credit" } ?: "Udhar / Credit") }
    var occurredAtMillis by remember(existing) { mutableLongStateOf(existing?.occurredAtMillis ?: System.currentTimeMillis()) }
    var attachmentUri by remember(existing) { mutableStateOf(existing?.attachmentUri) }
    var alsoRecordInAccount by remember { mutableStateOf(false) }
    var selectedAccountId by remember(accounts) { mutableStateOf(accounts.firstOrNull()?.id) }
    var confirmDelete by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = ReceiptStorage.copyPickedImageToInternal(context, uri)
                if (savedPath != null) {
                    attachmentUri = savedPath
                } else {
                    Toast.makeText(context, "Could not attach bill photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val modes = listOf("Udhar / Credit", "Cash", "UPI", "Bank")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (existing == null) "New Entry • ${party.name}" else "Edit Entry • ${party.name}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = party.partyKind.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val gaveSelected = entryType == KhataEntryType.YOU_GAVE
                    Surface(
                        color = if (gaveSelected) ledgerColors.expenseContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (gaveSelected) 1.5.dp else 1.dp,
                            color = if (gaveSelected) ledgerColors.expense else ledgerColors.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { entryType = KhataEntryType.YOU_GAVE }
                            .testTag("khata_entry_type_gave")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "YOU GAVE",
                                fontWeight = FontWeight.Bold,
                                color = if (gaveSelected) ledgerColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val gotSelected = entryType == KhataEntryType.YOU_GOT
                    Surface(
                        color = if (gotSelected) ledgerColors.positive.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (gotSelected) 1.5.dp else 1.dp,
                            color = if (gotSelected) ledgerColors.positive else ledgerColors.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { entryType = KhataEntryType.YOU_GOT }
                            .testTag("khata_entry_type_got")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "YOU GOT",
                                fontWeight = FontWeight.Bold,
                                color = if (gotSelected) ledgerColors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() || it == '.' }
                        if (clean.count { it == '.' } <= 1) amountText = clean
                    },
                    label = { Text("Amount (${CurrencyFormatter.symbol}) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("khata_entry_amount_input")
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Enter Details (Item name, quantity, notes)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("khata_entry_note_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = billNumber,
                        onValueChange = { billNumber = it.take(30) },
                        label = { Text("Bill #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            showKhataDatePicker(
                                context = context,
                                initialMillis = occurredAtMillis,
                                onSuppressNextRelock = onSuppressNextRelock,
                                onPicked = { occurredAtMillis = it }
                            )
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(LedgerDateUtils.formatDateOnly(occurredAtMillis), maxLines = 1)
                    }
                }

                Text(
                    text = "Payment Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    modes.forEach { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = { paymentMode = mode },
                            label = { Text(mode) }
                        )
                    }
                }

                // Bill Photo Attachment
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSuppressNextRelock()
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (attachmentUri == null) "Attach Bill Photo" else "Change Photo")
                    }
                    if (!attachmentUri.isNullOrBlank()) {
                        val file = ReceiptStorage.resolveReceiptFile(attachmentUri)
                        if (file != null) {
                            AsyncImage(
                                model = file,
                                contentDescription = "Bill photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        IconButton(onClick = { attachmentUri = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove bill photo")
                        }
                    }
                }

                // Optional Double-Entry Cash/Bank Account Sync on new entry
                if (existing == null && accounts.isNotEmpty()) {
                    HorizontalDivider(color = ledgerColors.cardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Also record in Cash/Bank Ledger",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (entryType == KhataEntryType.YOU_GOT) "Adds income to selected account" else "Deducts expense from selected account",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alsoRecordInAccount,
                            onCheckedChange = { alsoRecordInAccount = it }
                        )
                    }
                    if (alsoRecordInAccount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedAccountId == acc.id,
                                    onClick = { selectedAccountId = acc.id },
                                    label = { Text(acc.name) }
                                )
                            }
                        }
                    }
                }

                if (existing != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ledgerColors.expense),
                        border = BorderStroke(1.dp, ledgerColors.expense.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Entry")
                    }
                }
            }
        },
        confirmButton = {
            val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val paise = CurrencyFormatter.rupeesToPaise(parsedAmount)
                    if (paise <= 0L) return@Button
                    val target = (existing ?: KhataEntry()).copy(
                        partyId = party.id,
                        entryType = entryType.name,
                        amountPaise = paise,
                        note = note.trim(),
                        billNumber = billNumber.trim(),
                        paymentMode = paymentMode,
                        attachmentUri = attachmentUri,
                        occurredAtMillis = occurredAtMillis
                    )
                    val syncAcc = if (existing == null && alsoRecordInAccount) selectedAccountId else null
                    onSave(target, syncAcc)
                },
                enabled = parsedAmount > 0.0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (entryType == KhataEntryType.YOU_GAVE) ledgerColors.expense else ledgerColors.positive
                ),
                modifier = Modifier.testTag("khata_save_entry_btn")
            ) {
                Text(if (existing == null) "Save" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this Khata entry?") },
            text = { Text("This will remove ${CurrencyFormatter.formatInr(existing.amountPaise)} (${existing.khataEntryType.label}) and recalculate balance.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(existing)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.expense)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun KhataReportsAndRemindersDialog(
    summaries: List<KhataPartySummary>,
    onDismiss: () -> Unit,
    onExportAllCsv: () -> Unit,
    onSelectParty: (String) -> Unit,
    onRemindShare: (KhataPartySummary) -> Unit,
    onRemindSms: (KhataPartySummary) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val totalToGet = summaries.filter { it.netBalancePaise > 0L }.sumOf { it.netBalancePaise }
    val totalToGive = summaries.filter { it.netBalancePaise < 0L }.sumOf { abs(it.netBalancePaise) }
    val reminderList = remember(summaries) {
        summaries
            .filter { it.netBalancePaise > 0L }
            .sortedWith(
                compareByDescending<KhataPartySummary> { it.isOverdue }
                    .thenBy { it.party.dueDateMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.netBalancePaise }
            )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Khata Reports & Reminders", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, ledgerColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("YOU WILL GET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = CurrencyFormatter.formatInr(totalToGet),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.positive
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("YOU WILL GIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = CurrencyFormatter.formatInr(totalToGive),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.expense
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onExportAllCsv,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("khata_export_csv_btn")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export All Khata Entries (CSV / Excel)")
                }

                Text(
                    text = "Collection Due List (${reminderList.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                if (reminderList.isEmpty()) {
                    Text(
                        text = "No pending collections right now. All parties are settled!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(reminderList, key = { it.party.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (item.isOverdue) ledgerColors.expense.copy(alpha = 0.45f) else ledgerColors.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectParty(item.party.id)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.party.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(CurrencyFormatter.formatInr(item.netBalancePaise))
                                                item.party.dueDateMillis?.let { due ->
                                                    append(if (item.isOverdue) " • Overdue (${LedgerDateUtils.formatDateOnly(due)})" else " • Due ${LedgerDateUtils.formatDateOnly(due)}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.isOverdue) ledgerColors.expense else ledgerColors.positive
                                        )
                                    }
                                    IconButton(onClick = { onRemindSms(item) }) {
                                        Icon(Icons.Rounded.Sms, contentDescription = "SMS reminder", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { onRemindShare(item) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share reminder", tint = ledgerColors.positive)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
