package me.parham1995.didban.core

/** How a line of travel-selftest's output is shown. */
enum class LineKind {
    /** `PASS  ...`: green. */
    PASS,

    /** `FAIL  ...`: red. */
    FAIL,

    /** `INFO  ...`: neutral. */
    INFO,

    /** `== section`: a heading. */
    HEADING,

    /** Anything else: a hint (`      -> ...`) or a detail line, plain. */
    PLAIN,
}

data class OutputLine(
    val kind: LineKind,
    val text: String,
)

/** Splits travel-selftest's output into lines and colours each one. */
object SelfTestOutput {
    fun kind(line: String): LineKind {
        val head = line.trimStart()
        return when {
            head.startsWith("PASS") -> LineKind.PASS
            head.startsWith("FAIL") -> LineKind.FAIL
            head.startsWith("INFO") -> LineKind.INFO
            head.startsWith("==") -> LineKind.HEADING
            else -> LineKind.PLAIN
        }
    }

    fun parse(output: String): List<OutputLine> =
        output
            .lines()
            .dropLastWhile { it.isBlank() }
            .map { OutputLine(kind(it), it.trimEnd()) }

    /** How many checks passed and failed. */
    fun counts(lines: List<OutputLine>): Pair<Int, Int> =
        lines.count { it.kind == LineKind.PASS } to lines.count { it.kind == LineKind.FAIL }
}
