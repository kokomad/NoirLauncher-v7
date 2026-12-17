package com.khader.noirlauncher

/** Sorting rules: first keyword match wins, then Android's own category. */
class Cat(val title: String, val emoji: String, val keys: String)

val CATS = listOf(
    Cat("الذكاء الاصطناعي", "🤖", "chatgpt|openai|anthropic|claude|gemini|apps.bard|copilot|deepseek|perplexity|grok|mistral|poe.android"),
    Cat("التواصل الاجتماعي", "💬", "whatsapp|facebook|instagram|telegram|snapchat|twitter|tiktok|musically|messenger|discord|linkedin|reddit|signal|viber|threads|imo.android|pinterest"),
    Cat("إسلاميات", "🕌", "quran|prayer|athan|adhan|azan|muslim|islam|azkar|athkar|قرآن|القرآن|أذكار|صلاة"),
    Cat("المال والبنوك", "💳", "bank|wallet|paypal|cliq|zaincash|orangemoney|binance|fawateer|بنك|محفظة"),
    Cat("التسوق والتوصيل", "🛍️", "amazon|shein|temu|aliexpress|opensooq|noon|talabat|careem|shop|store.app|السوق"),
    Cat("الخرائط والسفر", "🧭", "maps|waze|uber|booking|airline|travel|petra"),
    Cat("الصور والكاميرا", "📸", "camera|gallery|photo|snapseed|lightroom|canva|capcut|picsart"),
    Cat("الوسائط", "🎬", "youtube|netflix|spotify|shahid|music|video|player|radio|vlc|anghami"),
    Cat("الألعاب", "🎮", "game|pubg|freefire|supercell|roblox|ludo"),
    Cat("العمل والدراسة", "📚", "docs|office|word|excel|drive|gmail|email|outlook|zoom|teams|classroom|calendar|notes|pdf|duolingo"),
    Cat("الأدوات", "🛠️", "settings|calculator|clock|file|flashlight|torch|compass|recorder|scanner|cleaner|vpn|chrome|browser|dialer|contacts|mms|messaging|vending|weather"),
    Cat("أخرى", "📦", "")
)

/** system = ApplicationInfo.category */
fun categoryOf(pkg: String, label: String, system: Int): String {
    Store.str("cat_$pkg").let { saved -> if (CATS.any { it.title == saved }) return saved }
    val text = "$pkg $label".lowercase()
    CATS.firstOrNull { it.keys.isNotEmpty() && Regex(it.keys).containsMatchIn(text) }?.let { return it.title }
    return when (system) {
        0 -> "الألعاب"
        1, 2 -> "الوسائط"
        3 -> "الصور والكاميرا"
        4 -> "التواصل الاجتماعي"
        6 -> "الخرائط والسفر"
        7 -> "العمل والدراسة"
        else -> "أخرى"
    }
}
