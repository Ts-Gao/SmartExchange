package com.example.smartexchange

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.smartexchange.ui.theme.SmartExchangeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private val Ink = Color(0xFF16251F)
private val Muted = Color(0xFF78857F)
private val Green = Color(0xFF217455)
private val Mint = Color(0xFFE8F4ED)
private val Paper = Color(0xFFF6F8F5)
private val Line = Color(0xFFE7ECE8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialItems = LocalStore.readItems(this)
        val savedQuotes = LocalStore.readQuotes(this)
        val initialQuotes = savedQuotes.filterKeys { id -> initialItems.any { it.id == id } }
        if (initialQuotes.size != savedQuotes.size) LocalStore.saveQuotes(this, initialQuotes)
        val storedLanguage = LocalStore.language(this)
        val initialGuideSeen = LocalStore.hasSeenGuide(this)
        val appContext = this
        WidgetRefreshScheduler.ensureScheduled(appContext)
        WidgetRenderer.updateAll(appContext)
        setContent {
            val currencies by produceState(
                initialValue = listOf("ARS", "AUD", "BRL", "CAD", "CHF", "CNY", "EUR", "GBP", "JPY", "MXN", "USD", "UYU").map { CurrencyInfo(it, it) },
                key1 = Unit
            ) { value = withContext(Dispatchers.IO) { MarketData.currencies() } }
            SmartExchangeTheme(dynamicColor = false) {
                ExchangeApp(
                    initialItems, initialQuotes, currencies,
                    storedLanguage ?: deviceLanguage(),
                    initialGuideSeen,
                        refresh = { items, old ->
                            withContext(Dispatchers.IO) {
                                val rates = runCatching { MarketData.fxRates() }.getOrDefault(emptyMap())
                                val result = old.toMutableMap()
                                var failures = 0
                                items.forEach { item ->
                                    runCatching { MarketData.quote(item, rates) }
                                        .onSuccess { result[item.id] = it }
                                        .onFailure { failures++ }
                                }
                                result to failures
                            }
                        },
                        saveItems = { LocalStore.saveItems(appContext, it) },
                        saveQuotes = { LocalStore.saveQuotes(appContext, it) },
                        saveLanguage = { LocalStore.saveLanguage(appContext, it) },
                        markGuideSeen = { LocalStore.markGuideSeen(appContext) },
                        updateWidgets = { WidgetRenderer.updateAll(appContext) }
                    )
            }
        }
    }
}

private fun deviceLanguage(): String = when (Locale.getDefault().language) {
    "zh" -> "zh"; "es" -> "es"; else -> "en"
}

private data class Copy(val home: String, val converter: String, val settings: String, val title: String,
                        val subtitle: String, val refresh: String, val add: String, val edit: String, val done: String,
                        val compare: String, val noHistory: String, val offline: String, val delete: String,
                        val moveUp: String, val moveDown: String, val base: String, val quote: String,
                        val currency: String, val gold: String, val bitcoin: String, val search: String,
                        val amount: String, val result: String, val swap: String, val source: String,
                        val updated: String, val language: String, val empty: String, val addTitle: String,
                        val cancel: String, val save: String, val market: String, val reference: String,
                        val pair: String, val other: String, val quickGuide: String, val guideIntro: String,
                        val guideHome: String, val guideRates: String, val guideConverter: String, val guideRefresh: String,
                        val gotIt: String, val assetType: String, val goldType: String, val bitcoinType: String,
                        val pinToTop: String, val pinHint: String, val alreadyOnHome: String,
                        val filterTarget: String, val allFilters: String, val noFilterMatches: String, val clearFilters: String)

private val copies = mapOf(
    "en" to Copy("Prices", "Convert", "Settings", "SmartExchange", "Your markets, at a glance", "Refresh", "Add pair", "Edit", "Done", "vs 24h", "History unavailable yet", "Showing last saved prices · Update failed", "Remove", "Move up", "Move down", "From", "To", "Currency", "Gold · 24K / gram", "Bitcoin · 1 BTC", "Search currency", "Amount", "Converted value", "Swap", "Source", "Updated", "Language", "Add your first comparison", "Add comparison", "Cancel", "Save", "Rate type", "Reference price", "Comparison", "Other", "Quick start guide", "A few tips to get started", "Home: add a comparison, then choose the From and To currencies. Use Edit to reorder or remove cards.", "Rates: tap the rate type on an ARS card to switch Blue, Official, MEP or CCL.", "Converter: choose currencies, gold or Bitcoin on either side, enter an amount, and use the swap button to reverse it.", "Prices: tap refresh to update. Each card shows its source, update time and change against the closest available 24-hour history.", "Got it", "Asset type", "Gold", "Bitcoin", "Add to top", "Show this comparison first on Home.", "Already on Home", "To currency", "All", "No comparisons match these filters.", "Clear filters"),
    "zh" to Copy("行情", "换算", "设置", "SmartExchange", "你关注的价格，一眼看清", "刷新", "添加对比", "编辑", "完成", "较 24 小时", "暂无历史数据", "显示上次保存的价格 · 更新失败", "删除", "上移", "下移", "从", "换算为", "货币", "黄金 · 24K / 克", "比特币 · 1 BTC", "搜索货币", "金额", "换算结果", "交换", "来源", "更新时间", "语言", "添加第一个对比项", "添加对比项", "取消", "保存", "汇率类型", "参考价格", "对比", "其他", "快速上手", "几步了解如何使用", "行情：首页添加对比项，分别选择“从”和“换算为”的货币。点“编辑”可排序或删除。", "汇率：在阿根廷比索卡片上点汇率类型，可切换 Blue、官方、MEP 或 CCL。", "换算：两侧都可选择货币、黄金或比特币，输入金额即可换算；点交换按钮可反转方向。", "价格：点刷新更新。每张卡片显示来源、更新时间，以及与最近可用的 24 小时历史价格相比的涨跌。", "知道了", "资产类型", "黄金", "比特币", "置顶到首页", "添加后显示在行情列表最上方。", "已在首页", "兑为", "全部", "没有符合条件的对比项。", "清除筛选"),
    "es" to Copy("Precios", "Convertir", "Ajustes", "SmartExchange", "Tus mercados, de un vistazo", "Actualizar", "Añadir par", "Editar", "Listo", "vs 24 h", "Historial aún no disponible", "Se muestran precios guardados · Error al actualizar", "Eliminar", "Subir", "Bajar", "De", "A", "Moneda", "Oro · 24K / gramo", "Bitcoin · 1 BTC", "Buscar moneda", "Importe", "Valor convertido", "Invertir", "Fuente", "Actualizado", "Idioma", "Añade tu primera comparación", "Añadir comparación", "Cancelar", "Guardar", "Tipo de cambio", "Precio de referencia", "Comparación", "Otro", "Guía rápida", "Consejos para empezar", "Inicio: añade una comparación y elige las monedas de origen y destino. Usa Editar para ordenar o quitar tarjetas.", "Cotizaciones: toca el tipo de cambio en una tarjeta ARS para cambiar entre Blue, Oficial, MEP o CCL.", "Conversor: elige monedas, oro o Bitcoin en ambos lados, introduce un importe y usa el botón para invertir la conversión.", "Precios: toca actualizar. Cada tarjeta muestra la fuente, la hora y el cambio frente al dato histórico disponible más cercano a 24 h.", "Entendido", "Tipo de activo", "Oro", "Bitcoin", "Añadir arriba", "Esta comparación aparecerá primero en Inicio.", "Ya está en Inicio", "Convertir a", "Todas", "No hay comparaciones que coincidan.", "Borrar filtros")
)

@Composable
private fun ExchangeApp(
    initialItems: List<WatchItem>, initialQuotes: Map<String, Quote>, currencies: List<CurrencyInfo>,
    initialLanguage: String, initialGuideSeen: Boolean,
    refresh: suspend (List<WatchItem>, Map<String, Quote>) -> Pair<Map<String, Quote>, Int>,
    saveItems: (List<WatchItem>) -> Unit, saveQuotes: (Map<String, Quote>) -> Unit,
    saveLanguage: (String) -> Unit, markGuideSeen: () -> Unit, updateWidgets: () -> Unit
) {
    var items by remember { mutableStateOf(initialItems) }
    var quotes by remember { mutableStateOf(initialQuotes) }
    var language by remember { mutableStateOf(initialLanguage) }
    var tab by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var addDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(!initialGuideSeen) }
    val text = copies[language] ?: copies.getValue("en")
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    fun reload() {
        if (loading) return
        loading = true; failed = false
        scope.launch {
            val (newQuotes, failures) = refresh(items, quotes)
            quotes = newQuotes; saveQuotes(newQuotes); failed = failures > 0; loading = false
            updateWidgets()
        }
    }
    LaunchedEffect(Unit) { reload() }

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(
                    onClick = { addDialog = true },
                    modifier = Modifier.semantics { contentDescription = text.add },
                    containerColor = Green,
                    contentColor = Color.White
                ) { Text("＋", style = MaterialTheme.typography.headlineSmall) }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("◷") }, label = { Text(text.home) })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("⇄") }, label = { Text(text.converter) })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("⚙") }, label = { Text(text.settings) })
            }
        }
    ) { padding ->
        when (tab) {
            0 -> HomeScreen(items, quotes, currencies, text, loading, failed, editing,
                onRefresh = ::reload, onEdit = { editing = !editing },
                onRemove = { item -> items = items.filterNot { it.id == item.id }; saveItems(items); updateWidgets() },
                onReorder = { from, to ->
                    if (to in items.indices && from in items.indices) {
                        val mutable = items.toMutableList(); val moved = mutable.removeAt(from); mutable.add(to, moved)
                        items = mutable; saveItems(items)
                    }
                }, onMarket = { item, market ->
                    items = items.map { if (it.id == item.id) it.copy(market = market) else it }
                    saveItems(items); updateWidgets(); reload()
                }, modifier = Modifier.padding(padding))
            1 -> ConverterScreen(currencies, text, quotes, modifier = Modifier.padding(padding))
            else -> SettingsScreen(language, text, onLanguage = { language = it; saveLanguage(it); updateWidgets() }, onGuide = { showGuide = true }, modifier = Modifier.padding(padding))
        }
    }
    if (addDialog) AddPairDialog(currencies, text, onDismiss = { addDialog = false }, onAdd = { item, pinToTop ->
        val existingIndex = items.indexOfFirst { it.comparisonKey() == item.comparisonKey() }
        if (existingIndex >= 0) {
            val existing = items[existingIndex]
            if (pinToTop && existingIndex != 0) {
                items = listOf(existing) + items.filterNot { it.id == existing.id }
                saveItems(items)
            }
            addDialog = false
            updateWidgets()
            scope.launch { snackbarHostState.showSnackbar(text.alreadyOnHome) }
        } else {
            items = if (pinToTop) listOf(item) + items else items + item
            saveItems(items); addDialog = false; reload()
        }
    })
    if (showGuide) GuideDialog(text, onDismiss = { showGuide = false; markGuideSeen() })
}

@Composable
private fun HomeScreen(
    items: List<WatchItem>, quotes: Map<String, Quote>, currencies: List<CurrencyInfo>, text: Copy,
    loading: Boolean, failed: Boolean, editing: Boolean, onRefresh: () -> Unit,
    onEdit: () -> Unit, onRemove: (WatchItem) -> Unit, onReorder: (Int, Int) -> Unit,
    onMarket: (WatchItem, String) -> Unit, modifier: Modifier = Modifier
) {
    var targetFilter by remember { mutableStateOf<String?>(null) }
    var typeFilter by remember { mutableStateOf<AssetType?>(null) }
    var currencyPickerOpen by remember { mutableStateOf(false) }
    var targetCurrencyQuery by remember { mutableStateOf("") }
    var typeMenuOpen by remember { mutableStateOf(false) }
    val availableTargetCurrencies = remember(items, currencies) {
        val homeTargets = items.map { it.quote.uppercase() }.toSet()
        currencies.filter { it.code.uppercase() in homeTargets }
    }
    val visibleItems = items.filter { item ->
        (targetFilter == null || item.quote.equals(targetFilter, true)) && (typeFilter == null || item.type == typeFilter)
    }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(3.dp)); Text(text.subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
                TextButton(onClick = onEdit) { Text(if (editing) text.done else text.edit, color = Green) }
                IconButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "…" else "↻", color = Green, style = MaterialTheme.typography.titleLarge) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = targetFilter != null,
                    onClick = { currencyPickerOpen = true },
                    modifier = Modifier.weight(1f),
                    label = { Text("${text.filterTarget}: ${targetFilter ?: text.allFilters}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                )
                Box(Modifier.weight(1f)) {
                    FilterChip(
                        selected = typeFilter != null,
                        onClick = { typeMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("${text.assetType}: ${typeFilter?.let { assetTypeLabel(it, text) } ?: text.allFilters}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                    )
                    DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                        DropdownMenuItem(text = { Text(text.allFilters) }, onClick = { typeFilter = null; typeMenuOpen = false })
                        listOf(AssetType.CURRENCY, AssetType.GOLD, AssetType.BITCOIN).forEach { type ->
                            DropdownMenuItem(text = { Text(assetTypeLabel(type, text)) }, onClick = { typeFilter = type; typeMenuOpen = false })
                        }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (failed) item { Text(text.offline, color = Color(0xFF9A5A24), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2DF)).padding(12.dp)) }
            if (items.isEmpty()) item { Surface(shape = RoundedCornerShape(22.dp), color = Color.White) { Text(text.empty, Modifier.fillMaxWidth().padding(28.dp), color = Muted) } }
            else if (visibleItems.isEmpty()) item {
                Surface(shape = RoundedCornerShape(22.dp), color = Color.White) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text.noFilterMatches, color = Muted)
                        TextButton(onClick = { targetFilter = null; typeFilter = null }) { Text(text.clearFilters, color = Green) }
                    }
                }
            }
            itemsIndexed(visibleItems, key = { _, item -> item.id }) { _, item ->
                val fullIndex = items.indexOfFirst { it.id == item.id }
                PriceCard(item, quotes[item.id], currencies, text, editing,
                    onRemove = { onRemove(item) }, onMoveUp = { onReorder(fullIndex, fullIndex - 1) }, onMoveDown = { onReorder(fullIndex, fullIndex + 1) },
                    onMarket = { onMarket(item, it) })
            }
            if (items.isNotEmpty()) item { Text("${text.reference} · XAUS / Kraken / Frankfurter / Bluelytics / DolarAPI", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp)) }
        }
        if (currencyPickerOpen) CurrencyPicker(
            availableTargetCurrencies, text, targetCurrencyQuery, onQuery = { targetCurrencyQuery = it }, onDismiss = { currencyPickerOpen = false }, includeAssets = false,
            includeAllOption = true, allLabel = text.allFilters,
            onSelect = { code -> targetFilter = code.ifBlank { null }; currencyPickerOpen = false; targetCurrencyQuery = "" }
        )
    }
}

@Composable
private fun PriceCard(item: WatchItem, quote: Quote?, currencies: List<CurrencyInfo>, text: Copy, editing: Boolean,
                      onRemove: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, onMarket: (String) -> Unit) {
    var marketMenu by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 1.dp) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Mint), contentAlignment = Alignment.Center) {
                    Text(when (item.type) { AssetType.GOLD -> "Au"; AssetType.BITCOIN -> "₿"; else -> "↔" }, color = Green, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(pairTitle(item, text), color = Ink, fontWeight = FontWeight.SemiBold)
                    Text(if (item.type == AssetType.CURRENCY && item.base == "USD" && item.quote == "ARS") marketName(item.market) else quote?.marketLabel ?: text.reference,
                        color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                if (editing) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row {
                            Text("↑", Modifier.clickable(onClick = onMoveUp).padding(7.dp), color = Green)
                            Text("↓", Modifier.clickable(onClick = onMoveDown).padding(7.dp), color = Green)
                            Text("×", Modifier.clickable(onClick = onRemove).padding(7.dp), color = Color(0xFFB44949))
                        }
                    }
                }
            }
            Spacer(Modifier.height(19.dp))
            Text(formatMoney(quote?.price, item.quote), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                quote?.percent?.let { value ->
                    val up = value >= 0
                    Text("${if (up) "↑" else "↓"} ${formatPercent(value)}", color = if (up) Green else Color(0xFFBF5551), fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (up) Mint else Color(0xFFFFEFEE)).padding(horizontal = 9.dp, vertical = 5.dp))
                    Spacer(Modifier.width(8.dp)); Text("${formatMoney(quote.change, item.quote)} ${text.compare}", color = Muted, style = MaterialTheme.typography.labelMedium)
                } ?: Text(text.noHistory, color = Muted, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Sparkline(quote?.history.orEmpty(), Modifier.width(72.dp).height(34.dp), quote?.change?.let { it >= 0 } ?: true)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("● ${quote?.source ?: text.source}", color = Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                Text(quote?.updatedAt?.let { "${text.updated} ${formatTime(it)}" } ?: text.updated, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
            if (item.type == AssetType.CURRENCY && item.quote == "ARS") {
                Spacer(Modifier.height(8.dp))
                Box {
                    TextButton(onClick = { marketMenu = true }, contentPadding = PaddingValues(0.dp)) {
                        Text("${text.market}: ${marketName(item.market)}  ▾", color = Green, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = marketMenu, onDismissRequest = { marketMenu = false }) {
                        listOf("blue", "official", "mep", "ccl", "wholesale", "card", "crypto").forEach { market ->
                            DropdownMenuItem(text = { Text(marketName(market)) }, onClick = { marketMenu = false; onMarket(market) })
                        }
                    }
                }
            }
            quote?.comparedAt?.let { Text("${text.compare}: ${formatTime(it)} · ${quote.marketLabel}", color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun Sparkline(points: List<PricePoint>, modifier: Modifier, positive: Boolean) {
    val color = if (positive) Green else Color(0xFFBF5551)
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val values = points.map { it.value }
        val min = values.minOrNull() ?: return@Canvas
        val max = values.maxOrNull() ?: return@Canvas
        val span = (max - min).takeIf { it > 0.0 } ?: 1.0
        val pathPoints = values.mapIndexed { index, v ->
            val x = size.width * index / (values.size - 1)
            val y = size.height - ((v - min) / span * (size.height - 4.dp.toPx())) - 2.dp.toPx()
            androidx.compose.ui.geometry.Offset(x, y.toFloat())
        }
        for (i in 0 until pathPoints.lastIndex) drawLine(color, pathPoints[i], pathPoints[i + 1], strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun ConverterScreen(currencies: List<CurrencyInfo>, text: Copy, quotes: Map<String, Quote>, modifier: Modifier = Modifier) {
    var amount by remember { mutableStateOf("1") }
    var from by remember { mutableStateOf("USD") }
    var to by remember { mutableStateOf("ARS") }
    var market by remember { mutableStateOf("blue") }
    var query by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var pickFrom by remember { mutableStateOf(true) }
    val rate by produceState<Double?>(null, from, to, market, quotes) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val rates = MarketData.fxRates()
                fun usdValue(code: String): Double = when (code) {
                    "USD" -> 1.0
                    "ARS" -> 1.0 / MarketData.getRateForConverter("USD", "ARS", market)
                    "XAU" -> quotes["gold-usd"]?.price ?: MarketData.assetUsd("XAU")
                    "BTC" -> quotes["btc-usd"]?.price ?: MarketData.assetUsd("BTC")
                    else -> 1.0 / (rates[code]?.first ?: error("Currency unavailable"))
                }
                usdValue(from) / usdValue(to)
            }.getOrNull()
        }
    }
    val result = amount.toDoubleOrNull()?.let { a -> rate?.let { a * it } }
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text(text.converter, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(5.dp)); Text(text.subtitle, color = Muted)
        Spacer(Modifier.height(24.dp))
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text.amount, color = Muted, style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.replace(',', '.') }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), textStyle = MaterialTheme.typography.headlineSmall)
                CurrencySelector(from, text.base, onClick = { pickFrom = true; picking = true })
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    HorizontalDivider(color = Line)
                    Surface(shape = CircleShape, color = Mint, modifier = Modifier.size(42.dp).clickable {
                        val swap = from; from = to; to = swap
                    }) { Box(contentAlignment = Alignment.Center) { Text("⇅", color = Green, style = MaterialTheme.typography.titleLarge) } }
                }
                CurrencySelector(to, text.quote, onClick = { pickFrom = false; picking = true })
                if (to == "ARS" || from == "ARS") {
                    Text(text.market, color = Muted, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("blue", "official", "mep", "ccl").forEach { m ->
                            FilterChip(selected = market == m, onClick = { market = m }, label = { Text(marketName(m)) })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(text.result, color = Muted, style = MaterialTheme.typography.labelLarge)
                Text(result?.let { formatMoney(it, to) } ?: "—", color = Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(rate?.let { "1 $from = ${formatNumber(it)} $to" } ?: "—", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(text.reference, style = MaterialTheme.typography.labelMedium, color = Muted)
        Spacer(Modifier.height(7.dp))
        Text("1 XAU = ${formatMoney(quotes["gold-usd"]?.price, "USD")} / g", color = Ink)
        Text("1 BTC = ${formatMoney(quotes["btc-usd"]?.price, "USD")}", color = Ink)
    }
    if (picking) CurrencyPicker(currencies, text, query, onQuery = { query = it }, onDismiss = { picking = false; query = "" }, onSelect = { code ->
        if (pickFrom) from = code else to = code
        picking = false; query = ""
    })
}

@Composable
private fun CurrencySelector(code: String, label: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = Paper, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(label, color = Muted, style = MaterialTheme.typography.labelSmall); Text(code, color = Ink, fontWeight = FontWeight.SemiBold) }
            Text("⌄", color = Green)
        }
    }
}

@Composable
private fun AddPairDialog(currencies: List<CurrencyInfo>, text: Copy, onDismiss: () -> Unit, onAdd: (WatchItem, Boolean) -> Unit) {
    var type by remember { mutableStateOf(AssetType.CURRENCY) }
    var base by remember { mutableStateOf("USD") }
    var quote by remember { mutableStateOf("ARS") }
    var market by remember { mutableStateOf("blue") }
    var picking by remember { mutableStateOf(false) }
    var pickBase by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var pinToTop by remember { mutableStateOf(false) }

    AlertDialog(onDismissRequest = onDismiss, containerColor = Color.White,
        title = { Text(text.addTitle, fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text.assetType, color = Muted, style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(AssetType.CURRENCY to text.currency, AssetType.GOLD to text.goldType, AssetType.BITCOIN to text.bitcoinType).forEach { (asset, label) ->
                            FilterChip(
                                selected = type == asset,
                                onClick = {
                                    type = asset
                                    base = when (asset) { AssetType.CURRENCY -> "USD"; AssetType.GOLD -> "XAU"; AssetType.BITCOIN -> "BTC" }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text(label, maxLines = 1) } },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                            )
                        }
                    }
                }
                if (type == AssetType.CURRENCY) {
                    CurrencySelector(base, text.base, onClick = { pickBase = true; query = ""; picking = true })
                } else {
                    Text(if (type == AssetType.GOLD) text.gold else text.bitcoin, color = Muted)
                }
                CurrencySelector(quote, text.quote, onClick = { pickBase = false; query = ""; picking = true })
                if (quote == "ARS") {
                    Surface(shape = RoundedCornerShape(16.dp), color = Paper, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(text.market, color = Muted, style = MaterialTheme.typography.labelMedium)
                            listOf("blue", "official", "mep", "ccl").chunked(2).forEach { rowMarkets ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowMarkets.forEach { m ->
                                        FilterChip(
                                            selected = market == m,
                                            onClick = { market = m },
                                            modifier = Modifier.weight(1f),
                                            label = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text(marketName(m), maxLines = 1) } },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (pinToTop) Mint else Paper,
                    modifier = Modifier.fillMaxWidth().clickable { pinToTop = !pinToTop }
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(text.pinToTop, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(text.pinHint, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = pinToTop, onCheckedChange = { pinToTop = it })
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = {
            val id = "${base.lowercase()}-${quote.lowercase()}-${UUID.randomUUID().toString().take(6)}"
            onAdd(WatchItem(id, base, quote, type, market), pinToTop)
        }) { Text(text.save, color = Green, fontWeight = FontWeight.SemiBold) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(text.cancel, color = Muted) } })

    if (picking) CurrencyPicker(currencies, text, query, onQuery = { query = it }, onDismiss = { picking = false }, includeAssets = false, onSelect = { code ->
        if (pickBase) base = code else quote = code
        picking = false
    })
}

@Composable
private fun CurrencyPicker(currencies: List<CurrencyInfo>, text: Copy, query: String, onQuery: (String) -> Unit, onDismiss: () -> Unit, includeAssets: Boolean = true, includeAllOption: Boolean = false, allLabel: String = "", onSelect: (String) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(text.search) }, text = {
        Column {
            OutlinedTextField(query, onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(text.currency) })
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                if (includeAllOption) item {
                    Text(allLabel, Modifier.fillMaxWidth().clickable { onSelect("") }.padding(vertical = 12.dp), color = Ink, fontWeight = FontWeight.SemiBold)
                }
                if (includeAssets) item { listOf("XAU", "BTC").filter { it.contains(query, true) || assetDisplay(it, text).contains(query, true) }.forEach { code ->
                    Text("${if (code == "XAU") "Au · 1 g" else "₿ · 1 BTC"}", Modifier.fillMaxWidth().clickable { onSelect(code) }.padding(vertical = 10.dp), color = Ink)
                } }
                itemsIndexed(currencies.filter { it.code.contains(query, true) || it.name.contains(query, true) }.take(60)) { _, c ->
                    Text("${c.code}  ${c.name}", Modifier.fillMaxWidth().clickable { onSelect(c.code) }.padding(vertical = 10.dp), color = Ink)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(text.cancel) } })
}

@Composable
private fun SettingsScreen(language: String, text: Copy, onLanguage: (String) -> Unit, onGuide: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text(text.settings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(22.dp))
        OutlinedButton(onClick = onGuide, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text(text.quickGuide, color = Green) }
        Spacer(Modifier.height(22.dp))
        Text(text.language, color = Muted, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White) {
            Column {
                listOf("zh" to "简体中文", "en" to "English", "es" to "Español").forEach { (code, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onLanguage(code) }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), color = Ink); if (language == code) Text("✓", color = Green, fontWeight = FontWeight.Bold)
                    }
                    if (code != "es") HorizontalDivider(color = Line)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("SmartExchange · 1.0", color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(text.reference, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GuideDialog(text: Copy, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.quickGuide, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(text.guideIntro, color = Muted)
                Text("1.  ${text.guideHome}", color = Ink)
                Text("2.  ${text.guideRates}", color = Ink)
                Text("3.  ${text.guideConverter}", color = Ink)
                Text("4.  ${text.guideRefresh}", color = Ink)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(text.gotIt, color = Green) } }
    )
}

private fun pairTitle(item: WatchItem, text: Copy): String = when (item.type) {
    AssetType.GOLD -> "1 g ${if (text.gold.startsWith("黄金")) "黄金" else if (text.gold.startsWith("Oro")) "Oro" else "Gold"} → ${item.quote}"
    AssetType.BITCOIN -> "1 BTC → ${item.quote}"
    AssetType.CURRENCY -> "${item.base} → ${item.quote}"
}

private fun assetDisplay(code: String, text: Copy): String = when (code) { "XAU" -> text.gold; "BTC" -> text.bitcoin; else -> code }

private fun assetTypeLabel(type: AssetType, text: Copy): String = when (type) {
    AssetType.CURRENCY -> text.currency
    AssetType.GOLD -> text.goldType
    AssetType.BITCOIN -> text.bitcoinType
}

private fun marketName(market: String): String = when (market) {
    "official" -> "Official"; "mep" -> "MEP"; "ccl" -> "CCL"; "wholesale" -> "Wholesale"
    "card" -> "Card"; "crypto" -> "Crypto"; else -> "Dollar Blue"
}

private fun formatMoney(value: Double?, currency: String): String {
    if (value == null) return "—"
    val format = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = if (abs(value) < 1) 6 else 2
        minimumFractionDigits = if (abs(value) < 1) 4 else 2
    }
    val sign = when (currency) { "USD" -> "$"; "ARS" -> "AR$"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; "CNY" -> "CN¥"; else -> "$currency " }
    return "$sign${format.format(value)}"
}

private fun formatNumber(value: Double): String = NumberFormat.getNumberInstance(Locale.getDefault()).apply { maximumFractionDigits = 6 }.format(value)
private fun formatPercent(value: Double): String = NumberFormat.getNumberInstance(Locale.getDefault()).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(kotlin.math.abs(value)) + "%"
private fun formatTime(value: Long): String = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(value))
