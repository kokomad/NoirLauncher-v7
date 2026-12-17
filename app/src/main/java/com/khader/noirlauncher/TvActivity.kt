package com.khader.noirlauncher

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.*
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class Stream(val url: String, val agent: String?, val referrer: String?)
private data class Channel(val name: String, val streams: MutableList<Stream> = mutableListOf())
private data class Section(val title: String, val path: String = "", val group: String? = null)

/** Channel names left out of every downloaded list, at the owner's request. */
private val EXCLUDED = Regex("karbala|kerbala|kafeel|kawthar|ahl.?[ue]?l?.?ba[yi]t|al.?forat|ghadeer|imam h[ou]ss|al.?anwar|fadak|maaref|al.?manar|al.?ahd|etejah|al.?alam|mas[ie]rah|" +
    "aghapy|\\bctv\\b|\\bme.?sat\\b|sat.?7|nour.?sat|lumi[eè]re|koogi|karma|marmar|logos|christ|church|gospel|jesus|miracle|كربلاء|الكوثر|المسيح|كنيسة", RegexOption.IGNORE_CASE)

class TvActivity : AppCompatActivity() {
    private val base = "https://iptv-org.github.io/iptv/"
    private val ara = "languages/ara.m3u"
    private val sections = listOf(
        Section("★ المفضلة"), Section("دينية", ara, "Religious"), Section("أخبار", ara, "News"),
        Section("أفلام", ara, "Movies"), Section("وثائقية", ara, "Documentary"),
        Section("الأردن", "countries/jo.m3u"), Section("مصر", "countries/eg.m3u"), Section("قنواتي")
    )
    private var query = ""
    private var everything = listOf<Channel>()
    private val tabViews = mutableListOf<TextView>()
    private var player: ExoPlayer? = null
    private var channels = listOf<Channel>()
    private var section = 0
    private var playing: Channel? = null
    private var attempt = 0
    private var full = false
    private var accent = 0
    private lateinit var video: PlayerView
    private lateinit var status: TextView
    private lateinit var panel: LinearLayout
    private lateinit var list: ListView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun button(t: String, f: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
        background = rimmed(accent, dp(22).toFloat(), dp(1)); setPadding(dp(8), dp(11), dp(8), dp(11))
        setOnClickListener { f() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        accent = Store.int("accent", Color.parseColor("#F5C542"))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.BLACK); fitsSystemWindows = true
        }
        root.background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#1B1F3A"), Color.parseColor("#0A0A12"), Color.parseColor("#2A0E24")))
        video = PlayerView(this)
        root.addView(video, -1, dp(220))
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), 0) }
        status = TextView(this).apply { setTextColor(accent); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(6)) }
        val tabs = LinearLayout(this)
        sections.forEachIndexed { i, s ->
            val b = button(s.title) { load(i) }.apply { setPadding(dp(18), dp(10), dp(18), dp(12)) }
            tabViews.add(b)
            tabs.addView(b, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        val search = EditText(this).apply {
            hint = "🔍 ابحث عن قناة"; setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            background = rimmed(accent, dp(22).toFloat(), dp(1)); setPadding(dp(16), dp(10), dp(16), dp(12))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { query = s.toString().trim(); show(everything) }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        val actions = LinearLayout(this)
        listOf<Pair<String, () -> Unit>>("＋ إضافة قناة" to { addChannel() }, "⛶ ملء الشاشة" to { setFull(true) },
            "↺ المحذوفة" to { Store.put("tv_hidden", "[]"); load(section); toast("تمت استعادة القنوات المحذوفة") }).forEach { (name, run) ->
            actions.addView(button(name, run), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(6)) })
        }
        list = ListView(this).apply { divider = null; dividerHeight = dp(6) }
        panel.addView(status)
        panel.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabs) })
        panel.addView(actions); panel.addView(search, -1, -2)
        panel.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        root.addView(panel, -1, -1)
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (full) setFull(false) else finish() }
        })
        load(1)
    }

    private fun setFull(on: Boolean) {
        full = on
        panel.visibility = if (on) View.GONE else View.VISIBLE
        video.layoutParams = LinearLayout.LayoutParams(-1, if (on) -1 else dp(220))
        requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun load(i: Int) {
        section = i
        val s = sections[i]
        tabViews.forEachIndexed { n, v -> v.alpha = if (n == i) 1f else .55f }
        if (s.path.isEmpty()) {
            show(saved(if (i == 0) "tv_fav" else "tv_custom"))
            status.text = if (channels.isEmpty()) (if (i == 0) "اضغط ☆ بجانب أي قناة لإضافتها هنا" else "أضف قناتك الأولى من زر الإضافة") else s.title
            return
        }
        val cache = File(cacheDir, "tv_" + s.path.substringAfterLast('/'))
        show(if (cache.exists()) parse(cache.readText(), s.group) else emptyList())
        status.text = "جارٍ تحديث القنوات…"
        Thread {
            val text = try {
                val c = URL(base + s.path).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 15000
                c.inputStream.bufferedReader().use { it.readText() }.also { cache.writeText(it) }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (section != i || isDestroyed) return@runOnUiThread
                if (text != null) show(parse(text, s.group))
                status.text = if (everything.isEmpty()) "لا توجد قنوات، تحقق من الإنترنت" else "${s.title}: ${channels.size} قناة"
            }
        }.start()
    }

    // Favourites and user channels are stored with their links, so they work offline from the lists.
    private fun saved(key: String): List<Channel> = try {
        val a = JSONArray(Store.str(key).ifEmpty { "[]" })
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i); val u = o.getJSONArray("s")
            Channel(o.getString("n"), (0 until u.length()).map { j ->
                val x = u.getJSONObject(j)
                Stream(x.getString("u"), x.optString("a").ifEmpty { null }, x.optString("r").ifEmpty { null })
            }.toMutableList())
        }
    } catch (_: Exception) { emptyList() }

    private fun save(key: String, items: List<Channel>) {
        val a = JSONArray()
        items.forEach { c ->
            val u = JSONArray()
            c.streams.forEach { u.put(JSONObject().put("u", it.url).put("a", it.agent ?: "").put("r", it.referrer ?: "")) }
            a.put(JSONObject().put("n", c.name).put("s", u))
        }
        Store.put(key, a.toString())
    }

    private fun hidden(): Set<String> = try {
        val a = JSONArray(Store.str("tv_hidden").ifEmpty { "[]" })
        (0 until a.length()).map { a.getString(it) }.toSet()
    } catch (_: Exception) { emptySet() }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun toggleFavorite(c: Channel) {
        val fav = saved("tv_fav")
        save("tv_fav", if (fav.any { it.name == c.name }) fav.filter { it.name != c.name } else fav + c)
        if (section == 0) load(0) else show(everything)
    }

    private fun delete(c: Channel) {
        AlertDialog.Builder(this).setMessage("حذف «${c.name}» من القوائم؟").setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف") { _, _ ->
                save("tv_fav", saved("tv_fav").filter { it.name != c.name })
                if (section == 7) save("tv_custom", saved("tv_custom").filter { it.name != c.name })
                else if (section != 0) Store.put("tv_hidden", JSONArray((hidden() + c.name).toList()).toString())
                load(section)
            }.show()
    }

    private fun addChannel() {
        val name = EditText(this).apply { hint = "اسم القناة (غير مطلوب لرابط قائمة m3u)" }
        val url = EditText(this).apply { hint = "رابط قناة أو قائمة قنوات m3u"; inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(name); addView(url) }
        AlertDialog.Builder(this).setTitle("إضافة قناة أو قائمة").setView(box).setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                val n = name.text.toString().trim(); val u = url.text.toString().trim()
                if (!u.startsWith("http")) toast("أدخل رابطاً يبدأ بـ http")
                else if (u.substringBefore('?').endsWith(".m3u", true)) importList(u)
                else if (n.isEmpty()) toast("أدخل اسم القناة")
                else {
                    save("tv_custom", saved("tv_custom").filter { it.name != n } + Channel(n, mutableListOf(Stream(u, null, null))))
                    load(7)
                }
            }.show()
    }

    private fun parse(text: String, group: String?): List<Channel> {
        val out = LinkedHashMap<String, Channel>()
        var name: String? = null; var agent: String? = null; var ref: String? = null
        text.lineSequence().map { it.trim() }.forEach { l ->
            when {
                l.startsWith("#EXTINF") -> {
                    val wanted = !EXCLUDED.containsMatchIn(l.substringAfterLast(",")) && (group == null || l.substringAfter("group-title=\"", "").substringBefore('"').contains(group))
                    name = if (wanted) l.substringAfterLast(",").replace(Regex("\\s*[(\\[].*"), "").trim() else null
                    agent = null; ref = null
                }
                l.startsWith("#EXTVLCOPT:http-user-agent=") -> agent = l.substringAfter('=')
                l.startsWith("#EXTVLCOPT:http-referrer=") -> ref = l.substringAfter('=')
                l.startsWith("http") -> {
                    name?.let { n -> out.getOrPut(n) { Channel(n) }.streams.add(Stream(l, agent, ref)) }
                    name = null
                }
            }
        }
        return out.values.sortedBy { if (it.name.contains("Quran", true) || it.name.contains("Sunnah", true)) 0 else 1 }
    }

    /** Adds every channel of an M3U playlist to "my channels"; repeated names are replaced. */
    private fun importList(link: String) {
        status.text = "جارٍ استيراد القائمة…"
        Thread {
            val found = try {
                val c = URL(link).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 20000
                parse(c.inputStream.bufferedReader().use { it.readText() }, null)
            } catch (_: Exception) { emptyList<Channel>() }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (found.isEmpty()) { status.text = "تعذر استيراد القائمة، تحقق من الرابط والإنترنت"; return@runOnUiThread }
                val names = found.map { it.name }.toSet()
                save("tv_custom", saved("tv_custom").filter { it.name !in names } + found)
                load(7)
                toast("تمت إضافة ${found.size} قناة")
            }
        }.start()
    }

    private fun show(items: List<Channel>) {
        everything = items
        val gone = if (sections[section].path.isEmpty()) emptySet() else hidden()
        channels = items.filter { it.name !in gone && it.name.contains(query, true) }
        val fav = saved("tv_fav").map { it.name }.toSet()
        val position = list.onSaveInstanceState()
        list.adapter = object : BaseAdapter() {
            override fun getCount() = channels.size
            override fun getItem(i: Int) = channels[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, parent: ViewGroup): View {
                val c = channels[i]
                fun action(t: String, color: Int, f: () -> Unit) = TextView(this@TvActivity).apply {
                    text = t; textSize = 20f; setTextColor(color); setPadding(dp(12), dp(8), dp(12), dp(8)); setOnClickListener { f() }
                }
                return LinearLayout(this@TvActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL; background = rimmed(accent, dp(18).toFloat(), dp(1))
                    setPadding(dp(14), dp(4), dp(6), dp(8))
                    addView(TextView(context).apply {
                        text = c.name; textSize = 15f; setTextColor(Color.WHITE); maxLines = 2
                        setPadding(0, dp(10), 0, dp(10)); setOnClickListener { playing = c; attempt = 0; play() }
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    addView(action(if (c.name in fav) "★" else "☆", accent) { toggleFavorite(c) })
                    addView(action("✕", Color.LTGRAY) { delete(c) })
                }
            }
        }
        position?.let { list.onRestoreInstanceState(it) }
    }

    /** Plays the current channel; on failure moves to its next link automatically. */
    private fun play() {
        val ch = playing ?: return
        val s = ch.streams.getOrNull(attempt) ?: run { status.text = "${ch.name}: البث غير متاح حالياً"; return }
        player?.release()
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        s.agent?.let { http.setUserAgent(it) }
        s.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }
        player = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http)).build().also { p ->
            video.player = p
            p.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { attempt++; video.post { play() } }
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) status.text = ch.name }
            })
            status.text = "جارٍ تشغيل ${ch.name}…"
            p.setMediaItem(MediaItem.fromUri(s.url)); p.prepare(); p.play()
        }
    }

    override fun onStart() { super.onStart(); if (player == null && playing != null) { attempt = 0; play() } }
    override fun onStop() { super.onStop(); player?.release(); player = null }
}
