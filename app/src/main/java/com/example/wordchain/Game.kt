package com.example.wordchain

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

class Player(val name: String) {
    var words = 0
    var mistakes = 0
    var out = false
}

object Game {
    val players = mutableListOf<Player>()
    var maxMistakes = 3
    var current = 0
    var lastWord: String? = null
    val used = HashSet<String>()
    val history = mutableListOf<String>()
    var finished = false
    var message = ""

    fun start(names: List<String>, limit: Int) {
        players.clear()
        names.forEach { players.add(Player(it)) }
        maxMistakes = limit
        current = 0
        lastWord = null
        used.clear()
        history.clear()
        finished = false
        message = ""
    }

    fun active(): Player = players[current]

    // Kiểm tra luật (chưa kiểm tra từ điển). Trả về lỗi, hoặc null nếu đạt.
    fun ruleError(raw: String): String? {
        val w = raw.trim().lowercase()
        if (!Regex("[a-z]{2,}").matches(w)) return "chỉ nhập chữ cái tiếng Anh, tối thiểu 2 chữ"
        if (used.contains(w)) return "\"$w\" đã được dùng"
        val last = lastWord
        if (last != null && w.first() != last.last()) return "phải bắt đầu bằng \"${last.last()}\""
        return null
    }

    fun accept(raw: String) {
        val w = raw.trim().lowercase()
        val p = active()
        p.words++
        used.add(w)
        lastWord = w
        history.add("${p.name}: $w")
        nextTurn()
    }

    fun reject(reason: String) {
        val p = active()
        p.mistakes++
        if (p.mistakes > maxMistakes) p.out = true
        val tag = if (p.out) " - bị loại" else ""
        history.add("${p.name} sai ($reason)$tag")
        nextTurn()
    }

    private fun nextTurn() {
        if (players.count { !it.out } <= 1) {
            finished = true
            return
        }
        do {
            current = (current + 1) % players.size
        } while (players[current].out)
    }
}

object WordCheck {
    @Volatile
    private var bundled: Set<String>? = null

    fun loadBundled(ctx: Context) {
        if (bundled != null) return
        synchronized(this) {
            if (bundled != null) return
            bundled = try {
                ctx.assets.open("words.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
                }
            } catch (e: Exception) {
                emptySet<String>()
            }
        }
    }

    // Trả về (đúng hay sai, lý do). Gọi trên luồng nền.
    fun check(ctx: Context, raw: String): Pair<Boolean, String> {
        val w = raw.trim().lowercase()
        loadBundled(ctx)
        if (bundled?.contains(w) == true) return Pair(true, "")

        val cache = ctx.getSharedPreferences("verified", Context.MODE_PRIVATE)
        if (cache.getStringSet("words", null)?.contains(w) == true) return Pair(true, "")

        val online: Boolean? = try {
            val conn = URL("https://api.dictionaryapi.dev/api/v2/entries/en/$w")
                .openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                when (conn.responseCode) {
                    200 -> true
                    404 -> false
                    else -> null
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }

        return when (online) {
            true -> {
                remember(ctx, w)
                Pair(true, "")
            }
            false -> Pair(false, "không có trong từ điển")
            null -> Pair(false, "không kiểm tra được (mất mạng hoặc lỗi) và từ chưa có trong danh sách")
        }
    }

    private fun remember(ctx: Context, w: String) {
        val p = ctx.getSharedPreferences("verified", Context.MODE_PRIVATE)
        val set = HashSet<String>(p.getStringSet("words", null) ?: emptySet())
        set.add(w)
        p.edit().putStringSet("words", set).apply()
    }
}
