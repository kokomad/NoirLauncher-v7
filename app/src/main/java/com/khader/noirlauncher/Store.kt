package com.khader.noirlauncher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.security.MessageDigest

object Store {
    lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("noir", Context.MODE_PRIVATE)
    }

    fun str(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun int(k: String, d: Int): Int = sp.getInt(k, d)
    fun bool(k: String, d: Boolean): Boolean = sp.getBoolean(k, d)
    fun put(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    fun strSet(k: String): MutableSet<String> = HashSet(sp.getStringSet(k, emptySet()) ?: emptySet())
    fun putSet(k: String, s: Set<String>) = sp.edit().putStringSet(k, HashSet(s)).apply()

    fun pages(): MutableList<MutableList<String>> {
        val out = mutableListOf<MutableList<String>>()
        try {
            val a = JSONArray(str("pages", "[]"))
            for (i in 0 until a.length()) {
                val p = a.getJSONArray(i)
                val l = mutableListOf<String>()
                for (j in 0 until p.length()) l.add(p.getString(j))
                out.add(l)
            }
        } catch (_: Exception) {}
        if (out.isEmpty()) out.add(mutableListOf())
        return out
    }

    fun putPages(p: List<List<String>>) {
        val a = JSONArray()
        p.forEach { a.put(JSONArray(it)) }
        put("pages", a.toString())
    }

    fun hash(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(("noir#$s").toByteArray()).joinToString("") { "%02x".format(it) }
}
