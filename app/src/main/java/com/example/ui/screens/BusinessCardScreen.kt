package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.SectionHeader
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.pressScale
import com.example.ui.theme.staggeredReveal
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.BusinessCardTheme
import com.example.util.CardImageGenerator
import com.example.util.CommunicationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessCardScreen(
    viewModel: KhataProViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var selectedTheme by remember { mutableStateOf(BusinessCardTheme.ROYAL_EMERALD) }
    var businessName by remember { mutableStateOf(settings.businessName) }
    var tagline by remember { mutableStateOf("Wholesale & Retail Suppliers") }
    var ownerName by remember { mutableStateOf(settings.ownerName) }
    var phone by remember { mutableStateOf(settings.businessPhone) }
    var address by remember { mutableStateOf(settings.businessAddress) }
    var gstin by remember { mutableStateOf(settings.businessGstin) }
    var upiId by remember { mutableStateOf(settings.merchantUpiId) }
    var isSharing by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        if (businessName.isBlank() || businessName == "My Business") businessName = settings.businessName
        if (ownerName.isBlank()) ownerName = settings.ownerName
        if (phone.isBlank()) phone = settings.businessPhone
        if (address.isBlank()) address = settings.businessAddress
        if (gstin.isBlank()) gstin = settings.businessGstin
        if (upiId.isBlank()) upiId = settings.merchantUpiId
    }

    val previewBitmap = remember(businessName, tagline, ownerName, phone, address, gstin, upiId, selectedTheme) {
        CardImageGenerator.renderBusinessCardBitmap(
            businessName = businessName,
            tagline = tagline,
            ownerName = ownerName,
            phone = phone,
            address = address,
            gstin = gstin,
            merchantUpiId = upiId,
            theme = selectedTheme,
            width = 900,
            height = 516
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KhataTopAppBar(
                title = "Digital Business Card",
                subtitle = "Share your shop visiting card with UPI QR",
                onBack = onNavigateBack,
                backTestTag = "business_card_back"
            )
        }
    ) { innerPadding ->
        KhataPullToRefreshBox(
            onRefresh = {},
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(KhataTokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(KhataTokens.SectionSpacing)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(KhataTokens.HeroRadius),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredReveal(0)
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Business visiting card preview",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(900f / 516f)
                            .clip(RoundedCornerShape(KhataTokens.HeroRadius))
                    )
                }
            }

            item {
                SectionHeader(title = "Card Theme")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpaceSm)) {
                    items(BusinessCardTheme.entries) { theme ->
                        FilterChip(
                            selected = selectedTheme == theme,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTheme = theme
                            },
                            label = { Text(theme.label) },
                            leadingIcon = if (selectedTheme == theme) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.testTag("card_theme_${theme.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                val shareInteraction = remember { MutableInteractionSource() }
                val saveInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isSharing) return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isSharing = true
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    CardImageGenerator.saveBusinessCardPng(
                                        context = context,
                                        businessName = businessName,
                                        tagline = tagline,
                                        ownerName = ownerName,
                                        phone = phone,
                                        address = address,
                                        gstin = gstin,
                                        merchantUpiId = upiId,
                                        theme = selectedTheme
                                    )
                                }
                                isSharing = false
                                if (file != null) {
                                    CommunicationUtils.shareFile(
                                        context = context,
                                        file = file,
                                        mimeType = "image/png",
                                        chooserTitle = "Share Business Card",
                                        caption = "Visit ${businessName.ifBlank { "our shop" }}! ${if (phone.isNotBlank()) "Call: $phone" else ""}"
                                    )
                                } else {
                                    viewModel.emitMessage("Could not generate visiting card image")
                                }
                            }
                        },
                        enabled = !isSharing,
                        interactionSource = shareInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(KhataTokens.ButtonHeight)
                            .pressScale(shareInteraction)
                            .testTag("share_business_card_btn"),
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share Business Card", modifier = Modifier.size(KhataTokens.IconSizeSm))
                        Spacer(Modifier.width(KhataTokens.SpaceSm))
                        Text(if (isSharing) "Preparing..." else "Share Card PNG", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.updateBusinessProfile(
                                businessName = businessName,
                                ownerName = ownerName,
                                phone = phone,
                                address = address,
                                gstin = gstin,
                                merchantUpiId = upiId
                            )
                        },
                        interactionSource = saveInteraction,
                        modifier = Modifier
                            .height(KhataTokens.ButtonHeight)
                            .pressScale(saveInteraction)
                            .testTag("save_business_card_profile_btn"),
                        shape = RoundedCornerShape(KhataTokens.ControlRadius)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = "Save Profile", modifier = Modifier.size(KhataTokens.IconSizeSm))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.staggeredReveal(1)) {
                    SectionHeader(title = "Customize Card Details")
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = businessName,
                            onValueChange = { businessName = it },
                            label = { Text("Shop / Business Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("card_business_name")
                        )
                        OutlinedTextField(
                            value = tagline,
                            onValueChange = { tagline = it },
                            label = { Text("Business Category / Tagline") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("card_tagline")
                        )
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("Owner / Proprietor Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone / WhatsApp Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Shop Address") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = gstin,
                            onValueChange = { gstin = it.uppercase() },
                            label = { Text("GSTIN (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = upiId,
                            onValueChange = { upiId = it },
                            label = { Text("Merchant UPI ID (Adds Scan & Pay QR)") },
                            placeholder = { Text("e.g. myshop@okaxis") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        }
    }
}
