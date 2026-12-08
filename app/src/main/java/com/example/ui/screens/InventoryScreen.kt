package com.example.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StockMovementType
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.KhataPullToRefreshBox
import com.example.ui.components.KhataTopAppBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.springScaleEntrance
import com.example.ui.theme.springScrollReveal
import com.example.ui.theme.staggeredReveal
import com.example.ui.viewmodel.KhataProViewModel
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    viewModel: KhataProViewModel,
    products: List<ProductEntity>,
    movements: List<StockMovementEntity>,
    onBack: () -> Unit
) {
    val khataColors = LocalKhataColors.current
    val haptic = LocalHapticFeedback.current
    var showMovements by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var adjustingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var productPendingDelete by remember { mutableStateOf<ProductEntity?>(null) }

    val lowStockCount = remember(products) { products.count { it.availableQtyMilliUnits <= it.lowStockThresholdMilliUnits } }
    val productsById = remember(products) { products.associateBy { it.id } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KhataTopAppBar(
                title = "Inventory (${products.size})",
                onBack = onBack
            )
        },
        floatingActionButton = {
            val fabInteraction = remember { MutableInteractionSource() }
            FloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    editingProduct = null
                    showProductDialog = true
                },
                interactionSource = fabInteraction,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(KhataTokens.HeroRadius),
                modifier = Modifier
                    .pressScale(fabInteraction)
                    .testTag("add_product_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Product")
            }
        }
    ) { innerPadding ->
        KhataPullToRefreshBox(
            onRefresh = {},
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = KhataTokens.ScreenPadding)
                    .testTag("inventory_screen")
            ) {
                Spacer(Modifier.height(KhataTokens.SpaceSm))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !showMovements,
                        onClick = { showMovements = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Products (${products.size})") }
                    SegmentedButton(
                        selected = showMovements,
                        onClick = { showMovements = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Stock History (${movements.size})") }
                }

                if (lowStockCount > 0 && !showMovements) {
                    Spacer(Modifier.height(10.dp))
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = KhataTokens.CardRadius) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = khataColors.warning, modifier = Modifier.size(KhataTokens.IconSizeSm))
                            Spacer(Modifier.width(KhataTokens.SpaceSm))
                            Text(
                                text = "$lowStockCount product(s) at or below low-stock alert level.",
                                style = MaterialTheme.typography.bodySmall,
                                color = khataColors.warning
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (!showMovements) {
                    if (products.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Outlined.Inventory2,
                            title = "No products added yet",
                            subtitle = "Track stock quantities, purchase/selling prices, low-stock alerts, and link items directly to invoices.",
                            actionLabel = "+ Add First Product",
                            onAction = { editingProduct = null; showProductDialog = true }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(products, key = { _, it -> it.id }) { index, p ->
                                val isLow = p.availableQtyMilliUnits <= p.lowStockThresholdMilliUnits
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggeredReveal(index.coerceAtMost(8))
                                        .springScrollReveal()
                                        .animateItem(placementSpec = KhataMotion.listPlacementSpring),
                                    cornerRadius = KhataTokens.CardRadius,
                                    onClick = { editingProduct = p; showProductDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.name, style = MaterialTheme.typography.titleSmall)
                                            if (p.sku.isNotBlank()) {
                                                Text("SKU: ${p.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(Modifier.height(KhataTokens.SpaceXs))
                                            Text(
                                                "Buy: ${MoneyUtils.formatRupees(p.purchasePricePaise)}  •  Sell: ${MoneyUtils.formatRupees(p.sellingPricePaise)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${MoneyUtils.formatMilliUnits(p.availableQtyMilliUnits)} ${p.unit}",
                                                style = KhataNumericTypography.rowAmount,
                                                color = if (isLow) khataColors.warning else khataColors.receivable
                                            )
                                            if (isLow) {
                                                Spacer(Modifier.height(KhataTokens.SpaceXs))
                                                StatusPill("Low Stock", khataColors.warning, khataColors.warningContainer)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(KhataTokens.SpaceSm))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(KhataTokens.SpaceSm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val adjInteraction = remember { MutableInteractionSource() }
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                adjustingProduct = p
                                            },
                                            interactionSource = adjInteraction,
                                            shape = RoundedCornerShape(KhataTokens.ControlRadius),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.pressScale(adjInteraction)
                                        ) {
                                            Icon(Icons.Outlined.SwapVert, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Adjust Stock", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                productPendingDelete = p
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Product", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (movements.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Outlined.SwapVert,
                            title = "No stock movements",
                            subtitle = "Purchases, sales, and adjustments appear here.",
                            actionLabel = "View Products",
                            onAction = { showMovements = false }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(KhataTokens.SpaceSm)
                        ) {
                            itemsIndexed(movements, key = { _, it -> it.id }) { index, m ->
                                val isPositive = m.deltaMilliUnits >= 0L
                                val prodName = productsById[m.productId]?.name ?: "Product #${m.productId}"
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .staggeredReveal(index.coerceAtMost(8))
                                        .springScrollReveal()
                                        .animateItem(placementSpec = KhataMotion.listPlacementSpring),
                                    cornerRadius = KhataTokens.CardRadius
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prodName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${m.movementType} • ${DateUtils.formatDateTime(m.timestamp)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(
                                            text = "${if (isPositive) "+" else ""}${MoneyUtils.formatMilliUnits(m.deltaMilliUnits)}",
                                            style = KhataNumericTypography.rowAmount,
                                            color = if (isPositive) khataColors.receivable else khataColors.payable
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

    if (showProductDialog) {
        ProductEditorDialog(
            initial = editingProduct,
            onDismiss = { showProductDialog = false },
            onSave = { prod, onResult ->
                viewModel.saveProduct(
                    product = prod,
                    onSaved = {
                        onResult(null)
                        showProductDialog = false
                    },
                    onError = { err -> onResult(err) }
                )
            }
        )
    }

    adjustingProduct?.let { prod ->
        StockAdjustDialog(
            product = prod,
            onDismiss = { adjustingProduct = null },
            onConfirm = { type, qtyMilli, pricePaise, note, onResult ->
                viewModel.adjustStock(
                    productId = prod.id,
                    movementType = type,
                    qtyMilliUnits = qtyMilli,
                    unitPricePaise = pricePaise,
                    note = note,
                    onDone = {
                        onResult(null)
                        adjustingProduct = null
                    },
                    onError = { err -> onResult(err) }
                )
            }
        )
    }

    productPendingDelete?.let { prod ->
        AlertDialog(
            onDismissRequest = { productPendingDelete = null },
            modifier = Modifier.springScaleEntrance(),
            title = { Text("Delete ${prod.name}?") },
            text = {
                Text(
                    "This removes '${prod.name}' (${MoneyUtils.formatMilliUnits(prod.availableQtyMilliUnits)} ${prod.unit} in stock) and its stock movement history."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.deleteProduct(prod.id)
                        productPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { productPendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    onDismiss: () -> Unit,
    onSave: (ProductEntity, onResult: (String?) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var sku by remember { mutableStateOf(initial?.sku ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: "pcs") }
    var buyStr by remember { mutableStateOf(initial?.purchasePricePaise?.takeIf { it > 0 }?.let { MoneyUtils.paiseToPlainRupees(it) } ?: "") }
    var sellStr by remember { mutableStateOf(initial?.sellingPricePaise?.takeIf { it > 0 }?.let { MoneyUtils.paiseToPlainRupees(it) } ?: "") }
    var qtyStr by remember { mutableStateOf(initial?.let { MoneyUtils.formatMilliUnits(it.availableQtyMilliUnits) } ?: "0") }
    var lowStr by remember { mutableStateOf(initial?.let { MoneyUtils.formatMilliUnits(it.lowStockThresholdMilliUnits) } ?: "5") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val haptic = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        modifier = Modifier.springScaleEntrance(),
        title = { Text(if (initial == null) "Add Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it; errorMsg = null }, label = { Text("Product Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (pcs/kg)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = buyStr, onValueChange = { buyStr = it; errorMsg = null }, label = { Text("Purchase ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = sellStr, onValueChange = { sellStr = it; errorMsg = null }, label = { Text("Selling ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it; errorMsg = null }, label = { Text("Available Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = lowStr, onValueChange = { lowStr = it; errorMsg = null }, label = { Text("Low Stock Alert") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                if (errorMsg != null) Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (name.isBlank()) { errorMsg = "Enter product name."; return@Button }
                    val buyPaise = if (buyStr.isBlank()) 0L else {
                        MoneyUtils.parseRupeesToPaise(buyStr)?.takeIf { it >= 0L }
                            ?: run { errorMsg = "Enter a valid non-negative purchase price."; return@Button }
                    }
                    val sellPaise = if (sellStr.isBlank()) 0L else {
                        MoneyUtils.parseRupeesToPaise(sellStr)?.takeIf { it >= 0L }
                            ?: run { errorMsg = "Enter a valid non-negative selling price."; return@Button }
                    }
                    val qtyMilli = if (qtyStr.isBlank()) 0L else {
                        MoneyUtils.parseQuantityToMilliUnits(qtyStr)?.takeIf { it >= 0L }
                            ?: run { errorMsg = "Enter a valid non-negative available quantity."; return@Button }
                    }
                    val lowMilli = if (lowStr.isBlank()) 5000L else {
                        MoneyUtils.parseQuantityToMilliUnits(lowStr)?.takeIf { it >= 0L }
                            ?: run { errorMsg = "Enter a valid non-negative low-stock threshold."; return@Button }
                    }
                    val entity = (initial ?: ProductEntity(name = name.trim())).copy(
                        name = name.trim(),
                        sku = sku.trim(),
                        unit = unit.trim().ifBlank { "pcs" },
                        purchasePricePaise = buyPaise,
                        sellingPricePaise = sellPaise,
                        availableQtyMilliUnits = qtyMilli,
                        lowStockThresholdMilliUnits = lowMilli
                    )
                    errorMsg = null
                    isSaving = true
                    onSave(entity) { err ->
                        isSaving = false
                        if (err != null) errorMsg = err
                    }
                }
            ) { Text(if (isSaving) "Saving..." else "Save") }
        },
        dismissButton = { TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun StockAdjustDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirm: (StockMovementType, Long, Long, String, onResult: (String?) -> Unit) -> Unit
) {
    var type by remember { mutableStateOf(StockMovementType.PURCHASE) }
    var qtyStr by remember { mutableStateOf("1") }
    var priceStr by remember { mutableStateOf(MoneyUtils.paiseToPlainRupees(product.purchasePricePaise)) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val haptic = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        modifier = Modifier.springScaleEntrance(),
        title = { Text("Adjust Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(StockMovementType.PURCHASE, StockMovementType.SALE, StockMovementType.ADJUSTMENT_IN, StockMovementType.ADJUSTMENT_OUT).forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                priceStr = if (t == StockMovementType.SALE) MoneyUtils.paiseToPlainRupees(product.sellingPricePaise)
                                else MoneyUtils.paiseToPlainRupees(product.purchasePricePaise)
                                errorMsg = null
                            },
                            label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it; errorMsg = null }, label = { Text("Quantity (${product.unit})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = priceStr, onValueChange = { priceStr = it; errorMsg = null }, label = { Text("Unit Price (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val qtyMilli = MoneyUtils.parseQuantityToMilliUnits(qtyStr)
                    if (qtyMilli == null || qtyMilli <= 0L) {
                        errorMsg = "Enter a valid quantity greater than 0."
                        return@Button
                    }
                    val pricePaise = if (priceStr.isBlank()) 0L else {
                        MoneyUtils.parseRupeesToPaise(priceStr)?.takeIf { it >= 0L }
                            ?: run { errorMsg = "Enter a valid non-negative unit price."; return@Button }
                    }
                    errorMsg = null
                    isSaving = true
                    onConfirm(type, qtyMilli, pricePaise, note) { err ->
                        isSaving = false
                        if (err != null) errorMsg = err
                    }
                }
            ) { Text(if (isSaving) "Updating..." else "Update Stock") }
        },
        dismissButton = { TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") } }
    )
}
