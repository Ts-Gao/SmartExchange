package com.example.smartexchange

import android.os.Bundle
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.ceil
import kotlin.math.log10

private val Ink = Color(0xFF16251F)
private val Muted = Color(0xFF78857F)
private val Green = Color(0xFF217455)
private val Mint = Color(0xFFE8F4ED)
private val Paper = Color(0xFFF6F8F5)
private val Line = Color(0xFFE7ECE8)

private data class HomePalette(
    val background: Color, val surface: Color, val primary: Color, val secondary: Color,
    val accent: Color, val accentSoft: Color, val outline: Color, val grid: Color,
    val positive: Color, val negative: Color, val chartPanel: Color, val chartPanelText: Color
)

private fun homePalette(appearance: HomeAppearance) = when (appearance) {
    HomeAppearance.CLASSIC_LIGHT -> HomePalette(Paper, Color.White, Ink, Muted, Green, Mint, Line, Color(0xFFE9EEEA), Green, Color(0xFFBF5551), Color(0xFF18201D), Color(0xFFF4F7F5))
    HomeAppearance.OLED_BLACK -> HomePalette(Color.Black, Color(0xFF0D0F10), Color(0xFFF4F7F5), Color(0xFF9AA5A0), Color(0xFF63D6B1), Color(0xFF11251F), Color(0xFF292D2B), Color(0xFF252A28), Color(0xFF63D6B1), Color(0xFFFF7770), Color(0xFF111719), Color(0xFFE8F0ED))
    HomeAppearance.GRAPHITE_DARK -> HomePalette(Color(0xFF11151A), Color(0xFF1D2329), Color(0xFFF2F5F7), Color(0xFFA7B0B8), Color(0xFF8ADBC1), Color(0xFF20352F), Color(0xFF303941), Color(0xFF353E46), Color(0xFF6ED5A9), Color(0xFFFF8078), Color(0xFF171D22), Color(0xFFF2F5F7))
    HomeAppearance.WARM_IVORY -> HomePalette(Color(0xFFF5EFE4), Color(0xFFFFFBF4), Color(0xFF30271E), Color(0xFF817568), Color(0xFF8B5E3C), Color(0xFFF2E4D5), Color(0xFFE7D9C8), Color(0xFFE9DFD2), Color(0xFF287654), Color(0xFFB64D45), Color(0xFF18201D), Color(0xFFF4F7F5))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialItems = LocalStore.readItems(this)
        val savedQuotes = LocalStore.readQuotes(this)
        val initialQuotes = savedQuotes.filterKeys { id -> initialItems.any { it.id == id } }
        if (initialQuotes.size != savedQuotes.size) LocalStore.saveQuotes(this, initialQuotes)
        val storedLanguage = LocalStore.language(this)
        val storedAppearance = LocalStore.homeAppearance(this)
        val storedChartStyle = LocalStore.chartStyle(this)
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
                    storedAppearance, storedChartStyle,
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
                        saveAppearance = { LocalStore.saveHomeAppearance(appContext, it) },
                        saveChartStyle = { LocalStore.saveChartStyle(appContext, it) },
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
                        val filterTarget: String, val allFilters: String, val noFilterMatches: String, val clearFilters: String,
                        val details: String, val history: String, val last24h: String, val last7d: String, val allHistory: String,
                        val noChartData: String, val priceAt: String, val changeAmount: String, val duplicatePrompt: String,
                        val pinExisting: String, val keepPosition: String, val appearance: String, val chartStyle: String,
                        val themeClassic: String, val themeOled: String, val themeGraphite: String, val themeWarm: String,
                        val chartGradient: String, val chartGrid: String, val chartDark: String,
                        val high: String, val low: String)

private val copies = mapOf(
    "en" to Copy("Prices", "Convert", "Settings", "SmartExchange", "Your markets, at a glance", "Refresh", "Add pair", "Edit", "Done", "vs 24h", "History unavailable yet", "Showing last saved prices · Update failed", "Remove", "Move up", "Move down", "From", "To", "Currency", "Gold · 24K / gram", "Bitcoin · 1 BTC", "Search currency", "Amount", "Converted value", "Swap", "Source", "Updated", "Language", "Add your first comparison", "Add comparison", "Cancel", "Save", "Rate type", "Reference price", "Comparison", "Other", "Quick start guide", "A few tips to get started", "Home: add a comparison, then choose the From and To currencies. Use Edit to reorder or remove cards.", "Rates: tap the rate type on an ARS card to switch Blue, Official, MEP or CCL.", "Converter: choose currencies, gold or Bitcoin on either side, enter an amount, and use the swap button to reverse it.", "Prices: tap refresh to update. Each card shows its source, update time and change against the closest available 24-hour history.", "Got it", "Asset type", "Gold", "Bitcoin", "Add to top", "Show this comparison first on Home.", "Already on Home", "To currency", "All", "No comparisons match these filters.", "Clear filters", "Details", "Price history", "24 hours", "7 days", "All data", "Chart data is not available yet.", "Price at", "Change", "This comparison is already on Home. Would you like to move it to the top?", "Pin to top", "Keep position", "Home appearance", "Chart background", "Classic light", "OLED black", "Graphite dark", "Warm ivory", "Theme gradient", "Clean grid", "Dark panel", "High", "Low"),
    "zh" to Copy("行情", "换算", "设置", "SmartExchange", "你关注的价格，一眼看清", "刷新", "添加对比", "编辑", "完成", "较 24 小时", "暂无历史数据", "显示上次保存的价格 · 更新失败", "删除", "上移", "下移", "从", "换算为", "货币", "黄金 · 24K / 克", "比特币 · 1 BTC", "搜索货币", "金额", "换算结果", "交换", "来源", "更新时间", "语言", "添加第一个对比项", "添加对比项", "取消", "保存", "汇率类型", "参考价格", "对比", "其他", "快速上手", "几步了解如何使用", "行情：首页添加对比项，分别选择“从”和“换算为”的货币。点“编辑”可排序或删除。", "汇率：在阿根廷比索卡片上点汇率类型，可切换 Blue、官方、MEP 或 CCL。", "换算：两侧都可选择货币、黄金或比特币，输入金额即可换算；点交换按钮可反转方向。", "价格：点刷新更新。每张卡片显示来源、更新时间，以及与最近可用的 24 小时历史价格相比的涨跌。", "知道了", "资产类型", "黄金", "比特币", "置顶到首页", "添加后显示在行情列表最上方。", "已在首页", "兑为", "全部", "没有符合条件的对比项。", "清除筛选", "详情", "价格走势", "24 小时", "7 天", "全部数据", "暂无可显示的曲线数据。", "该时点价格", "涨跌", "该对比项已在首页，是否将它置顶？", "置顶", "保持原位", "主页外观", "曲线背景", "经典浅色", "OLED 纯黑", "石墨深色", "柔和暖白", "主题渐变", "简洁网格", "深色面板", "最高", "最低"),
    "es" to Copy("Precios", "Convertir", "Ajustes", "SmartExchange", "Tus mercados, de un vistazo", "Actualizar", "Añadir par", "Editar", "Listo", "vs 24 h", "Historial aún no disponible", "Se muestran precios guardados · Error al actualizar", "Eliminar", "Subir", "Bajar", "De", "A", "Moneda", "Oro · 24K / gramo", "Bitcoin · 1 BTC", "Buscar moneda", "Importe", "Valor convertido", "Invertir", "Fuente", "Actualizado", "Idioma", "Añade tu primera comparación", "Añadir comparación", "Cancelar", "Guardar", "Tipo de cambio", "Precio de referencia", "Comparación", "Otro", "Guía rápida", "Consejos para empezar", "Inicio: añade una comparación y elige las monedas de origen y destino. Usa Editar para ordenar o quitar tarjetas.", "Cotizaciones: toca el tipo de cambio en una tarjeta ARS para cambiar entre Blue, Oficial, MEP o CCL.", "Conversor: elige monedas, oro o Bitcoin en ambos lados, introduce un importe y usa el botón para invertir la conversión.", "Precios: toca actualizar. Cada tarjeta muestra la fuente, la hora y el cambio frente al dato histórico disponible más cercano a 24 h.", "Entendido", "Tipo de activo", "Oro", "Bitcoin", "Añadir arriba", "Esta comparación aparecerá primero en Inicio.", "Ya está en Inicio", "Convertir a", "Todas", "No hay comparaciones que coincidan.", "Borrar filtros", "Detalles", "Historial de precios", "24 horas", "7 días", "Todos los datos", "Aún no hay datos para el gráfico.", "Precio en", "Cambio", "Esta comparación ya está en Inicio. ¿Quieres subirla arriba?", "Fijar arriba", "Mantener posición", "Apariencia de inicio", "Fondo del gráfico", "Claro clásico", "Negro OLED", "Grafito oscuro", "Marfil cálido", "Degradado del tema", "Cuadrícula simple", "Panel oscuro", "Máximo", "Mínimo")
)

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun ExchangeApp(
    initialItems: List<WatchItem>, initialQuotes: Map<String, Quote>, currencies: List<CurrencyInfo>,
    initialLanguage: String, initialGuideSeen: Boolean, initialAppearance: HomeAppearance, initialChartStyle: ChartStyle,
    refresh: suspend (List<WatchItem>, Map<String, Quote>) -> Pair<Map<String, Quote>, Int>,
    saveItems: (List<WatchItem>) -> Unit, saveQuotes: (Map<String, Quote>) -> Unit,
    saveLanguage: (String) -> Unit, saveAppearance: (HomeAppearance) -> Unit, saveChartStyle: (ChartStyle) -> Unit,
    markGuideSeen: () -> Unit, updateWidgets: () -> Unit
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
    var detailItemId by remember { mutableStateOf<String?>(null) }
    var duplicatePromptItemId by remember { mutableStateOf<String?>(null) }
    var appearance by remember { mutableStateOf(initialAppearance) }
    var chartStyle by remember { mutableStateOf(initialChartStyle) }
    var targetFilter by remember { mutableStateOf<String?>(null) }
    var typeFilter by remember { mutableStateOf<AssetType?>(null) }
    val homeListState = rememberLazyListState()
    val text = copies[language] ?: copies.getValue("en")
    val palette = remember(appearance) { homePalette(appearance) }
    val view = LocalView.current
    SideEffect {
        val activity = view.context as? ComponentActivity
        activity?.window?.let { window ->
            val homeSurface = tab == 0
            val lightAppearance = appearance == HomeAppearance.CLASSIC_LIGHT || appearance == HomeAppearance.WARM_IVORY
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !homeSurface || lightAppearance
                isAppearanceLightNavigationBars = !homeSurface || lightAppearance
            }
            window.navigationBarColor = (if (homeSurface) palette.background else Paper).toArgb()
            window.isNavigationBarContrastEnforced = false
        }
    }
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
    BackHandler(enabled = tab == 0 && detailItemId != null) { detailItemId = null }

    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val sharedScope = this
        Scaffold(
            containerColor = if (tab == 0) palette.background else Paper,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (tab == 0 && detailItemId == null) {
                    FloatingActionButton(
                        onClick = { addDialog = true },
                        modifier = Modifier.semantics { contentDescription = text.add },
                        containerColor = palette.accent,
                        contentColor = Color.White
                    ) { Text("＋", style = MaterialTheme.typography.headlineSmall) }
                }
            },
            bottomBar = {
                val homeBar = tab == 0
                val navigationItemColors = if (homeBar) NavigationBarItemDefaults.colors(
                    selectedIconColor = palette.accent,
                    selectedTextColor = palette.accent,
                    indicatorColor = palette.accentSoft,
                    unselectedIconColor = palette.secondary,
                    unselectedTextColor = palette.secondary
                ) else NavigationBarItemDefaults.colors()
                NavigationBar(
                    modifier = with(sharedScope) { Modifier.renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f) },
                    containerColor = if (homeBar) palette.background else Color.White, tonalElevation = 0.dp
                ) {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Text("◷") }, label = { Text(text.home) }, colors = navigationItemColors)
                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Text("⇄") }, label = { Text(text.converter) }, colors = navigationItemColors)
                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("⚙") }, label = { Text(text.settings) }, colors = navigationItemColors)
                }
            }
        ) { padding ->
            when (tab) {
                0 -> AnimatedContent(
                    targetState = detailItemId?.takeIf { id -> items.any { it.id == id } },
                    modifier = Modifier.fillMaxSize().padding(padding),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "home-detail-transition"
                ) { destinationId ->
                    val animatedScope = this
                    if (destinationId != null) {
                        val item = items.first { it.id == destinationId }
                        RateDetailScreen(
                            item, quotes[item.id], text, palette, chartStyle,
                            onBack = { detailItemId = null },
                            sharedTransitionScope = sharedScope,
                            animatedVisibilityScope = animatedScope,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else HomeScreen(
                        items, quotes, currencies, text, loading, failed, editing,
                        targetFilter = targetFilter, onTargetFilter = { targetFilter = it },
                        typeFilter = typeFilter, onTypeFilter = { typeFilter = it },
                        listState = homeListState, palette = palette,
                        sharedTransitionScope = sharedScope, animatedVisibilityScope = animatedScope,
                        onRefresh = ::reload, onEdit = { editing = !editing },
                        onRemove = { item -> items = items.filterNot { it.id == item.id }; saveItems(items); updateWidgets() },
                        onReorder = { from, to ->
                            if (to in items.indices && from in items.indices) {
                                val mutable = items.toMutableList(); val moved = mutable.removeAt(from); mutable.add(to, moved)
                                items = mutable; saveItems(items)
                            }
                        }, onDetails = { item -> detailItemId = item.id }, onMarket = { item, market ->
                            items = items.map { if (it.id == item.id) it.copy(market = market) else it }
                            saveItems(items); updateWidgets(); reload()
                        }, modifier = Modifier.fillMaxSize()
                    )
                }
                1 -> ConverterScreen(currencies, text, quotes, modifier = Modifier.fillMaxSize().padding(padding))
                else -> SettingsScreen(
                    language, text, appearance, chartStyle,
                    onLanguage = { language = it; saveLanguage(it); updateWidgets() },
                    onAppearance = { appearance = it; saveAppearance(it) },
                    onChartStyle = { chartStyle = it; saveChartStyle(it) },
                    onGuide = { showGuide = true }, modifier = Modifier.fillMaxSize().padding(padding)
                )
            }
        }
    }
    if (addDialog) AddPairDialog(currencies, text, onDismiss = { addDialog = false }, onAdd = { item, pinToTop ->
        val existingIndex = items.indexOfFirst { it.comparisonKey() == item.comparisonKey() }
        if (existingIndex >= 0) {
            addDialog = false
            duplicatePromptItemId = items[existingIndex].id
        } else {
            items = if (pinToTop) listOf(item) + items else items + item
            saveItems(items); addDialog = false; reload()
        }
    })
    duplicatePromptItemId?.let { duplicateId ->
        AlertDialog(
            onDismissRequest = { duplicatePromptItemId = null },
            title = { Text(text.alreadyOnHome, color = Ink, fontWeight = FontWeight.Bold) },
            text = { Text(text.duplicatePrompt, color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    val existing = items.firstOrNull { it.id == duplicateId }
                    if (existing != null) {
                        items = listOf(existing) + items.filterNot { it.id == existing.id }
                        saveItems(items)
                    }
                    duplicatePromptItemId = null
                }) { Text(text.pinExisting, color = Green, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { duplicatePromptItemId = null }) { Text(text.keepPosition, color = Muted) } }
        )
    }
    if (showGuide) GuideDialog(text, onDismiss = { showGuide = false; markGuideSeen() })
}

@Composable
private fun HomeScreen(
    items: List<WatchItem>, quotes: Map<String, Quote>, currencies: List<CurrencyInfo>, text: Copy,
    loading: Boolean, failed: Boolean, editing: Boolean, targetFilter: String?, onTargetFilter: (String?) -> Unit,
    typeFilter: AssetType?, onTypeFilter: (AssetType?) -> Unit, listState: LazyListState, palette: HomePalette,
    sharedTransitionScope: SharedTransitionScope, animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
    onRefresh: () -> Unit,
    onEdit: () -> Unit, onRemove: (WatchItem) -> Unit, onReorder: (Int, Int) -> Unit,
    onDetails: (WatchItem) -> Unit, onMarket: (WatchItem, String) -> Unit, modifier: Modifier = Modifier
) {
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

    Column(modifier.fillMaxSize().background(palette.background)) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = palette.primary)
                    Spacer(Modifier.height(3.dp)); Text(text.subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.secondary)
                }
                TextButton(onClick = onEdit) { Text(if (editing) text.done else text.edit, color = palette.accent) }
                IconButton(onClick = onRefresh, enabled = !loading) { Text(if (loading) "…" else "↻", color = palette.accent, style = MaterialTheme.typography.titleLarge) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = targetFilter != null,
                    onClick = { currencyPickerOpen = true },
                    modifier = Modifier.weight(1f),
                    label = { Text("${text.filterTarget}: ${targetFilter ?: text.allFilters}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(labelColor = palette.secondary, selectedContainerColor = palette.accentSoft, selectedLabelColor = palette.accent)
                )
                Box(Modifier.weight(1f)) {
                    FilterChip(
                        selected = typeFilter != null,
                        onClick = { typeMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("${text.assetType}: ${typeFilter?.let { assetTypeLabel(it, text) } ?: text.allFilters}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(labelColor = palette.secondary, selectedContainerColor = palette.accentSoft, selectedLabelColor = palette.accent)
                    )
                    DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                        DropdownMenuItem(text = { Text(text.allFilters) }, onClick = { onTypeFilter(null); typeMenuOpen = false })
                        listOf(AssetType.CURRENCY, AssetType.GOLD, AssetType.BITCOIN).forEach { type ->
                            DropdownMenuItem(text = { Text(assetTypeLabel(type, text)) }, onClick = { onTypeFilter(type); typeMenuOpen = false })
                        }
                    }
                }
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (failed) item { Text(text.offline, color = Color(0xFF9A5A24), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF2DF)).padding(12.dp)) }
            if (items.isEmpty()) item { Surface(shape = RoundedCornerShape(22.dp), color = palette.surface) { Text(text.empty, Modifier.fillMaxWidth().padding(28.dp), color = palette.secondary) } }
            else if (visibleItems.isEmpty()) item {
                Surface(shape = RoundedCornerShape(22.dp), color = palette.surface) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text.noFilterMatches, color = palette.secondary)
                        TextButton(onClick = { onTargetFilter(null); onTypeFilter(null) }) { Text(text.clearFilters, color = palette.accent) }
                    }
                }
            }
            itemsIndexed(visibleItems, key = { _, item -> item.id }) { _, item ->
                val fullIndex = items.indexOfFirst { it.id == item.id }
                PriceCard(item, quotes[item.id], currencies, text, editing, palette, sharedTransitionScope, animatedVisibilityScope,
                    onRemove = { onRemove(item) }, onMoveUp = { onReorder(fullIndex, fullIndex - 1) }, onMoveDown = { onReorder(fullIndex, fullIndex + 1) },
                    onDetails = { onDetails(item) }, onMarket = { onMarket(item, it) })
            }
            if (items.isNotEmpty()) item { Text("${text.reference} · XAUS / Kraken / Frankfurter / Bluelytics / DolarAPI", color = palette.secondary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp)) }
        }
        if (currencyPickerOpen) CurrencyPicker(
            availableTargetCurrencies, text, targetCurrencyQuery, onQuery = { targetCurrencyQuery = it }, onDismiss = { currencyPickerOpen = false }, includeAssets = false,
            includeAllOption = true, allLabel = text.allFilters,
            onSelect = { code -> onTargetFilter(code.ifBlank { null }); currencyPickerOpen = false; targetCurrencyQuery = "" }
        )
    }
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
private fun PriceCard(item: WatchItem, quote: Quote?, currencies: List<CurrencyInfo>, text: Copy, editing: Boolean, palette: HomePalette,
                      sharedTransitionScope: SharedTransitionScope, animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
                      onRemove: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit,
                      onDetails: () -> Unit, onMarket: (String) -> Unit) {
    var marketMenu by remember { mutableStateOf(false) }
    val sharedCardModifier = with(sharedTransitionScope) {
        Modifier.sharedBounds(
            rememberSharedContentState(key = "quote-card-${item.id}"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = { _, _ -> tween(300) },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds()
        )
    }
    Surface(
        modifier = sharedCardModifier
            .clip(RoundedCornerShape(22.dp))
            .then(if (editing) Modifier else Modifier.clickable(onClick = onDetails)),
        shape = RoundedCornerShape(22.dp), color = palette.surface, shadowElevation = 1.dp
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(palette.accentSoft), contentAlignment = Alignment.Center) {
                    Text(when (item.type) { AssetType.GOLD -> "Au"; AssetType.BITCOIN -> "₿"; else -> "↔" }, color = palette.accent, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(pairTitle(item, text), color = palette.primary, fontWeight = FontWeight.SemiBold)
                    Text(if (item.type == AssetType.CURRENCY && item.base == "USD" && item.quote == "ARS") marketName(item.market) else quote?.marketLabel ?: text.reference,
                        color = palette.secondary, style = MaterialTheme.typography.labelSmall)
                }
                if (editing) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row {
                            Text("↑", Modifier.clickable(onClick = onMoveUp).padding(7.dp), color = palette.accent)
                            Text("↓", Modifier.clickable(onClick = onMoveDown).padding(7.dp), color = palette.accent)
                            Text("×", Modifier.clickable(onClick = onRemove).padding(7.dp), color = Color(0xFFB44949))
                        }
                    }
                }
            }
            Spacer(Modifier.height(19.dp))
            Text(formatMoney(quote?.price, item.quote), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = palette.primary)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                quote?.percent?.let { value ->
                    val up = value >= 0
                    Text("${if (up) "↑" else "↓"} ${formatPercent(value)}", color = if (up) palette.positive else palette.negative, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (up) palette.accentSoft else palette.negative.copy(alpha = .10f)).padding(horizontal = 9.dp, vertical = 5.dp))
                    Spacer(Modifier.width(8.dp)); Text("${formatMoney(quote.change, item.quote)} ${text.compare}", color = palette.secondary, style = MaterialTheme.typography.labelMedium)
                } ?: Text(text.noHistory, color = palette.secondary, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Sparkline(quote?.history.orEmpty(), Modifier.width(72.dp).height(34.dp), quote?.change?.let { it >= 0 } ?: true, palette)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("● ${quote?.source ?: text.source}", color = palette.secondary, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                Text(quote?.updatedAt?.let { "${text.updated} ${formatTime(it)}" } ?: text.updated, color = palette.secondary, style = MaterialTheme.typography.labelSmall)
            }
            if (item.type == AssetType.CURRENCY && item.quote == "ARS") {
                Spacer(Modifier.height(8.dp))
                Box {
                    TextButton(onClick = { marketMenu = true }, contentPadding = PaddingValues(0.dp)) {
                        Text("${text.market}: ${marketName(item.market)}  ▾", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = marketMenu, onDismissRequest = { marketMenu = false }) {
                        listOf("blue", "official", "mep", "ccl", "wholesale", "card", "crypto").forEach { market ->
                            DropdownMenuItem(text = { Text(marketName(market)) }, onClick = { marketMenu = false; onMarket(market) })
                        }
                    }
                }
            }
            quote?.comparedAt?.let { Text("${text.compare}: ${formatTime(it)} · ${quote.marketLabel}", color = palette.secondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

private enum class ChartRange { DAY, WEEK, ALL }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RateDetailScreen(
    item: WatchItem, quote: Quote?, text: Copy, palette: HomePalette, chartStyle: ChartStyle,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope,
    onBack: () -> Unit, modifier: Modifier = Modifier
) {
    val history = quote?.history.orEmpty().sortedBy { it.time }
    val span = (history.lastOrNull()?.time ?: 0L) - (history.firstOrNull()?.time ?: 0L)
    val ranges = buildList {
        add(ChartRange.DAY)
        if (span >= 3L * 24 * 60 * 60 * 1000) add(ChartRange.WEEK)
        if (span > 7L * 24 * 60 * 60 * 1000) add(ChartRange.ALL)
    }
    var range by remember(item.id, history) { mutableStateOf(ranges.lastOrNull() ?: ChartRange.DAY) }
    val visiblePoints = when (range) {
        ChartRange.DAY -> history.filter { it.time >= (history.lastOrNull()?.time ?: 0L) - 24L * 60 * 60 * 1000 }
        ChartRange.WEEK -> history.filter { it.time >= (history.lastOrNull()?.time ?: 0L) - 7L * 24 * 60 * 60 * 1000 }
        ChartRange.ALL -> history
    }
    val sharedModifier = with(sharedTransitionScope) {
        Modifier.sharedBounds(
            rememberSharedContentState(key = "quote-card-${item.id}"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = { _, _ -> tween(300) },
            enter = fadeIn(tween(180)), exit = fadeOut(tween(120)),
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds()
        )
    }
    Surface(modifier.then(sharedModifier), color = palette.background) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).background(palette.background)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹  ${text.home}", color = palette.accent) }
                Text(text.history, Modifier.weight(1f), color = palette.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Surface(shape = RoundedCornerShape(24.dp), color = palette.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(pairTitle(item, text), color = palette.secondary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text(formatMoney(quote?.price, item.quote), color = palette.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (quote?.percent != null && quote.change != null) {
                                val up = quote.percent >= 0
                                Text("${if (up) "↑" else "↓"} ${formatPercent(quote.percent)}", color = if (up) palette.positive else palette.negative, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(10.dp))
                                Text("${text.changeAmount}: ${formatMoney(quote.change, item.quote)}", color = palette.primary, style = MaterialTheme.typography.bodyMedium)
                            } else Text(text.noHistory, color = palette.secondary)
                        }
                        HorizontalDivider(color = palette.outline)
                        Text("${text.source}: ${quote?.source ?: "—"}", color = palette.secondary, style = MaterialTheme.typography.bodySmall)
                        Text("${text.market}: ${quote?.marketLabel ?: "—"}", color = palette.secondary, style = MaterialTheme.typography.bodySmall)
                        Text("${text.updated}: ${quote?.updatedAt?.let(::formatTime) ?: "—"}", color = palette.secondary, style = MaterialTheme.typography.bodySmall)
                        quote?.comparedAt?.let { Text("${text.compare}: ${formatTime(it)}", color = palette.secondary, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ranges.forEach { option ->
                        val label = when (option) { ChartRange.DAY -> text.last24h; ChartRange.WEEK -> text.last7d; ChartRange.ALL -> text.allHistory }
                        FilterChip(selected = range == option, onClick = { range = option }, label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accentSoft, selectedLabelColor = palette.accent))
                    }
                }
                Spacer(Modifier.height(8.dp))
                val chartSurface = if (chartStyle == ChartStyle.DARK_PANEL) palette.chartPanel else palette.surface
                Surface(shape = RoundedCornerShape(24.dp), color = chartSurface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (visiblePoints.size < 2) {
                            Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) { Text(text.noChartData, color = palette.secondary) }
                        } else {
                            PriceHistoryChart(visiblePoints, item.quote, quote?.change?.let { it >= 0 } ?: true, text, palette, chartStyle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceHistoryChart(points: List<PricePoint>, currency: String, positive: Boolean, text: Copy, palette: HomePalette, style: ChartStyle) {
    var selectedIndex by remember(points) { mutableIntStateOf(-1) }
    val color = if (positive) palette.positive else palette.negative
    val chartText = if (style == ChartStyle.DARK_PANEL) palette.chartPanelText else palette.primary
    val secondaryText = if (style == ChartStyle.DARK_PANEL) palette.chartPanelText.copy(alpha = .7f) else palette.secondary
    val gridColor = if (style == ChartStyle.DARK_PANEL) Color.White.copy(alpha = .14f) else palette.grid
    val min = points.minOfOrNull { it.value } ?: 0.0
    val max = points.maxOfOrNull { it.value } ?: 0.0
    val mid = (min + max) / 2.0
    val firstTime = points.first().time
    val lastTime = points.last().time
    val shortRange = lastTime - firstTime < 36L * 60 * 60 * 1000
    val selected = points.getOrNull(selectedIndex)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${text.high}  ${formatMoney(max, currency)}", color = chartText, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        Text("${text.low}  ${formatMoney(min, currency)}", color = secondaryText, style = MaterialTheme.typography.labelMedium)
    }
    Spacer(Modifier.height(12.dp))
    if (selected != null) {
        Surface(color = palette.accentSoft, shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${text.priceAt} ${formatAxisTime(selected.time, shortRange)}", color = chartText, style = MaterialTheme.typography.labelMedium)
                Text(formatMoney(selected.value, currency), color = chartText, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(82.dp).height(224.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(max, mid, min).forEach { value -> Text(formatAxisMoney(value, currency, (max - min) / 2.0), color = secondaryText, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }
        Canvas(Modifier.weight(1f).height(224.dp).pointerInput(points) {
        detectTapGestures { selectedIndex = nearestPointIndex(it.x, size.width, points) }
    }.pointerInput(points) {
        detectDragGestures(
            onDragStart = { selectedIndex = nearestPointIndex(it.x, size.width, points) },
            onDrag = { change, _ -> selectedIndex = nearestPointIndex(change.position.x, size.width, points) }
        )
    }) {
        if (points.size < 2) return@Canvas
        val span = (max - min).takeIf { it > 0.0 } ?: 1.0
        val padY = 12.dp.toPx()
        val timeSpan = (lastTime - firstTime).takeIf { it > 0 } ?: 1L
        val positions = points.map { point ->
            val x = size.width * ((point.time - firstTime).toFloat() / timeSpan)
            val value = point.value
            val y = size.height - padY - ((value - min) / span * (size.height - 2 * padY))
            androidx.compose.ui.geometry.Offset(x, y.toFloat())
        }
        for (line in 0..2) {
            val y = padY + (size.height - 2 * padY) * line / 2f
            drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (style == ChartStyle.THEME_GRADIENT) {
            val area = Path().apply {
                moveTo(positions.first().x, size.height)
                positions.forEach { lineTo(it.x, it.y) }
                lineTo(positions.last().x, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = .25f), color.copy(alpha = .015f)), startY = 0f, endY = size.height))
        }
        for (i in 0 until positions.lastIndex) drawLine(color, positions[i], positions[i + 1], strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        if (selectedIndex in positions.indices) {
            val point = positions[selectedIndex]
            drawLine(secondaryText.copy(alpha = .35f), androidx.compose.ui.geometry.Offset(point.x, 0f), androidx.compose.ui.geometry.Offset(point.x, size.height), strokeWidth = 1.dp.toPx())
            drawCircle(Color.White, 7.dp.toPx(), point)
            drawCircle(color, 5.dp.toPx(), point)
        }
    }
    }
    Row(Modifier.fillMaxWidth().padding(start = 82.dp, top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatAxisTime(firstTime, shortRange), color = secondaryText, style = MaterialTheme.typography.labelSmall)
        Text(formatAxisTime(firstTime + (lastTime - firstTime) / 2, shortRange), color = secondaryText, style = MaterialTheme.typography.labelSmall)
        Text(formatAxisTime(lastTime, shortRange), color = secondaryText, style = MaterialTheme.typography.labelSmall)
    }
}

private fun nearestPointIndex(x: Float, width: Int, points: List<PricePoint>): Int {
    if (width <= 0 || points.isEmpty()) return -1
    val first = points.first().time
    val span = (points.last().time - first).takeIf { it > 0 } ?: return 0
    val targetTime = first + (span * (x / width).coerceIn(0f, 1f)).toLong()
    return points.indices.minByOrNull { index -> abs(points[index].time - targetTime) } ?: -1
}

private fun formatCompactMoney(value: Double, currency: String): String {
    val magnitude = abs(value)
    if (magnitude < 1_000) return formatMoney(value, currency)
    val divisor: Double
    val suffix: String
    when {
        magnitude >= 1_000_000_000 -> { divisor = 1_000_000_000.0; suffix = "B" }
        magnitude >= 1_000_000 -> { divisor = 1_000_000.0; suffix = "M" }
        else -> { divisor = 1_000.0; suffix = "K" }
    }
    val symbol = when (currency) { "USD" -> "$"; "ARS" -> "AR$"; "CNY" -> "¥"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; else -> "$currency " }
    val number = NumberFormat.getNumberInstance(Locale.getDefault()).apply { maximumFractionDigits = 2 }.format(magnitude / divisor)
    return "${if (value < 0) "−" else ""}$symbol$number$suffix"
}

private fun formatAxisMoney(value: Double, currency: String, interval: Double): String {
    if (abs(value) >= 1_000) return formatCompactMoney(value, currency)
    val decimals = if (interval > 0) (ceil(-log10(interval)) + 1).toInt().coerceIn(2, 6) else 2
    val symbol = when (currency) { "USD" -> "$"; "ARS" -> "AR$"; "CNY" -> "¥"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; else -> "$currency " }
    val number = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }.format(value)
    return "$symbol$number"
}

private fun formatAxisTime(value: Long, shortRange: Boolean): String = DateTimeFormatter.ofPattern(
    if (shortRange) "HH:mm" else "MMM d", Locale.getDefault()
).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(value))

@Composable
private fun Sparkline(points: List<PricePoint>, modifier: Modifier, positive: Boolean, palette: HomePalette) {
    val color = if (positive) palette.positive else palette.negative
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
private fun SettingsScreen(
    language: String, text: Copy, appearance: HomeAppearance, chartStyle: ChartStyle,
    onLanguage: (String) -> Unit, onAppearance: (HomeAppearance) -> Unit, onChartStyle: (ChartStyle) -> Unit,
    onGuide: () -> Unit, modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text(text.settings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(22.dp))
        OutlinedButton(onClick = onGuide, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text(text.quickGuide, color = Green) }
        Spacer(Modifier.height(22.dp))
        Text(text.appearance, color = Muted, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        listOf(
            HomeAppearance.CLASSIC_LIGHT to text.themeClassic,
            HomeAppearance.OLED_BLACK to text.themeOled,
            HomeAppearance.GRAPHITE_DARK to text.themeGraphite,
            HomeAppearance.WARM_IVORY to text.themeWarm
        ).chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    FilterChip(
                        selected = appearance == value, onClick = { onAppearance(value) }, modifier = Modifier.weight(1f),
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(text.chartStyle, color = Muted, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        listOf(
            ChartStyle.THEME_GRADIENT to text.chartGradient,
            ChartStyle.CLEAN_GRID to text.chartGrid,
            ChartStyle.DARK_PANEL to text.chartDark
        ).chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    FilterChip(
                        selected = chartStyle == value, onClick = { onChartStyle(value) }, modifier = Modifier.weight(1f),
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Mint, selectedLabelColor = Green)
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(18.dp))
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
