package com.khader.noirlauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class App(val label: String, val pkg: String, val intent: Intent, val icon: Drawable)
class AppVH(v: View, val img: ImageView, val tv: TextView) : RecyclerView.ViewHolder(v)
class PageVH(v: View, val rv: RecyclerView, val hint: TextView) : RecyclerView.ViewHolder(v)
class PickRow(v: View, val img: ImageView, val tv: TextView, val cb: CheckBox) : RecyclerView.ViewHolder(v)

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : AppCompatActivity() {
    private var all: List<App> = emptyList()
    private val h = Handler(Looper.getMainLooper())
    private lateinit var bgGrad: View
    private lateinit var bgImg: ImageView
    private lateinit var scrim: View
    private lateinit var pager: ViewPager2
    private lateinit var dots: LinearLayout
    private lateinit var tvTime: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvHijri: TextView
    private lateinit var tvWeather: TextView
    private lateinit var tvPrayer: TextView
    private lateinit var tvOcc: TextView
    private lateinit var gd: GestureDetector
    private val pagesAdapter = PagesAdapter()
    private var accent = 0
    private val layers = mutableListOf<View>()
    private var baseY = 0f
    private val motion = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            baseY += (e.values[1] - baseY) * .02f
            layers.forEach {
                it.rotationY = it.rotationY * .85f + (e.values[0] * 1.2f * Store.int("d3", 1)).coerceIn(-7f, 7f) * .15f
                it.rotationX = it.rotationX * .85f + ((e.values[1] - baseY) * 1.5f * Store.int("d3", 1)).coerceIn(-7f, 7f) * .15f
            }
        }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    }
    private fun sensors() = getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager

    private val gradients = listOf(
        "رخام أسود وذهبي" to arrayOf("#000000", "#0B0B10", "#000000"),
        "ذهب ليلي" to arrayOf("#000000", "#17110A", "#3A2A06"),
        "فحم وفيروز" to arrayOf("#000000", "#06181A", "#0B3B3F"),
        "بنفسجي داكن" to arrayOf("#000000", "#120A1F", "#2B1552"),
        "أحمر قاني" to arrayOf("#000000", "#1A0707", "#4A0D12"),
        "قرمزي نوار" to arrayOf("#02060E", "#3A0316", "#C50337")
    )
    private val accents = listOf(
        "ذهبي" to "#F5C542", "فيروزي" to "#2EE6D6", "أحمر" to "#FF4D5E",
        "بنفسجي" to "#B388FF", "أخضر" to "#5BE584", "أزرق" to "#4DA3FF", "قرمزي" to "#E0184F"
    )

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshData(true) }
    private val pickImg = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) saveWallpaper(uri) }

    private var iconFor = ""
    private val pickIcon = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val pkg = iconFor.ifEmpty { Store.str("icon_target") }
        if (uri != null && pkg.isNotEmpty()) try {
            // decode at reduced size so large photos do not exhaust memory
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val opt = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 256) }
            val bm = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opt) }
            if (bm == null) toast("تعذر قراءة الصورة") else {
                customIconFile(this, pkg).outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
                recreate()
            }
        } catch (_: Exception) { toast("تعذر قراءة الصورة") }
    }

    private fun iconSettings() = choose("شكل الأيقونات", listOf("الشكل", "الحجم", "عدد الأعمدة", "إطار معدني (تشغيل / إيقاف)", "لون موحّد (تشغيل / إيقاف)", "أسماء التطبيقات (إظهار / إخفاء)")) { w ->
        fun set(k: String, v: Int) { Store.put(k, v); recreate() }
        fun flip(k: String, d: Boolean) { Store.put(k, !Store.bool(k, d)); recreate() }
        when (w) {
            0 -> choose("الشكل", ICON_SHAPES) { set("ic_shape", it) }
            1 -> choose("الحجم", listOf("صغير", "متوسط", "كبير")) { set("ic_size", it) }
            2 -> choose("الأعمدة", listOf("3", "4", "5")) { set("ic_cols", it + 3) }
            3 -> flip("ic_frame", false)
            4 -> flip("ic_mono", false)
            else -> flip("ic_names", true)
        }
    }

    private val pkgRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { loadApps(); refreshPages() }
    }
    private val tick = object : Runnable {
        override fun run() { updateClock(); h.postDelayed(this, 15000) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ───────────────────────── lifecycle ─────────────────────────
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        accent = Store.int("accent", Color.parseColor("#F5C542"))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        loadApps()
        buildUi()
        applyBackground()
        refreshPages()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { pager.currentItem = 0 }
        })
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgRx, f, ContextCompat.RECEIVER_EXPORTED)
        requestPerms()
        if (!Store.bool("setup_done", false)) showSetup()
        if (Store.bool("fl_on", false) && Settings.canDrawOverlays(this)) startFloat()
    }

    override fun onResume() {
        super.onResume()
        h.post(tick)
        sensors().getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let {
            sensors().registerListener(motion, it, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
        refreshData(false)
        PrayerScheduler.schedule(this)
    }

    override fun onPause() { super.onPause(); h.removeCallbacks(tick); sensors().unregisterListener(motion) }
    override fun onDestroy() { super.onDestroy(); try { unregisterReceiver(pkgRx) } catch (_: Exception) {} }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); if (::pager.isInitialized) pager.setCurrentItem(0, true) }
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { gd.onTouchEvent(ev); return super.dispatchTouchEvent(ev) }

    // ───────────────────────── data ─────────────────────────
    private fun loadApps() {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = packageManager
        all = pm.queryIntentActivities(q, 0).mapNotNull { ri ->
            val ai = ri.activityInfo
            if (ai.packageName == packageName) null
            else App(
                ri.loadLabel(pm).toString(), ai.packageName,
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(ai.packageName, ai.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                ri.loadIcon(pm)
            )
        }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }

    // ───────────────────────── UI ─────────────────────────
    private fun glass(radius: Int = 24, fill: Int = Color.argb(225, 10, 10, 12), stroke: Int = Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent))) =
        GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(fill); setStroke(dp(1), stroke) }

    private fun icon(res: Int, tint: Int, f: () -> Unit) = ImageView(this).apply {
        setImageResource(res); imageTintList = ColorStateList.valueOf(tint)
        setPadding(dp(13), dp(13), dp(13), dp(13)); setOnClickListener { f() }
    }

    private fun pill(res: Int, tv: TextView) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; background = rimmed(accent, dp(24).toFloat(), dp(1))
        val medal = icon(res, accent) { tv.performClick() }
        medal.background = rimmed(accent, 0f, dp(2), true); medal.setPadding(dp(10), dp(10), dp(10), dp(10))
        addView(medal, dp(44), dp(44))
        tv.setPadding(dp(12), dp(4), dp(12), dp(4))
        addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun label(t: String, sp: Float, col: Int = Color.WHITE, face: Typeface? = null) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(col)
        if (face != null) typeface = face
    }

    private fun buildUi() {
        val root = FrameLayout(this)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bgGrad = View(this); root.addView(bgGrad, MATCH, MATCH)
        bgImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; scaleX = 1.2f; scaleY = 1.12f; visibility = View.GONE }
        root.addView(bgImg, MATCH, MATCH)
        scrim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = Store.int("scrim", 35) / 100f }
        root.addView(scrim, MATCH, MATCH)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, MATCH, MATCH)
        ViewCompat.setOnApplyWindowInsetsListener(col) { v, w ->
            val b = w.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(14), b.top + dp(10), dp(14), b.bottom + dp(10)); w
        }

        // header card
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = CardDrawable(accent, resources.displayMetrics.density); setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val r1 = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        tvTime = label("00:00", 54f, accent, Typeface.create("sans-serif-thin", Typeface.NORMAL))
        val dcol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(6), 0) }
        tvDate = label("", 14f); tvHijri = label("", 12f, accent)
        dcol.addView(tvDate); dcol.addView(tvHijri)
        val gear = icon(R.drawable.ic_gear, accent) { auth("الإعدادات") { showSettings() } }
        r1.addView(tvTime); r1.addView(dcol, LinearLayout.LayoutParams(0, WRAP, 1f)); r1.addView(gear, dp(48), dp(48))
        tvWeather = label("…", 15f).apply {
            setPadding(0, dp(6), 0, dp(2)); setOnClickListener { requestPerms(); refreshData(true) }
        }
        tvPrayer = label("", 14f, accent, Typeface.DEFAULT_BOLD).apply {
            setPadding(0, dp(4), 0, dp(2)); setOnClickListener { showPrayerTimes() }
        }
        tvOcc = label("", 13f, Color.parseColor("#FFD9A0")).apply { visibility = View.GONE; setPadding(0, dp(4), 0, 0) }
        head.addView(r1)
        listOf(pill(R.drawable.ic_pin, tvWeather), pill(R.drawable.ic_moon, tvPrayer)).forEach {
            head.addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        head.addView(tvOcc)
        val tv = label("البث التلفزيوني المباشر", 14f)
        tv.setOnClickListener { safeStart(Intent(this, TvActivity::class.java)) }
        head.addView(pill(R.drawable.ic_tv, tv), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        col.addView(head, MATCH, WRAP)
        head.cameraDistance = 9000 * resources.displayMetrics.density
        layers.add(head)

        // pager
        pager = ViewPager2(this).apply { adapter = pagesAdapter; offscreenPageLimit = 2 }
        pager.setPageTransformer { page, pos ->
            val p = if (pager.layoutDirection == View.LAYOUT_DIRECTION_RTL) -pos else pos
            page.cameraDistance = 12000 * resources.displayMetrics.density
            val style = Store.int("fx", 0)
            val q = p.coerceIn(-1f, 1f)
            page.pivotX = if (style != 0) page.width / 2f else if (p < 0) page.width.toFloat() else 0f
            page.pivotY = page.height / 2f
            page.rotationY = when (style) { 0 -> 60f * q; 2 -> 90f * q; else -> 0f }
            val scale = if (style == 1) 1f - .35f * Math.abs(q) else 1f
            page.scaleX = scale; page.scaleY = scale
            page.alpha = if (Math.abs(p) >= 1f) 0f else 1f - Math.abs(p) * .4f
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, px: Int) {
                val t = ((position + offset) * dp(14)).coerceIn(0f, dp(36).toFloat())
                bgImg.translationX = t - dp(18)
            }
            override fun onPageSelected(position: Int) { updateDots() }
        })
        col.addView(pager, LinearLayout.LayoutParams(MATCH, 0, 1f))
        dots = LinearLayout(this).apply { gravity = Gravity.CENTER }
        col.addView(dots, MATCH, dp(18))

        // dock
        val dock = LinearLayout(this).apply {
            gravity = Gravity.CENTER; background = rimmed(accent, dp(36).toFloat(), dp(1)); setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val defaults = listOf<Pair<Int, () -> Unit>>(
            R.drawable.ic_phone to { safeStart(Intent(Intent.ACTION_DIAL)) },
            R.drawable.ic_chat to { safeStart(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)) },
            R.drawable.ic_grid to { showDrawer() },
            R.drawable.ic_globe to { safeStart(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)) },
            R.drawable.ic_camera to { safeStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
        )
        val scale = floatArrayOf(.86f, 1f, 1.1f)[Store.int("dock_size", 1)]
        defaults.forEachIndexed { n, def ->
            val center = n == 2
            val choice = Store.str("dock_$n")
            val app = all.firstOrNull { "app:${it.pkg}" == choice }
            val res = when (choice) { "torch" -> R.drawable.ic_torch; "tv" -> R.drawable.ic_tv; else -> def.first }
            val b = icon(res, if (center) Color.BLACK else accent) {
                when {
                    app != null -> launch(app)
                    choice == "torch" -> toggleTorch()
                    choice == "tv" -> safeStart(Intent(this, TvActivity::class.java))
                    else -> def.second()
                }
            }
            val corner = if (Store.bool("dock_square", false)) dp(16).toFloat() else dp(40).toFloat()
            b.background = if (center) GradientDrawable(GradientDrawable.Orientation.TL_BR, metal(accent)).apply { cornerRadius = corner }
                else rimmed(accent, corner, dp(2))
            if (app != null) { b.setImageDrawable(styledIcon(this, app.pkg, app.icon, accent)); b.imageTintList = null; b.setPadding(dp(8), dp(6), dp(8), dp(10)) }
            b.setOnLongClickListener { editSlot(n); true }
            val size = (dp(if (center) 62 else 52) * scale).toInt()
            dock.addView(b, LinearLayout.LayoutParams(size, size).apply { setMargins(dp(5), 0, dp(5), 0) })
        }
        col.addView(dock, MATCH, WRAP)
        dock.cameraDistance = 9000 * resources.displayMetrics.density
        layers.add(dock)
        for (i in 0 until dock.childCount) dock.getChildAt(i).tilt3d()

        gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val list = homeScroll
                if (e1 != null && list != null) {
                    val r = android.graphics.Rect()
                    if (list.getGlobalVisibleRect(r) && r.contains(e1.rawX.toInt(), e1.rawY.toInt())) return false
                }
                if (e1 != null && vy < -1400 && Math.abs(e2.y - e1.y) > Math.abs(e2.x - e1.x) * 1.5f) { showDrawer(); return true }
                return false
            }
        })
        if (Store.bool("soft", true)) buildSoft(col, root)
        setContentView(root)
    }

    private var softTime: TextView? = null
    private var softDate: TextView? = null

    private fun buildSoft(col: LinearLayout, root: View) {
        col.removeAllViews(); layers.clear()
        val d = resources.displayMetrics.density
        val ink = Themes.cur.ink
        root.setBackgroundColor(Themes.cur.bg)
        bgGrad.alpha = 0f; scrim.alpha = 0f
        bgImg.alpha = 0f
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !Themes.dark; isAppearanceLightNavigationBars = !Themes.dark
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = DuskDrawable(dp(24).toFloat())
            setPadding(dp(18), dp(12), dp(18), dp(14))
        }
        card.addView(label("أهلاً،", 14f, ink))
        card.addView(label(Store.str("soft_name", "خضر"), 30f, ink, Typeface.DEFAULT_BOLD).apply {
            setOnClickListener {
                val input = android.widget.EditText(context).apply { setText(Store.str("soft_name", "خضر")); setTextColor(Color.WHITE) }
                AlertDialog.Builder(context, R.style.DarkDialog).setTitle("اسمك").setView(input)
                    .setPositiveButton("حفظ") { _, _ -> Store.put("soft_name", input.text.toString().trim()); recreate() }.show()
            }
        })
        softDate = label("", 13f, ink); softTime = label("", 40f, ink, Typeface.DEFAULT_BOLD)
        softPrayer = label("", 14f, ink, Typeface.DEFAULT_BOLD).apply { setOnClickListener { showPrayerTimes() } }
        val place = label(tvWeather.text.toString(), 13f, ink).apply { setOnClickListener { requestPerms(); refreshData(true) } }
        tvWeather.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { place.text = s }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        card.addView(softTime); card.addView(softDate); card.addView(place); card.addView(softPrayer)
        col.addView(card, MATCH, WRAP)

        val body = LinearLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeRows = rows
        val scroller = ScrollView(this).apply { addView(rows); isVerticalScrollBarEnabled = true }
        homeScroll = scroller
        body.addView(scroller, LinearLayout.LayoutParams(0, MATCH, 1f))
        renderHome()
        val search = label("⌕  |  Google", 26f, ink, Typeface.MONOSPACE).apply {
            gravity = Gravity.CENTER; rotation = 90f; maxLines = 1
        }
        val rail = android.widget.FrameLayout(this).apply {
            background = softSurface(dp(32).toFloat(), d)
            addView(search, android.widget.FrameLayout.LayoutParams(dp(280), dp(56), Gravity.CENTER))
            clipChildren = false
            setOnClickListener { safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))) }
        }
        search.setOnClickListener { rail.performClick() }
        body.addView(rail, LinearLayout.LayoutParams(dp(64), MATCH).apply { marginStart = dp(10) })
        col.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(12) })

        val bar = LinearLayout(this)
        listOf<Pair<String, () -> Unit>>("التطبيقات" to { showDrawer() },
            "التلفاز" to { safeStart(Intent(this, TvActivity::class.java)) },
            "الإعدادات" to { auth("الإعدادات") { showSettings() } }).forEach { (name, run) ->
            val b = label(name, 14f, ink).apply {
                gravity = Gravity.CENTER; background = softSurface(dp(24).toFloat(), d)
                setPadding(0, dp(12), 0, dp(12)); tilt3d(); setOnClickListener { run() }
            }
            bar.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(4), dp(8), dp(4), 0) })
        }
        col.addView(bar, MATCH, WRAP)
        updateClock()
    }

    private var homeRows: LinearLayout? = null
    private var homeScroll: ScrollView? = null
    private var softPrayer: TextView? = null
    private val soft get() = Store.bool("soft", true)

    // ───────────────────────── home list ─────────────────────────
    private fun homeList(): MutableList<String> {
        if (!Store.sp.contains("home")) {
            val defaults = listOf("com.google.android.dialer", "com.android.chrome", "com.google.android.youtube",
                "com.google.android.apps.photos", "com.whatsapp", "com.pinterest")
            return defaults.mapIndexed { n, def -> Store.str("soft_$n", def) }.distinct().toMutableList()
        }
        return Store.str("home").split("\n").filter { it.isNotEmpty() }.toMutableList()
    }

    private fun saveHome(l: List<String>) { Store.put("home", l.joinToString("\n")); renderHome() }

    private fun addHome(pkg: String) {
        val vis = Store.strSet("visible")
        if (vis.add(pkg)) applyVisible(vis)
        val l = homeList()
        if (pkg in l) toast("موجود على الشاشة") else { l.add(pkg); saveHome(l); toast("تمت الإضافة") }
    }

    private fun pickForHome() {
        val current = homeList()
        val vis = Store.strSet("visible")
        // hidden apps stay behind the password
        val show = { list: List<App> ->
            showGrid("➕ أضف إلى الشاشة الرئيسية", list.filter { it.pkg !in current }, true,
                { d, a -> d.dismiss(); addHome(a.pkg) }, { d, a -> d.dismiss(); addHome(a.pkg) })
        }
        if (all.any { it.pkg !in vis } && Store.str("pin").isNotEmpty()) auth("إضافة تطبيق") { show(all) } else show(all)
    }

    private fun homeMenu(a: App) {
        val l = homeList()
        val i = l.indexOf(a.pkg)
        fun move(to: Int) { l.removeAt(i); l.add(to.coerceIn(0, l.size), a.pkg); saveHome(l) }
        choose(a.label, listOf("⬆️  للأعلى", "⬇️  للأسفل", "➖  إزالة من الشاشة", "⚙️  خيارات التطبيق")) { w ->
            when (w) {
                0 -> move(i - 1)
                1 -> move(i + 1)
                2 -> { l.remove(a.pkg); saveHome(l) }
                else -> showAppMenu(a, -1) {}
            }
        }
    }

    private fun renderHome() {
        val rows = homeRows ?: return
        rows.removeAllViews()
        val d = resources.displayMetrics.density
        val t = Themes.cur
        val map = all.associateBy { it.pkg }
        fun row(icon: Drawable?, title: String, sun: Boolean) = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = softSurface(dp(34).toFloat(), d)
            setPadding(dp(8), dp(7), dp(12), dp(7))
            val img = ImageView(context).apply {
                background = softSurface(dp(30).toFloat(), d, t.inner)
                setPadding(dp(10), dp(10), dp(10), dp(10))
                if (icon != null) setImageDrawable(icon)
                else { setImageResource(R.drawable.ic_grid); imageTintList = ColorStateList.valueOf(t.ink) }
            }
            addView(img, dp(48), dp(48))
            addView(label(title, 15f, t.ink).apply { setPadding(dp(12), 0, 0, 0); maxLines = 1 },
                LinearLayout.LayoutParams(0, WRAP, 1f))
            if (sun) addView(View(context).apply { background = SunDrawable() }, dp(32), dp(32))
            tilt3d()
        }
        fun add(v: View) = rows.addView(v, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) })
        homeList().mapNotNull { map[it] }.forEach { a ->
            val r = row(styledIcon(this, a.pkg, a.icon, accent), a.label, true)
            r.setOnClickListener { launch(a) }
            r.setOnLongClickListener { homeMenu(a); true }
            add(r)
        }
        add(row(null, "➕ إضافة تطبيق", false).apply { setOnClickListener { pickForHome() } })
    }

    private fun showThemes() {
        val names = Themes.all.map { it.name } + if (Themes.dark) "🌕  إيقاف الوضع الأسود" else "🌑  الوضع الداكن الأسود"
        choose("الثيمات", names) { w ->
            if (w < Themes.all.size) { Store.put("theme", w); Store.put("dark", false) }
            else Store.put("dark", !Themes.dark)
            Store.put("soft", true); recreate()
        }
    }

    // ألوان قوائم التطبيقات تتبع الشاشة الرئيسية
    private val listInk get() = if (soft) Themes.cur.ink else Color.WHITE
    private val listBg get() = if (soft) Themes.cur.bg else Color.rgb(4, 4, 6)
    private val listMain get() = if (soft) Themes.cur.main else accent
    private fun listCard(radius: Int): Drawable =
        if (soft) softSurface(dp(radius).toFloat(), resources.displayMetrics.density)
        else rimmed(accent, dp(radius).toFloat(), dp(2))

    private var torchOn = false
    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            cm.setTorchMode(id, !torchOn); torchOn = !torchOn
        } catch (_: Exception) { toast("المصباح غير متاح") }
    }

    private fun choose(title: String, names: List<String>, done: (Int) -> Unit) {
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle(title).setItems(names.toTypedArray()) { _, w -> done(w) }.show()
    }

    private fun editSlot(n: Int) = choose("تخصيص الزر ${n + 1}", listOf("📱  اختيار تطبيق", "🔦  المصباح", "📺  البث المباشر", "↩️  الوضع الأصلي")) { w ->
        fun save(v: String) { Store.put("dock_$n", v); recreate() }
        when (w) {
            0 -> {
                val apps = all.filter { it.pkg in Store.strSet("visible") }
                choose("اختر تطبيقاً", apps.map { it.label }) { save("app:${apps[it].pkg}") }
            }
            1 -> save("torch")
            2 -> save("tv")
            else -> save("")
        }
    }

    private fun dockSettings() = choose("الشريط السفلي", listOf("الزر 1", "الزر 2", "الزر الأوسط", "الزر 4", "الزر 5", "حجم الأزرار", "شكل الأزرار (دائري / مربع)")) { w ->
        when (w) {
            5 -> choose("الحجم", listOf("صغير", "متوسط", "كبير")) { Store.put("dock_size", it); recreate() }
            6 -> { Store.put("dock_square", !Store.bool("dock_square", false)); recreate() }
            else -> editSlot(w)
        }
    }

    private fun safeStart(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { toast("التطبيق غير متاح") }
    }

    private fun updateClock() {
        val now = Date()
        tvTime.text = SimpleDateFormat(if (DateFormat.is24HourFormat(this)) "HH:mm" else "hh:mm", Locale.US).format(now)
        tvDate.text = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(now)
        softTime?.text = tvTime.text
        softDate?.text = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(now)
        tvHijri.text = try {
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ar")).withChronology(HijrahChronology.INSTANCE).format(LocalDate.now()) + " هـ"
        } catch (_: Exception) { "" }
        updatePrayerLine()
    }

    private fun updatePrayerLine() {
        val np = Net.nextPrayer()
        if (np == null) { tvPrayer.text = "فعّل الموقع والإنترنت لعرض مواعيد الصلاة"; softPrayer?.text = tvPrayer.text; return }
        val mins = ((np.second - System.currentTimeMillis()) / 60000).toInt().coerceAtLeast(0)
        val t = SimpleDateFormat("HH:mm", Locale.US).format(Date(np.second))
        tvPrayer.text = "${np.first} · $t · بعد ${mins / 60}س ${mins % 60}د"
        softPrayer?.text = "🕌 ${tvPrayer.text}"
    }

    private fun updateDots() {
        dots.removeAllViews()
        val n = pagesAdapter.itemCount
        if (n < 2) return
        for (i in 0 until n) {
            val sel = i == pager.currentItem
            val v = View(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(4).toFloat(); setColor(if (sel) accent else Color.argb(90, 255, 255, 255))
                }
            }
            dots.addView(v, LinearLayout.LayoutParams(dp(if (sel) 18 else 6), dp(6)).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
    }

    // ───────────────────────── pages & apps ─────────────────────────
    inner class PagesAdapter : RecyclerView.Adapter<PageVH>() {
        var pages: List<List<App>> = emptyList()
        override fun getItemCount() = pages.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): PageVH {
            val f = FrameLayout(p.context)
            f.layoutParams = ViewGroup.LayoutParams(MATCH, MATCH)
            val rv = RecyclerView(p.context).apply {
                layoutManager = GridLayoutManager(p.context, Store.int("ic_cols", 4))
                overScrollMode = View.OVER_SCROLL_NEVER; clipToPadding = false; setPadding(0, dp(10), 0, dp(10))
            }
            val hint = TextView(p.context).apply {
                text = "شاشة فارغة\nاضغط مطولاً على أي تطبيق في القائمة\nواختر «إضافة إلى الشاشة الرئيسية»"
                gravity = Gravity.CENTER; setTextColor(Color.argb(130, 255, 255, 255)); textSize = 13f; visibility = View.GONE
            }
            f.addView(rv, MATCH, MATCH); f.addView(hint, MATCH, MATCH)
            return PageVH(f, rv, hint)
        }
        override fun onBindViewHolder(vh: PageVH, i: Int) {
            vh.rv.adapter = AppAdapter(pages[i], i, { launch(it) })
            vh.hint.visibility = if (pages[i].isEmpty()) View.VISIBLE else View.GONE
        }
    }

    inner class AppAdapter(
        val items: List<App>, val page: Int, val onTap: (App) -> Unit,
        val onLong: (App) -> Unit = { showAppMenu(it, page) {} }
    ) : RecyclerView.Adapter<AppVH>() {
        private val locked = Store.strSet("locked")
        override fun getItemCount() = items.size
        @SuppressLint("ClickableViewAccessibility")
        override fun onCreateViewHolder(p: ViewGroup, t: Int): AppVH {
            val ctx = p.context
            val img = ImageView(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)) }
            val tv = TextView(ctx).apply {
                setTextColor(listInk); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); maxLines = 1
                ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER
                if (!soft) setShadowLayer(4f, 0f, 1f, Color.BLACK); setPadding(0, dp(4), 0, 0)
            }
            val v = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
                addView(img); addView(tv, MATCH, WRAP)
            }
            v.tilt3d()
            img.elevation = dp(6).toFloat()
            return AppVH(v, img, tv)
        }
        override fun onBindViewHolder(vh: AppVH, i: Int) {
            val a = items[i]
            vh.img.setImageDrawable(styledIcon(this@MainActivity, a.pkg, a.icon, accent))
            val side = dp(listOf(46, 54, 62)[Store.int("ic_size", 1)])
            vh.img.layoutParams = LinearLayout.LayoutParams(side, side)
            vh.tv.visibility = if (Store.bool("ic_names", true)) View.VISIBLE else View.GONE
            vh.tv.text = (if (a.pkg in locked) "🔒 " else "") + a.label
            vh.itemView.setOnClickListener { onTap(a) }
            vh.itemView.setOnLongClickListener { onLong(a); true }
            vh.itemView.alpha = 0f; vh.itemView.translationY = dp(18).toFloat()
            vh.itemView.animate().alpha(1f).translationY(0f).setStartDelay(minOf(i, 12) * 25L).setDuration(260).start()
        }
    }

    private fun refreshPages() {
        val vis = Store.strSet("visible")
        val map = all.associateBy { it.pkg }
        pagesAdapter.pages = Store.pages().map { p -> p.filter { it in vis }.mapNotNull { map[it] } }
        pagesAdapter.notifyDataSetChanged()
        updateDots()
        renderHome()
    }

    private fun applyVisible(chosen: Set<String>) {
        Store.putSet("visible", chosen)
        val p = Store.pages()
        p.forEach { it.retainAll(chosen) }
        val placed = p.flatten().toSet()
        for (a in all) {
            if (a.pkg in chosen && a.pkg !in placed) {
                val tgt = p.firstOrNull { it.size < 20 } ?: mutableListOf<String>().also { p.add(it) }
                tgt.add(a.pkg)
            }
        }
        while (p.size > 1 && p.last().isEmpty()) p.removeAt(p.size - 1)
        Store.putPages(p)
    }

    private fun addToPage(pkg: String, idx: Int) {
        val p = Store.pages(); p.forEach { it.remove(pkg) }
        p[idx.coerceIn(0, p.size - 1)].add(pkg); Store.putPages(p)
    }

    private fun removeFromPages(pkg: String) { val p = Store.pages(); p.forEach { it.remove(pkg) }; Store.putPages(p) }

    private fun launch(a: App) {
        val go: () -> Unit = { try { startActivity(a.intent) } catch (_: Exception) { toast("تعذر فتح التطبيق") } }
        if (a.pkg in Store.strSet("locked")) auth("فتح ${a.label}") { go() } else go()
    }

    private fun showAppMenu(a: App, page: Int, after: () -> Unit) {
        val locked = a.pkg in Store.strSet("locked")
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (soft) opts.add("➕  إضافة إلى الشاشة الرئيسية" to { addHome(a.pkg) })
        else if (page >= 0) opts.add("➖  إزالة من الشاشة" to { removeFromPages(a.pkg) })
        else opts.add("➕  إضافة إلى الشاشة الرئيسية" to { addToPage(a.pkg, pager.currentItem) })
        opts.add("🙈  إخفاء التطبيق" to {
            val s = Store.strSet("visible"); s.remove(a.pkg); Store.putSet("visible", s); removeFromPages(a.pkg)
            val home = homeList(); home.remove(a.pkg); saveHome(home)
        })
        opts.add((if (locked) "🔓  إلغاء قفل التطبيق" else "🔒  قفل التطبيق") to {
            val toggle = {
                val s = Store.strSet("locked"); if (locked) s.remove(a.pkg) else s.add(a.pkg); Store.putSet("locked", s)
            }
            if (!locked && Store.str("pin").isEmpty()) setPin { toggle(); refreshPages() } else toggle()
        })
        opts.add("ℹ️  معلومات التطبيق" to {
            safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
        })
        opts.add("🗑️  إلغاء التثبيت" to { safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))) })
        opts.add("🖼️  تغيير الأيقونة" to { iconFor = a.pkg; Store.put("icon_target", a.pkg); pickIcon.launch("image/*") })
        if (customIconFile(this, a.pkg).exists()) opts.add("↩️  استعادة الأيقونة الأصلية" to { customIconFile(this, a.pkg).delete(); recreate() })
        opts.add("🗂️  نقل إلى قسم" to {
            AlertDialog.Builder(this, R.style.DarkDialog).setTitle("اختر القسم")
                .setItems(CATS.map { "${it.emoji}  ${it.title}" }.toTypedArray()) { _, w -> Store.put("cat_${a.pkg}", CATS[w].title) }.show()
        })
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle(a.label)
            .setItems(opts.map { it.first }.toTypedArray()) { _, w -> opts[w].second(); refreshPages(); after() }.show()
    }

    // ───────────────────────── drawer / grids / pickers ─────────────────────────
    private fun showDrawer() {
        val vis = Store.strSet("visible")
        val apps = all.filter { it.pkg in vis }
        val groups = apps.groupBy { a ->
            val sys = try { packageManager.getApplicationInfo(a.pkg, 0).category } catch (_: Exception) { -1 }
            categoryOf(a.pkg, a.label, sys)
        }
        val dlg = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(44), dp(14), dp(20))
        }
        val folders = mutableListOf(Triple("جميع التطبيقات", "✨", apps))
        CATS.forEach { c -> groups[c.title]?.let { folders.add(Triple(c.title, c.emoji, it)) } }
        folders.chunked(2).forEach { pair ->
            val row = LinearLayout(this)
            pair.forEach { (title, emoji, list) ->
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = listCard(24)
                    setPadding(dp(8), dp(14), dp(8), dp(20))
                }
                val icons = LinearLayout(this).apply { gravity = Gravity.CENTER }
                list.take(3).forEach { a ->
                    icons.addView(ImageView(this).apply { setImageDrawable(styledIcon(this@MainActivity, a.pkg, a.icon, accent)) },
                        LinearLayout.LayoutParams(dp(36), dp(36)).apply { setMargins(dp(3), 0, dp(3), 0) })
                }
                box.addView(icons)
                box.addView(label("$emoji $title", 14f, listInk).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
                box.addView(label("${list.size} تطبيق", 11f, listInk).apply { gravity = Gravity.CENTER })
                box.tilt3d()
                box.setOnClickListener {
                    dlg.dismiss()
                    showGrid(title, list, true, { d, a -> d.dismiss(); launch(a) }, { d, a -> showAppMenu(a, -1) { d.dismiss() } })
                }
                row.addView(box, LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(6), 0, dp(6), 0) })
            col.addView(row, MATCH, WRAP)
        }
        dlg.setContentView(ScrollView(this).apply { setBackgroundColor(listBg); addView(col) })
        dlg.window?.setLayout(MATCH, MATCH)
        dlg.show()
    }

    private fun showGrid(title: String, list: List<App>, searchable: Boolean, onTap: (Dialog, App) -> Unit, onLong: (Dialog, App) -> Unit) {
        val dlg = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(listBg); setPadding(dp(14), dp(44), dp(14), dp(14))
        }
        col.addView(label(title, 20f, listInk, Typeface.DEFAULT_BOLD).apply { setPadding(dp(6), 0, 0, dp(10)) })
        val rv = RecyclerView(this).apply { layoutManager = GridLayoutManager(context, Store.int("ic_cols", 4)) }
        fun bind(l: List<App>) { rv.adapter = AppAdapter(l, -1, { onTap(dlg, it) }, { onLong(dlg, it) }) }
        if (searchable) {
            val et = EditText(this).apply {
                hint = "🔍 ابحث عن تطبيق…"; setHintTextColor(Color.GRAY); setTextColor(listInk); isSingleLine = true
                background = listCard(22); setPadding(dp(16), dp(10), dp(16), dp(10))
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        val q = s.toString().trim().lowercase()
                        bind(if (q.isEmpty()) list else list.filter { it.label.lowercase().contains(q) })
                    }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            }
            col.addView(et, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
        bind(list)
        col.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        dlg.setContentView(col)
        dlg.window?.setLayout(MATCH, MATCH)
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dlg.show()
    }

    private fun pickApps(title: String, preset: Set<String>, cancelable: Boolean, onDone: (Set<String>) -> Unit) {
        val sel = preset.toMutableSet()
        val dlg = Dialog(this, android.R.style.Theme_Black_NoTitleBar)
        dlg.setCancelable(cancelable)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(listBg); setPadding(dp(14), dp(40), dp(14), dp(12))
        }
        col.addView(label(title, 20f, listInk, Typeface.DEFAULT_BOLD))
        col.addView(label("المحدَّد يظهر في اللانشر والباقي يُخفى (يمكنك تغييره لاحقاً)", 12f, listInk).apply { setPadding(0, dp(4), 0, dp(8)) })
        val rv = RecyclerView(this).apply { layoutManager = LinearLayoutManager(context) }
        val ad = object : RecyclerView.Adapter<PickRow>() {
            override fun getItemCount() = all.size
            override fun onCreateViewHolder(p: ViewGroup, t: Int): PickRow {
                val img = ImageView(p.context)
                val tv = TextView(p.context).apply { setTextColor(listInk); textSize = 16f; setPadding(dp(12), 0, dp(12), 0) }
                val cb = CheckBox(p.context).apply {
                    buttonTintList = ColorStateList.valueOf(listMain); isClickable = false; isFocusable = false
                }
                val v = LinearLayout(p.context).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(8))
                    layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
                }
                v.addView(img, dp(42), dp(42)); v.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f)); v.addView(cb)
                return PickRow(v, img, tv, cb)
            }
            override fun onBindViewHolder(r: PickRow, i: Int) {
                val a = all[i]
                r.img.setImageDrawable(a.icon); r.tv.text = a.label; r.cb.isChecked = a.pkg in sel
                r.itemView.setOnClickListener { if (!sel.add(a.pkg)) sel.remove(a.pkg); r.cb.isChecked = a.pkg in sel }
            }
        }
        rv.adapter = ad
        val bar = LinearLayout(this)
        fun chip(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
        bar.addView(chip("تحديد الكل") { sel.addAll(all.map { it.pkg }); ad.notifyDataSetChanged() })
        bar.addView(chip("إلغاء الكل") { sel.clear(); ad.notifyDataSetChanged() })
        col.addView(bar)
        col.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        col.addView(Button(this).apply {
            text = "تم ✓"; setTextColor(Color.BLACK); background = glass(24, listMain, listMain)
            setOnClickListener { dlg.dismiss(); onDone(sel) }
        }, MATCH, dp(52))
        dlg.setContentView(col)
        dlg.window?.setLayout(MATCH, MATCH)
        dlg.show()
    }

    private fun showSetup() {
        pickApps("مرحباً بك في Noir ✨\nاختر التطبيقات التي تريد إظهارها", emptySet(), false) { chosen ->
            applyVisible(chosen); Store.put("setup_done", true); refreshPages()
            toast("تم! التطبيقات الأخرى مخفية — يمكنك إظهارها من الإعدادات")
        }
    }

    // ───────────────────────── security ─────────────────────────
    private fun auth(title: String, ok: () -> Unit) {
        if (Store.str("pin").isEmpty()) { ok(); return }
        val strong = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (Store.bool("bio", false) && BiometricManager.from(this).canAuthenticate(strong) == BiometricManager.BIOMETRIC_SUCCESS) {
            val info = BiometricPrompt.PromptInfo.Builder().setTitle(title)
                .setNegativeButtonText("كلمة السر").setAllowedAuthenticators(strong).build()
            BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { ok() }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) askPin(title, ok)
                }
            }).authenticate(info)
        } else askPin(title, ok)
    }

    private fun pwField(hintText: String) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        hint = hintText; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
    }

    private fun askPin(title: String, ok: () -> Unit) {
        val et = pwField("كلمة السر")
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle(title).setView(et)
            .setPositiveButton("فتح") { _, _ ->
                if (Store.hash(et.text.toString()) == Store.str("pin")) ok() else toast("كلمة السر غير صحيحة")
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun setPin(done: () -> Unit) {
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), 0) }
        val a = pwField("كلمة السر الجديدة (4 أحرف فأكثر)"); val b = pwField("أعد كتابتها")
        c.addView(a); c.addView(b)
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("تعيين كلمة السر").setView(c)
            .setPositiveButton("حفظ") { _, _ ->
                val x = a.text.toString()
                if (x.length < 4) toast("قصيرة جداً") else if (x != b.text.toString()) toast("غير متطابقتين")
                else { Store.put("pin", Store.hash(x)); toast("تم حفظ كلمة السر"); done() }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun showSecurity() {
        val bioOn = Store.bool("bio", false)
        val items = arrayOf(
            "🔑  تعيين / تغيير كلمة السر",
            if (bioOn) "🖐️  البصمة: مفعّلة (اضغط للإيقاف)" else "🖐️  البصمة: متوقفة (اضغط للتفعيل)",
            "❌  إزالة كلمة السر والقفل"
        )
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("الأمان").setItems(items) { _, w ->
            when (w) {
                0 -> setPin {}
                1 -> {
                    if (Store.str("pin").isEmpty()) { toast("عيّن كلمة سر أولاً (تُستخدم كبديل للبصمة)"); setPin {} }
                    else if (bioOn) Store.put("bio", false)
                    else if (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
                        Store.put("bio", true); toast("تم تفعيل البصمة")
                    } else toast("لا توجد بصمة مسجّلة في الجهاز")
                }
                2 -> auth("تأكيد الإزالة") { Store.put("pin", ""); Store.put("bio", false); Store.putSet("locked", emptySet()); refreshPages(); toast("تمت الإزالة") }
            }
        }.show()
    }

    private fun lockPicker() {
        if (Store.str("pin").isEmpty()) { toast("عيّن كلمة سر أولاً"); setPin { lockPicker() }; return }
        pickApps("اختر التطبيقات المراد قفلها 🔒", Store.strSet("locked"), true) { Store.putSet("locked", it); refreshPages() }
    }

    private fun showHidden() = auth("التطبيقات المخفية") {
        val vis = Store.strSet("visible")
        showGrid("🙈 التطبيقات المخفية", all.filter { it.pkg !in vis }, true,
            { _, a -> try { startActivity(a.intent) } catch (_: Exception) { toast("تعذر الفتح") } },
            { d, a ->
                AlertDialog.Builder(this, R.style.DarkDialog).setTitle(a.label)
                    .setItems(arrayOf("👁️  إظهار في الشاشة الرئيسية")) { _, _ ->
                        val s = Store.strSet("visible"); s.add(a.pkg); applyVisible(s); refreshPages(); d.dismiss()
                    }.show()
            })
    }

    // ───────────────────────── settings ─────────────────────────
    private fun showSettings() {
        val items = arrayOf(
            "📱  التطبيقات الظاهرة", "🙈  التطبيقات المخفية", "🔒  قفل التطبيقات", "🔑  كلمة السر والبصمة",
            "🖼️  تغيير الخلفية", "🎨  لون التمييز", "➕  إضافة شاشة", "🗑️  حذف الشاشة الحالية",
            "💬  الشريط العائم (تكبير النص + منبه)", " الأذان والصلاة", "⏰  السماح بالمنبهات الدقيقة",
            "🏠  تعيين لانشر افتراضي", "ℹ️  عن التطبيق والمطوّر",
            "🎛️  تخصيص الشريط السفلي", "🔄  تأثير تقليب الصفحات", "🧊  قوة تأثير 3D", "💠  شكل الأيقونات", "🎨  نمط الواجهة (ناعم ملوّن / رخامي)", "🌈  الثيمات والوضع الأسود"
        )
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("الإعدادات").setItems(items) { _, w ->
            when (w) {
                0 -> pickApps("التطبيقات الظاهرة", Store.strSet("visible"), true) { applyVisible(it); refreshPages() }
                1 -> showHidden()
                2 -> lockPicker()
                3 -> showSecurity()
                4 -> showWallpaper()
                5 -> showAccent()
                6 -> { val p = Store.pages(); p.add(mutableListOf()); Store.putPages(p); refreshPages(); pager.setCurrentItem(p.size - 1, true) }
                7 -> {
                    val p = Store.pages()
                    if (p.size < 2) toast("لا يمكن حذف الشاشة الوحيدة") else {
                        p.removeAt(pager.currentItem.coerceIn(0, p.size - 1)); Store.putPages(p); refreshPages()
                    }
                }
                8 -> showFloatDialog()
                9 -> showAdhan()
                10 -> if (Build.VERSION.SDK_INT >= 31) safeStart(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) else toast("مفعّلة تلقائياً")
                11 -> safeStart(Intent(Settings.ACTION_HOME_SETTINGS))
                12 -> showAbout()
                13 -> dockSettings()
                16 -> iconSettings()
                17 -> { Store.put("soft", !Store.bool("soft", true)); recreate() }
                18 -> showThemes()
                14 -> choose("تأثير التقليب", listOf("مكعب", "عمق", "قلب البطاقة")) { Store.put("fx", it) }
                15 -> choose("قوة 3D", listOf("إيقاف الميلان", "متوازن", "قوي")) { Store.put("d3", it); recreate() }
            }
        }.show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("Noir Launcher  v1.1")
            .setMessage("لانشر عصري بتصميم أسود أنيق.\n\n👨‍💻 المطوّر: خضر أبو صالحه (Khader Abo Salha)\n✉️ mankhader@gmail.com")
            .setPositiveButton("حسناً", null).show()
    }

    private fun showAccent() {
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("لون التمييز")
            .setItems(accents.map { it.first }.toTypedArray()) { _, w ->
                Store.put("accent", Color.parseColor(accents[w].second)); recreate()
            }.show()
    }

    private fun showWallpaper() {
        val order = listOf(0, 20, 35, 50, 65)
        val cur = Store.int("scrim", 35)
        val names = gradients.map { "🌑  ${it.first}" } + listOf("📷  صورة من المعرض", "🌓  شدة التعتيم: $cur%")
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("الخلفية").setItems(names.toTypedArray()) { _, w ->
            when {
                w < gradients.size -> { Store.put("bg", "g$w"); applyBackground() }
                w == gradients.size -> pickImg.launch("image/*")
                else -> { val n = order[(order.indexOf(cur) + 1) % order.size]; Store.put("scrim", n); scrim.alpha = n / 100f; toast("التعتيم $n%") }
            }
        }.show()
    }

    private fun applyBackground() {
        val t = Store.str("bg", "g0")
        val f = File(filesDir, "wall.jpg")
        if (t == "img" && f.exists()) {
            val bm = BitmapFactory.decodeFile(f.path)
            if (bm != null) { bgImg.setImageBitmap(bm); bgImg.visibility = View.VISIBLE; bgGrad.setBackgroundColor(Color.BLACK); return }
        }
        bgImg.visibility = View.GONE
        val idx = (t.removePrefix("g").toIntOrNull() ?: 0).coerceIn(0, gradients.size - 1)
        bgGrad.background = if (idx == 0) MarbleDrawable(accent, resources.displayMetrics.density) else GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, gradients[idx].second.map { Color.parseColor(it) }.toIntArray())
    }

    private fun saveWallpaper(uri: Uri) {
        try {
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1
            while (o.outHeight / s > 2000 || o.outWidth / s > 2000) s *= 2
            val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return
            File(filesDir, "wall.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            Store.put("bg", "img"); applyBackground()
        } catch (_: Exception) { toast("تعذر تحميل الصورة") }
    }

    // ───────────────────────── floating bar ─────────────────────────
    private fun startFloat() {
        if (!Settings.canDrawOverlays(this)) {
            toast("امنح إذن «الظهور فوق التطبيقات» ثم أعد الحفظ")
            safeStart(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return
        }
        ContextCompat.startForegroundService(this, Intent(this, FloatingService::class.java))
        Store.put("fl_on", true)
    }

    private fun showFloatDialog() {
        val sv = ScrollView(this)
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(4)) }
        sv.addView(c)
        val et = EditText(this).apply {
            setText(Store.str("fl_text", "")); hint = "النص الذي سيظهر مكبّراً"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
        }
        c.addView(et)
        val sizeLbl = label("حجم الخط: ${Store.int("fl_size", 28)}", 13f, Color.LTGRAY)
        val sb = SeekBar(this).apply {
            max = 50; progress = Store.int("fl_size", 28) - 14
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { sizeLbl.text = "حجم الخط: ${p + 14}" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        c.addView(sizeLbl); c.addView(sb)
        var color = Store.int("fl_color", Color.WHITE)
        val cols = intArrayOf(Color.WHITE, Color.parseColor("#F5C542"), Color.parseColor("#2EE6D6"), Color.parseColor("#FF4D5E"), Color.parseColor("#5BE584"), Color.parseColor("#4DA3FF"))
        val row = LinearLayout(this).apply { setPadding(0, dp(10), 0, dp(10)) }
        val dotsV = cols.map { View(this) }
        fun paint() {
            dotsV.forEachIndexed { i, v ->
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(cols[i])
                    setStroke(dp(if (cols[i] == color) 3 else 1), if (cols[i] == color) Color.parseColor("#888888") else Color.DKGRAY)
                }
            }
        }
        dotsV.forEachIndexed { i, v ->
            v.setOnClickListener { color = cols[i]; paint() }
            row.addView(v, LinearLayout.LayoutParams(dp(34), dp(34)).apply { setMargins(dp(5), 0, dp(5), 0) })
        }
        paint()
        c.addView(label("لون النص", 13f, Color.LTGRAY)); c.addView(row)
        var time = Store.str("fl_time", "")
        val tb = Button(this)
        fun tbText() { tb.text = "⏰ وقت المنبه: " + if (time.isEmpty()) "غير محدد" else time }
        tbText()
        tb.setOnClickListener {
            TimePickerDialog(this, { _, hh, mm -> time = "%02d:%02d".format(hh, mm); tbText() }, 8, 0, true).show()
        }
        val cbAlarm = CheckBox(this).apply { text = "تفعيل المنبه الصوتي"; setTextColor(Color.WHITE); isChecked = Store.bool("fl_alarm_on", false) }
        val cbRep = CheckBox(this).apply { text = "تكرار يومياً"; setTextColor(Color.WHITE); isChecked = Store.bool("fl_repeat", true) }
        c.addView(tb); c.addView(cbAlarm); c.addView(cbRep)
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("الشريط العائم").setView(sv)
            .setPositiveButton("حفظ وتشغيل") { _, _ ->
                Store.put("fl_text", et.text.toString()); Store.put("fl_size", sb.progress + 14); Store.put("fl_color", color)
                Store.put("fl_time", time); Store.put("fl_alarm_on", cbAlarm.isChecked && time.isNotEmpty()); Store.put("fl_repeat", cbRep.isChecked)
                startFloat()
            }
            .setNeutralButton("إيقاف الشريط") { _, _ -> Store.put("fl_on", false); stopService(Intent(this, FloatingService::class.java)) }
            .setNegativeButton("إلغاء", null).show()
    }

    // ───────────────────────── prayer / adhan ─────────────────────────
    private fun showPrayerTimes() {
        val c = try { JSONObject(Store.str("pcache", "{}")).optJSONObject(LocalDate.now().toString()) } catch (_: Exception) { null }
        val msg = if (c == null) "لا توجد مواعيد بعد — فعّل الموقع والإنترنت ثم اضغط على الطقس للتحديث"
        else Net.PRAYERS.joinToString("\n") { "${it.second}      ${c.optString(it.first)}" }
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("مواعيد الصلاة اليوم").setMessage(msg).setPositiveButton("حسناً", null).show()
    }

    private fun showAdhan() {
        val checks = booleanArrayOf(Store.bool("adhan_on", true), Store.bool("flash_on", true))
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("الأذان والصلاة")
            .setMultiChoiceItems(arrayOf("تنبيه عند دخول وقت الصلاة", "وميض الفلاش عند الأذان"), checks) { _, i, v -> checks[i] = v }
            .setPositiveButton("حفظ") { _, _ ->
                Store.put("adhan_on", checks[0]); Store.put("flash_on", checks[1]); PrayerScheduler.schedule(this)
            }
            .setNeutralButton("طريقة الحساب") { _, _ -> showMethods() }
            .setNegativeButton("تجربة الفلاش") { _, _ -> Thread { blinkTorch(this, 3) }.start() }.show()
    }

    private fun showMethods() {
        val names = arrayOf("أم القرى (مكة)", "رابطة العالم الإسلامي", "الهيئة المصرية", "كراتشي", "أمريكا الشمالية", "الكويت", "قطر", "الأردن", "دبي", "تركيا (ديانت)", "المغرب", "تونس", "الجزائر")
        val ids = intArrayOf(4, 3, 5, 1, 2, 9, 10, 23, 16, 13, 21, 18, 19)
        val cur = ids.indexOf(Store.int("pmethod", 4)).coerceAtLeast(0)
        AlertDialog.Builder(this, R.style.DarkDialog).setTitle("طريقة حساب المواقيت")
            .setSingleChoiceItems(names, cur) { d, w ->
                Store.put("pmethod", ids[w]); Store.put("ptag", ""); d.dismiss(); refreshData(true)
            }.show()
    }

    // ───────────────────────── location / weather / occasions ─────────────────────────
    private fun requestPerms() {
        val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
        val need = p.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) permLauncher.launch(need.toTypedArray())
    }

    private fun showCached() {
        val city = Store.str("city"); val w = Store.str("weather")
        tvWeather.text = if (w.isEmpty()) "📍 جارٍ تحديد الموقع…" else (if (city.isNotEmpty()) "📍 $city · " else "📍 ") + w
        val o = Net.occasionLine()
        tvOcc.visibility = if (o.isEmpty()) View.GONE else View.VISIBLE
        tvOcc.text = o
        updatePrayerLine()
    }

    @SuppressLint("MissingPermission")
    private fun refreshData(force: Boolean) {
        showCached()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            tvWeather.text = "📍 اضغط هنا لتفعيل الموقع (الطقس والصلاة)"; return
        }
        if (!force && System.currentTimeMillis() - Store.sp.getLong("last", 0) < 20 * 60 * 1000) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var loc: Location? = null
        for (p in lm.getProviders(true)) {
            val l = lm.getLastKnownLocation(p)
            if (l != null && l.time > (loc?.time ?: 0L)) loc = l
        }
        val got = loc
        if (got != null) { onLocation(got); return }
        val prov = lm.getProviders(true).firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return
        @Suppress("DEPRECATION")
        lm.requestSingleUpdate(prov, object : LocationListener {
            override fun onLocationChanged(l: Location) { onLocation(l) }
            @Deprecated("old") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }, Looper.getMainLooper())
    }

    private fun onLocation(l: Location) {
        Store.put("lat", l.latitude.toString()); Store.put("lon", l.longitude.toString())
        Store.sp.edit().putLong("last", System.currentTimeMillis()).apply()
        Thread {
            var cc = ""; var city = ""
            try {
                val a = Geocoder(this, Locale("ar")).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()
                cc = a?.countryCode ?: ""
                city = a?.locality ?: a?.subAdminArea ?: a?.adminArea ?: ""
            } catch (_: Exception) {}
            if (cc.isEmpty()) cc = Locale.getDefault().country
            if (city.isNotEmpty()) Store.put("city", city)
            Net.fetchWeather(l.latitude, l.longitude)?.let { Store.put("weather", it) }
            Net.ensurePrayers()
            if (cc.isNotEmpty() && Store.str("holday") != LocalDate.now().toString()) {
                val hs = Net.fetchHolidays(cc)
                if (hs.isNotEmpty()) {
                    val arr = JSONArray()
                    hs.forEach { arr.put(JSONArray().put(it.first.toString()).put(it.second)) }
                    Store.put("hol", arr.toString()); Store.put("holday", LocalDate.now().toString())
                }
            }
            runOnUiThread { showCached(); PrayerScheduler.schedule(this) }
        }.start()
    }
}
