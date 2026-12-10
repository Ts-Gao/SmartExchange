package com.example.smartexchange

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

internal enum class AssetType { GOLD, BITCOIN, CURRENCY }
internal enum class HomeAppearance { CLASSIC_LIGHT, OLED_BLACK, GRAPHITE_DARK, WARM_IVORY }
internal enum class ChartStyle { THEME_GRADIENT, CLEAN_GRID, DARK_PANEL }

internal data class WatchItem(
    val id: String,
    val base: String,
    val quote: String,
    val type: AssetType,
    val market: String = "blue"
)

internal data class ComparisonKey(
    val type: AssetType,
    val base: String,
    val quote: String,
    val market: String?
)

internal fun WatchItem.comparisonKey(): ComparisonKey = ComparisonKey(
    type = type,
    base = base.uppercase(Locale.ROOT),
    quote = quote.uppercase(Locale.ROOT),
    market = if (base.equals("ARS", true) || quote.equals("ARS", true)) market.lowercase(Locale.ROOT) else null
)

internal fun deduplicateWatchItems(items: List<WatchItem>): List<WatchItem> {
    val seen = mutableSetOf<ComparisonKey>()
    return items.filter { seen.add(it.comparisonKey()) }
}

internal data class PricePoint(val time: Long, val value: Double)

internal data class Quote(
    val itemId: String,
    val price: Double,
    val change: Double?,
    val percent: Double?,
    val updatedAt: Long,
    val comparedAt: Long?,
    val source: String,
    val marketLabel: String,
    val history: List<PricePoint> = emptyList()
)

internal data class CurrencyInfo(val code: String, val name: String)

internal object LocalStore {
    private fun prefs(context: Context) = context.getSharedPreferences("smart_exchange", Context.MODE_PRIVATE)

    fun readItems(context: Context): List<WatchItem> {
        val stored = prefs(context).getString("watch_items", null) ?: return defaultItems()
        return try {
            val array = JSONArray(stored)
            val parsed = (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                WatchItem(
                    id = o.getString("id"), base = o.getString("base"), quote = o.getString("quote"),
                    type = runCatching { AssetType.valueOf(o.getString("type")) }.getOrDefault(AssetType.CURRENCY),
                    market = o.optString("market", "blue")
                )
            }
            val firstByKey = mutableMapOf<ComparisonKey, String>()
            val aliases = mutableMapOf<String, String>()
            parsed.forEach { item ->
                val firstId = firstByKey.putIfAbsent(item.comparisonKey(), item.id)
                if (firstId != null) aliases[item.id] = firstId
            }
            if (aliases.isNotEmpty()) remapWidgetBindings(context, aliases)
            val unique = deduplicateWatchItems(parsed)
            if (unique.size != parsed.size) saveItems(context, unique)
            unique
        } catch (_: Exception) { defaultItems() }
    }

    fun saveItems(context: Context, items: List<WatchItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("base", item.base).put("quote", item.quote)
                .put("type", item.type.name).put("market", item.market))
        }
        prefs(context).edit().putString("watch_items", array.toString()).apply()
    }

    fun readQuotes(context: Context): Map<String, Quote> {
        val raw = prefs(context).getString("quotes", null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            root.keys().asSequence().associateWith { id ->
                val o = root.getJSONObject(id)
                val points = o.optJSONArray("history") ?: JSONArray()
                Quote(
                    itemId = id, price = o.getDouble("price"),
                    change = if (o.isNull("change")) null else o.optDouble("change"),
                    percent = if (o.isNull("percent")) null else o.optDouble("percent"),
                    updatedAt = o.optLong("updatedAt"), comparedAt = if (o.isNull("comparedAt")) null else o.optLong("comparedAt"),
                    source = o.optString("source"), marketLabel = o.optString("marketLabel"),
                    history = (0 until points.length()).map { n ->
                        val p = points.getJSONObject(n); PricePoint(p.optLong("time"), p.optDouble("value"))
                    }
                )
            }
        }.getOrDefault(emptyMap())
    }

    fun saveQuotes(context: Context, quotes: Map<String, Quote>) {
        val root = JSONObject()
        quotes.forEach { (id, q) ->
            val points = JSONArray()
            q.history.takeLast(720).forEach { points.put(JSONObject().put("time", it.time).put("value", it.value)) }
            root.put(id, JSONObject().put("price", q.price).put("change", q.change).put("percent", q.percent)
                .put("updatedAt", q.updatedAt).put("comparedAt", q.comparedAt).put("source", q.source)
                .put("marketLabel", q.marketLabel).put("history", points))
        }
        prefs(context).edit().putString("quotes", root.toString()).apply()
    }

    fun language(context: Context): String? = prefs(context).getString("language", null)
    fun saveLanguage(context: Context, language: String) { prefs(context).edit().putString("language", language).apply() }
    fun homeAppearance(context: Context): HomeAppearance = runCatching {
        HomeAppearance.valueOf(prefs(context).getString("home_appearance", null) ?: HomeAppearance.CLASSIC_LIGHT.name)
    }.getOrDefault(HomeAppearance.CLASSIC_LIGHT)
    fun saveHomeAppearance(context: Context, appearance: HomeAppearance) {
        prefs(context).edit().putString("home_appearance", appearance.name).apply()
    }
    fun chartStyle(context: Context): ChartStyle = runCatching {
        ChartStyle.valueOf(prefs(context).getString("chart_style", null) ?: ChartStyle.THEME_GRADIENT.name)
    }.getOrDefault(ChartStyle.THEME_GRADIENT)
    fun saveChartStyle(context: Context, style: ChartStyle) {
        prefs(context).edit().putString("chart_style", style.name).apply()
    }
    fun hasSeenGuide(context: Context): Boolean = prefs(context).getBoolean("guide_seen", false)
    fun markGuideSeen(context: Context) { prefs(context).edit().putBoolean("guide_seen", true).apply() }

    private fun widgetPrefs(context: Context) = context.getSharedPreferences("smart_exchange_widgets", Context.MODE_PRIVATE)
    fun widgetItemId(context: Context, widgetId: Int): String? = widgetPrefs(context).getString("item_$widgetId", null)
    fun bindWidget(context: Context, widgetId: Int, itemId: String) {
        widgetPrefs(context).edit().putString("item_$widgetId", itemId).apply()
    }
    private fun remapWidgetBindings(context: Context, aliases: Map<String, String>) {
        val editor = widgetPrefs(context).edit()
        widgetPrefs(context).all.forEach { (key, value) ->
            if (key.startsWith("item_") && value is String) {
                val survivor = aliases[value]
                if (survivor != null) editor.putString(key, survivor)
            }
        }
        editor.apply()
    }
    fun removeWidgetBindings(context: Context, widgetIds: IntArray) {
        val editor = widgetPrefs(context).edit()
        widgetIds.forEach { editor.remove("item_$it") }
        editor.apply()
    }
    fun widgetBindings(context: Context): Map<Int, String> = widgetPrefs(context).all.mapNotNull { (key, value) ->
        if (!key.startsWith("item_") || value !is String) return@mapNotNull null
        key.removePrefix("item_").toIntOrNull()?.let { it to value }
    }.toMap()

    fun defaultItems() = listOf(
        WatchItem("gold-usd", "XAU", "USD", AssetType.GOLD),
        WatchItem("btc-usd", "BTC", "USD", AssetType.BITCOIN),
        WatchItem("usd-ars-blue", "USD", "ARS", AssetType.CURRENCY, "blue"),
        WatchItem("gold-cny", "XAU", "CNY", AssetType.GOLD),
        WatchItem("usd-cny", "USD", "CNY", AssetType.CURRENCY),
        WatchItem("usd-eur", "USD", "EUR", AssetType.CURRENCY)
    )
}

internal object MarketData {
    private fun get(url: String): JSONObject = JSONObject(getText(url))
    private fun getArray(url: String): JSONArray = JSONArray(getText(url))
    private fun getText(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 10_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("User-Agent", "SmartExchange/1.0 Android")
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) error("HTTP $status")
            return text
        } finally { connection.disconnect() }
    }

    fun currencies(): List<CurrencyInfo> = try {
        val a = getArray("https://api.frankfurter.dev/v2/currencies")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val code = o.optString("iso_code").ifBlank { o.optString("currency") }.ifBlank { o.optString("code") }
            if (code.length != 3 || o.optString("type", "currency") != "currency") null
            else CurrencyInfo(code.uppercase(), o.optString("name", code))
        }.sortedBy { it.code }
    } catch (_: Exception) {
        listOf("ARS", "AUD", "BRL", "CAD", "CHF", "CNY", "EUR", "GBP", "JPY", "MXN", "USD", "UYU")
            .map { CurrencyInfo(it, it) }
    }

    private fun blueRate(market: String): Pair<Double, String> {
        if (market == "blue" || market == "official") {
            val root = get("https://api.bluelytics.com.ar/v2/latest")
            val key = if (market == "blue") "blue" else "oficial"
            val quote = root.getJSONObject(key)
            return quote.getDouble("value_sell") to "Bluelytics · ${marketName(market)}"
        }
        val key = when (market) {
            "official" -> "oficial"
            "mep" -> "bolsa"
            "ccl" -> "contadoconliqui"
            "wholesale" -> "mayorista"
            "card" -> "tarjeta"
            "crypto" -> "cripto"
            else -> "blue"
        }
        val o = get("https://dolarapi.com/v1/dolares/$key")
        return o.getDouble("venta") to "DolarAPI · ${o.optString("nombre", key)}"
    }

    fun fxRates(date: String? = null): Map<String, Pair<Double, Long>> {
        val params = if (date == null) "" else "&date=$date"
        val array = getArray("https://api.frankfurter.dev/v2/rates?base=USD$params")
        val result = mutableMapOf("USD" to (1.0 to System.currentTimeMillis()))
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val code = o.optString("quote").uppercase()
            val stamp = runCatching { LocalDate.parse(o.optString("date")).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(0L)
            if (code.isNotBlank()) result[code] = o.optDouble("rate") to stamp
        }
        return result
    }

    private fun frankfurterSeries(currency: String): List<PricePoint> {
        val from = LocalDate.now().minusDays(7).toString()
        val array = getArray("https://api.frankfurter.dev/v2/rates?base=USD&quotes=$currency&from=$from")
        return (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val time = runCatching { LocalDate.parse(o.getString("date")).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            PricePoint(time, o.optDouble("rate"))
        }
    }

    private fun currencySeries(base: String, quote: String, market: String): List<PricePoint> {
        if (base == "USD" && quote == "ARS") return blueSeries(market)
        val baseSeries = if (base == "USD") emptyList() else if (base == "ARS") blueSeries(market) else frankfurterSeries(base)
        val quoteSeries = if (quote == "USD") emptyList() else if (quote == "ARS") blueSeries(market) else frankfurterSeries(quote)
        val baseByDate = baseSeries.associateBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.time), ZoneId.systemDefault()) }
        val quoteByDate = quoteSeries.associateBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.time), ZoneId.systemDefault()) }
        val dates = when { base == "USD" -> quoteByDate.keys; quote == "USD" -> baseByDate.keys; else -> baseByDate.keys.intersect(quoteByDate.keys) }
        return dates.sorted().mapNotNull { date ->
            val baseUsd = when (base) { "USD" -> 1.0; "ARS" -> baseByDate[date]?.value?.let { 1.0 / it }; else -> baseByDate[date]?.value?.let { 1.0 / it } } ?: return@mapNotNull null
            val quoteUsd = when (quote) { "USD" -> 1.0; "ARS" -> quoteByDate[date]?.value; else -> quoteByDate[date]?.value } ?: return@mapNotNull null
            val timestamp = (if (base != "USD") baseByDate[date]?.time else quoteByDate[date]?.time) ?: ((if (quote != "USD") quoteByDate[date]?.time else 0L) ?: 0L)
            PricePoint(timestamp, baseUsd * quoteUsd)
        }
    }

    fun assetUsd(code: String): Double = when (code) {
        "XAU" -> get("https://xaus.com/api/v1/spot?unit=gram&currency=USD&compact=1").getDouble("per_gram_usd")
        "BTC" -> {
            val result = get("https://api.kraken.com/0/public/Ticker?pair=XBTUSD").getJSONObject("result")
            val key = result.keys().asSequence().firstOrNull() ?: error("BTC price unavailable")
            result.getJSONObject(key).getJSONArray("c").getString(0).toDouble()
        }
        else -> error("Unknown asset")
    }

    fun getRateForConverter(base: String, quote: String, market: String): Double {
        val rates = fxRates()
        val baseUsd = when (base) { "USD" -> 1.0; "ARS" -> 1.0 / blueRate(market).first; else -> 1.0 / (rates[base]?.first ?: error("Unsupported currency $base")) }
        val quoteUsd = when (quote) { "USD" -> 1.0; "ARS" -> blueRate(market).first; else -> rates[quote]?.first ?: error("Unsupported currency $quote") }
        return baseUsd * quoteUsd
    }

    private fun blueSeries(market: String): List<PricePoint> {
        if (market == "blue" || market == "official") {
            val data = getArray("https://api.bluelytics.com.ar/v2/evolution.json?days=20")
            return (0 until data.length()).mapNotNull { i ->
                val o = data.getJSONObject(i)
                val expected = if (market == "blue") "Blue" else "Oficial"
                if (!o.optString("source").equals(expected, true)) return@mapNotNull null
                val time = runCatching { LocalDate.parse(o.getString("date")).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull() ?: return@mapNotNull null
                PricePoint(time, o.optDouble("value_sell"))
            }.sortedBy { it.time }
        }
        val variant = when (market) { "mep" -> "bolsa"; "ccl" -> "ccl"; "wholesale" -> "mayorista"; "card" -> "tarjeta"; "crypto" -> "cripto"; else -> "blue" }
        val from = LocalDate.now().minusDays(10)
        val to = LocalDate.now()
        val a = getArray("https://monedapi.ar/api/v2/history/usd/$variant?date_from=$from&date_to=$to")
        return (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val time = runCatching { Instant.parse(o.getString("createdAt")).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            PricePoint(time, o.optDouble("sell"))
        }.sortedBy { it.time }
    }

    private fun btcSeries(): List<PricePoint> {
        val root = get("https://api.kraken.com/0/public/OHLC?pair=XBTUSD&interval=30")
        val result = root.getJSONObject("result")
        val key = result.keys().asSequence().firstOrNull { it != "last" } ?: error("BTC history unavailable")
        val rows = result.getJSONArray(key)
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.getJSONArray(i)
            PricePoint(row.getLong(0) * 1000, row.getString(4).toDoubleOrNull() ?: return@mapNotNull null)
        }
    }

    private fun goldSeries(): List<PricePoint> {
        val root = get("https://xaus.com/api/v1/intraday?symbol=xau&hours=24")
        val points = root.optJSONArray("points") ?: return emptyList()
        return (0 until points.length()).mapNotNull { i ->
            val p = points.getJSONObject(i)
            PricePoint(p.optLong("t") * 1000, p.optDouble("p") / 31.1034768)
        }
    }

    fun quote(item: WatchItem, currencyRates: Map<String, Pair<Double, Long>>): Quote {
        val now = System.currentTimeMillis()
        val marketLabel: String
        val source: String
        val usdPerBase: Double
        val pointsUsd: List<PricePoint>
        when (item.type) {
            AssetType.GOLD -> {
                val o = get("https://xaus.com/api/v1/spot?unit=gram&currency=USD&compact=1")
                usdPerBase = o.getDouble("per_gram_usd")
                marketLabel = "24K · 1 g"
                source = "XAUS"
                pointsUsd = goldSeries()
            }
            AssetType.BITCOIN -> {
                val ticker = get("https://api.kraken.com/0/public/Ticker?pair=XBTUSD")
                val result = ticker.getJSONObject("result")
                val key = result.keys().asSequence().firstOrNull() ?: error("BTC price unavailable")
                usdPerBase = result.getJSONObject(key).getJSONArray("c").getString(0).toDouble()
                marketLabel = "BTC/USD · Kraken"
                source = "Kraken"
                pointsUsd = btcSeries()
            }
            AssetType.CURRENCY -> {
                val rates = if (currencyRates.isEmpty()) fxRates() else currencyRates
                usdPerBase = if (item.base == "USD") 1.0 else {
                    if (item.base == "ARS") 1.0 / blueRate(item.market).first else 1.0 / (rates[item.base]?.first ?: error("Unsupported currency ${item.base}"))
                }
                marketLabel = if (item.base == "ARS" || item.quote == "ARS") "${item.base} → ${item.quote} · ${marketName(item.market)}" else "${item.base} → ${item.quote}"
                source = if (item.base == "ARS" || item.quote == "ARS") {
                    if (item.market == "blue" || item.market == "official") "Bluelytics + Frankfurter" else "DolarAPI + Frankfurter"
                } else "Frankfurter"
                pointsUsd = currencySeries(item.base, item.quote, item.market)
            }
        }
        val rates = if (currencyRates.isEmpty()) fxRates() else currencyRates
        val usdToQuote = if (item.quote == "ARS") blueRate(item.market).first
            else rates[item.quote]?.first ?: if (item.quote == "USD") 1.0 else error("Unsupported currency ${item.quote}")
        val price = usdPerBase * usdToQuote
        val history = if (item.type == AssetType.CURRENCY) pointsUsd else pointsUsd.map { PricePoint(it.time, it.value * usdToQuote) }.sortedBy { it.time }
        val cutoff = now - 24 * 60 * 60 * 1000L
        val previous = history.filter { it.time <= cutoff }.maxByOrNull { it.time }
            ?: history.minByOrNull { abs(it.time - cutoff) }?.takeIf { abs(it.time - cutoff) < 6 * 60 * 60 * 1000L }
        val delta = previous?.let { price - it.value }
        val pct = previous?.value?.takeIf { it != 0.0 }?.let { (price - it) / it * 100.0 }
        val comparisonTime = previous?.time ?: history.lastOrNull()?.time
        val cleanedHistory = history.sortedBy { it.time }.takeLast(720)
        return Quote(item.id, price, delta, pct, now, comparisonTime, source, marketLabel, cleanedHistory)
    }

    fun marketName(value: String): String = when (value) {
        "official" -> "Official"; "mep" -> "MEP"; "ccl" -> "CCL"; "wholesale" -> "Wholesale"
        "card" -> "Card"; "crypto" -> "Crypto"; else -> "Dollar Blue"
    }
}
