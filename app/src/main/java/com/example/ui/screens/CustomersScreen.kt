package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.PartyType
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.PartyAvatar
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.staggeredReveal
import com.example.util.AttachmentStorage
import com.example.util.ContactPickerUtils
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlin.math.abs

private enum class PartySortOrder(val label: String) {
    RECENT("Recent"),
    HIGHEST_DUE("Highest Balance"),
    NAME_ASC("Name A–Z")
}

@Composable
fun CustomersScreen(
    activeParties: List<PartyWithSummary>,
    archivedParties: List<PartyWithSummary>,
    onOpenParty: (Long) -> Unit,
    onSaveParty: (PartyEntity) -> Unit,
    fixedPartyType: PartyType? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    val context = LocalContext.current
    var internalSelectedType by remember(fixedPartyType) { mutableStateOf(fixedPartyType ?: PartyType.CUSTOMER) }
    val selectedType = fixedPartyType ?: internalSelectedType
    var showArchived by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(PartySortOrder.RECENT) }
    var showAddPartyDialog by remember { mutableStateOf(false) }
    var prefillPartyFromContact by remember { mutableStateOf<PartyEntity?>(null) }

    val quickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val picked = ContactPickerUtils.extractContactFromUri(context, uri)
            if (picked != null) {
                prefillPartyFromContact = PartyEntity(
                    name = picked.name,
                    phone = picked.phone,
                    type = selectedType.name
                )
                showAddPartyDialog = true
            }
        }
    }

    val sourceList = if (showArchived) archivedParties else activeParties
    val filteredList = remember(sourceList, selectedType, searchQuery, sortOrder) {
        val q = searchQuery.trim().lowercase()
        sourceList
            .filter { it.party.type == selectedType.name }
            .filter {
                q.isEmpty() ||
                    it.party.name.lowercase().contains(q) ||
                    it.party.phone.lowercase().contains(q) ||
                    it.party.category.lowercase().contains(q)
            }
            .let { list ->
                when (sortOrder) {
                    PartySortOrder.RECENT -> list.sortedByDescending { it.lastTransactionTimestamp ?: it.party.updatedAt }
                    PartySortOrder.HIGHEST_DUE -> list.sortedByDescending { abs(it.netBalancePaise) }
                    PartySortOrder.NAME_ASC -> list.sortedBy { it.party.name.lowercase() }
                }
            }
    }

    val totalReceivable = remember(filteredList) { filteredList.filter { it.netBalancePaise > 0 }.sumOf { it.netBalancePaise } }
    val totalPayable = remember(filteredList) { filteredList.filter { it.netBalancePaise < 0 }.sumOf { abs(it.netBalancePaise) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (selectedType == PartyType.SUPPLIER) "suppliers_screen" else "customers_screen")
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredReveal(0),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (selectedType == PartyType.CUSTOMER) strings.customers else strings.suppliers,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${filteredList.size} ${if (showArchived) "archived" else "active"} account${if (filteredList.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = {
                        runCatching {
                            quickContactLauncher.launch(ContactPickerUtils.buildPickPhoneContactIntent())
                        }
                    },
                    modifier = Modifier.testTag("pick_contact_quick_button")
                ) {
                    Icon(
                        Icons.Outlined.Contacts,
                        contentDescription = "Add from Phone Contacts"
                    )
                }
                Button(
                    onClick = {
                        prefillPartyFromContact = null
                        showAddPartyDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("add_party_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (selectedType == PartyType.CUSTOMER) "Add Customer" else "Add Supplier")
                }
            }
        }

        if (fixedPartyType == null) {
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedType == PartyType.CUSTOMER,
                    onClick = { internalSelectedType = PartyType.CUSTOMER },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_customers")
                ) {
                    Text("${strings.customers} (${sourceList.count { it.party.type == PartyType.CUSTOMER.name }})")
                }
                SegmentedButton(
                    selected = selectedType == PartyType.SUPPLIER,
                    onClick = { internalSelectedType = PartyType.SUPPLIER },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_suppliers")
                ) {
                    Text("${strings.suppliers} (${sourceList.count { it.party.type == PartyType.SUPPLIER.name }})")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Summary Bar
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredReveal(1),
            cornerRadius = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(strings.youWillGet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AnimatedRupeeText(
                        paise = totalReceivable,
                        style = KhataNumericTypography.rowAmount,
                        color = khataColors.receivable,
                        animateOnFirstLoad = true
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(strings.youWillGive, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AnimatedRupeeText(
                        paise = totalPayable,
                        style = KhataNumericTypography.rowAmount,
                        color = khataColors.payable,
                        animateOnFirstLoad = true
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchHint) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .staggeredReveal(2)
                .testTag("party_search_input")
        )

        Spacer(Modifier.height(8.dp))

        // Sort & Archive Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredReveal(3)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PartySortOrder.entries.forEach { order ->
                FilterChip(
                    selected = sortOrder == order,
                    onClick = { sortOrder = order },
                    label = { Text(order.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
            FilterChip(
                selected = showArchived,
                onClick = { showArchived = !showArchived },
                leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Archived", style = MaterialTheme.typography.labelSmall) }
            )
        }

        Spacer(Modifier.height(6.dp))

        AnimatedContent(
            targetState = filteredList.isEmpty(),
            transitionSpec = {
                fadeIn(tween(220, easing = KhataMotion.EmphasizedDecelerate)) togetherWith
                    fadeOut(tween(140, easing = KhataMotion.StandardEasing))
            },
            label = "partyListEmptyState"
        ) { isEmpty ->
            if (isEmpty) {
                EmptyStateView(
                    icon = Icons.Outlined.PeopleOutline,
                    title = if (showArchived) "No archived accounts" else "No ${selectedType.name.lowercase()}s found",
                    subtitle = if (showArchived) "Archived accounts appear here and can be restored anytime." else strings.noPartiesYet,
                    actionLabel = if (!showArchived) "+ Add ${if (selectedType == PartyType.CUSTOMER) "Customer" else "Supplier"}" else null,
                    onAction = if (!showArchived) ({ showAddPartyDialog = true }) else null
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filteredList,
                        key = { it.party.id },
                        contentType = { "party_row" }
                    ) { item ->
                        val bal = item.netBalancePaise
                        val balColor = when {
                            bal > 0L -> khataColors.receivable
                            bal < 0L -> khataColors.payable
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val balLabel = when {
                            bal > 0L -> strings.youWillGet
                            bal < 0L -> strings.youWillGive
                            else -> strings.settled
                        }
                        val formattedDate = remember(item.lastTransactionTimestamp, item.party.category) {
                            item.lastTransactionTimestamp?.let { DateUtils.formatShortDate(it) }
                                ?: item.party.category
                        }
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(200, easing = KhataMotion.EmphasizedDecelerate),
                                    fadeOutSpec = tween(150),
                                    placementSpec = KhataMotion.listPlacementSpring
                                )
                                .testTag("party_row_${item.party.id}"),
                            cornerRadius = 16.dp,
                            onClick = { onOpenParty(item.party.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PartyAvatar(
                                    name = item.party.name,
                                    imagePath = item.party.profileImagePath,
                                    isSupplier = item.party.type == PartyType.SUPPLIER.name
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.party.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (item.party.phone.isNotBlank()) {
                                            Icon(
                                                Icons.Outlined.Phone,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = item.party.phone,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = formattedDate,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyUtils.formatRupees(abs(bal)),
                                        style = KhataNumericTypography.rowAmount,
                                        color = balColor
                                    )
                                    Text(
                                        text = balLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = balColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPartyDialog) {
        PartyEditorDialog(
            initialParty = prefillPartyFromContact,
            defaultType = selectedType,
            onDismiss = {
                showAddPartyDialog = false
                prefillPartyFromContact = null
            },
            onSave = { party ->
                onSaveParty(party)
                showAddPartyDialog = false
                prefillPartyFromContact = null
            }
        )
    }
}

@Composable
fun PartyEditorDialog(
    initialParty: PartyEntity?,
    defaultType: PartyType = PartyType.CUSTOMER,
    onDismiss: () -> Unit,
    onSave: (PartyEntity) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialParty?.name ?: "") }
    var phone by remember { mutableStateOf(initialParty?.phone ?: "") }
    var partyType by remember {
        mutableStateOf(
            initialParty?.type?.let { runCatching { PartyType.valueOf(it) }.getOrNull() } ?: defaultType
        )
    }
    var address by remember { mutableStateOf(initialParty?.address ?: "") }
    var category by remember { mutableStateOf(initialParty?.category ?: "Regular") }
    var openingStr by remember {
        mutableStateOf(
            initialParty?.openingBalancePaise?.takeIf { it != 0L }
                ?.let { MoneyUtils.paiseToPlainRupees(abs(it)) } ?: ""
        )
    }
    var openingIsReceivable by remember {
        mutableStateOf((initialParty?.openingBalancePaise ?: 0L) >= 0L)
    }
    var profileImagePath by remember { mutableStateOf(initialParty?.profileImagePath) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            AttachmentStorage.copyUriToInternalStorage(context, uri, "party")?.let {
                profileImagePath = it
            }
        }
    }

    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val picked = ContactPickerUtils.extractContactFromUri(context, uri)
            if (picked != null) {
                name = picked.name
                if (picked.phone.isNotBlank()) phone = picked.phone
                errorMsg = null
            } else {
                errorMsg = "Could not read selected contact details."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialParty == null || initialParty.id == 0L) "Add ${if (partyType == PartyType.CUSTOMER) "Customer" else "Supplier"}"
                else "Edit Account"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = partyType == PartyType.CUSTOMER,
                        onClick = { partyType = PartyType.CUSTOMER },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Customer") }
                    SegmentedButton(
                        selected = partyType == PartyType.SUPPLIER,
                        onClick = { partyType = PartyType.SUPPLIER },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Supplier") }
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            contactPicker.launch(ContactPickerUtils.buildPickPhoneContactIntent())
                        }.onFailure {
                            errorMsg = "No contacts app available on this device."
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_from_contacts_button")
                ) {
                    Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick from Phone Contacts")
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_name_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Number (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_phone_input")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address / Shop Location") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (e.g. Retail, Wholesale)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = openingStr,
                    onValueChange = { openingStr = it; errorMsg = null },
                    label = { Text("Opening Balance (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_opening_input")
                )

                if (openingStr.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = openingIsReceivable,
                            onClick = { openingIsReceivable = true },
                            label = { Text("You'll Get (+)") }
                        )
                        FilterChip(
                            selected = !openingIsReceivable,
                            onClick = { openingIsReceivable = false },
                            label = { Text("You'll Give (-)") }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (profileImagePath != null) "Change Profile Photo" else "Add Profile Photo (Optional)")
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        errorMsg = "Please enter a name."
                        return@Button
                    }
                    val absOpening = if (openingStr.isBlank()) 0L else {
                        MoneyUtils.parseRupeesToPaise(openingStr)
                            ?: run {
                                errorMsg = "Enter a valid opening balance amount."
                                return@Button
                            }
                    }
                    isSaving = true
                    val signedOpening = if (openingIsReceivable) abs(absOpening) else -abs(absOpening)
                    val entity = (initialParty ?: PartyEntity(name = trimmedName)).copy(
                        name = trimmedName,
                        phone = phone.trim(),
                        type = partyType.name,
                        address = address.trim(),
                        category = category.trim().ifBlank { "General" },
                        openingBalancePaise = signedOpening,
                        profileImagePath = profileImagePath
                    )
                    onSave(entity)
                },
                modifier = Modifier.testTag("save_party_confirm_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
