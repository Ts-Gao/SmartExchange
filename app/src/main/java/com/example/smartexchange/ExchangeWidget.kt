package com.example.smartexchange

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.smartexchange.ui.theme.SmartExchangeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

private val WidgetInk = Color(0xFF16251F)
private val WidgetMuted = Color(0xFF78857F)
private val WidgetGreen = Color(0xFF217455)

internal abstract class BaseExchangeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetRefreshScheduler.ensureScheduled(context)
        ids.forEach { WidgetRenderer.update(context, it) }
    }

    override fun onEnabled(context: Context) {
        WidgetRefreshScheduler.ensureScheduled(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        LocalStore.removeWidgetBindings(context, appWidgetIds)
        if (WidgetRenderer.widgetIds(context).isEmpty()) WidgetRefreshScheduler.cancel(context)
    }

    override fun onDisabled(context: Context) {
        if (WidgetRenderer.widgetIds(context).isEmpty()) WidgetRefreshScheduler.cancel(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        WidgetRenderer.update(context, appWidgetId)
    }
}

internal class ExchangeWidgetProvider : BaseExchangeWidgetProvider()
internal class CompactExchangeWidgetProvider : BaseExchangeWidgetProvider()
internal class LargeExchangeWidgetProvider : BaseExchangeWidgetProvider()

internal object WidgetRefreshScheduler {
    private const val WORK_NAME = "smartexchange-widget-refresh"

    fun ensureScheduled(context: Context) {
        if (WidgetRenderer.widgetIds(context).isEmpty()) return
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

internal class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val bindings = LocalStore.widgetBindings(applicationContext)
        val ids = bindings.values.toSet()
        val selectedItems = LocalStore.readItems(applicationContext).filter { it.id in ids }
        if (selectedItems.isEmpty()) {
            WidgetRenderer.updateAll(applicationContext)
            return@withContext Result.success()
        }

        val oldQuotes = LocalStore.readQuotes(applicationContext).toMutableMap()
        val rates = runCatching { MarketData.fxRates() }.getOrElse {
            WidgetRenderer.updateAll(applicationContext)
            return@withContext Result.retry()
        }
        var failures = 0
        selectedItems.forEach { item ->
            runCatching { MarketData.quote(item, rates) }
                .onSuccess { oldQuotes[item.id] = it }
                .onFailure { failures++ }
        }
        LocalStore.saveQuotes(applicationContext, oldQuotes)
        WidgetRenderer.updateAll(applicationContext)
        if (failures > 0) Result.retry() else Result.success()
    }
}

internal object WidgetRenderer {
    fun widgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return listOf(ExchangeWidgetProvider::class.java, CompactExchangeWidgetProvider::class.java, LargeExchangeWidgetProvider::class.java)
            .flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }.toIntArray()
    }

    fun updateAll(context: Context) {
        widgetIds(context).forEach { update(context, it) }
    }

    fun update(context: Context, widgetId: Int) {
        val manager = AppWidgetManager.getInstance(context)
        val views = RemoteViews(context.packageName, R.layout.widget_exchange)
        val language = widgetLanguage(context)
        val text = widgetCopy(language)
        val itemId = LocalStore.widgetItemId(context, widgetId)
        val item = itemId?.let { id -> LocalStore.readItems(context).firstOrNull { it.id == id } }
        val quote = item?.let { LocalStore.readQuotes(context)[it.id] }
        val options = manager.getAppWidgetOptions(widgetId)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 100)
        val compact = width < 180 || height < 100
        val large = width >= 250 && height >= 140

        if (item == null) {
            views.setTextViewText(R.id.widget_pair, if (itemId == null) text.chooseRate else text.removed)
            views.setTextViewText(R.id.widget_price, text.tapToChoose)
            views.setTextViewText(R.id.widget_change, "")
            views.setTextViewText(R.id.widget_updated, "")
            views.setViewVisibility(R.id.widget_change, View.GONE)
            views.setViewVisibility(R.id.widget_updated, View.GONE)
            views.setViewVisibility(R.id.widget_trend, View.GONE)
            views.setContentDescription(R.id.widget_root, "${text.removed}. ${text.tapToChoose}")
            views.setOnClickPendingIntent(R.id.widget_root, configurationIntent(context, widgetId))
        } else {
            views.setTextViewText(R.id.widget_pair, widgetPairTitle(item, language))
            views.setTextViewText(R.id.widget_price, widgetMoney(quote?.price, item.quote, language))
            val priceLength = widgetMoney(quote?.price, item.quote, language).length.coerceAtLeast(1)
            val availableWidth = (width - 32).coerceAtLeast(80)
            val priceFont = (availableWidth / (priceLength * .55f)).coerceIn(11f, 25f)
            views.setTextViewTextSize(R.id.widget_price, android.util.TypedValue.COMPLEX_UNIT_SP, priceFont)
            val percent = quote?.percent
            if (percent != null && quote.change != null) {
                val up = percent >= 0
                val arrow = if (up) "↑" else "↓"
                views.setTextViewText(
                    R.id.widget_change,
                    "$arrow ${widgetPercent(percent, language)} · ${widgetChangeAmount(quote.change, item.quote, language)} ${text.vs24h}"
                )
                views.setTextColor(R.id.widget_change, if (up) 0xFF217455.toInt() else 0xFFBF5551.toInt())
                views.setViewVisibility(R.id.widget_change, if (compact) View.GONE else View.VISIBLE)
            } else {
                views.setTextViewText(R.id.widget_change, text.noHistory)
                views.setTextColor(R.id.widget_change, 0xFF78857F.toInt())
                views.setViewVisibility(R.id.widget_change, if (compact) View.GONE else View.VISIBLE)
            }
            if (quote != null) {
                views.setTextViewText(R.id.widget_updated, "${text.updated} ${widgetTime(quote.updatedAt, language)}")
                views.setViewVisibility(R.id.widget_updated, if (compact) View.GONE else View.VISIBLE)
            } else {
                views.setTextViewText(R.id.widget_updated, text.noQuoteYet)
                views.setViewVisibility(R.id.widget_updated, if (compact) View.GONE else View.VISIBLE)
            }
            if (large && quote != null && quote.history.size >= 2) {
                val lineColor = if ((quote.change ?: 0.0) >= 0.0) 0xFF217455.toInt() else 0xFFBF5551.toInt()
                views.setImageViewBitmap(R.id.widget_trend, trendBitmap(quote.history, lineColor))
                views.setViewVisibility(R.id.widget_trend, View.VISIBLE)
            } else views.setViewVisibility(R.id.widget_trend, View.GONE)
            views.setViewVisibility(R.id.widget_change, if (compact) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_updated, if (compact) View.GONE else View.VISIBLE)
            views.setContentDescription(R.id.widget_root, "${widgetPairTitle(item, language)} ${widgetMoney(quote?.price, item.quote, language)}")
            views.setOnClickPendingIntent(R.id.widget_root, appIntent(context))
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun trendBitmap(history: List<PricePoint>, color: Int): Bitmap {
        val width = 420
        val height = 96
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val values = history.takeLast(720).map { it.value }
        if (values.size < 2) return bitmap
        val min = values.minOrNull() ?: return bitmap
        val max = values.maxOrNull() ?: return bitmap
        val range = (max - min).takeIf { it > 0.0 } ?: 1.0
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 6f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = width.toFloat() * index / (values.size - 1)
            val y = height - 8f - ((value - min) / range * (height - 16f)).toFloat()
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
        return bitmap
    }

    private fun appIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun configurationIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        return PendingIntent.getActivity(context, widgetId + 1000, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

internal class WidgetConfigActivity : ComponentActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(Activity.RESULT_CANCELED)
        val items = LocalStore.readItems(this)
        val language = widgetLanguage(this)
        val text = widgetCopy(language)
        setContent {
            SmartExchangeTheme(dynamicColor = false) {
                WidgetConfigurationScreen(items, language, text, onSelect = { item ->
                    LocalStore.bindWidget(this, appWidgetId, item.id)
                    WidgetRefreshScheduler.ensureScheduled(this)
                    WidgetRenderer.update(this, appWidgetId)
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                    finish()
                }, onOpenApp = {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                    finish()
                })
            }
        }
    }
}

private data class WidgetCopy(
    val title: String, val chooseRate: String, val removed: String, val tapToChoose: String,
    val noHistory: String, val noQuoteYet: String, val vs24h: String, val updated: String,
    val noComparisons: String, val openApp: String, val rateType: String,
    val currency: String, val gold: String, val bitcoin: String
)

private fun widgetLanguage(context: Context): String {
    val stored = LocalStore.language(context)
    return stored ?: when (Locale.getDefault().language) { "zh" -> "zh"; "es" -> "es"; else -> "en" }
}

private fun widgetCopy(language: String): WidgetCopy = when (language) {
    "zh" -> WidgetCopy("选择汇率", "点击选择汇率", "对比项已移除", "点按重新选择", "暂无历史数据", "暂无报价", "24h", "更新", "请先在 App 添加对比项。", "打开 App", "汇率类型", "货币", "黄金", "比特币")
    "es" -> WidgetCopy("Elegir cotización", "Toca para elegir", "Comparación eliminada", "Toca para elegir otra", "Historial no disponible", "Sin cotización", "24 h", "Actualizado", "Añade una comparación en la app.", "Abrir app", "Tipo de cambio", "Moneda", "Oro", "Bitcoin")
    else -> WidgetCopy("Choose a rate", "Tap to choose a rate", "Comparison removed", "Tap to choose another", "History unavailable", "No quote yet", "24h", "Updated", "Add a comparison in the app first.", "Open app", "Rate type", "Currency", "Gold", "Bitcoin")
}

private fun widgetPairTitle(item: WatchItem, language: String): String {
    val from = when (item.type) {
        AssetType.GOLD -> when (language) { "zh" -> "1 g 黄金"; "es" -> "1 g Oro"; else -> "1 g Gold" }
        AssetType.BITCOIN -> "1 BTC"
        AssetType.CURRENCY -> item.base
    }
    val market = if (item.base.equals("ARS", true) || item.quote.equals("ARS", true)) " · ${widgetMarketName(item.market, language)}" else ""
    return "$from → ${item.quote}$market"
}

private fun widgetMarketName(market: String, language: String): String = when (market) {
    "official" -> if (language == "zh") "官方" else if (language == "es") "Oficial" else "Official"
    "mep" -> "MEP"
    "ccl" -> "CCL"
    "wholesale" -> if (language == "zh") "批发" else if (language == "es") "Mayorista" else "Wholesale"
    "card" -> if (language == "zh") "信用卡" else if (language == "es") "Tarjeta" else "Card"
    "crypto" -> if (language == "zh") "加密" else if (language == "es") "Cripto" else "Crypto"
    else -> "Dollar Blue"
}

private fun widgetMoney(value: Double?, currency: String, language: String): String {
    if (value == null) return "—"
    val locale = when (language) { "zh" -> Locale.SIMPLIFIED_CHINESE; "es" -> Locale.forLanguageTag("es"); else -> Locale.US }
    val number = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = if (kotlin.math.abs(value) < 1) 6 else 2
        minimumFractionDigits = if (kotlin.math.abs(value) < 1) 4 else 2
    }.format(value)
    val symbol = when (currency) { "USD" -> "$"; "ARS" -> "AR$"; "CNY" -> "CN¥"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; else -> "$currency " }
    return "$symbol$number"
}

private fun widgetChangeAmount(value: Double, currency: String, language: String): String {
    val locale = when (language) { "zh" -> Locale.SIMPLIFIED_CHINESE; "es" -> Locale.forLanguageTag("es"); else -> Locale.US }
    val number = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(kotlin.math.abs(value))
    val symbol = when (currency) { "USD" -> "$"; "ARS" -> "AR$"; "CNY" -> "CN¥"; "EUR" -> "€"; "GBP" -> "£"; "JPY" -> "¥"; else -> "$currency " }
    return "$symbol$number"
}

private fun widgetPercent(value: Double, language: String): String = NumberFormat.getNumberInstance(
    when (language) { "zh" -> Locale.SIMPLIFIED_CHINESE; "es" -> Locale.forLanguageTag("es"); else -> Locale.US }
).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(kotlin.math.abs(value)) + "%"

private fun widgetTime(value: Long, language: String): String = DateTimeFormatter.ofPattern(
    "MMM d, HH:mm", when (language) { "zh" -> Locale.SIMPLIFIED_CHINESE; "es" -> Locale.forLanguageTag("es"); else -> Locale.US }
).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(value))

@Composable
private fun WidgetConfigurationScreen(
    items: List<WatchItem>, language: String, text: WidgetCopy, onSelect: (WatchItem) -> Unit, onOpenApp: () -> Unit
) {
    val descriptions = remember(items, language) { items.associate { it.id to widgetPairTitle(it, language) } }
    Scaffold(containerColor = Color(0xFFF6F8F5)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text.title, style = MaterialTheme.typography.headlineSmall, color = WidgetInk, fontWeight = FontWeight.Bold)
            if (items.isEmpty()) {
                Text(text.noComparisons, color = WidgetMuted)
                Button(onClick = onOpenApp) { Text(text.openApp) }
            } else {
                Text(text.rateType, color = WidgetMuted)
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items, key = { it.id }) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(item) },
                            color = Color.White,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 1.dp
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(descriptions[item.id].orEmpty(), color = WidgetInk, fontWeight = FontWeight.SemiBold)
                                val typeLabel = when (item.type) {
                                    AssetType.CURRENCY -> text.currency
                                    AssetType.GOLD -> text.gold
                                    AssetType.BITCOIN -> text.bitcoin
                                }
                                val market = if (item.base.equals("ARS", true) || item.quote.equals("ARS", true)) " · ${widgetMarketName(item.market, language)}" else ""
                                Text("$typeLabel$market", color = WidgetMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
