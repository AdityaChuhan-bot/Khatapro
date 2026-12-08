package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.AppSettings
import com.example.data.local.entity.CommunicationLogEntity
import com.example.data.local.entity.PartyType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionType
import com.example.data.repository.LedgerEntryWithRunningBalance
import com.example.ui.components.AnimatedRupeeText
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.PartyAvatar
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScaleEntrance
import com.example.ui.theme.springScrollReveal
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.CardImageGenerator
import com.example.util.CommunicationUtils
import com.example.util.DateUtils
import com.example.util.DirectSmsResult
import com.example.util.MoneyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private sealed interface ChatLedgerItem {
    val key: String

    data class DateHeader(val dayStartMillis: Long, val label: String) : ChatLedgerItem {
        override val key: String = "date_$dayStartMillis"
    }

    data class Bubble(val entry: LedgerEntryWithRunningBalance) : ChatLedgerItem {
        override val key: String = "txn_${entry.transaction.id}"
    }
}

private fun formatChatDayLabel(dayStartMillis: Long, todayStartMillis: Long): String {
    val diffDays = ((todayStartMillis - dayStartMillis) / 86_400_000L).toInt()
    return when (diffDays) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> DateUtils.formatShortDate(dayStartMillis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyDetailScreen(
    partyId: Long,
    viewModel: KhataProViewModel,
    settings: AppSettings,
    onBack: () -> Unit,
    onAddTransaction: (partyId: Long, defaultType: TransactionType) -> Unit,
    onOpenTransaction: (transactionId: Long) -> Unit,
    onOpenUpiCollect: (partyId: Long, amountPaise: Long) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalKhataStrings.current
    val khataColors = LocalKhataColors.current

    val summary by viewModel.observePartySummary(partyId).collectAsStateWithLifecycle(initialValue = null)
    val ledgerEntries by viewModel.observePartyLedger(partyId).collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }
    var showToolsBar by remember { mutableStateOf(false) }
    var showEditPartyDialog by remember { mutableStateOf(false) }
    var showSettleConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReminderPreview by remember { mutableStateOf(false) }
    var showDueDateDialog by remember { mutableStateOf(false) }
    var reminderChannel by remember { mutableStateOf("SMS") }
    var reminderDraft by remember { mutableStateOf("") }
    var pendingSmsAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingSmsAction
        pendingSmsAction = null
        action?.invoke(granted)
    }

    fun runWithSmsPermission(action: (Boolean) -> Unit) {
        if (CommunicationUtils.hasSendSmsPermission(context)) {
            action(true)
        } else {
            pendingSmsAction = action
            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        }
    }

    val party = summary?.party
    val currentNetBalance = summary?.netBalancePaise ?: 0L

    // Build chronological WhatsApp-style chat timeline grouped by day (oldest -> newest)
    val chatItems = remember(ledgerEntries) {
        val todayStart = DateUtils.startOfTodayMillis()
        val result = mutableListOf<ChatLedgerItem>()
        var lastDayStart: Long? = null
        for (entry in ledgerEntries) {
            val dayStart = DateUtils.startOfTodayMillis(entry.transaction.timestamp)
            if (dayStart != lastDayStart) {
                result.add(ChatLedgerItem.DateHeader(dayStart, formatChatDayLabel(dayStart, todayStart)))
                lastDayStart = dayStart
            }
            result.add(ChatLedgerItem.Bubble(entry))
        }
        result
    }

    val listState = rememberLazyListState()
    LaunchedEffect(chatItems.size) {
        if (chatItems.isNotEmpty()) {
            listState.scrollToItem(chatItems.lastIndex)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBack()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("party_detail_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        if (party != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PartyAvatar(
                                    name = party.name,
                                    imagePath = party.profileImagePath,
                                    size = 34.dp,
                                    isSupplier = party.type == PartyType.SUPPLIER.name
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = party.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            party.phone.takeIf { it.isNotBlank() },
                                            party.category.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ").ifBlank { party.type },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Text("Account", style = MaterialTheme.typography.titleMedium)
                        }
                    },
                    actions = {
                        if (party != null) {
                            if (party.phone.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val opened = CommunicationUtils.openDialer(context, party.phone)
                                        if (!opened) viewModel.emitMessage("Could not open dialer")
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("party_call_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Call,
                                        contentDescription = "Call ${party.name}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("party_more_options_button")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Account options")
                                }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (currentNetBalance == 0L) "Account Settled (₹0)" else "Mark Account Settled (₹0)",
                                                color = if (currentNetBalance == 0L) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    khataColors.receivable
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = if (currentNetBalance == 0L) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    khataColors.receivable
                                                }
                                            )
                                        },
                                        enabled = currentNetBalance != 0L,
                                        onClick = {
                                            menuExpanded = false
                                            showSettleConfirm = true
                                        },
                                        modifier = Modifier.testTag("menu_settle_account")
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Edit Profile / Opening Balance") },
                                        onClick = { menuExpanded = false; showEditPartyDialog = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (party.isArchived) "Restore Account" else "Archive Account") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.setPartyArchived(party.id, !party.isArchived)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export CSV Ledger") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.exportCsv(partyId = party.id) { file ->
                                                CommunicationUtils.shareFile(context, file, "text/csv", "Share Ledger CSV")
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Account", color = MaterialTheme.colorScheme.error) },
                                        onClick = { menuExpanded = false; showDeleteConfirm = true }
                                    )
                                }
                            }
                        }
                    }
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            if (party != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val gaveInteraction = remember { MutableInteractionSource() }
                            val gotInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAddTransaction(party.id, TransactionType.YOU_GAVE)
                                },
                                interactionSource = gaveInteraction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = khataColors.payable,
                                    contentColor = khataColors.onAction
                                ),
                                shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(KhataTokens.ButtonHeight)
                                    .pressScale(gaveInteraction)
                                    .testTag("party_you_gave_button")
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${strings.youGave} ₹", style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAddTransaction(party.id, TransactionType.YOU_GOT)
                                },
                                interactionSource = gotInteraction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = khataColors.receivable,
                                    contentColor = khataColors.onAction
                                ),
                                shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(KhataTokens.ButtonHeight)
                                    .pressScale(gotInteraction)
                                    .testTag("party_you_got_button")
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${strings.youGot} ₹", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (summary == null || party == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Account not found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        val currentSummary = summary!!
        val netBalance = currentSummary.netBalancePaise

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("party_detail_screen")
        ) {
            // Sleek Pinned Balance Header Strip (Navy Platinum)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(khataColors.heroStart, khataColors.heroEnd)
                        )
                    )
                    .padding(horizontal = KhataTokens.ScreenPadding, vertical = KhataTokens.SpaceMd)
                    .animateContentSize(animationSpec = KhataMotion.contentSizeSpring)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(KhataTokens.SpaceSm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    netBalance > 0L -> strings.youWillGet
                                    netBalance < 0L -> strings.youWillGive
                                    else -> "Account Settled"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = khataColors.heroPlatinum
                            )
                            AnimatedRupeeText(
                                paise = abs(netBalance),
                                style = KhataNumericTypography.heroAmount,
                                color = khataColors.onHero,
                                animateOnFirstLoad = true
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (netBalance != 0L) {
                                val settleInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showSettleConfirm = true
                                    },
                                    interactionSource = settleInteraction,
                                    shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                    color = khataColors.heroSurfaceOverlay,
                                    border = BorderStroke(1.dp, khataColors.heroBorder),
                                    modifier = Modifier
                                        .pressScale(settleInteraction)
                                        .testTag("hero_settle_account_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Mark Account Settled",
                                            tint = khataColors.heroPositive,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Settle ₹0",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = khataColors.onHero
                                        )
                                    }
                                }
                            } else {
                                StatusPill(
                                    text = "Settled",
                                    color = khataColors.heroPositive,
                                    containerColor = khataColors.heroSurfaceOverlay
                                )
                            }

                            val toggleInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showToolsBar = !showToolsBar
                                },
                                interactionSource = toggleInteraction,
                                shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                color = khataColors.heroSurfaceOverlay,
                                modifier = Modifier
                                    .pressScale(toggleInteraction)
                                    .testTag("party_toggle_tools_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (showToolsBar) "Hide" else "Tools",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = khataColors.onHero
                                    )
                                    Icon(
                                        imageVector = if (showToolsBar) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Toggle account tools",
                                        tint = khataColors.onHero,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact Gave / Got / Opening Breakdown Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(KhataTokens.ControlRadius))
                            .background(khataColors.heroSurfaceOverlay)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Opening", style = MaterialTheme.typography.labelSmall, color = khataColors.heroPlatinum)
                            AnimatedRupeeText(
                                paise = party.openingBalancePaise,
                                style = KhataNumericTypography.badgeAmount,
                                color = khataColors.onHero,
                                showSign = true,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Gave", style = MaterialTheme.typography.labelSmall, color = khataColors.heroPlatinum)
                            AnimatedRupeeText(
                                paise = currentSummary.totalGivenPaise,
                                style = KhataNumericTypography.badgeAmount,
                                color = khataColors.heroNegative,
                                animateOnFirstLoad = true
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Got", style = MaterialTheme.typography.labelSmall, color = khataColors.heroPlatinum)
                            AnimatedRupeeText(
                                paise = currentSummary.totalReceivedPaise,
                                style = KhataNumericTypography.badgeAmount,
                                color = khataColors.heroPositive,
                                animateOnFirstLoad = true
                            )
                        }
                    }
                }
            }

            // Quick Action Strip & Optional Due Date / Address Drawer
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PartyActionPill(
                            icon = Icons.Outlined.Event,
                            label = party.nextDueDate?.let { "Due ${DateUtils.formatShortDate(it)}" } ?: "Due Date",
                            onClick = { showDueDateDialog = true },
                            modifier = Modifier.testTag("party_due_date_bar")
                        )
                        PartyActionPill(
                            icon = Icons.Outlined.PictureAsPdf,
                            label = strings.exportPdf,
                            onClick = {
                                viewModel.generatePartyStatementPdf(party.id) { pdf ->
                                    CommunicationUtils.shareFile(
                                        context,
                                        pdf,
                                        "application/pdf",
                                        "Share Account Statement",
                                        "Account statement for ${party.name} from ${settings.businessName}"
                                    )
                                }
                            }
                        )
                        PartyActionPill(
                            icon = Icons.Outlined.QrCode2,
                            label = "UPI Collect",
                            onClick = { onOpenUpiCollect(party.id, abs(netBalance)) }
                        )
                        PartyActionPill(
                            icon = Icons.Outlined.Sms,
                            label = strings.sendSms,
                            onClick = {
                                val tpl = settings.customReminderTemplate.ifBlank {
                                    CommunicationUtils.defaultReminderTemplate(settings.language)
                                }
                                reminderDraft = CommunicationUtils.renderTemplate(
                                    template = tpl,
                                    businessName = settings.businessName,
                                    customerName = party.name,
                                    amountPaise = abs(netBalance),
                                    balancePaise = netBalance,
                                    merchantUpiId = settings.merchantUpiId
                                )
                                reminderChannel = "SMS"
                                showReminderPreview = true
                            }
                        )
                        PartyActionPill(
                            icon = Icons.Outlined.Share,
                            label = strings.shareWhatsApp,
                            onClick = {
                                val tpl = settings.customReminderTemplate.ifBlank {
                                    CommunicationUtils.defaultReminderTemplate(settings.language)
                                }
                                reminderDraft = CommunicationUtils.renderTemplate(
                                    template = tpl,
                                    businessName = settings.businessName,
                                    customerName = party.name,
                                    amountPaise = abs(netBalance),
                                    balancePaise = netBalance,
                                    merchantUpiId = settings.merchantUpiId
                                )
                                reminderChannel = "WHATSAPP"
                                showReminderPreview = true
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = showToolsBar,
                        enter = expandVertically(animationSpec = KhataMotion.emphasizedTween(280)) + fadeIn(tween(200)),
                        exit = shrinkVertically(animationSpec = tween(220)) + fadeOut(tween(150))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PartyActionPill(
                                    icon = Icons.Outlined.Print,
                                    label = strings.print,
                                    onClick = {
                                        viewModel.generatePartyStatementPdf(party.id) { pdf ->
                                            viewModel.pdfGenerator.printPdfFile(context, pdf, "KhataPro Statement - ${party.name}")
                                        }
                                    }
                                )
                                PartyActionPill(
                                    icon = Icons.Outlined.CreditCard,
                                    label = "Balance Card",
                                    onClick = {
                                        scope.launch {
                                            val file = withContext(Dispatchers.IO) {
                                                CardImageGenerator.saveBalanceDueCardPng(
                                                    context = context,
                                                    businessName = settings.businessName,
                                                    businessPhone = settings.businessPhone,
                                                    partyName = party.name,
                                                    netBalancePaise = netBalance,
                                                    dueDateMillis = party.nextDueDate,
                                                    merchantUpiId = settings.merchantUpiId
                                                )
                                            }
                                            if (file != null) {
                                                val ok = CommunicationUtils.shareFile(
                                                    context = context,
                                                    file = file,
                                                    mimeType = "image/png",
                                                    chooserTitle = "Share Payment Balance Card",
                                                    caption = "Balance statement from ${settings.businessName} for ${party.name}: ${MoneyUtils.formatRupees(abs(netBalance))}"
                                                )
                                                viewModel.recordCommunication(
                                                    CommunicationLogEntity(
                                                        partyId = party.id,
                                                        partyName = party.name,
                                                        channel = "SHARESHEET",
                                                        messageType = "BALANCE_CARD",
                                                        recipientPhone = party.phone,
                                                        messagePreview = "Shared Balance Card PNG (${MoneyUtils.formatRupees(abs(netBalance))})",
                                                        status = if (ok) "SHARESHEET_OPENED" else "FAILED"
                                                    )
                                                )
                                            } else {
                                                viewModel.emitMessage("Could not generate balance card image")
                                            }
                                        }
                                    }
                                )
                            }
                            if (party.address.isNotBlank()) {
                                Text(
                                    text = "Address: ${party.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // WhatsApp-Style Chat Ledger Stream
            KhataPullToRefreshBox(
                onRefresh = {},
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        if (khataColors.isDark) {
                            MaterialTheme.colorScheme.background
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        }
                    )
            ) {
                if (chatItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(KhataTokens.HeroRadius),
                            color = khataColors.glassSurface,
                            border = BorderStroke(1.dp, khataColors.glassBorder)
                        ) {
                            EmptyStateView(
                                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                title = "No transactions yet",
                                subtitle = "Use You Gave ₹ or You Got ₹ below to start recording entries in this chat ledger."
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Subtle Ledger Info Pill at the top of the chat thread
                        item(key = "chat_thread_hint") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "${ledgerEntries.size} entries • Tap any bubble to edit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        items(
                            items = chatItems,
                            key = { it.key },
                            contentType = { if (it is ChatLedgerItem.DateHeader) "date_header" else "chat_bubble" }
                        ) { item ->
                            when (item) {
                                is ChatLedgerItem.DateHeader -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .animateItem(placementSpec = KhataMotion.listPlacementSpring),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Text(
                                                text = item.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                is ChatLedgerItem.Bubble -> {
                                    val entry = item.entry
                                    val txn = entry.transaction
                                    val isGave = txn.type == TransactionType.YOU_GAVE.name
                                    val accent = if (isGave) khataColors.payable else khataColors.receivable
                                    val bubbleBg = if (isGave) {
                                        if (khataColors.isDark) khataColors.payableContainer.copy(alpha = 0.55f)
                                        else khataColors.payableContainer.copy(alpha = 0.72f)
                                    } else {
                                        if (khataColors.isDark) khataColors.receivableContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.surface
                                    }
                                    val bubbleBorder = if (isGave) {
                                        khataColors.payable.copy(alpha = 0.28f)
                                    } else {
                                        khataColors.receivable.copy(alpha = 0.30f)
                                    }
                                    val bubbleShape = remember(isGave) {
                                        if (isGave) {
                                            // Outgoing / Right-aligned WhatsApp bubble tail top-right
                                            RoundedCornerShape(
                                                topStart = 16.dp,
                                                topEnd = 4.dp,
                                                bottomEnd = 16.dp,
                                                bottomStart = 16.dp
                                            )
                                        } else {
                                            // Incoming / Left-aligned WhatsApp bubble tail top-left
                                            RoundedCornerShape(
                                                topStart = 4.dp,
                                                topEnd = 16.dp,
                                                bottomEnd = 16.dp,
                                                bottomStart = 16.dp
                                            )
                                        }
                                    }
                                    val timeLabel = remember(txn.timestamp) { DateUtils.formatTimeOnly(txn.timestamp) }
                                    val methodLabel = remember(txn.paymentMethod) { PaymentMethod.fromString(txn.paymentMethod).displayName }
                                    val attachmentFile = remember(txn.attachmentPath) {
                                        txn.attachmentPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                                    }
                                    val bubbleInteraction = remember { MutableInteractionSource() }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .springScrollReveal(slideOffset = 14.dp, initialScale = 0.95f)
                                            .animateItem(
                                                fadeInSpec = tween(220, easing = KhataMotion.EmphasizedDecelerate),
                                                fadeOutSpec = tween(150),
                                                placementSpec = KhataMotion.listPlacementSpring
                                            ),
                                        horizontalArrangement = if (isGave) Arrangement.End else Arrangement.Start
                                    ) {
                                        Surface(
                                            onClick = { onOpenTransaction(txn.id) },
                                            interactionSource = bubbleInteraction,
                                            shape = bubbleShape,
                                            color = bubbleBg,
                                            border = BorderStroke(1.dp, bubbleBorder),
                                            tonalElevation = 0.dp,
                                            shadowElevation = 0.dp,
                                            modifier = Modifier
                                                .widthIn(min = 186.dp, max = 294.dp)
                                                .pressScale(bubbleInteraction)
                                                .testTag("ledger_entry_${txn.id}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                // Top Row: Direction icon + Rupee Amount + Payment Mode Pill
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(22.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(accent.copy(alpha = 0.14f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = if (isGave) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                                                contentDescription = if (isGave) strings.youGave else strings.youGot,
                                                                tint = accent,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                        }
                                                        Spacer(Modifier.width(7.dp))
                                                        Text(
                                                            text = "${if (isGave) "-" else "+"}${MoneyUtils.formatRupees(txn.amountPaise)}",
                                                            style = KhataNumericTypography.cardAmount,
                                                            color = accent,
                                                            maxLines = 1
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                                    ) {
                                                        Text(
                                                            text = methodLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }

                                                // Description / Note / Reference / Due Date
                                                if (txn.description.isNotBlank()) {
                                                    Text(
                                                        text = txn.description,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                if (txn.note.isNotBlank()) {
                                                    Text(
                                                        text = txn.note,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                                                    )
                                                }
                                                if (txn.referenceNumber.isNotBlank()) {
                                                    Text(
                                                        text = "Ref: ${txn.referenceNumber}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                txn.dueDate?.let { due ->
                                                    Text(
                                                        text = "Due: ${DateUtils.formatShortDate(due)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (due < System.currentTimeMillis() && netBalance > 0) khataColors.payable else khataColors.warning
                                                    )
                                                }

                                                // Optional Receipt Attachment Thumbnail
                                                if (attachmentFile != null) {
                                                    AsyncImage(
                                                        model = attachmentFile,
                                                        contentDescription = "Attached bill receipt",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(104.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                    )
                                                } else if (!txn.attachmentPath.isNullOrBlank()) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            Icons.Outlined.AttachFile,
                                                            contentDescription = "Receipt attached",
                                                            modifier = Modifier.size(13.dp),
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            text = "Attachment",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }

                                                // Bottom Metadata Row: Running Balance + Time (WhatsApp footer style)
                                                HorizontalDivider(
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = when {
                                                            entry.runningBalancePaise > 0 ->
                                                                "Bal: ${MoneyUtils.formatRupees(entry.runningBalancePaise)} Due"
                                                            entry.runningBalancePaise < 0 ->
                                                                "Bal: ${MoneyUtils.formatRupees(abs(entry.runningBalancePaise))} Adv"
                                                            else -> "Bal: ₹0 Settled"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(
                                                        text = timeLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditPartyDialog && party != null) {
        PartyEditorDialog(
            initialParty = party,
            onDismiss = { showEditPartyDialog = false },
            onSave = { updated, onResult ->
                viewModel.saveParty(
                    party = updated,
                    onSaved = {
                        onResult(null)
                        showEditPartyDialog = false
                    },
                    onError = { err -> onResult(err) }
                )
            }
        )
    }

    if (showSettleConfirm && party != null && currentNetBalance != 0L) {
        var settlementMethod by remember { mutableStateOf(PaymentMethod.CASH) }
        var settlementNote by remember { mutableStateOf("") }
        var isSettling by remember { mutableStateOf(false) }
        val autoSmsEnabled = settings.autoSmsOnPaymentEnabled && party.phone.isNotBlank()
        val autoWhatsAppEnabled = settings.autoWhatsAppOnPaymentEnabled
        val formattedAmt = MoneyUtils.formatRupees(abs(currentNetBalance))
        val isReceivable = currentNetBalance > 0L

        fun performSettlement(allowDirectSms: Boolean) {
            if (isSettling) return
            isSettling = true
            val shouldSms = allowDirectSms && autoSmsEnabled
            val shouldWa = autoWhatsAppEnabled
            viewModel.settlePartyAccount(
                partyId = party.id,
                paymentMethod = settlementMethod,
                note = settlementNote,
                onSettled = { settled ->
                    if (shouldSms || shouldWa) {
                        val template = settings.customReceiptTemplate.ifBlank {
                            CommunicationUtils.defaultReceiptTemplate(settings.language)
                        }
                        val rendered = CommunicationUtils.renderTemplate(
                            template = template,
                            businessName = settings.businessName,
                            customerName = party.name,
                            amountPaise = settled.settledAmountPaise,
                            balancePaise = 0L,
                            dateMillis = System.currentTimeMillis(),
                            method = settlementMethod.displayName,
                            note = settlementNote.ifBlank { "Account Settled (₹0)" },
                            merchantUpiId = settings.merchantUpiId
                        )
                        if (shouldSms) {
                            val smsRes = CommunicationUtils.sendDirectSms(context, party.phone, rendered)
                            viewModel.recordCommunication(
                                CommunicationLogEntity(
                                    partyId = party.id,
                                    partyName = party.name,
                                    channel = "SMS_DIRECT",
                                    messageType = "ACCOUNT_SETTLED",
                                    recipientPhone = party.phone,
                                    messagePreview = rendered,
                                    status = if (smsRes == DirectSmsResult.SENT) "SENT_DIRECT_SMS" else smsRes.name
                                )
                            )
                        }
                        if (shouldWa) {
                            val waStatus = CommunicationUtils.shareViaWhatsAppOrChooser(
                                context = context,
                                phone = party.phone,
                                message = rendered,
                                title = "Share Settlement Receipt"
                            )
                            viewModel.recordCommunication(
                                CommunicationLogEntity(
                                    partyId = party.id,
                                    partyName = party.name,
                                    channel = "WHATSAPP_SHARE",
                                    messageType = "ACCOUNT_SETTLED",
                                    recipientPhone = party.phone,
                                    messagePreview = rendered,
                                    status = waStatus
                                )
                            )
                        }
                    }
                },
                onFinished = {
                    isSettling = false
                    showSettleConfirm = false
                }
            )
        }

        AlertDialog(
            onDismissRequest = { if (!isSettling) showSettleConfirm = false },
            modifier = Modifier.springScaleEntrance(),
            icon = {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = khataColors.receivable
                )
            },
            title = { Text("Settle ${party.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isReceivable) {
                            "This account has $formattedAmt receivable. Marking it settled will record a final payment of $formattedAmt so the balance becomes ₹0."
                        } else {
                            "This account has $formattedAmt payable. Marking it settled will record a final payment of $formattedAmt so the balance becomes ₹0."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Settlement Mode", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            PaymentMethod.CASH,
                            PaymentMethod.UPI,
                            PaymentMethod.BANK_TRANSFER,
                            PaymentMethod.CHEQUE
                        ).forEach { method ->
                            FilterChip(
                                selected = settlementMethod == method,
                                onClick = { settlementMethod = method },
                                label = { Text(method.displayName) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = settlementNote,
                        onValueChange = { settlementNote = it },
                        label = { Text("Settlement Note (Optional)") },
                        placeholder = { Text("e.g. Full and final settlement / Waived") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSettling,
                    onClick = {
                        if (isSettling) return@Button
                        if (autoSmsEnabled) {
                            runWithSmsPermission { granted -> performSettlement(allowDirectSms = granted) }
                        } else {
                            performSettlement(allowDirectSms = false)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = khataColors.receivable,
                        contentColor = khataColors.onAction
                    ),
                    modifier = Modifier.testTag("confirm_settle_account_button")
                ) {
                    Text(if (isSettling) "Settling..." else "Mark Settled (₹0)")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSettling,
                    onClick = { showSettleConfirm = false }
                ) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm && party != null) {
        val hasOutstanding = currentNetBalance != 0L
        val balanceDirection = if (currentNetBalance > 0L) "receivable" else "payable"
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            modifier = Modifier.springScaleEntrance(),
            title = { Text("Delete ${party.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasOutstanding) {
                        Text(
                            text = "Warning: This account has an outstanding balance of ${MoneyUtils.formatRupees(abs(currentNetBalance))} ($balanceDirection) across ${ledgerEntries.size} ledger entry(s).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (ledgerEntries.isNotEmpty()) {
                        Text(
                            text = "This account has ${ledgerEntries.size} historical ledger entry(s).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Deleting permanently removes this account and all its ledger entries (existing invoices will be kept without an account link). Archive instead to keep your financial history intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteParty(party.id, onDeleted = onBack)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_party_button")
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!party.isArchived) {
                        TextButton(
                            onClick = {
                                showDeleteConfirm = false
                                viewModel.setPartyArchived(party.id, true)
                                onBack()
                            }
                        ) { Text("Archive Instead") }
                    }
                    TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showReminderPreview && party != null) {
        AlertDialog(
            onDismissRequest = { showReminderPreview = false },
            modifier = Modifier.springScaleEntrance(),
            title = {
                Text(if (reminderChannel == "SMS") "Send Direct SMS Reminder" else "Preview WhatsApp Message")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (reminderChannel == "SMS") {
                        Text(
                            text = "Sends this SMS directly from the app without opening the Messages app. Standard carrier SMS rates may apply.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Opens WhatsApp straight to ${party.name}'s chat with this message pre-filled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = reminderDraft,
                        onValueChange = { reminderDraft = it },
                        label = { Text("Message") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (party.phone.isBlank() && reminderChannel == "SMS") {
                        Text(
                            text = "No mobile number saved for ${party.name}. Edit profile to add one, or share via WhatsApp/Sharesheet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = reminderDraft.isNotBlank() && (reminderChannel != "SMS" || party.phone.isNotBlank()),
                    onClick = {
                        if (reminderChannel == "SMS") {
                            runWithSmsPermission { granted ->
                                val res = if (granted) {
                                    CommunicationUtils.sendDirectSms(context, party.phone, reminderDraft)
                                } else {
                                    DirectSmsResult.PERMISSION_DENIED
                                }
                                viewModel.recordCommunication(
                                    CommunicationLogEntity(
                                        partyId = party.id,
                                        partyName = party.name,
                                        channel = "SMS_DIRECT",
                                        messageType = "REMINDER",
                                        recipientPhone = party.phone,
                                        messagePreview = reminderDraft.take(240),
                                        status = if (res == DirectSmsResult.SENT) "SENT_DIRECT_SMS" else res.name
                                    )
                                )
                                showReminderPreview = false
                                viewModel.emitMessage(
                                    when (res) {
                                        DirectSmsResult.SENT -> "SMS sent directly to ${party.name}"
                                        DirectSmsResult.PERMISSION_DENIED -> "Allow SMS permission to send directly"
                                        else -> "Could not send SMS (check SIM/network)"
                                    }
                                )
                            }
                        } else {
                            val status = CommunicationUtils.shareViaWhatsAppOrChooser(context, party.phone, reminderDraft)
                            viewModel.recordCommunication(
                                CommunicationLogEntity(
                                    partyId = party.id,
                                    partyName = party.name,
                                    channel = "WHATSAPP_SHARE",
                                    messageType = "REMINDER",
                                    recipientPhone = party.phone,
                                    messagePreview = reminderDraft.take(240),
                                    status = status
                                )
                            )
                            showReminderPreview = false
                            viewModel.emitMessage(
                                if (status == "FAILED") "No compatible messaging app found"
                                else "WhatsApp opened — tap Send to deliver"
                            )
                        }
                    }
                ) {
                    Text(if (reminderChannel == "SMS") "Send SMS Directly" else "Open WhatsApp / Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPreview = false }) { Text("Cancel") }
            }
        )
    }

    if (showDueDateDialog && party != null) {
        var draftDueMillis by remember(party.nextDueDate) { mutableStateOf(party.nextDueDate) }
        val todayStart = DateUtils.startOfTodayMillis()
        AlertDialog(
            onDismissRequest = { showDueDateDialog = false },
            modifier = Modifier.springScaleEntrance(),
            title = { Text("Collection Due Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose a quick preset or pick any date to track expected collection from ${party.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Tomorrow" to 1,
                            "+3 Days" to 3,
                            "+7 Days" to 7,
                            "+15 Days" to 15,
                            "+30 Days" to 30
                        ).forEach { (label, daysAhead) ->
                            AssistChip(
                                onClick = {
                                    draftDueMillis = todayStart + daysAhead * 86_400_000L
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    DatePickerField(
                        label = "Selected Due Date",
                        selectedMillis = draftDueMillis,
                        onDateSelected = { draftDueMillis = it },
                        allowClear = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePartyNextDueDate(party.id, draftDueMillis)
                        showDueDateDialog = false
                    },
                    modifier = Modifier.testTag("save_due_date_btn")
                ) {
                    Text("Save Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDueDateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PartyActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(KhataTokens.ControlRadius),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = modifier
            .heightIn(min = 38.dp)
            .minimumInteractiveComponentSize()
            .pressScale(interactionSource)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
