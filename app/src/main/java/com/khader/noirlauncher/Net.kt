package com.khader.noirlauncher

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.HijrahChronology
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Locale

object Net {
    val PRAYERS = listOf(
        "Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر",
        "Maghrib" to "المغرب", "Isha" to "العشاء"
    )

    fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 12000
        c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "NoirLauncher/1.0")
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun weatherDesc(code: Int): Pair<String, String> = when (code) {
        0 -> "☀️" to "صافٍ"
        1, 2 -> "🌤️" to "غائم جزئياً"
        3 -> "☁️" to "غائم"
        45, 48 -> "🌫️" to "ضباب"
        in 51..57 -> "🌦️" to "رذاذ"
        in 61..67 -> "🌧️" to "مطر"
        in 71..77 -> "❄️" to "ثلج"
        in 80..82 -> "🌧️" to "زخات مطر"
        85, 86 -> "🌨️" to "زخات ثلج"
        95, 96, 99 -> "⛈️" to "عاصفة رعدية"
        else -> "🌡️" to ""
    }

    fun fetchWeather(lat: Double, lon: Double): String? = try {
        val j = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto"))
        val cur = j.getJSONObject("current")
        val (e, d) = weatherDesc(cur.getInt("weather_code"))
        "$e ${Math.round(cur.getDouble("temperature_2m"))}° $d"
    } catch (_: Exception) { null }

    private fun fetchPrayers(lat: Double, lon: Double, day: LocalDate): JSONObject? = try {
        val d = day.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
        val m = Store.int("pmethod", 4)
        val j = JSONObject(get("https://api.aladhan.com/v1/timings/$d?latitude=$lat&longitude=$lon&method=$m"))
        val t = j.getJSONObject("data").getJSONObject("timings")
        val o = JSONObject()
        PRAYERS.forEach { o.put(it.first, t.getString(it.first).take(5)) }
        o
    } catch (_: Exception) { null }

    /** Call from a background thread. Keeps today + next 2 days cached. */
    fun ensurePrayers() {
        if (Store.str("lat").isEmpty()) return
        val lat = Store.str("lat").toDouble()
        val lon = Store.str("lon").toDouble()
        val tag = String.format(Locale.US, "%d|%.1f|%.1f", Store.int("pmethod", 4), lat, lon)
        var cache = try { JSONObject(Store.str("pcache", "{}")) } catch (_: Exception) { JSONObject() }
        if (Store.str("ptag") != tag) cache = JSONObject()
        val today = LocalDate.now()
        val fresh = JSONObject()
        for (i in 0..2) {
            val day = today.plusDays(i.toLong())
            val k = day.toString()
            val v = if (cache.has(k)) cache.getJSONObject(k) else fetchPrayers(lat, lon, day)
            if (v != null) fresh.put(k, v)
        }
        Store.put("pcache", fresh.toString())
        Store.put("ptag", tag)
    }

    fun nextPrayer(): Pair<String, Long>? {
        val cache = try { JSONObject(Store.str("pcache", "{}")) } catch (_: Exception) { return null }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        var best: Pair<String, Long>? = null
        val keys = mutableListOf<String>()
        cache.keys().forEach { keys.add(it) }
        for (k in keys) {
            try {
                val day = LocalDate.parse(k)
                val o = cache.getJSONObject(k)
                for ((en, ar) in PRAYERS) {
                    val t = LocalTime.parse(o.getString(en))
                    val ms = day.atTime(t).atZone(zone).toInstant().toEpochMilli()
                    val b = best
                    if (ms > now && (b == null || ms < b.second)) best = ar to ms
                }
            } catch (_: Exception) {}
        }
        return best
    }

    fun fetchHolidays(cc: String): List<Pair<LocalDate, String>> {
        val out = mutableListOf<Pair<LocalDate, String>>()
        val y = LocalDate.now().year
        for (yr in listOf(y, y + 1)) {
            try {
                val a = JSONArray(get("https://date.nager.at/api/v3/PublicHolidays/$yr/$cc"))
                for (i in 0 until a.length()) {
                    val h = a.getJSONObject(i)
                    out.add(LocalDate.parse(h.getString("date")) to h.optString("localName", h.optString("name")))
                }
            } catch (_: Exception) {}
        }
        return out
    }

    private val HIJRI = mapOf(
        (1 to 1) to "رأس السنة الهجرية", (1 to 10) to "يوم عاشوراء",
        (3 to 12) to "المولد النبوي الشريف", (7 to 27) to "الإسراء والمعراج",
        (8 to 15) to "ليلة النصف من شعبان", (9 to 1) to "أول أيام رمضان المبارك",
        (10 to 1) to "عيد الفطر المبارك", (12 to 9) to "يوم عرفة", (12 to 10) to "عيد الأضحى المبارك"
    )

    private fun hijriOccasions(from: LocalDate, days: Int): List<Pair<LocalDate, String>> {
        val out = mutableListOf<Pair<LocalDate, String>>()
        for (i in 0..days) {
            try {
                val d = from.plusDays(i.toLong())
                val h = HijrahChronology.INSTANCE.date(d)
                val key = h.get(ChronoField.MONTH_OF_YEAR) to h.get(ChronoField.DAY_OF_MONTH)
                HIJRI[key]?.let { out.add(d to it) }
            } catch (_: Exception) {}
        }
        return out
    }

    fun occasionLine(): String {
        val today = LocalDate.now()
        val all = mutableListOf<Pair<LocalDate, String>>()
        try {
            val a = JSONArray(Store.str("hol", "[]"))
            for (i in 0 until a.length()) {
                val p = a.getJSONArray(i)
                all.add(LocalDate.parse(p.getString(0)) to p.getString(1))
            }
        } catch (_: Exception) {}
        all.addAll(hijriOccasions(today, 45))
        val n = all.filter { !it.first.isBefore(today) }.minByOrNull { it.first.toEpochDay() } ?: return ""
        val diff = ChronoUnit.DAYS.between(today, n.first).toInt()
        if (diff > 45) return ""
        val w = when (diff) {
            0 -> "اليوم"
            1 -> "غداً"
            else -> "بعد $diff يوم"
        }
        return "🎉 ${n.second} · $w"
    }
}
