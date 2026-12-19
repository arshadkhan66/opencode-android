package com.aicore.core.tool

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class CalculatorTool : AiTool {
    override val manifest = ToolManifest(
        id = "calculator",
        name = "Calculator",
        description = "Evaluates a simple arithmetic expression (+ - * / parentheses, decimals).",
        risk = ToolRisk.LOW,
        inputSchema = mapOf("expression" to "Arithmetic expression, e.g. (2+3)*4")
    )

    override suspend fun execute(arguments: Map<String, String>): ToolResult {
        val expr = arguments["expression"].orEmpty()
        return try {
            val value = SimpleMathEvaluator.evaluate(expr)
            ToolResult(manifest.id, true, value.toString())
        } catch (e: Exception) {
            ToolResult(manifest.id, false, "", "Invalid expression: ${e.message ?: "error"}")
        }
    }
}

class CurrentTimeTool : AiTool {
    override val manifest = ToolManifest(
        id = "current_time",
        name = "Current Time",
        description = "Returns the current device time in ISO-8601 format.",
        risk = ToolRisk.LOW
    )

    override suspend fun execute(arguments: Map<String, String>): ToolResult {
        val now = Instant.now().atZone(ZoneId.systemDefault())
        val text = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(now)
        return ToolResult(manifest.id, true, text)
    }
}

/** Small safe evaluator for basic arithmetic; no script engine. */
internal object SimpleMathEvaluator {
    fun evaluate(input: String): Double {
        val parser = Parser(input.replace(" ", ""))
        return parser.parse()
    }

    private class Parser(private val s: String) {
        private var i: Int = 0

        fun parse(): Double {
            require(s.isNotBlank()) { "empty expression" }
            val result = parseExpr()
            require(i == s.length) { "unexpected token at $i" }
            require(result.isFinite()) { "non-finite result" }
            return result
        }

        private fun peek(): Char? = s.getOrNull(i)
        private fun consume(): Char = s[i++]

        private fun parseExpr(): Double {
            var v = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = consume()
                val rhs = parseTerm()
                v = if (op == '+') v + rhs else v - rhs
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (peek() == '*' || peek() == '/') {
                val op = consume()
                val rhs = parseFactor()
                v = if (op == '*') v * rhs else {
                    require(rhs != 0.0) { "division by zero" }
                    v / rhs
                }
            }
            return v
        }

        private fun parseFactor(): Double {
            return when (val c = peek()) {
                '(' -> {
                    consume()
                    val v = parseExpr()
                    require(peek() == ')') { "missing )" }
                    consume()
                    v
                }
                '-' -> {
                    consume()
                    -parseFactor()
                }
                '+' -> {
                    consume()
                    parseFactor()
                }
                else -> {
                    require(c != null) { "unexpected end" }
                    parseNumber()
                }
            }
        }

        private fun parseNumber(): Double {
            val start = i
            while (peek()?.isDigit() == true || peek() == '.') {
                consume()
            }
            require(i > start) { "number expected at $start" }
            return s.substring(start, i).toDouble()
        }
    }
}
