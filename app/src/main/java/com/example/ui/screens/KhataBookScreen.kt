package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.KhataEntry
import com.example.data.model.KhataEntryType
import com.example.data.model.KhataParty
import com.example.data.model.KhataPartyType
import com.example.data.model.Account
import com.example.data.util.CurrencyFormatter
import com.example.data.util.KhataStatementPdfManager
import com.example.data.util.KhataStatementReportData
import com.example.data.util.KhataStatementRow
import com.example.data.util.LedgerDateUtils
import com.example.data.util.ReceiptStorage
import com.example.ui.theme.LocalLedgerColors
import kotlin.math.abs

private enum class KhataFilterOption(val label: String) {
    ALL("All"),
    YOU_WILL_GET("You'll Get"),
    YOU_WILL_GIVE("You'll Give"),
    DUE_SOON("Due / Overdue"),
    SETTLED("Settled")
}

private enum class KhataSortOption(val label: String) {
    RECENT("Recent"),
    HIGHEST("Highest"),
    NAME("A-Z")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataBookScreen(
    parties: List<KhataParty>,
    entries: List<KhataEntry>,
    accounts: List<Account>,
    onBack: () -> Unit,
    onSaveParty: (KhataParty, Long, KhataEntryType, (String) -> Unit) -> Unit,
    onDeleteParty: (KhataParty, () -> Unit) -> Unit,
    onSaveEntry: (KhataEntry, String?, String, () -> Unit) -> Unit,
    onDeleteEntry: (KhataEntry, () -> Unit) -> Unit,
    onMarkReminded: (String) -> Unit,
    onExportPartyPdf: (KhataStatementReportData) -> Unit,
    onPrintPartyPdf: (KhataStatementReportData) -> Unit,
    onExportAllKhataCsv: () -> Unit,
    onSuppressNextRelock: () -> Unit
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current

    var selectedPartyId by remember { mutableStateOf<String?>(null) }
    var activePartyTab by remember { mutableStateOf(KhataPartyType.CUSTOMER) }
    var searchQuery by remember { mutableStateOf("") }
    var filterOption by remember { mutableStateOf(KhataFilterOption.ALL) }
    var sortOption by remember { mutableStateOf(KhataSortOption.RECENT) }

    var showPartyDialog by remember { mutableStateOf(false) }
    var editingParty by remember { mutableStateOf<KhataParty?>(null) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<KhataEntry?>(null) }
    var draftEntryType by remember { mutableStateOf(KhataEntryType.YOU_GAVE) }
    var draftEntryAmountPaise by remember { mutableStateOf(0L) }
    var showReportsDialog by remember { mutableStateOf(false) }
    var previewPhotoPath by remember { mutableStateOf<String?>(null) }

    val entriesByParty = remember(entries) { entries.groupBy { it.partyId } }
    val summaries = remember(parties, entriesByParty) {
        parties.map { p ->
            val partyEntries = entriesByParty[p.id].orEmpty()
            var gave = 0L
            var got = 0L
            var lastAct = p.updatedAtMillis
            partyEntries.forEach { e ->
                if (e.khataEntryType == KhataEntryType.YOU_GAVE) gave += e.amountPaise else got += e.amountPaise
                if (e.occurredAtMillis > lastAct) lastAct = e.occurredAtMillis
            }
            KhataPartySummary(
                party = p,
                entries = partyEntries,
                totalGavePaise = gave,
                totalGotPaise = got,
                netBalancePaise = gave - got,
                lastActivityMillis = lastAct
            )
        }
    }

    val selectedSummary = remember(summaries, selectedPartyId) {
        selectedPartyId?.let { id -> summaries.firstOrNull { it.party.id == id } }
    }

    BackHandler {
        if (selectedSummary != null) {
            selectedPartyId = null
        } else {
            onBack()
        }
    }

    if (selectedSummary != null) {
        KhataPartyDetailView(
            summary = selectedSummary,
            onBack = { selectedPartyId = null },
            onEditParty = {
                editingParty = selectedSummary.party
                showPartyDialog = true
            },
            onSetDueDate = {
                showKhataDatePicker(
                    context = context,
                    initialMillis = selectedSummary.party.dueDateMillis ?: (System.currentTimeMillis() + 7L * 86_400_000L),
                    onSuppressNextRelock = onSuppressNextRelock,
                    onPicked = { picked ->
                        onSaveParty(selectedSummary.party.copy(dueDateMillis = picked), 0L, KhataEntryType.YOU_GAVE) {}
                    }
                )
            },
            onCall = { launchKhataDialer(context, selectedSummary.party.phone, onSuppressNextRelock) },
            onRemindShare = {
                launchKhataShareReminder(
                    context = context,
                    party = selectedSummary.party,
                    netBalancePaise = selectedSummary.netBalancePaise,
                    onSuppressNextRelock = onSuppressNextRelock,
                    onReminded = { onMarkReminded(selectedSummary.party.id) }
                )
            },
            onRemindSms = {
                launchKhataSmsReminder(
                    context = context,
                    party = selectedSummary.party,
                    netBalancePaise = selectedSummary.netBalancePaise,
                    onSuppressNextRelock = onSuppressNextRelock,
                    onReminded = { onMarkReminded(selectedSummary.party.id) }
                )
            },
            onExportPdf = {
                onExportPartyPdf(KhataStatementReportData(selectedSummary.party, selectedSummary.entries))
            },
            onPrintPdf = {
                onPrintPartyPdf(KhataStatementReportData(selectedSummary.party, selectedSummary.entries))
            },
            onSettleUp = {
                val net = selectedSummary.netBalancePaise
                if (net != 0L) {
                    editingEntry = null
                    draftEntryType = if (net > 0L) KhataEntryType.YOU_GOT else KhataEntryType.YOU_GAVE
                    draftEntryAmountPaise = abs(net)
                    showEntryDialog = true
                }
            },
            onAddEntry = { type ->
                editingEntry = null
                draftEntryType = type
                draftEntryAmountPaise = 0L
                showEntryDialog = true
            },
            onEditEntry = { entry ->
                editingEntry = entry
                draftEntryType = entry.khataEntryType
                draftEntryAmountPaise = entry.amountPaise
                showEntryDialog = true
            },
            onViewPhoto = { path -> previewPhotoPath = path }
        )
    } else {
        val customersCount = summaries.count { it.party.partyKind == KhataPartyType.CUSTOMER }
        val suppliersCount = summaries.count { it.party.partyKind == KhataPartyType.SUPPLIER }
        val tabSummaries = remember(summaries, activePartyTab) {
            summaries.filter { it.party.partyKind == activePartyTab }
        }
        val tabToGet = tabSummaries.filter { it.netBalancePaise > 0L }.sumOf { it.netBalancePaise }
        val tabToGive = tabSummaries.filter { it.netBalancePaise < 0L }.sumOf { abs(it.netBalancePaise) }
        val overdueCount = summaries.count { it.isOverdue }

        val visibleParties = remember(tabSummaries, searchQuery, filterOption, sortOption) {
            val q = searchQuery.trim().lowercase()
            val filtered = tabSummaries.filter { s ->
                val matchesSearch = q.isEmpty() ||
                    s.party.name.lowercase().contains(q) ||
                    s.party.phone.lowercase().contains(q) ||
                    s.party.note.lowercase().contains(q)
                val matchesFilter = when (filterOption) {
                    KhataFilterOption.ALL -> true
                    KhataFilterOption.YOU_WILL_GET -> s.netBalancePaise > 0L
                    KhataFilterOption.YOU_WILL_GIVE -> s.netBalancePaise < 0L
                    KhataFilterOption.DUE_SOON -> s.party.dueDateMillis != null && s.netBalancePaise != 0L
                    KhataFilterOption.SETTLED -> s.netBalancePaise == 0L
                }
                matchesSearch && matchesFilter
            }
            when (sortOption) {
                KhataSortOption.RECENT -> filtered.sortedByDescending { it.lastActivityMillis }
                KhataSortOption.HIGHEST -> filtered.sortedByDescending { abs(it.netBalancePaise) }
                KhataSortOption.NAME -> filtered.sortedBy { it.party.name.lowercase() }
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("khata_back_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text("Khata Book", fontWeight = FontWeight.Bold)
                            Text(
                                text = "${parties.size} parties • ${entries.size} entries",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showReportsDialog = true },
                            modifier = Modifier.testTag("khata_reports_btn")
                        ) {
                            Icon(Icons.Rounded.Assessment, contentDescription = "Khata Reports & Reminders")
                        }
                        IconButton(
                            onClick = {
                                editingParty = null
                                showPartyDialog = true
                            },
                            modifier = Modifier.testTag("khata_add_party_top_btn")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = "Add Party")
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingParty = null
                        showPartyDialog = true
                    },
                    icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                    text = { Text("Add ${activePartyTab.label}") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("khata_add_party_fab")
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TabRow(
                    selectedTabIndex = activePartyTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = activePartyTab == KhataPartyType.CUSTOMER,
                        onClick = { activePartyTab = KhataPartyType.CUSTOMER },
                        text = { Text("Customers ($customersCount)", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("khata_tab_customers")
                    )
                    Tab(
                        selected = activePartyTab == KhataPartyType.SUPPLIER,
                        onClick = { activePartyTab = KhataPartyType.SUPPLIER },
                        text = { Text("Suppliers ($suppliersCount)", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("khata_tab_suppliers")
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ledgerColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("YOU WILL GET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = CurrencyFormatter.formatInr(tabToGet),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.positive
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text("YOU WILL GIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = CurrencyFormatter.formatInr(tabToGive),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.expense
                                        )
                                    }
                                }
                                HorizontalDivider(color = ledgerColors.cardBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val netTab = tabToGet - tabToGive
                                    Text(
                                        text = when {
                                            netTab > 0L -> "Net: You'll get ${CurrencyFormatter.formatInr(netTab)}"
                                            netTab < 0L -> "Net: You'll give ${CurrencyFormatter.formatInr(abs(netTab))}"
                                            else -> "Net: Balanced ₹0"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (netTab >= 0L) ledgerColors.positive else ledgerColors.expense
                                    )
                                    TextButton(onClick = { showReportsDialog = true }) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (overdueCount > 0) "$overdueCount Overdue" else "Reports & CSV")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search ${activePartyTab.label.lowercase()} by name or phone") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("khata_search_input")
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KhataFilterOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = filterOption == opt,
                                    onClick = { filterOption = opt },
                                    label = { Text(opt.label) }
                                )
                            }
                            FilterChip(
                                selected = sortOption != KhataSortOption.RECENT,
                                onClick = {
                                    sortOption = KhataSortOption.entries[(sortOption.ordinal + 1) % KhataSortOption.entries.size]
                                },
                                leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Sort: ${sortOption.label}") }
                            )
                        }
                    }

                    if (visibleParties.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = if (tabSummaries.isEmpty()) "No ${activePartyTab.label}s in your Khata yet" else "No matching parties found",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Add customers or suppliers to track Udhar (You Gave / You Got), due dates, payment reminders & PDF statements.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(visibleParties, key = { it.party.id }) { item ->
                            KhataPartyCard(
                                summary = item,
                                onClick = { selectedPartyId = item.party.id },
                                onCall = { launchKhataDialer(context, item.party.phone, onSuppressNextRelock) },
                                onRemind = {
                                    launchKhataShareReminder(
                                        context = context,
                                        party = item.party,
                                        netBalancePaise = item.netBalancePaise,
                                        onSuppressNextRelock = onSuppressNextRelock,
                                        onReminded = { onMarkReminded(item.party.id) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPartyDialog) {
        KhataPartyEditorDialog(
            existing = editingParty,
            defaultPartyType = activePartyTab,
            onDismiss = {
                showPartyDialog = false
                editingParty = null
            },
            onSave = { party, openingPaise, openingType ->
                onSaveParty(party, openingPaise, openingType) { savedId ->
                    showPartyDialog = false
                    editingParty = null
                    if (selectedPartyId == null && party.id.isBlank()) {
                        selectedPartyId = savedId
                    }
                }
            },
            onDelete = editingParty?.let { target ->
                {
                    onDeleteParty(target) {
                        showPartyDialog = false
                        editingParty = null
                        if (selectedPartyId == target.id) {
                            selectedPartyId = null
                        }
                    }
                }
            },
            onSuppressNextRelock = onSuppressNextRelock
        )
    }

    val targetParty = selectedSummary?.party
    if (showEntryDialog && targetParty != null) {
        KhataEntryEditorDialog(
            party = targetParty,
            existing = editingEntry,
            initialEntryType = draftEntryType,
            initialAmountPaise = draftEntryAmountPaise,
            accounts = accounts,
            onDismiss = {
                showEntryDialog = false
                editingEntry = null
                draftEntryAmountPaise = 0L
            },
            onSave = { entry, syncAccId ->
                onSaveEntry(entry, syncAccId, targetParty.name) {
                    showEntryDialog = false
                    editingEntry = null
                    draftEntryAmountPaise = 0L
                }
            },
            onDelete = editingEntry?.let { entryToDelete ->
                {
                    onDeleteEntry(entryToDelete) {
                        showEntryDialog = false
                        editingEntry = null
                    }
                }
            },
            onSuppressNextRelock = onSuppressNextRelock
        )
    }

    if (showReportsDialog) {
        KhataReportsAndRemindersDialog(
            summaries = summaries,
            onDismiss = { showReportsDialog = false },
            onExportAllCsv = onExportAllKhataCsv,
            onSelectParty = { id -> selectedPartyId = id },
            onRemindShare = { item ->
                launchKhataShareReminder(
                    context = context,
                    party = item.party,
                    netBalancePaise = item.netBalancePaise,
                    onSuppressNextRelock = onSuppressNextRelock,
                    onReminded = { onMarkReminded(item.party.id) }
                )
            },
            onRemindSms = { item ->
                launchKhataSmsReminder(
                    context = context,
                    party = item.party,
                    netBalancePaise = item.netBalancePaise,
                    onSuppressNextRelock = onSuppressNextRelock,
                    onReminded = { onMarkReminded(item.party.id) }
                )
            }
        )
    }

    previewPhotoPath?.let { path ->
        val file = ReceiptStorage.resolveReceiptFile(path)
        AlertDialog(
            onDismissRequest = { previewPhotoPath = null },
            title = { Text("Attached Bill Photo") },
            text = {
                if (file != null) {
                    AsyncImage(
                        model = file,
                        contentDescription = "Full bill photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Text("Bill photo file not available on this device.")
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPhotoPath = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun KhataPartyCard(
    summary: KhataPartySummary,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onRemind: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val party = summary.party
    val initials = party.name.trim().split(" ").filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "K" }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (summary.isOverdue) ledgerColors.expense.copy(alpha = 0.45f) else ledgerColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("khata_party_card_${party.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = party.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildString {
                    if (party.phone.isNotBlank()) append(party.phone)
                    else append(party.partyKind.label)
                    append(" • ${summary.entries.size} entries")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                party.dueDateMillis?.let { due ->
                    if (summary.netBalancePaise != 0L) {
                        Text(
                            text = if (summary.isOverdue) "Overdue • ${LedgerDateUtils.formatDateOnly(due)}" else "Due ${LedgerDateUtils.formatDateOnly(due)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (summary.isOverdue) ledgerColors.expense else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                val net = summary.netBalancePaise
                val amtColor = when {
                    net > 0L -> ledgerColors.positive
                    net < 0L -> ledgerColors.expense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = CurrencyFormatter.formatInr(abs(net)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amtColor
                )
                Text(
                    text = when {
                        net > 0L -> "You'll get"
                        net < 0L -> "You'll give"
                        else -> "Settled"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = amtColor
                )
            }
            if (party.phone.isNotBlank() || summary.netBalancePaise > 0L) {
                Spacer(Modifier.width(2.dp))
                if (summary.netBalancePaise > 0L) {
                    IconButton(onClick = onRemind) {
                        Icon(Icons.Rounded.Share, contentDescription = "Send reminder", tint = ledgerColors.positive)
                    }
                } else if (party.phone.isNotBlank()) {
                    IconButton(onClick = onCall) {
                        Icon(Icons.Rounded.Call, contentDescription = "Call party", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KhataPartyDetailView(
    summary: KhataPartySummary,
    onBack: () -> Unit,
    onEditParty: () -> Unit,
    onSetDueDate: () -> Unit,
    onCall: () -> Unit,
    onRemindShare: () -> Unit,
    onRemindSms: () -> Unit,
    onExportPdf: () -> Unit,
    onPrintPdf: () -> Unit,
    onSettleUp: () -> Unit,
    onAddEntry: (KhataEntryType) -> Unit,
    onEditEntry: (KhataEntry) -> Unit,
    onViewPhoto: (String) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val party = summary.party
    val rowsDesc = remember(summary.entries) {
        KhataStatementPdfManager.buildRowsWithRunningBalance(summary.entries).asReversed()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("khata_party_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to parties")
                    }
                },
                title = {
                    Column {
                        Text(party.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = buildString {
                                append(party.partyKind.label)
                                if (party.phone.isNotBlank()) append(" • ${party.phone}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onEditParty) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit party")
                    }
                    IconButton(onClick = onExportPdf, modifier = Modifier.testTag("khata_party_pdf_btn")) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Download PDF statement")
                    }
                    IconButton(onClick = onPrintPdf) {
                        Icon(Icons.Rounded.Print, contentDescription = "Print statement")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { onAddEntry(KhataEntryType.YOU_GAVE) },
                        colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.expense),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("khata_btn_you_gave")
                    ) {
                        Text("YOU GAVE ${CurrencyFormatter.symbol}", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onAddEntry(KhataEntryType.YOU_GOT) },
                        colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.positive),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("khata_btn_you_got")
                    ) {
                        Text("YOU GOT ${CurrencyFormatter.symbol}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ledgerColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val net = summary.netBalancePaise
                    val statusColor = when {
                        net > 0L -> ledgerColors.positive
                        net < 0L -> ledgerColors.expense
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = when {
                                    net > 0L -> "You will get"
                                    net < 0L -> "You will give"
                                    else -> "Account settled"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = CurrencyFormatter.formatInr(abs(net)),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        if (net != 0L) {
                            OutlinedButton(onClick = onSettleUp, modifier = Modifier.heightIn(min = 48.dp)) {
                                Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Settle Up")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = party.dueDateMillis != null,
                            onClick = onSetDueDate,
                            leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(party.dueDateMillis?.let { "Due: ${LedgerDateUtils.formatDateOnly(it)}" } ?: "Set Due Date")
                            }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onCall,
                            leadingIcon = { Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Call") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onRemindShare,
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Remind") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onRemindSms,
                            leadingIcon = { Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("SMS") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onExportPdf,
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("PDF") }
                        )
                    }
                }
            }

            // Two-column Khatabook Ledger Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ENTRIES (${rowsDesc.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
                Text("YOU GAVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ledgerColors.expense, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                Text("YOU GOT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ledgerColors.positive, textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
            }

            if (rowsDesc.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No entries recorded for ${party.name} yet.\nTap YOU GAVE or YOU GOT below to start.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rowsDesc, key = { it.entry.id }) { row ->
                        KhataEntryLedgerRow(
                            row = row,
                            onClick = { onEditEntry(row.entry) },
                            onViewPhoto = { path -> onViewPhoto(path) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KhataEntryLedgerRow(
    row: KhataStatementRow,
    onClick: () -> Unit,
    onViewPhoto: (String) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val e = row.entry
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ledgerColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${LedgerDateUtils.formatDateOnly(e.occurredAtMillis)} • ${LedgerDateUtils.formatTimeOnly(e.occurredAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = row.details,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val runLabel = when {
                        row.runningNetPaise > 0L -> "Bal: ${CurrencyFormatter.formatInr(row.runningNetPaise)} Get"
                        row.runningNetPaise < 0L -> "Bal: ${CurrencyFormatter.formatInr(abs(row.runningNetPaise))} Give"
                        else -> "Bal: ₹0 Settled"
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = runLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    e.attachmentUri?.let { path ->
                        if (ReceiptStorage.resolveReceiptFile(path) != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onViewPhoto(path) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Photo, contentDescription = "View bill photo", modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Bill", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = if (row.gavePaise > 0L) CurrencyFormatter.formatInr(row.gavePaise) else "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ledgerColors.expense,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.8f)
            )
            Text(
                text = if (row.gotPaise > 0L) CurrencyFormatter.formatInr(row.gotPaise) else "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ledgerColors.positive,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.8f)
            )
        }
    }
}
