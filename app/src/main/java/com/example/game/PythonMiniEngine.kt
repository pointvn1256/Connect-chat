package com.example.game

import com.example.model.PythonGameMode
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.ensureActive

data class PythonGameTemplate(
    val id: String,
    val title: String,
    val description: String,
    val mode: PythonGameMode,
    val code: String
)

sealed interface PyDrawCmd {
    data class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val colorHex: String) : PyDrawCmd
    data class Circle(val x: Float, val y: Float, val r: Float, val colorHex: String) : PyDrawCmd
    data class Text(val x: Float, val y: Float, val text: String, val colorHex: String) : PyDrawCmd
}

data class PyCanvasFrame(
    val cols: Int = 16,
    val rows: Int = 16,
    val bgHex: String = "#070D1B",
    val commands: List<PyDrawCmd> = emptyList(),
    val score: Long = 0L,
    val isGameOver: Boolean = false,
    val statusText: String = "",
    val hasArcadeCanvas: Boolean = false
)

data class PyExecutionSnapshot(
    val consoleLines: List<String> = emptyList(),
    val frame: PyCanvasFrame = PyCanvasFrame(),
    val waitingInputPrompt: String? = null,
    val finished: Boolean = false,
    val errorMessage: String? = null
)

sealed interface PyVal {
    data class PyInt(val v: Long) : PyVal
    data class PyFloat(val v: Double) : PyVal
    data class PyBool(val v: Boolean) : PyVal
    data class PyStr(val v: String) : PyVal
    data class PyList(val items: MutableList<PyVal>, val isTuple: Boolean = false) : PyVal
    data class PyDict(val map: MutableMap<String, PyVal>) : PyVal
    data class PyFunc(
        val name: String,
        val params: List<Pair<String, PyExpr?>>,
        val body: List<PyStmt>
    ) : PyVal
    data object PyNone : PyVal

    fun asBool(): Boolean = when (this) {
        is PyBool -> v
        is PyInt -> v != 0L
        is PyFloat -> v != 0.0
        is PyStr -> v.isNotEmpty()
        is PyList -> items.isNotEmpty()
        is PyDict -> map.isNotEmpty()
        is PyFunc -> true
        PyNone -> false
    }

    fun asDouble(): Double = when (this) {
        is PyInt -> v.toDouble()
        is PyFloat -> v
        is PyBool -> if (v) 1.0 else 0.0
        is PyStr -> v.trim().toDoubleOrNull() ?: throw PyRuntimeException("Cannot convert '$v' to number")
        else -> throw PyRuntimeException("Expected a number")
    }

    fun asLong(): Long = when (this) {
        is PyInt -> v
        is PyFloat -> v.toLong()
        is PyBool -> if (v) 1L else 0L
        is PyStr -> v.trim().toLongOrNull() ?: throw PyRuntimeException("Cannot convert '$v' to int")
        else -> throw PyRuntimeException("Expected an integer")
    }

    fun display(): String = when (this) {
        is PyInt -> v.toString()
        is PyFloat -> if (v % 1.0 == 0.0 && v in -1e15..1e15) v.toLong().toString() + ".0" else v.toString()
        is PyBool -> if (v) "True" else "False"
        is PyStr -> v
        is PyList -> {
            val inner = items.joinToString(", ") { it.repr() }
            if (isTuple) "($inner)" else "[$inner]"
        }
        is PyDict -> "{${map.entries.joinToString(", ") { "'${it.key}': ${it.value.repr()}" }}}"
        is PyFunc -> "<fn $name>"
        PyNone -> "None"
    }

    fun repr(): String = when (this) {
        is PyStr -> "'$v'"
        else -> display()
    }
}

class PyRuntimeException(message: String) : RuntimeException(message)

// --- AST ---

sealed interface PyExpr {
    data class Literal(val value: PyVal) : PyExpr
    data class FString(val raw: String) : PyExpr
    data class Var(val name: String) : PyExpr
    data class ListLit(val elements: List<PyExpr>, val isTuple: Boolean = false) : PyExpr
    data class DictLit(val entries: List<Pair<PyExpr, PyExpr>>) : PyExpr
    data class Unary(val op: String, val expr: PyExpr) : PyExpr
    data class Binary(val left: PyExpr, val op: String, val right: PyExpr) : PyExpr
    data class Call(val target: PyExpr, val args: List<PyExpr>) : PyExpr
    data class Attr(val target: PyExpr, val name: String) : PyExpr
    data class Index(val target: PyExpr, val index: PyExpr) : PyExpr
    data class Slice(val target: PyExpr, val start: PyExpr?, val end: PyExpr?) : PyExpr
    data class Ternary(val cond: PyExpr, val ifTrue: PyExpr, val ifFalse: PyExpr) : PyExpr
}

sealed interface PyStmt {
    data class ExprStmt(val expr: PyExpr) : PyStmt
    data class Assign(val target: PyExpr, val op: String, val value: PyExpr) : PyStmt
    data class GlobalStmt(val names: List<String>) : PyStmt
    data class IfStmt(val branches: List<Pair<PyExpr, List<PyStmt>>>, val elseBody: List<PyStmt>) : PyStmt
    data class WhileStmt(val cond: PyExpr, val body: List<PyStmt>) : PyStmt
    data class ForStmt(val targets: List<String>, val iterExpr: PyExpr, val body: List<PyStmt>) : PyStmt
    data class DefStmt(val name: String, val params: List<Pair<String, PyExpr?>>, val body: List<PyStmt>) : PyStmt
    data class ReturnStmt(val value: PyExpr?) : PyStmt
    data object BreakStmt : PyStmt
    data object ContinueStmt : PyStmt
    data object PassStmt : PyStmt
}

private sealed interface ExecSignal {
    data object Normal : ExecSignal
    data object Break : ExecSignal
    data object Continue : ExecSignal
    data class Return(val value: PyVal) : ExecSignal
}

// --- Lexer & Parser ---

private enum class TokType {
    IDENT, NUMBER, STRING, FSTRING, OP, NEWLINE, INDENT, DEDENT, EOF
}

private data class Tok(val type: TokType, val text: String, val line: Int)

private object PyParser {
    private val multiCharOps = listOf("**", "//", "==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=", "//=", "->")

    fun parse(source: String): List<PyStmt> {
        val tokens = tokenize(source)
        val cursor = TokenCursor(tokens)
        return parseBlock(cursor, stopAtDedent = false)
    }

    private fun tokenize(source: String): List<Tok> {
        val out = mutableListOf<Tok>()
        val indentStack = mutableListOf(0)
        val rawLines = source.replace("\r\n", "\n").replace("\r", "\n").split('\n')

        var parenDepth = 0
        var lineNo = 0
        for (rawLine in rawLines) {
            lineNo++
            val expanded = rawLine.replace("\t", "    ")
            var idx = 0
            while (idx < expanded.length && expanded[idx] == ' ') idx++
            if (idx >= expanded.length || expanded[idx] == '#') continue

            if (parenDepth == 0) {
                val indent = idx
                val top = indentStack.last()
                if (indent > top) {
                    indentStack.add(indent)
                    out.add(Tok(TokType.INDENT, "", lineNo))
                } else if (indent < top) {
                    while (indentStack.size > 1 && indentStack.last() > indent) {
                        indentStack.removeAt(indentStack.lastIndex)
                        out.add(Tok(TokType.DEDENT, "", lineNo))
                    }
                    if (indentStack.last() != indent) {
                        throw PyRuntimeException("IndentationError on line $lineNo")
                    }
                }
            }

            while (idx < expanded.length) {
                val ch = expanded[idx]
                when {
                    ch == ' ' -> idx++
                    ch == '#' -> break
                    (ch == 'f' || ch == 'F') && idx + 1 < expanded.length && (expanded[idx + 1] == '"' || expanded[idx + 1] == '\'') -> {
                        val quote = expanded[idx + 1]
                        val (strVal, nextIdx) = readString(expanded, idx + 1, quote, lineNo)
                        out.add(Tok(TokType.FSTRING, strVal, lineNo))
                        idx = nextIdx
                    }
                    ch == '"' || ch == '\'' -> {
                        val (strVal, nextIdx) = readString(expanded, idx, ch, lineNo)
                        out.add(Tok(TokType.STRING, strVal, lineNo))
                        idx = nextIdx
                    }
                    ch.isDigit() || (ch == '.' && idx + 1 < expanded.length && expanded[idx + 1].isDigit()) -> {
                        val start = idx
                        var hasDot = false
                        while (idx < expanded.length) {
                            val c = expanded[idx]
                            if (c.isDigit() || c == '_') idx++
                            else if (c == '.' && !hasDot) {
                                hasDot = true
                                idx++
                            } else break
                        }
                        out.add(Tok(TokType.NUMBER, expanded.substring(start, idx).replace("_", ""), lineNo))
                    }
                    ch.isLetter() || ch == '_' -> {
                        val start = idx
                        while (idx < expanded.length && (expanded[idx].isLetterOrDigit() || expanded[idx] == '_')) {
                            idx++
                        }
                        out.add(Tok(TokType.IDENT, expanded.substring(start, idx), lineNo))
                    }
                    else -> {
                        val matchedMulti = multiCharOps.firstOrNull { expanded.startsWith(it, idx) }
                        if (matchedMulti != null) {
                            out.add(Tok(TokType.OP, matchedMulti, lineNo))
                            idx += matchedMulti.length
                        } else {
                            if (ch == '(' || ch == '[' || ch == '{') parenDepth++
                            if ((ch == ')' || ch == ']' || ch == '}') && parenDepth > 0) parenDepth--
                            out.add(Tok(TokType.OP, ch.toString(), lineNo))
                            idx++
                        }
                    }
                }
            }

            if (parenDepth == 0) {
                out.add(Tok(TokType.NEWLINE, "\n", lineNo))
            }
        }

        while (indentStack.size > 1) {
            indentStack.removeAt(indentStack.lastIndex)
            out.add(Tok(TokType.DEDENT, "", lineNo))
        }
        out.add(Tok(TokType.EOF, "", lineNo))
        return out
    }

    private fun readString(line: String, quoteIdx: Int, quote: Char, lineNo: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = quoteIdx + 1
        while (i < line.length) {
            val c = line[i]
            if (c == '\\' && i + 1 < line.length) {
                val next = line[i + 1]
                when (next) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    '\\' -> sb.append('\\')
                    '\'' -> sb.append('\'')
                    '"' -> sb.append('"')
                    else -> sb.append(next)
                }
                i += 2
            } else if (c == quote) {
                return sb.toString() to (i + 1)
            } else {
                sb.append(c)
                i++
            }
        }
        throw PyRuntimeException("Unterminated string on line $lineNo")
    }

    private class TokenCursor(private val tokens: List<Tok>) {
        private var pos = 0
        fun peek(offset: Int = 0): Tok = tokens.getOrElse(pos + offset) { tokens.last() }
        fun next(): Tok = peek().also { if (pos < tokens.lastIndex) pos++ }
        fun matchOp(op: String): Boolean {
            if (peek().type == TokType.OP && peek().text == op) {
                next()
                return true
            }
            return false
        }
        fun matchIdent(kw: String): Boolean {
            if (peek().type == TokType.IDENT && peek().text == kw) {
                next()
                return true
            }
            return false
        }
        fun expectOp(op: String) {
            val t = peek()
            if (t.type != TokType.OP || t.text != op) {
                throw PyRuntimeException("SyntaxError line ${t.line}: expected '$op', got '${t.text}'")
            }
            next()
        }
        fun expectIdent(): String {
            val t = peek()
            if (t.type != TokType.IDENT) {
                throw PyRuntimeException("SyntaxError line ${t.line}: expected identifier, got '${t.text}'")
            }
            next()
            return t.text
        }
        fun consumeNewlines() {
            while (peek().type == TokType.NEWLINE) next()
        }
    }

    private fun parseBlock(c: TokenCursor, stopAtDedent: Boolean): List<PyStmt> {
        val stmts = mutableListOf<PyStmt>()
        while (true) {
            c.consumeNewlines()
            val t = c.peek()
            if (t.type == TokType.EOF) break
            if (stopAtDedent && t.type == TokType.DEDENT) {
                c.next()
                break
            }
            if (t.type == TokType.DEDENT) {
                c.next()
                continue
            }
            stmts.add(parseStmt(c))
        }
        return stmts
    }

    private fun parseSuite(c: TokenCursor): List<PyStmt> {
        c.expectOp(":")
        return if (c.peek().type == TokType.NEWLINE) {
            c.consumeNewlines()
            if (c.peek().type != TokType.INDENT) {
                throw PyRuntimeException("IndentationError line ${c.peek().line}: expected indented block")
            }
            c.next()
            parseBlock(c, stopAtDedent = true)
        } else {
            val single = parseSimpleStmt(c)
            c.consumeNewlines()
            listOf(single)
        }
    }

    private fun parseStmt(c: TokenCursor): PyStmt {
        val t = c.peek()
        if (t.type == TokType.IDENT) {
            when (t.text) {
                "if" -> return parseIf(c)
                "while" -> {
                    c.next()
                    val cond = parseExpr(c)
                    val body = parseSuite(c)
                    return PyStmt.WhileStmt(cond, body)
                }
                "for" -> {
                    c.next()
                    val targets = mutableListOf(c.expectIdent())
                    while (c.matchOp(",")) {
                        targets.add(c.expectIdent())
                    }
                    if (!c.matchIdent("in")) {
                        throw PyRuntimeException("SyntaxError line ${c.peek().line}: expected 'in' in for loop")
                    }
                    val iterExpr = parseTupleOrExpr(c)
                    val body = parseSuite(c)
                    return PyStmt.ForStmt(targets, iterExpr, body)
                }
                "def" -> {
                    c.next()
                    val name = c.expectIdent()
                    c.expectOp("(")
                    val params = mutableListOf<Pair<String, PyExpr?>>()
                    if (!c.matchOp(")")) {
                        while (true) {
                            val pName = c.expectIdent()
                            val defaultExpr = if (c.matchOp("=")) parseExpr(c) else null
                            params.add(pName to defaultExpr)
                            if (!c.matchOp(",")) break
                        }
                        c.expectOp(")")
                    }
                    val body = parseSuite(c)
                    return PyStmt.DefStmt(name, params, body)
                }
            }
        }
        val simple = parseSimpleStmt(c)
        c.consumeNewlines()
        return simple
    }

    private fun parseIf(c: TokenCursor): PyStmt.IfStmt {
        c.next() // if
        val branches = mutableListOf<Pair<PyExpr, List<PyStmt>>>()
        val firstCond = parseExpr(c)
        branches.add(firstCond to parseSuite(c))
        while (c.peek().type == TokType.IDENT && c.peek().text == "elif") {
            c.next()
            val cond = parseExpr(c)
            branches.add(cond to parseSuite(c))
        }
        var elseBody: List<PyStmt> = emptyList()
        if (c.peek().type == TokType.IDENT && c.peek().text == "else") {
            c.next()
            elseBody = parseSuite(c)
        }
        return PyStmt.IfStmt(branches, elseBody)
    }

    private fun parseSimpleStmt(c: TokenCursor): PyStmt {
        val t = c.peek()
        if (t.type == TokType.IDENT) {
            when (t.text) {
                "pass" -> { c.next(); return PyStmt.PassStmt }
                "break" -> { c.next(); return PyStmt.BreakStmt }
                "continue" -> { c.next(); return PyStmt.ContinueStmt }
                "return" -> {
                    c.next()
                    val v = if (c.peek().type == TokType.NEWLINE || c.peek().type == TokType.EOF) null else parseTupleOrExpr(c)
                    return PyStmt.ReturnStmt(v)
                }
                "global" -> {
                    c.next()
                    val names = mutableListOf(c.expectIdent())
                    while (c.matchOp(",")) names.add(c.expectIdent())
                    return PyStmt.GlobalStmt(names)
                }
                "import", "from" -> {
                    // Safely consume import lines (random & math built-in)
                    while (c.peek().type != TokType.NEWLINE && c.peek().type != TokType.EOF) {
                        c.next()
                    }
                    return PyStmt.PassStmt
                }
            }
        }

        val left = parseTupleOrExpr(c)
        val opTok = c.peek()
        if (opTok.type == TokType.OP && opTok.text in setOf("=", "+=", "-=", "*=", "/=", "//=", "%=")) {
            c.next()
            val rhs = parseTupleOrExpr(c)
            return PyStmt.Assign(left, opTok.text, rhs)
        }
        return PyStmt.ExprStmt(left)
    }

    private fun parseTupleOrExpr(c: TokenCursor): PyExpr {
        val first = parseExpr(c)
        if (!c.matchOp(",")) return first
        val items = mutableListOf(first)
        if (c.peek().type != TokType.NEWLINE && c.peek().type != TokType.EOF &&
            !(c.peek().type == TokType.OP && c.peek().text in setOf("=", ":"))) {
            items.add(parseExpr(c))
            while (c.matchOp(",")) {
                if (c.peek().type == TokType.NEWLINE || c.peek().type == TokType.EOF) break
                items.add(parseExpr(c))
            }
        }
        return PyExpr.ListLit(items, isTuple = true)
    }

    private fun parseExpr(c: TokenCursor): PyExpr {
        val expr = parseOr(c)
        if (c.peek().type == TokType.IDENT && c.peek().text == "if") {
            c.next()
            val cond = parseOr(c)
            if (!c.matchIdent("else")) {
                throw PyRuntimeException("SyntaxError line ${c.peek().line}: expected 'else' in conditional expression")
            }
            val elseExpr = parseExpr(c)
            return PyExpr.Ternary(cond, expr, elseExpr)
        }
        return expr
    }

    private fun parseOr(c: TokenCursor): PyExpr {
        var left = parseAnd(c)
        while (c.matchIdent("or")) {
            left = PyExpr.Binary(left, "or", parseAnd(c))
        }
        return left
    }

    private fun parseAnd(c: TokenCursor): PyExpr {
        var left = parseNot(c)
        while (c.matchIdent("and")) {
            left = PyExpr.Binary(left, "and", parseNot(c))
        }
        return left
    }

    private fun parseNot(c: TokenCursor): PyExpr {
        if (c.matchIdent("not")) {
            return PyExpr.Unary("not", parseNot(c))
        }
        return parseCompare(c)
    }

    private fun parseCompare(c: TokenCursor): PyExpr {
        var left = parseAdd(c)
        while (true) {
            val t = c.peek()
            when {
                t.type == TokType.OP && t.text in setOf("==", "!=", "<", "<=", ">", ">=") -> {
                    c.next()
                    left = PyExpr.Binary(left, t.text, parseAdd(c))
                }
                t.type == TokType.IDENT && t.text == "in" -> {
                    c.next()
                    left = PyExpr.Binary(left, "in", parseAdd(c))
                }
                t.type == TokType.IDENT && t.text == "not" && c.peek(1).type == TokType.IDENT && c.peek(1).text == "in" -> {
                    c.next()
                    c.next()
                    left = PyExpr.Binary(left, "not in", parseAdd(c))
                }
                t.type == TokType.IDENT && t.text == "is" -> {
                    c.next()
                    val op = if (c.matchIdent("not")) "is not" else "is"
                    left = PyExpr.Binary(left, op, parseAdd(c))
                }
                else -> break
            }
        }
        return left
    }

    private fun parseAdd(c: TokenCursor): PyExpr {
        var left = parseMul(c)
        while (c.peek().type == TokType.OP && c.peek().text in setOf("+", "-")) {
            val op = c.next().text
            left = PyExpr.Binary(left, op, parseMul(c))
        }
        return left
    }

    private fun parseMul(c: TokenCursor): PyExpr {
        var left = parseUnary(c)
        while (c.peek().type == TokType.OP && c.peek().text in setOf("*", "/", "//", "%")) {
            val op = c.next().text
            left = PyExpr.Binary(left, op, parseUnary(c))
        }
        return left
    }

    private fun parseUnary(c: TokenCursor): PyExpr {
        if (c.peek().type == TokType.OP && c.peek().text in setOf("-", "+")) {
            val op = c.next().text
            return PyExpr.Unary(op, parseUnary(c))
        }
        return parsePow(c)
    }

    private fun parsePow(c: TokenCursor): PyExpr {
        val base = parsePostfix(c)
        return if (c.matchOp("**")) {
            PyExpr.Binary(base, "**", parseUnary(c))
        } else base
    }

    private fun parsePostfix(c: TokenCursor): PyExpr {
        var expr = parsePrimary(c)
        while (true) {
            when {
                c.matchOp("(") -> {
                    val args = mutableListOf<PyExpr>()
                    if (!c.matchOp(")")) {
                        while (true) {
                            // Ignore keyword name if passed like end=""
                            if (c.peek().type == TokType.IDENT && c.peek(1).type == TokType.OP && c.peek(1).text == "=") {
                                c.next()
                                c.next()
                            }
                            args.add(parseExpr(c))
                            if (!c.matchOp(",")) break
                            if (c.peek().type == TokType.OP && c.peek().text == ")") break
                        }
                        c.expectOp(")")
                    }
                    expr = PyExpr.Call(expr, args)
                }
                c.matchOp(".") -> {
                    val attr = c.expectIdent()
                    expr = PyExpr.Attr(expr, attr)
                }
                c.matchOp("[") -> {
                    if (c.matchOp(":")) {
                        val endExpr = if (c.matchOp("]")) null else {
                            val e = parseExpr(c)
                            c.expectOp("]")
                            e
                        }
                        expr = PyExpr.Slice(expr, null, endExpr)
                    } else {
                        val first = parseExpr(c)
                        if (c.matchOp(":")) {
                            val endExpr = if (c.matchOp("]")) null else {
                                val e = parseExpr(c)
                                c.expectOp("]")
                                e
                            }
                            expr = PyExpr.Slice(expr, first, endExpr)
                        } else {
                            c.expectOp("]")
                            expr = PyExpr.Index(expr, first)
                        }
                    }
                }
                else -> break
            }
        }
        return expr
    }

    private fun parsePrimary(c: TokenCursor): PyExpr {
        val t = c.peek()
        return when (t.type) {
            TokType.NUMBER -> {
                c.next()
                if ('.' in t.text) PyExpr.Literal(PyVal.PyFloat(t.text.toDouble()))
                else PyExpr.Literal(PyVal.PyInt(t.text.toLong()))
            }
            TokType.STRING -> {
                c.next()
                PyExpr.Literal(PyVal.PyStr(t.text))
            }
            TokType.FSTRING -> {
                c.next()
                PyExpr.FString(t.text)
            }
            TokType.IDENT -> {
                c.next()
                when (t.text) {
                    "True" -> PyExpr.Literal(PyVal.PyBool(true))
                    "False" -> PyExpr.Literal(PyVal.PyBool(false))
                    "None" -> PyExpr.Literal(PyVal.PyNone)
                    else -> PyExpr.Var(t.text)
                }
            }
            TokType.OP -> when (t.text) {
                "(" -> {
                    c.next()
                    if (c.matchOp(")")) return PyExpr.ListLit(emptyList(), isTuple = true)
                    val first = parseExpr(c)
                    if (c.matchOp(",")) {
                        val items = mutableListOf(first)
                        while (c.peek().type != TokType.OP || c.peek().text != ")") {
                            items.add(parseExpr(c))
                            if (!c.matchOp(",")) break
                        }
                        c.expectOp(")")
                        PyExpr.ListLit(items, isTuple = true)
                    } else {
                        c.expectOp(")")
                        first
                    }
                }
                "[" -> {
                    c.next()
                    val items = mutableListOf<PyExpr>()
                    if (!c.matchOp("]")) {
                        while (true) {
                            items.add(parseExpr(c))
                            if (!c.matchOp(",")) break
                            if (c.peek().type == TokType.OP && c.peek().text == "]") break
                        }
                        c.expectOp("]")
                    }
                    PyExpr.ListLit(items, isTuple = false)
                }
                "{" -> {
                    c.next()
                    val pairs = mutableListOf<Pair<PyExpr, PyExpr>>()
                    if (!c.matchOp("}")) {
                        while (true) {
                            val k = parseExpr(c)
                            c.expectOp(":")
                            val v = parseExpr(c)
                            pairs.add(k to v)
                            if (!c.matchOp(",")) break
                            if (c.peek().type == TokType.OP && c.peek().text == "}") break
                        }
                        c.expectOp("}")
                    }
                    PyExpr.DictLit(pairs)
                }
                else -> throw PyRuntimeException("SyntaxError line ${t.line}: unexpected '${t.text}'")
            }
            else -> throw PyRuntimeException("SyntaxError line ${t.line}: unexpected token '${t.text}'")
        }
    }
}

// --- Runtime Interpreter ---

class PythonMiniRuntime(
    private val onRequestInput: suspend (prompt: String) -> String
) {
    private val globals = mutableMapOf<String, PyVal>()
    private val consoleOutput = mutableListOf<String>()
    private var frameCols = 16
    private var frameRows = 16
    private var frameBg = "#070D1B"
    private val drawCommands = mutableListOf<PyDrawCmd>()
    private var currentScore = 0L
    private var isGameOver = false
    private var statusMessage = ""
    private var hasArcadeCanvas = false
    private var stepBudget = 250_000

    suspend fun loadAndStart(code: String): PyExecutionSnapshot {
        globals.clear()
        consoleOutput.clear()
        drawCommands.clear()
        frameCols = 16
        frameRows = 16
        frameBg = "#070D1B"
        currentScore = 0L
        isGameOver = false
        statusMessage = ""
        hasArcadeCanvas = false

        return try {
            val stmts = PyParser.parse(code)
            stepBudget = 250_000
            execBlock(stmts, scope = globals, globalNames = null)
            if (globals["update"] is PyVal.PyFunc) {
                hasArcadeCanvas = true
                callFunc(globals["update"] as PyVal.PyFunc, listOf(PyVal.PyStr("")))
            }
            snapshot(finished = !hasArcadeCanvas || isGameOver)
        } catch (e: PyRuntimeException) {
            snapshot(finished = true, errorMessage = e.message ?: "Python execution error")
        }
    }

    suspend fun stepArcade(button: String): PyExecutionSnapshot {
        val updateFn = globals["update"] as? PyVal.PyFunc ?: return snapshot(finished = true)
        if (isGameOver) return snapshot(finished = true)
        return try {
            stepBudget = 120_000
            callFunc(updateFn, listOf(PyVal.PyStr(button)))
            snapshot(finished = isGameOver)
        } catch (e: PyRuntimeException) {
            snapshot(finished = true, errorMessage = e.message ?: "Runtime error in update()")
        }
    }

    fun hasUpdateHook(): Boolean = globals["update"] is PyVal.PyFunc

    fun snapshot(
        waitingPrompt: String? = null,
        finished: Boolean = false,
        errorMessage: String? = null
    ): PyExecutionSnapshot = PyExecutionSnapshot(
        consoleLines = consoleOutput.toList(),
        frame = PyCanvasFrame(
            cols = frameCols,
            rows = frameRows,
            bgHex = frameBg,
            commands = drawCommands.toList(),
            score = currentScore,
            isGameOver = isGameOver,
            statusText = statusMessage,
            hasArcadeCanvas = hasArcadeCanvas
        ),
        waitingInputPrompt = waitingPrompt,
        finished = finished,
        errorMessage = errorMessage
    )

    private suspend fun tickStep() {
        stepBudget--
        if (stepBudget <= 0) {
            throw PyRuntimeException("Execution step limit exceeded (check for infinite loops)")
        }
        if (stepBudget % 2000 == 0) {
            coroutineContext.ensureActive()
        }
    }

    private suspend fun execBlock(
        stmts: List<PyStmt>,
        scope: MutableMap<String, PyVal>,
        globalNames: MutableSet<String>?
    ): ExecSignal {
        for (stmt in stmts) {
            tickStep()
            val sig = execStmt(stmt, scope, globalNames)
            if (sig != ExecSignal.Normal) return sig
        }
        return ExecSignal.Normal
    }

    private suspend fun execStmt(
        stmt: PyStmt,
        scope: MutableMap<String, PyVal>,
        globalNames: MutableSet<String>?
    ): ExecSignal {
        return when (stmt) {
            PyStmt.PassStmt -> ExecSignal.Normal
            PyStmt.BreakStmt -> ExecSignal.Break
            PyStmt.ContinueStmt -> ExecSignal.Continue
            is PyStmt.GlobalStmt -> {
                globalNames?.addAll(stmt.names)
                ExecSignal.Normal
            }
            is PyStmt.ReturnStmt -> {
                val v = stmt.value?.let { evalExpr(it, scope) } ?: PyVal.PyNone
                ExecSignal.Return(v)
            }
            is PyStmt.ExprStmt -> {
                evalExpr(stmt.expr, scope)
                ExecSignal.Normal
            }
            is PyStmt.DefStmt -> {
                val fn = PyVal.PyFunc(stmt.name, stmt.params, stmt.body)
                writeVar(stmt.name, fn, scope, globalNames)
                ExecSignal.Normal
            }
            is PyStmt.Assign -> {
                val rhs = evalExpr(stmt.value, scope)
                if (stmt.op == "=") {
                    assignTarget(stmt.target, rhs, scope, globalNames)
                } else {
                    val current = evalExpr(stmt.target, scope)
                    val baseOp = stmt.op.removeSuffix("=")
                    val updated = applyBinaryOp(current, baseOp, rhs)
                    assignTarget(stmt.target, updated, scope, globalNames)
                }
                ExecSignal.Normal
            }
            is PyStmt.IfStmt -> {
                for ((cond, body) in stmt.branches) {
                    if (evalExpr(cond, scope).asBool()) {
                        return execBlock(body, scope, globalNames)
                    }
                }
                if (stmt.elseBody.isNotEmpty()) {
                    return execBlock(stmt.elseBody, scope, globalNames)
                }
                ExecSignal.Normal
            }
            is PyStmt.WhileStmt -> {
                while (evalExpr(stmt.cond, scope).asBool()) {
                    tickStep()
                    when (val sig = execBlock(stmt.body, scope, globalNames)) {
                        ExecSignal.Break -> break
                        ExecSignal.Continue -> continue
                        is ExecSignal.Return -> return sig
                        ExecSignal.Normal -> Unit
                    }
                }
                ExecSignal.Normal
            }
            is PyStmt.ForStmt -> {
                val iterable = toIterable(evalExpr(stmt.iterExpr, scope))
                for (item in iterable) {
                    tickStep()
                    if (stmt.targets.size == 1) {
                        writeVar(stmt.targets[0], item, scope, globalNames)
                    } else {
                        val subItems = toIterable(item)
                        if (subItems.size != stmt.targets.size) {
                            throw PyRuntimeException("ValueError: cannot unpack ${subItems.size} values into ${stmt.targets.size}")
                        }
                        stmt.targets.forEachIndexed { idx, name ->
                            writeVar(name, subItems[idx], scope, globalNames)
                        }
                    }
                    when (val sig = execBlock(stmt.body, scope, globalNames)) {
                        ExecSignal.Break -> break
                        ExecSignal.Continue -> continue
                        is ExecSignal.Return -> return sig
                        ExecSignal.Normal -> Unit
                    }
                }
                ExecSignal.Normal
            }
        }
    }

    private fun readVar(name: String, scope: Map<String, PyVal>): PyVal {
        return scope[name] ?: globals[name]
            ?: throw PyRuntimeException("NameError: '$name' is not defined")
    }

    private fun writeVar(
        name: String,
        value: PyVal,
        scope: MutableMap<String, PyVal>,
        globalNames: Set<String>?
    ) {
        if (globalNames != null && name in globalNames) {
            globals[name] = value
        } else {
            scope[name] = value
        }
    }

    private suspend fun assignTarget(
        target: PyExpr,
        value: PyVal,
        scope: MutableMap<String, PyVal>,
        globalNames: Set<String>?
    ) {
        when (target) {
            is PyExpr.Var -> writeVar(target.name, value, scope, globalNames)
            is PyExpr.ListLit -> {
                val items = toIterable(value)
                if (items.size != target.elements.size) {
                    throw PyRuntimeException("ValueError: expected ${target.elements.size} values, got ${items.size}")
                }
                target.elements.forEachIndexed { idx, elem ->
                    assignTarget(elem, items[idx], scope, globalNames)
                }
            }
            is PyExpr.Index -> {
                val container = evalExpr(target.target, scope)
                val key = evalExpr(target.index, scope)
                when (container) {
                    is PyVal.PyList -> {
                        if (container.isTuple) throw PyRuntimeException("TypeError: tuple is immutable")
                        val rawIdx = key.asLong().toInt()
                        val idx = if (rawIdx < 0) container.items.size + rawIdx else rawIdx
                        if (idx !in container.items.indices) throw PyRuntimeException("IndexError: index $rawIdx out of range")
                        container.items[idx] = value
                    }
                    is PyVal.PyDict -> container.map[key.display()] = value
                    else -> throw PyRuntimeException("TypeError: object does not support item assignment")
                }
            }
            else -> throw PyRuntimeException("SyntaxError: invalid assignment target")
        }
    }

    private suspend fun evalExpr(expr: PyExpr, scope: MutableMap<String, PyVal>): PyVal {
        tickStep()
        return when (expr) {
            is PyExpr.Literal -> expr.value
            is PyExpr.Var -> readVar(expr.name, scope)
            is PyExpr.ListLit -> {
                val evals = expr.elements.map { evalExpr(it, scope) }.toMutableList()
                PyVal.PyList(evals, isTuple = expr.isTuple)
            }
            is PyExpr.DictLit -> {
                val map = linkedMapOf<String, PyVal>()
                for ((k, v) in expr.entries) {
                    map[evalExpr(k, scope).display()] = evalExpr(v, scope)
                }
                PyVal.PyDict(map)
            }
            is PyExpr.FString -> evalFString(expr.raw, scope)
            is PyExpr.Unary -> {
                val v = evalExpr(expr.expr, scope)
                when (expr.op) {
                    "not" -> PyVal.PyBool(!v.asBool())
                    "-" -> if (v is PyVal.PyFloat) PyVal.PyFloat(-v.v) else PyVal.PyInt(-v.asLong())
                    "+" -> v
                    else -> v
                }
            }
            is PyExpr.Ternary -> {
                if (evalExpr(expr.cond, scope).asBool()) evalExpr(expr.ifTrue, scope)
                else evalExpr(expr.ifFalse, scope)
            }
            is PyExpr.Binary -> {
                when (expr.op) {
                    "and" -> {
                        val l = evalExpr(expr.left, scope)
                        if (!l.asBool()) l else evalExpr(expr.right, scope)
                    }
                    "or" -> {
                        val l = evalExpr(expr.left, scope)
                        if (l.asBool()) l else evalExpr(expr.right, scope)
                    }
                    else -> applyBinaryOp(evalExpr(expr.left, scope), expr.op, evalExpr(expr.right, scope))
                }
            }
            is PyExpr.Index -> {
                val target = evalExpr(expr.target, scope)
                val idxVal = evalExpr(expr.index, scope)
                when (target) {
                    is PyVal.PyList -> {
                        val rawIdx = idxVal.asLong().toInt()
                        val idx = if (rawIdx < 0) target.items.size + rawIdx else rawIdx
                        target.items.getOrElse(idx) {
                            throw PyRuntimeException("IndexError: index $rawIdx out of range")
                        }
                    }
                    is PyVal.PyStr -> {
                        val rawIdx = idxVal.asLong().toInt()
                        val idx = if (rawIdx < 0) target.v.length + rawIdx else rawIdx
                        if (idx !in target.v.indices) throw PyRuntimeException("IndexError: string index out of range")
                        PyVal.PyStr(target.v[idx].toString())
                    }
                    is PyVal.PyDict -> target.map[idxVal.display()]
                        ?: throw PyRuntimeException("KeyError: '${idxVal.display()}'")
                    else -> throw PyRuntimeException("TypeError: not subscriptable")
                }
            }
            is PyExpr.Slice -> {
                val target = evalExpr(expr.target, scope)
                val s = expr.start?.let { evalExpr(it, scope).asLong().toInt() }
                val e = expr.end?.let { evalExpr(it, scope).asLong().toInt() }
                when (target) {
                    is PyVal.PyList -> {
                        val size = target.items.size
                        val start = ((s ?: 0).let { if (it < 0) size + it else it }).coerceIn(0, size)
                        val end = ((e ?: size).let { if (it < 0) size + it else it }).coerceIn(start, size)
                        PyVal.PyList(target.items.subList(start, end).toMutableList(), target.isTuple)
                    }
                    is PyVal.PyStr -> {
                        val size = target.v.length
                        val start = ((s ?: 0).let { if (it < 0) size + it else it }).coerceIn(0, size)
                        val end = ((e ?: size).let { if (it < 0) size + it else it }).coerceIn(start, size)
                        PyVal.PyStr(target.v.substring(start, end))
                    }
                    else -> throw PyRuntimeException("TypeError: slice unsupported")
                }
            }
            is PyExpr.Attr -> {
                val target = evalExpr(expr.target, scope)
                throw PyRuntimeException("Attribute '${expr.name}' is only supported as method call on ${target.display()}")
            }
            is PyExpr.Call -> evalCall(expr, scope)
        }
    }

    private suspend fun evalFString(raw: String, scope: MutableMap<String, PyVal>): PyVal.PyStr {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '{') {
                val close = raw.indexOf('}', i + 1)
                if (close > i) {
                    val inner = raw.substring(i + 1, close).trim()
                    val innerCode = inner.substringBefore(":")
                    val stmts = PyParser.parse(innerCode)
                    val firstExpr = (stmts.firstOrNull() as? PyStmt.ExprStmt)?.expr
                    val valStr = if (firstExpr != null) evalExpr(firstExpr, scope).display() else ""
                    sb.append(valStr)
                    i = close + 1
                    continue
                }
            }
            sb.append(c)
            i++
        }
        return PyVal.PyStr(sb.toString())
    }

    private suspend fun evalCall(call: PyExpr.Call, scope: MutableMap<String, PyVal>): PyVal {
        if (call.target is PyExpr.Attr) {
            val attr = call.target
            if (attr.target is PyExpr.Var && (attr.target.name == "random" || attr.target.name == "math")) {
                val args = call.args.map { evalExpr(it, scope) }
                return callModuleBuiltin(attr.target.name, attr.name, args)
            }
            val receiver = evalExpr(attr.target, scope)
            val args = call.args.map { evalExpr(it, scope) }
            return callMethod(receiver, attr.name, args)
        }

        if (call.target is PyExpr.Var) {
            val fnName = call.target.name
            val args = call.args.map { evalExpr(it, scope) }
            callBuiltin(fnName, args)?.let { return it }
            val fnVal = scope[fnName] ?: globals[fnName]
                ?: throw PyRuntimeException("NameError: function '$fnName' is not defined")
            if (fnVal !is PyVal.PyFunc) {
                throw PyRuntimeException("TypeError: '$fnName' is not callable")
            }
            return callFunc(fnVal, args)
        }

        val targetVal = evalExpr(call.target, scope)
        val args = call.args.map { evalExpr(it, scope) }
        if (targetVal is PyVal.PyFunc) return callFunc(targetVal, args)
        throw PyRuntimeException("TypeError: object is not callable")
    }

    private suspend fun callFunc(fn: PyVal.PyFunc, args: List<PyVal>): PyVal {
        val localScope = mutableMapOf<String, PyVal>()
        val globalNames = mutableSetOf<String>()
        fn.params.forEachIndexed { idx, (name, defaultExpr) ->
            val argVal = args.getOrNull(idx)
                ?: defaultExpr?.let { evalExpr(it, localScope) }
                ?: throw PyRuntimeException("TypeError: ${fn.name}() missing argument '$name'")
            localScope[name] = argVal
        }
        return when (val sig = execBlock(fn.body, localScope, globalNames)) {
            is ExecSignal.Return -> sig.value
            else -> PyVal.PyNone
        }
    }

    private suspend fun callBuiltin(name: String, args: List<PyVal>): PyVal? {
        return when (name) {
            "print" -> {
                val line = args.joinToString(" ") { it.display() }
                consoleOutput.add(line)
                if (consoleOutput.size > 300) consoleOutput.removeAt(0)
                PyVal.PyNone
            }
            "input" -> {
                val prompt = args.firstOrNull()?.display() ?: ""
                if (prompt.isNotBlank()) {
                    consoleOutput.add(prompt)
                }
                val answer = onRequestInput(prompt)
                consoleOutput.add("> $answer")
                PyVal.PyStr(answer)
            }
            "len" -> {
                val target = args.firstOrNull() ?: throw PyRuntimeException("len() missing arg")
                val size = when (target) {
                    is PyVal.PyList -> target.items.size
                    is PyVal.PyStr -> target.v.length
                    is PyVal.PyDict -> target.map.size
                    else -> throw PyRuntimeException("object has no len()")
                }
                PyVal.PyInt(size.toLong())
            }
            "int" -> PyVal.PyInt(args.firstOrNull()?.asLong() ?: 0L)
            "float" -> PyVal.PyFloat(args.firstOrNull()?.asDouble() ?: 0.0)
            "str" -> PyVal.PyStr(args.firstOrNull()?.display() ?: "")
            "bool" -> PyVal.PyBool(args.firstOrNull()?.asBool() ?: false)
            "abs" -> {
                val a = args.firstOrNull() ?: throw PyRuntimeException("abs() missing arg")
                if (a is PyVal.PyFloat) PyVal.PyFloat(kotlin.math.abs(a.v))
                else PyVal.PyInt(kotlin.math.abs(a.asLong()))
            }
            "round" -> PyVal.PyInt((args.firstOrNull()?.asDouble() ?: 0.0).roundToLong())
            "min" -> {
                val items = if (args.size == 1 && args[0] is PyVal.PyList) (args[0] as PyVal.PyList).items else args
                items.minByOrNull { it.asDouble() } ?: throw PyRuntimeException("min() empty sequence")
            }
            "max" -> {
                val items = if (args.size == 1 && args[0] is PyVal.PyList) (args[0] as PyVal.PyList).items else args
                items.maxByOrNull { it.asDouble() } ?: throw PyRuntimeException("max() empty sequence")
            }
            "sum" -> {
                val items = toIterable(args.firstOrNull() ?: throw PyRuntimeException("sum() missing arg"))
                val hasFloat = items.any { it is PyVal.PyFloat }
                if (hasFloat) PyVal.PyFloat(items.sumOf { it.asDouble() })
                else PyVal.PyInt(items.sumOf { it.asLong() })
            }
            "list" -> PyVal.PyList(args.firstOrNull()?.let { toIterable(it).toMutableList() } ?: mutableListOf())
            "sorted" -> {
                val items = toIterable(args.firstOrNull() ?: throw PyRuntimeException("sorted() missing arg"))
                    .sortedBy { if (it is PyVal.PyStr) it.v else it.asDouble().toString() }
                PyVal.PyList(items.toMutableList())
            }
            "enumerate" -> {
                val items = toIterable(args.firstOrNull() ?: throw PyRuntimeException("enumerate() missing arg"))
                PyVal.PyList(
                    items.mapIndexed { idx, v -> PyVal.PyList(mutableListOf(PyVal.PyInt(idx.toLong()), v), isTuple = true) }
                        .toMutableList()
                )
            }
            "range" -> {
                val start: Long
                val stop: Long
                val step: Long
                when (args.size) {
                    1 -> { start = 0L; stop = args[0].asLong(); step = 1L }
                    2 -> { start = args[0].asLong(); stop = args[1].asLong(); step = 1L }
                    3 -> { start = args[0].asLong(); stop = args[1].asLong(); step = args[2].asLong() }
                    else -> throw PyRuntimeException("range() expects 1-3 arguments")
                }
                if (step == 0L) throw PyRuntimeException("range() step cannot be 0")
                val list = mutableListOf<PyVal>()
                var cur = start
                while ((step > 0 && cur < stop) || (step < 0 && cur > stop)) {
                    list.add(PyVal.PyInt(cur))
                    cur += step
                    if (list.size > 10_000) break
                }
                PyVal.PyList(list)
            }
            // Shortcuts if imported directly (from random import randint, choice)
            "randint" -> callModuleBuiltin("random", "randint", args)
            "randrange" -> callModuleBuiltin("random", "randrange", args)
            "choice" -> callModuleBuiltin("random", "choice", args)
            "sqrt" -> callModuleBuiltin("math", "sqrt", args)
            // Codeline 2D Arcade Built-in API
            "game_init" -> {
                hasArcadeCanvas = true
                frameCols = (args.getOrNull(0)?.asLong()?.toInt() ?: 16).coerceIn(6, 40)
                frameRows = (args.getOrNull(1)?.asLong()?.toInt() ?: 16).coerceIn(6, 40)
                PyVal.PyNone
            }
            "clear" -> {
                hasArcadeCanvas = true
                drawCommands.clear()
                frameBg = args.getOrNull(0)?.display()?.takeIf { it.startsWith("#") } ?: "#070D1B"
                PyVal.PyNone
            }
            "draw_rect" -> {
                hasArcadeCanvas = true
                drawCommands.add(
                    PyDrawCmd.Rect(
                        x = args.getOrNull(0)?.asDouble()?.toFloat() ?: 0f,
                        y = args.getOrNull(1)?.asDouble()?.toFloat() ?: 0f,
                        w = args.getOrNull(2)?.asDouble()?.toFloat() ?: 1f,
                        h = args.getOrNull(3)?.asDouble()?.toFloat() ?: 1f,
                        colorHex = args.getOrNull(4)?.display() ?: "#22D3EE"
                    )
                )
                PyVal.PyNone
            }
            "draw_circle" -> {
                hasArcadeCanvas = true
                drawCommands.add(
                    PyDrawCmd.Circle(
                        x = args.getOrNull(0)?.asDouble()?.toFloat() ?: 0f,
                        y = args.getOrNull(1)?.asDouble()?.toFloat() ?: 0f,
                        r = args.getOrNull(2)?.asDouble()?.toFloat() ?: 0.5f,
                        colorHex = args.getOrNull(3)?.display() ?: "#34D399"
                    )
                )
                PyVal.PyNone
            }
            "draw_text" -> {
                hasArcadeCanvas = true
                drawCommands.add(
                    PyDrawCmd.Text(
                        x = args.getOrNull(0)?.asDouble()?.toFloat() ?: 1f,
                        y = args.getOrNull(1)?.asDouble()?.toFloat() ?: 1f,
                        text = args.getOrNull(2)?.display().orEmpty(),
                        colorHex = args.getOrNull(3)?.display() ?: "#FFFFFF"
                    )
                )
                PyVal.PyNone
            }
            "set_score" -> {
                currentScore = (args.getOrNull(0)?.asLong() ?: 0L).coerceAtLeast(0L)
                PyVal.PyNone
            }
            "game_over" -> {
                isGameOver = true
                statusMessage = args.getOrNull(0)?.display()?.ifBlank { "Game Over!" } ?: "Game Over!"
                PyVal.PyNone
            }
            else -> null
        }
    }

    private fun callModuleBuiltin(mod: String, fn: String, args: List<PyVal>): PyVal {
        return when (mod to fn) {
            "random" to "randint" -> {
                val a = args.getOrNull(0)?.asLong() ?: 0L
                val b = args.getOrNull(1)?.asLong() ?: 10L
                val low = minOf(a, b)
                val high = maxOf(a, b)
                PyVal.PyInt(Random.nextLong(low, high + 1))
            }
            "random" to "randrange" -> {
                val start = if (args.size >= 2) args[0].asLong() else 0L
                val stop = if (args.size >= 2) args[1].asLong() else (args.firstOrNull()?.asLong() ?: 10L)
                PyVal.PyInt(Random.nextLong(start, maxOf(start + 1, stop)))
            }
            "random" to "choice" -> {
                val items = toIterable(args.firstOrNull() ?: throw PyRuntimeException("choice() empty"))
                if (items.isEmpty()) throw PyRuntimeException("IndexError: choice from empty sequence")
                items[Random.nextInt(items.size)]
            }
            "random" to "random" -> PyVal.PyFloat(Random.nextDouble())
            "math" to "sqrt" -> PyVal.PyFloat(sqrt(args.firstOrNull()?.asDouble() ?: 0.0))
            "math" to "floor" -> PyVal.PyInt(floor(args.firstOrNull()?.asDouble() ?: 0.0).toLong())
            "math" to "ceil" -> PyVal.PyInt(ceil(args.firstOrNull()?.asDouble() ?: 0.0).toLong())
            else -> throw PyRuntimeException("AttributeError: '$mod' has no '$fn'")
        }
    }

    private fun callMethod(receiver: PyVal, method: String, args: List<PyVal>): PyVal {
        return when (receiver) {
            is PyVal.PyList -> when (method) {
                "append" -> {
                    receiver.items.add(args.firstOrNull() ?: PyVal.PyNone)
                    PyVal.PyNone
                }
                "insert" -> {
                    val idx = (args.getOrNull(0)?.asLong()?.toInt() ?: 0).coerceIn(0, receiver.items.size)
                    receiver.items.add(idx, args.getOrNull(1) ?: PyVal.PyNone)
                    PyVal.PyNone
                }
                "pop" -> {
                    if (receiver.items.isEmpty()) throw PyRuntimeException("IndexError: pop from empty list")
                    val rawIdx = args.firstOrNull()?.asLong()?.toInt() ?: (receiver.items.size - 1)
                    val idx = if (rawIdx < 0) receiver.items.size + rawIdx else rawIdx
                    receiver.items.removeAt(idx)
                }
                "remove" -> {
                    val target = args.firstOrNull() ?: PyVal.PyNone
                    val idx = receiver.items.indexOfFirst { valuesEqual(it, target) }
                    if (idx >= 0) receiver.items.removeAt(idx)
                    PyVal.PyNone
                }
                "clear" -> { receiver.items.clear(); PyVal.PyNone }
                "copy" -> PyVal.PyList(receiver.items.toMutableList(), receiver.isTuple)
                else -> throw PyRuntimeException("AttributeError: list has no '$method'")
            }
            is PyVal.PyStr -> when (method) {
                "upper" -> PyVal.PyStr(receiver.v.uppercase())
                "lower" -> PyVal.PyStr(receiver.v.lowercase())
                "strip" -> PyVal.PyStr(receiver.v.trim())
                "split" -> {
                    val delim = args.firstOrNull()?.display()
                    val parts = if (delim.isNullOrEmpty()) receiver.v.trim().split(Regex("\\s+"))
                    else receiver.v.split(delim)
                    PyVal.PyList(parts.filter { it.isNotEmpty() }.map { PyVal.PyStr(it) }.toMutableList())
                }
                "join" -> {
                    val seq = toIterable(args.firstOrNull() ?: PyVal.PyList(mutableListOf()))
                    PyVal.PyStr(seq.joinToString(receiver.v) { it.display() })
                }
                else -> throw PyRuntimeException("AttributeError: str has no '$method'")
            }
            is PyVal.PyDict -> when (method) {
                "get" -> receiver.map[args.getOrNull(0)?.display().orEmpty()] ?: args.getOrNull(1) ?: PyVal.PyNone
                "keys" -> PyVal.PyList(receiver.map.keys.map { PyVal.PyStr(it) }.toMutableList())
                "values" -> PyVal.PyList(receiver.map.values.toMutableList())
                else -> throw PyRuntimeException("AttributeError: dict has no '$method'")
            }
            else -> throw PyRuntimeException("AttributeError: '${receiver.display()}' has no '$method'")
        }
    }

    private fun toIterable(value: PyVal): List<PyVal> = when (value) {
        is PyVal.PyList -> value.items.toList()
        is PyVal.PyStr -> value.v.map { PyVal.PyStr(it.toString()) }
        is PyVal.PyDict -> value.map.keys.map { PyVal.PyStr(it) }
        else -> throw PyRuntimeException("TypeError: object is not iterable")
    }

    private fun valuesEqual(a: PyVal, b: PyVal): Boolean {
        if ((a is PyVal.PyInt || a is PyVal.PyFloat || a is PyVal.PyBool) &&
            (b is PyVal.PyInt || b is PyVal.PyFloat || b is PyVal.PyBool)) {
            return a.asDouble() == b.asDouble()
        }
        return when {
            a is PyVal.PyStr && b is PyVal.PyStr -> a.v == b.v
            a is PyVal.PyNone && b is PyVal.PyNone -> true
            a is PyVal.PyList && b is PyVal.PyList ->
                a.items.size == b.items.size && a.items.indices.all { valuesEqual(a.items[it], b.items[it]) }
            else -> false
        }
    }

    private fun applyBinaryOp(l: PyVal, op: String, r: PyVal): PyVal {
        return when (op) {
            "+" -> when {
                l is PyVal.PyStr && r is PyVal.PyStr -> PyVal.PyStr(l.v + r.v)
                l is PyVal.PyList && r is PyVal.PyList -> PyVal.PyList((l.items + r.items).toMutableList(), l.isTuple)
                l is PyVal.PyFloat || r is PyVal.PyFloat -> PyVal.PyFloat(l.asDouble() + r.asDouble())
                else -> PyVal.PyInt(l.asLong() + r.asLong())
            }
            "-" -> if (l is PyVal.PyFloat || r is PyVal.PyFloat) PyVal.PyFloat(l.asDouble() - r.asDouble())
            else PyVal.PyInt(l.asLong() - r.asLong())
            "*" -> when {
                l is PyVal.PyStr && r is PyVal.PyInt -> PyVal.PyStr(l.v.repeat(r.v.toInt().coerceIn(0, 500)))
                l is PyVal.PyFloat || r is PyVal.PyFloat -> PyVal.PyFloat(l.asDouble() * r.asDouble())
                else -> PyVal.PyInt(l.asLong() * r.asLong())
            }
            "/" -> {
                val d = r.asDouble()
                if (d == 0.0) throw PyRuntimeException("ZeroDivisionError")
                PyVal.PyFloat(l.asDouble() / d)
            }
            "//" -> {
                val d = r.asLong()
                if (d == 0L) throw PyRuntimeException("ZeroDivisionError")
                PyVal.PyInt(Math.floorDiv(l.asLong(), d))
            }
            "%" -> {
                val d = r.asLong()
                if (d == 0L) throw PyRuntimeException("ZeroDivisionError")
                PyVal.PyInt(Math.floorMod(l.asLong(), d))
            }
            "**" -> PyVal.PyFloat(l.asDouble().pow(r.asDouble()))
            "==" -> PyVal.PyBool(valuesEqual(l, r))
            "!=" -> PyVal.PyBool(!valuesEqual(l, r))
            "<" -> PyVal.PyBool(compareVals(l, r) < 0)
            "<=" -> PyVal.PyBool(compareVals(l, r) <= 0)
            ">" -> PyVal.PyBool(compareVals(l, r) > 0)
            ">=" -> PyVal.PyBool(compareVals(l, r) >= 0)
            "in" -> PyVal.PyBool(containsVal(r, l))
            "not in" -> PyVal.PyBool(!containsVal(r, l))
            "is" -> PyVal.PyBool(valuesEqual(l, r))
            "is not" -> PyVal.PyBool(!valuesEqual(l, r))
            else -> throw PyRuntimeException("Unsupported operator $op")
        }
    }

    private fun compareVals(l: PyVal, r: PyVal): Int {
        if (l is PyVal.PyStr && r is PyVal.PyStr) return l.v.compareTo(r.v)
        return l.asDouble().compareTo(r.asDouble())
    }

    private fun containsVal(container: PyVal, item: PyVal): Boolean = when (container) {
        is PyVal.PyList -> container.items.any { valuesEqual(it, item) }
        is PyVal.PyStr -> item is PyVal.PyStr && item.v in container.v
        is PyVal.PyDict -> item.display() in container.map
        else -> false
    }
}

object PythonGameTemplates {
    val all: List<PythonGameTemplate> = listOf(
        PythonGameTemplate(
            id = "snake_arcade",
            title = "Neon Snake",
            description = "Classic grid snake with D-Pad / WASD controls",
            mode = PythonGameMode.ARCADE,
            code = """
import random
game_init(16, 16)
snake = [(8, 8), (7, 8), (6, 8)]
dx, dy = 1, 0
food = (12, 8)
score = 0

def update(btn):
    global dx, dy, food, score, snake
    if btn == "UP" and dy != 1:
        dx, dy = 0, -1
    elif btn == "DOWN" and dy != -1:
        dx, dy = 0, 1
    elif btn == "LEFT" and dx != 1:
        dx, dy = -1, 0
    elif btn == "RIGHT" and dx != -1:
        dx, dy = 1, 0

    hx, hy = snake[0]
    nx, ny = (hx + dx) % 16, (hy + dy) % 16
    if (nx, ny) in snake:
        game_over(f"Crashed! Final Score: {score}")
        return

    snake.insert(0, (nx, ny))
    if (nx, ny) == food:
        score += 10
        set_score(score)
        food = (random.randint(0, 15), random.randint(0, 15))
    else:
        snake.pop()

    clear("#070D1B")
    draw_circle(food[0] + 0.5, food[1] + 0.5, 0.42, "#FB7185")
    for i, seg in enumerate(snake):
        col = "#22D3EE" if i == 0 else "#34D399"
        draw_rect(seg[0] + 0.08, seg[1] + 0.08, 0.84, 0.84, col)
""".trimIndent()
        ),
        PythonGameTemplate(
            id = "star_dodger",
            title = "Star Dodger",
            description = "Dodge falling meteors & catch golden orbs",
            mode = PythonGameMode.ARCADE,
            code = """
import random
game_init(14, 14)
px = 6
score = 0
meteors = [(3, 0), (9, -4), (6, -8)]
orb = (7, 2)

def update(btn):
    global px, score, meteors, orb
    if btn == "LEFT" and px > 0:
        px -= 1
    elif btn == "RIGHT" and px < 13:
        px += 1

    new_m = []
    for mx, my in meteors:
        ny = my + 1
        if ny == 12 and mx == px:
            game_over(f"Hit by meteor! Score: {score}")
            return
        if ny > 13:
            score += 5
            new_m.append((random.randint(0, 13), 0))
        else:
            new_m.append((mx, ny))
    meteors = new_m

    ox, oy = orb
    oy += 1
    if oy == 12 and ox == px:
        score += 25
        orb = (random.randint(0, 13), 0)
    elif oy > 13:
        orb = (random.randint(0, 13), 0)
    else:
        orb = (ox, oy)

    set_score(score)
    clear("#0B132B")
    for mx, my in meteors:
        if my >= 0:
            draw_rect(mx + 0.1, my + 0.1, 0.8, 0.8, "#EF4444")
    draw_circle(orb[0] + 0.5, orb[1] + 0.5, 0.4, "#FBBF24")
    draw_rect(px + 0.05, 12.1, 0.9, 0.8, "#22D3EE")
""".trimIndent()
        ),
        PythonGameTemplate(
            id = "guess_number",
            title = "Guess Quest",
            description = "Interactive Python console guessing game",
            mode = PythonGameMode.CONSOLE,
            code = """
import random
secret = random.randint(1, 50)
tries = 0
print("=== GUESS THE SECRET NUMBER (1-50) ===")
while tries < 7:
    raw = input(f"Attempt {tries + 1}/7 - Enter guess:")
    guess = int(raw)
    tries += 1
    if guess == secret:
        pts = (8 - tries) * 20
        set_score(pts)
        print(f"YOU WIN in {tries} tries! Score: {pts}")
        break
    elif guess < secret:
        print("Too low! Aim higher.")
    else:
        print("Too high! Aim lower.")
if tries >= 7:
    print(f"Out of tries! Number was {secret}")
""".trimIndent()
        ),
        PythonGameTemplate(
            id = "math_blitz",
            title = "Math Blitz",
            description = "5-round mental math challenge in Python",
            mode = PythonGameMode.CONSOLE,
            code = """
import random
score = 0
print("=== PYTHON MATH BLITZ (5 ROUNDS) ===")
for r in range(1, 6):
    a = random.randint(4, 25)
    b = random.randint(3, 19)
    ans = int(input(f"Round {r}: What is {a} + {b}?"))
    if ans == a + b:
        score += 20
        set_score(score)
        print("Correct! +20 pts")
    else:
        print(f"Nope! Answer was {a + b}")
print(f"Final Blitz Score: {score}/100")
""".trimIndent()
        )
    )
}
