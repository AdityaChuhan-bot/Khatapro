package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.dao.PartyWithSummary
import com.example.data.local.entity.*
import com.example.util.MoneyUtils

@Composable
fun BusinessHub(
    parties: List<PartyWithSummary>,
    invoices: List<InvoiceEntity>,
    products: List<ProductEntity>,
    onCsv: () -> Unit,
    onPdf: (PartyWithSummary) -> Unit,
    onInvoice: (Long, String, String, Long, Boolean, Boolean) -> Unit,
    onProduct: (ProductEntity) -> Unit,
    onStock: (Long, StockMovementType, Long, Long, String) -> Unit
) {
    var section by remember { mutableStateOf("Statements") }
    var invoiceOpen by remember { mutableStateOf(false) }
    var productOpen by remember { mutableStateOf(false) }
    var stockProduct by remember { mutableStateOf<ProductEntity?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Statements", "Invoices", "Inventory").forEach { name ->
                FilterChip(section == name, { section = name }, label = { Text(name) })
            }
        }
        when (section) {
            "Statements" -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Account reports", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Share account statements as paginated PDFs or export the transaction ledger.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onCsv, modifier = Modifier.fillMaxWidth()) { Text("Export ledger CSV") }
                parties.forEach { party -> Card(shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(party.party.name, fontWeight = FontWeight.SemiBold)
                            Text(party.transactionCount.toString() + " entries · " + MoneyUtils.formatRupees(kotlin.math.abs(party.netBalancePaise)), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onPdf(party) }) { Text("PDF") }
                    }
                } }
            }
            "Invoices" -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Invoices", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Button(onClick = { invoiceOpen = true }, enabled = parties.any { it.party.type == PartyType.CUSTOMER.name }) { Text("+ New") }
                }
                if (parties.none { it.party.type == PartyType.CUSTOMER.name }) Text("Add a customer before creating an invoice.")
                else if (invoices.isEmpty()) Text("No invoices yet. Create a cash or credit invoice.")
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    invoices.forEach { inv -> Card(shape = RoundedCornerShape(15.dp)) {
                        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(inv.invoiceNumber + " · " + inv.partyName, fontWeight = FontWeight.SemiBold)
                                Text(inv.invoiceType.replace("_", " ") + " · " + inv.status + if (inv.isGst) " · GST" else "", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(MoneyUtils.formatRupees(inv.grandTotalPaise), fontWeight = FontWeight.Bold)
                        }
                    } }
                }
            }
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Inventory", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Button(onClick = { productOpen = true }) { Text("+ Product") }
                }
                if (products.isEmpty()) Text("Your product list is empty. Add products to track stock.")
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    products.forEach { product -> Card(shape = RoundedCornerShape(15.dp)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(product.name, fontWeight = FontWeight.SemiBold)
                                Text("SKU " + product.sku.ifBlank { "—" } + " · Low stock below " + MoneyUtils.formatMilliUnits(product.lowStockThresholdMilliUnits), style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(MoneyUtils.formatMilliUnits(product.availableQtyMilliUnits) + " " + product.unit, fontWeight = FontWeight.Bold, color = if (product.availableQtyMilliUnits <= product.lowStockThresholdMilliUnits) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                TextButton(onClick = { stockProduct = product }) { Text("Adjust") }
                            }
                        }
                    } }
                }
            }
        }
    }
    if (invoiceOpen) InvoiceDialog(parties, { invoiceOpen = false }, { id, name, description, amount, gst, credit ->
        onInvoice(id, name, description, amount, gst, credit); invoiceOpen = false
    })
    if (productOpen) ProductDialog({ productOpen = false }, { onProduct(it); productOpen = false })
    stockProduct?.let { product -> StockDialog(product, { stockProduct = null }, { type, qty, price, note ->
        onStock(product.id, type, qty, price, note); stockProduct = null
    }) }
}

@Composable
private fun InvoiceDialog(parties: List<PartyWithSummary>, dismiss: () -> Unit, save: (Long, String, String, Long, Boolean, Boolean) -> Unit) {
    var selected by remember { mutableLongStateOf(parties.firstOrNull { it.party.type == PartyType.CUSTOMER.name }?.party?.id ?: 0L) }
    var menu by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var gst by remember { mutableStateOf(false) }
    var credit by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val party = parties.firstOrNull { it.party.id == selected && it.party.type == PartyType.CUSTOMER.name }
    AlertDialog(onDismissRequest = dismiss, title = { Text("New invoice") },
        text = { Column(Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(party?.party?.name ?: "Select customer") }
                DropdownMenu(menu, { menu = false }) { parties.filter { it.party.type == PartyType.CUSTOMER.name }.forEach { p ->
                    DropdownMenuItem(text = { Text(p.party.name) }, onClick = { selected = p.party.id; menu = false })
                } }
            }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Item / description") }, singleLine = true)
            OutlinedTextField(amount, { amount = it; error = null }, Modifier.fillMaxWidth(), label = { Text("Unit price (₹)") }, singleLine = true)
            Row { FilterChip(gst, { gst = it }, label = { Text("GST invoice (18%)") }); FilterChip(credit, { credit = it }, label = { Text("Credit") }); FilterChip(!credit, { credit = !it }, label = { Text("Cash / paid") }) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = {
            val paise = MoneyUtils.parseRupeesToPaise(amount)
            if (party == null) { error = "Select a customer."; return@TextButton }
            if (title.isBlank()) { error = "Enter an item description."; return@TextButton }
            if (paise == null || paise <= 0L) { error = "Enter a valid amount."; return@TextButton }
            save(selected, party.party.name, title.trim(), paise, gst, credit)
        }) { Text("Create invoice") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun ProductDialog(dismiss: () -> Unit, save: (ProductEntity) -> Unit) {
    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pcs") }
    var price by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Add product") },
        text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Product name") }, singleLine = true)
            OutlinedTextField(sku, { sku = it }, Modifier.fillMaxWidth(), label = { Text("SKU") }, singleLine = true)
            OutlinedTextField(unit, { unit = it }, Modifier.fillMaxWidth(), label = { Text("Unit (pcs, kg, etc.)") }, singleLine = true)
            OutlinedTextField(price, { price = it }, Modifier.fillMaxWidth(), label = { Text("Purchase price (₹)") }, singleLine = true)
            OutlinedTextField(stock, { stock = it }, Modifier.fillMaxWidth(), label = { Text("Opening stock") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = {
            val paise = if (price.isBlank()) 0L else MoneyUtils.parseRupeesToPaise(price)
            val qty = if (stock.isBlank()) 0L else MoneyUtils.parseQuantityToMilliUnits(stock)
            if (name.isBlank()) { error = "Enter a product name."; return@TextButton }
            if (paise == null || qty == null || qty < 0L) { error = "Enter valid price and stock values."; return@TextButton }
            save(ProductEntity(name = name.trim(), sku = sku.trim(), unit = unit.ifBlank { "pcs" }, purchasePricePaise = paise, availableQtyMilliUnits = qty))
        }) { Text("Save product") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun StockDialog(product: ProductEntity, dismiss: () -> Unit, save: (StockMovementType, Long, Long, String) -> Unit) {
    var quantity by remember { mutableStateOf("") }
    var price by remember { mutableStateOf(MoneyUtils.paiseToPlainRupees(product.purchasePricePaise)) }
    var note by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(StockMovementType.PURCHASE) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Adjust " + product.name) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row { FilterChip(type == StockMovementType.PURCHASE, { type = StockMovementType.PURCHASE }, label = { Text("Stock in") }); FilterChip(type == StockMovementType.SALE, { type = StockMovementType.SALE }, label = { Text("Stock out") }) }
            OutlinedTextField(quantity, { quantity = it }, Modifier.fillMaxWidth(), label = { Text("Quantity (" + product.unit + ")") }, singleLine = true)
            OutlinedTextField(price, { price = it }, Modifier.fillMaxWidth(), label = { Text("Unit price (₹)") }, singleLine = true)
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note") })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } },
        confirmButton = { TextButton(onClick = {
            val qty = MoneyUtils.parseQuantityToMilliUnits(quantity)
            val paise = MoneyUtils.parseRupeesToPaise(price)
            if (qty == null || qty <= 0L || paise == null) { error = "Enter a positive quantity and valid price."; return@TextButton }
            save(type, qty, paise, note)
        }) { Text("Save adjustment") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
