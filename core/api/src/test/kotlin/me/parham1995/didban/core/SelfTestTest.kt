package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SelfTestTest {
    @Test
    fun `each line of the script gets its colour`() {
        val lines = SelfTestOutput.parse(resource("selftest.txt"))

        assertThat(lines.map { it.kind })
            .containsExactly(
                LineKind.HEADING,
                LineKind.INFO,
                LineKind.INFO,
                LineKind.INFO,
                LineKind.HEADING,
                LineKind.PASS,
                LineKind.PASS,
                LineKind.FAIL,
                LineKind.PLAIN,
                LineKind.HEADING,
                LineKind.PLAIN,
                LineKind.PASS,
                LineKind.PLAIN,
                LineKind.HEADING,
            ).inOrder()
        assertThat(lines[8].text).isEqualTo("      -> the firewall is not loaded; run systemctl start nftables")
        assertThat(SelfTestOutput.counts(lines)).isEqualTo(3 to 1)
    }

    @Test
    fun `an indented INFO is still INFO, and a word in the middle does not count`() {
        assertThat(SelfTestOutput.kind("INFO    hy2-home       Hysteria2  NO ANSWER")).isEqualTo(LineKind.INFO)
        assertThat(SelfTestOutput.kind("  PASS  x")).isEqualTo(LineKind.PASS)
        assertThat(SelfTestOutput.kind("== some checks FAILED")).isEqualTo(LineKind.HEADING)
        assertThat(SelfTestOutput.kind("the FAIL is here")).isEqualTo(LineKind.PLAIN)
    }

    @Test
    fun `empty output has no lines`() {
        assertThat(SelfTestOutput.parse("")).isEmpty()
        assertThat(SelfTestOutput.parse("\n\n")).isEmpty()
    }
}
