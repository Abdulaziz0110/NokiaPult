package uz.pult.server

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Kalkulyator: 2+2*5, 1 500 000/12, 200+15%, sqrt(81), 2^10. */
object Calc {
    private val MC = MathContext(28, RoundingMode.HALF_EVEN)
    private val HALF = BigDecimal("0.5")
    private const val HINT = "tushunmadim. Masalan: 2+2*5, 1500000/12, 200+15%, sqrt(81)"
    private const val WRONG = "misol noto'g'ri yozilgan"
    private const val TOO_BIG = "hisoblab bo'lmadi (nolga bo'lish yoki juda katta son)"
    private val X = Regex("(?<=[0-9)])x(?=[0-9(])")
    private val PLUS_PERCENT = Regex("^(.*[0-9)])([+-])([0-9]+(?:\\.[0-9]+)?)%$")
    private val PERCENT = Regex("([0-9]+(?:\\.[0-9]+)?)%")

    fun run(arg: String): String {
        var s = arg.trim().lowercase().replace(" ", "").replace(",", ".").replace("\u00d7", "*").replace(":", "/")
            .replace("\u00f7", "/").replace("\u2212", "-")
        s = s.replace("^", "**").replace("ildiz", "sqrt").replace("\u221a", "sqrt")
        s = X.replace(s, "*")
        if (s.isEmpty() || s.length > 120) throw ToolError("misol yozing, masalan: 200+15%")
        val m = PLUS_PERCENT.find(s)
        s = if (m != null) { // 200+15% -> 200 ning ustiga 15 foiz
            "(${m.groupValues[1]})*(1${m.groupValues[2]}${m.groupValues[3]}/100)"
        } else {
            PERCENT.replace(s) { "(${it.groupValues[1]}/100)" }
        }
        val v = try {
            Parser(s).all().setScale(6, RoundingMode.HALF_EVEN)
        } catch (e: ArithmeticException) {
            throw ToolError(TOO_BIG)
        }
        if (v.precision() > 28) throw ToolError(TOO_BIG)
        return arg.trim() + " = " + show(v)
    }

    /** Kvadrat ildiz (Nyuton usuli): tayyor BigDecimal.sqrt eski Android larda yo'q. */
    private fun root(v: BigDecimal): BigDecimal {
        if (v.signum() == 0) return BigDecimal.ZERO
        val wide = MathContext(34, RoundingMode.HALF_EVEN)
        // boshlang'ich qiymat: son juda katta yoki kichik bo'lsa ham Double ga sig'adigan qilib
        val shift = (v.precision() - v.scale()) / 2 * 2
        var x = BigDecimal(Math.sqrt(v.scaleByPowerOfTen(-shift).toDouble())).scaleByPowerOfTen(shift / 2)
        repeat(6) { x = x.add(v.divide(x, wide), wide).multiply(HALF, wide) }
        return x.round(MC)
    }

    private fun show(v: BigDecimal): String {
        if (v.signum() == 0) return "0"
        val t = v.abs().toPlainString()
        val whole = thousands(t.substringBefore('.'))
        val rest = t.substringAfter('.', "").trimEnd('0')
        return (if (v.signum() < 0) "-" else "") + whole + if (rest.isEmpty()) "" else ".$rest"
    }

    /** Amallar tartibi: + -, keyin * /, ishora, daraja (o'ngdan chapga). */
    private class Parser(val s: String) {
        var i = 0
        var depth = 0

        fun all(): BigDecimal {
            val v = sum()
            if (i != s.length) throw ToolError(if (s[i].isLetter() || s[i] == '(') HINT else WRONG)
            return v
        }

        private fun eat(t: String): Boolean {
            if (!s.startsWith(t, i)) return false
            i += t.length
            return true
        }

        private fun sum(): BigDecimal {
            if (++depth > 60) throw ToolError(WRONG)
            var v = product()
            while (true) {
                v = if (eat("+")) v.add(product(), MC) else if (eat("-")) v.subtract(product(), MC) else break
            }
            depth--
            return v
        }

        private fun product(): BigDecimal {
            var v = signed()
            while (true) {
                if (s.startsWith("**", i)) break
                if (s.startsWith("//", i)) throw ToolError(HINT)
                v = if (eat("*")) {
                    v.multiply(signed(), MC)
                } else if (eat("/")) {
                    val d = signed()
                    if (d.signum() == 0) throw ToolError(if (v.signum() == 0) TOO_BIG else "nolga bo'lib bo'lmaydi")
                    v.divide(d, MC)
                } else {
                    break
                }
            }
            return v
        }

        private fun signed(): BigDecimal {
            if (++depth > 120) throw ToolError(WRONG)
            val v = if (eat("-")) signed().negate() else if (eat("+")) signed() else power()
            depth--
            return v
        }

        private fun power(): BigDecimal {
            val base = atom()
            if (!eat("**")) return base
            return pow(base, signed())
        }

        private fun pow(a: BigDecimal, b: BigDecimal): BigDecimal {
            if (b.abs() > BigDecimal(100)) throw ToolError("daraja juda katta")
            val n = b.stripTrailingZeros()
            if (n.scale() <= 0) {
                if (a.signum() == 0 && n.signum() <= 0) throw ToolError(TOO_BIG)
                val p = a.pow(n.abs().intValueExact(), MC)
                return if (n.signum() < 0) BigDecimal.ONE.divide(p, MC) else p
            }
            if (a.signum() < 0) throw ToolError(TOO_BIG)
            if (n.compareTo(HALF) == 0) return root(a)
            val d = Math.pow(a.toDouble(), b.toDouble())
            if (d.isNaN() || d.isInfinite()) throw ToolError(TOO_BIG)
            return BigDecimal(d).round(MathContext(14, RoundingMode.HALF_EVEN))
        }

        private fun atom(): BigDecimal {
            if (eat("(")) {
                val v = sum()
                if (!eat(")")) throw ToolError(WRONG)
                return v
            }
            if (eat("sqrt")) {
                // "sqrt(81)" va "√81" ikkalasi ham
                val v = atom()
                if (v.signum() < 0) throw ToolError(TOO_BIG)
                return root(v)
            }
            val from = i
            while (i < s.length && (s[i] in '0'..'9' || s[i] == '.')) i++
            if (from == i) throw ToolError(if (i < s.length && s[i].isLetter()) HINT else WRONG)
            val t = s.substring(from, i)
            if (t.count { it == '.' } > 1 || t == ".") throw ToolError(WRONG)
            return BigDecimal(if (t.startsWith(".")) "0$t" else t.trimEnd('.'))
        }
    }
}
