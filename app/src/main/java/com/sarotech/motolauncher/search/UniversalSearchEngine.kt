package com.sarotech.motolauncher.search

import android.content.ClipboardManager
import android.content.Context
import android.util.Patterns
import com.sarotech.motolauncher.data.AppEntry
import com.sarotech.motolauncher.data.InstantSearchResult
import com.sarotech.motolauncher.data.LauncherSettings
import java.net.URLEncoder
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.pow

class UniversalSearchEngine(private val context: Context) {

    fun filterApps(apps: List<AppEntry>, query: String, labelProvider: (AppEntry) -> String): List<AppEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return apps
        return apps.mapNotNull { entry ->
            val label = labelProvider(entry).lowercase(Locale.ROOT)
            val pkg = entry.packageName.lowercase(Locale.ROOT)
            val score = when {
                label == q -> 100
                label.startsWith(q) -> 90
                label.contains(q) -> 75
                pkg.contains(q) -> 60
                isSubsequence(q, label) -> 45
                else -> 0
            }
            if (score > 0) entry to score else null
        }.sortedWith(compareByDescending<Pair<AppEntry, Int>> { it.second }.thenBy { labelProvider(it.first).lowercase(Locale.ROOT) })
            .map { it.first }
    }

    fun evaluateInstant(query: String, settings: LauncherSettings): InstantSearchResult? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return getClipboardChip()

        // Secret Hidden Vault trigger
        val secret = settings.secretSearchKeyword.trim().lowercase(Locale.ROOT)
        if (secret.isNotEmpty() && trimmed.lowercase(Locale.ROOT) == secret) {
            return InstantSearchResult("Open Hidden Vault", "Secret trigger matched", "VAULT", "")
        }

        // Web bangs (!g, !y, !d, !b, !m, !p)
        if (trimmed.startsWith("!") && trimmed.contains(" ")) {
            val bang = trimmed.substringBefore(" ").lowercase(Locale.ROOT)
            val term = trimmed.substringAfter(" ").trim()
            val enc = URLEncoder.encode(term, "UTF-8")
            val (name, url) = when (bang) {
                "!g" -> "Google" to "https://www.google.com/search?q=$enc"
                "!y" -> "YouTube" to "https://www.youtube.com/results?search_query=$enc"
                "!d" -> "DuckDuckGo" to "https://duckduckgo.com/?q=$enc"
                "!b" -> "Brave" to "https://search.brave.com/search?q=$enc"
                "!m" -> "Maps" to "https://www.google.com/maps/search/$enc"
                "!p" -> "Play Store" to "https://play.google.com/store/search?q=$enc&c=apps"
                else -> return null
            }
            return InstantSearchResult("Search $name", term, "URL", url)
        }

        // Unit conversion (e.g., "10 km to m", "100 c to f", "5 kg to lb")
        convertUnit(trimmed)?.let { return it }

        // Inline calculator
        if (trimmed.any { it in "+-*/%^" } && trimmed.any { it.isDigit() }) {
            try {
                val value = MathParser(trimmed).parse()
                val formatted = DecimalFormat("#.######").format(value)
                return InstantSearchResult("= $formatted", "Tap to copy result", "COPY", formatted)
            } catch (_: Exception) {
                // Not valid arithmetic
            }
        }

        // Fallback web search URL suggestion
        val enc = URLEncoder.encode(trimmed, "UTF-8")
        val engineUrl = when (settings.searchEngine) {
            "DUCKDUCKGO" -> "https://duckduckgo.com/?q=$enc"
            "BRAVE" -> "https://search.brave.com/search?q=$enc"
            "YOUTUBE" -> "https://www.youtube.com/results?search_query=$enc"
            else -> "https://www.google.com/search?q=$enc"
        }
        return InstantSearchResult("Search web for \"$trimmed\"", settings.searchEngine.lowercase().replaceFirstChar { it.uppercase() }, "URL", engineUrl)
    }

    private fun getClipboardChip(): InstantSearchResult? {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
            if (clip.isEmpty() || clip.length > 120) return null
            when {
                Patterns.WEB_URL.matcher(clip).matches() -> {
                    val url = if (clip.startsWith("http")) clip else "https://$clip"
                    InstantSearchResult("Open copied link", clip.take(40), "URL", url)
                }
                clip.matches(Regex("^\\+?[0-9 ]{7,15}$")) -> {
                    InstantSearchResult("Call copied number", clip, "DIAL", clip.replace(" ", ""))
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun convertUnit(input: String): InstantSearchResult? {
        val m = Regex("^([0-9]+(?:\\.[0-9]+)?)\\s*(km|m|cm|mm|mi|ft|in|kg|g|lb|c|f|l|ml)\\s+(?:to|in)\\s+(km|m|cm|mm|mi|ft|in|kg|g|lb|c|f|l|ml)$", RegexOption.IGNORE_CASE)
            .find(input) ?: return null
        val v = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = m.groupValues[2].lowercase(Locale.ROOT)
        val to = m.groupValues[3].lowercase(Locale.ROOT)

        val result = when ("$from->$to") {
            "km->m" -> v * 1000
            "m->km" -> v / 1000
            "m->cm" -> v * 100
            "cm->m" -> v / 100
            "cm->mm" -> v * 10
            "mm->cm" -> v / 10
            "km->mi" -> v * 0.621371
            "mi->km" -> v * 1.60934
            "m->ft" -> v * 3.28084
            "ft->m" -> v * 0.3048
            "cm->in" -> v / 2.54
            "in->cm" -> v * 2.54
            "kg->g" -> v * 1000
            "g->kg" -> v / 1000
            "kg->lb" -> v * 2.20462
            "lb->kg" -> v * 0.453592
            "c->f" -> (v * 9 / 5) + 32
            "f->c" -> (v - 32) * 5 / 9
            "l->ml" -> v * 1000
            "ml->l" -> v / 1000
            else -> return null
        }
        val formatted = "${DecimalFormat("#.####").format(result)} $to"
        return InstantSearchResult(formatted, "$v $from converted • Tap to copy", "COPY", formatted)
    }

    private fun isSubsequence(sub: String, target: String): Boolean {
        var i = 0
        var j = 0
        while (i < sub.length && j < target.length) {
            if (sub[i] == target[j]) i++
            j++
        }
        return i == sub.length
    }

    private class MathParser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) throw IllegalArgumentException("Unexpected char")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> x / parseFactor()
                    eat('%'.code) -> x % parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return +parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                if (!eat(')'.code)) throw IllegalArgumentException("Missing )")
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected token")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
