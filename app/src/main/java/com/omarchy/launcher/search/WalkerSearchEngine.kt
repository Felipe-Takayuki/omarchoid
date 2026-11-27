package com.omarchy.launcher.search

import com.omarchy.launcher.data.AppEntry
import com.omarchy.launcher.data.AppRepository
import com.omarchy.launcher.theme.OmarchyPalette
import java.math.BigDecimal
import java.math.RoundingMode

data class AppSearchMatch(
    val app: AppEntry,
    val score: Int,
    val matchedIndices: List<Int>
)

sealed interface WalkerCommand {
    data class SwitchTheme(val theme: OmarchyPalette) : WalkerCommand
    data class SetIconMode(val mode: String) : WalkerCommand
    data object ToggleWallpaper : WalkerCommand
    data object OpenSettings : WalkerCommand
    data object OpenThemePicker : WalkerCommand
    data class MathResult(val expression: String, val result: String) : WalkerCommand
}

object WalkerSearchEngine {

    fun filterApps(query: String, apps: List<AppEntry>): List<AppSearchMatch> {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return apps.map { AppSearchMatch(it, 0, emptyList()) }
        }
        return apps.mapNotNull { app ->
            fuzzyMatch(clean, app.label)?.let { (score, indices) ->
                AppSearchMatch(app, score, indices)
            }
        }.sortedWith(compareByDescending<AppSearchMatch> { it.score }
            .thenBy { it.app.label.lowercase() })
    }

    fun fuzzyMatch(query: String, target: String): Pair<Int, List<Int>>? {
        val q = AppRepository.normalizeForSort(query.trim())
        if (q.isEmpty()) return 0 to emptyList()
        val t = AppRepository.normalizeForSort(target)
        if (t.isEmpty()) return null

        // Exact or prefix match gets highest priority
        if (t == q) {
            return 10_000 to (0 until target.length).toList()
        }
        if (t.startsWith(q)) {
            return (5_000 - t.length) to (0 until q.length).toList()
        }

        // Substring match
        val subIdx = t.indexOf(q)
        if (subIdx >= 0) {
            val boundaryBonus = if (subIdx == 0 || !t[subIdx - 1].isLetterOrDigit()) 1_500 else 0
            return (2_500 + boundaryBonus - subIdx) to (subIdx until (subIdx + q.length).coerceAtMost(target.length)).toList()
        }

        // Subsequence fuzzy match
        val matched = ArrayList<Int>(q.length)
        var qi = 0
        var score = 0
        var lastMatch = -2
        for (ti in t.indices) {
            if (qi >= q.length) break
            if (t[ti] == q[qi]) {
                matched.add(ti)
                score += 100
                if (ti == lastMatch + 1) score += 120
                if (ti == 0 || !t[ti - 1].isLetterOrDigit()) score += 180
                lastMatch = ti
                qi++
            }
        }
        return if (qi == q.length) (score - t.length) to matched else null
    }

    fun evaluateCommands(
        rawQuery: String,
        themes: List<OmarchyPalette>
    ): List<WalkerCommand> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()

        val results = mutableListOf<WalkerCommand>()

        // Math expression with '=' prefix or pure arithmetic expression
        val mathCandidate = if (q.startsWith("=")) q.drop(1).trim() else q
        if (looksLikeMath(mathCandidate)) {
            evaluateMath(mathCandidate)?.let { value ->
                results.add(WalkerCommand.MathResult(mathCandidate, value))
            }
        }

        if (q.startsWith(":")) {
            val cmdBody = q.drop(1).trim()
            val parts = cmdBody.split(Regex("\\s+"), limit = 2)
            val verb = parts.getOrNull(0)?.lowercase().orEmpty()
            val arg = parts.getOrNull(1)?.trim().orEmpty()

            when {
                verb.isEmpty() || "theme".startsWith(verb) || verb == "t" -> {
                    results.add(WalkerCommand.OpenThemePicker)
                    val matchingThemes = if (arg.isEmpty()) {
                        themes.take(6)
                    } else {
                        themes.filter {
                            it.name.contains(arg, ignoreCase = true) ||
                                it.id.contains(arg, ignoreCase = true)
                        }.take(8)
                    }
                    matchingThemes.forEach { results.add(WalkerCommand.SwitchTheme(it)) }
                }
                "settings".startsWith(verb) || "config".startsWith(verb) -> {
                    results.add(WalkerCommand.OpenSettings)
                }
                "wallpaper".startsWith(verb) || "wall".startsWith(verb) -> {
                    results.add(WalkerCommand.ToggleWallpaper)
                }
                "icons".startsWith(verb) || "icon".startsWith(verb) -> {
                    listOf("TINTED", "ORIGINAL", "TERMINAL")
                        .filter { arg.isEmpty() || it.contains(arg, ignoreCase = true) }
                        .forEach { results.add(WalkerCommand.SetIconMode(it)) }
                }
            }
        }

        return results
    }

    private fun looksLikeMath(expr: String): Boolean {
        if (expr.length < 3) return false
        val hasOperator = expr.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '%' }
        val validChars = expr.all { it.isDigit() || it in "+-*/%(). " }
        return hasOperator && validChars
    }

    fun evaluateMath(expr: String): String? {
        return try {
            val parser = MathParser(expr)
            val value = parser.parseExpression()
            if (!parser.isAtEnd() || value.isNaN() || value.isInfinite()) return null
            val bd = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
            bd.toPlainString()
        } catch (_: Exception) {
            null
        }
    }

    private class MathParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean {
            skipWhitespace()
            return pos >= input.length
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                skipWhitespace()
                x = when {
                    match('+') -> x + parseTerm()
                    match('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                skipWhitespace()
                x = when {
                    match('*') -> x * parseFactor()
                    match('/') -> x / parseFactor()
                    match('%') -> x % parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            skipWhitespace()
            if (match('+')) return parseFactor()
            if (match('-')) return -parseFactor()
            if (match('(')) {
                val x = parseExpression()
                if (!match(')')) error("Missing )")
                return x
            }
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (start == pos) error("Unexpected char")
            return input.substring(start, pos).toDouble()
        }

        private fun match(c: Char): Boolean {
            skipWhitespace()
            if (pos < input.length && input[pos] == c) {
                pos++
                return true
            }
            return false
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
