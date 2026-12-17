package com.khader.noirlauncher

import android.graphics.Color

/** ألوان الواجهة: سبعة ثيمات زاهية، والوضع الأسود يطبّق فوق أي منها. */
data class Palette(
    val name: String, val bg: Int, val face: Int, val inner: Int, val ink: Int,
    val main: Int, val deep: Int, val glow: Int
)

object Themes {
    private fun c(s: String) = Color.parseColor(s)
    private fun p(n: String, bg: String, face: String, inner: String, ink: String, main: String, deep: String, glow: String) =
        Palette(n, c(bg), c(face), c(inner), c(ink), c(main), c(deep), c(glow))

    val all = listOf(
        p("💜 بنفسجي", "#CFCBFF", "#D8D4FF", "#E7E4FF", "#1B1735", "#8A72D8", "#3F3578", "#F2C9E8"),
        p("🌸 وردي", "#FFC2DC", "#FFD1E5", "#FFE5F0", "#3D0A22", "#FF2E88", "#A80F55", "#FFD36E"),
        p("🌊 أزرق سماوي", "#B5E3FF", "#C9EBFF", "#E2F4FF", "#06263D", "#0094FF", "#00569A", "#8CFFF0"),
        p("🌿 أخضر", "#B8F5C9", "#CBF8D7", "#E3FCEA", "#06301A", "#00C16A", "#00703D", "#F4FF8A"),
        p("🍊 برتقالي", "#FFD3A8", "#FFDEBD", "#FFEEDB", "#3A1A00", "#FF7A00", "#A84600", "#FFE45C"),
        p("🍓 أحمر مرجاني", "#FFC0B8", "#FFCFC9", "#FFE4E0", "#3B0906", "#FF3B30", "#A3140C", "#FFB86B"),
        p("☀️ أصفر", "#FFEC8A", "#FFF1A8", "#FFF8D2", "#332800", "#F2B600", "#8A6500", "#FF9ECF")
    )

    val dark get() = Store.bool("dark", false)

    val cur: Palette get() {
        val t = all[Store.int("theme", 0).coerceIn(0, all.size - 1)]
        return if (!dark) t else t.copy(
            bg = Color.BLACK, face = c("#111114"), inner = c("#1C1C21"), ink = Color.WHITE,
            deep = c("#0B0B0D"), glow = t.deep
        )
    }
}
