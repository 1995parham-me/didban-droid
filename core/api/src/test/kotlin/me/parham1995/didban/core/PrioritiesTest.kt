package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PrioritiesTest {
    private val phone = Network(uuid = "a", name = "Phone", priority = 100)
    private val hotel = Network(uuid = "b", name = "Hotel", priority = 10)
    private val cafe = Network(uuid = "c", name = "Cafe", priority = 0)
    private val saved = listOf(cafe, phone, hotel)

    @Test
    fun `the list is highest first`() {
        assertThat(Priorities.ordered(saved).map { it.name }).containsExactly("Phone", "Hotel", "Cafe").inOrder()
    }

    @Test
    fun `raise goes just above the next one up, lower just below the next one down`() {
        assertThat(Priorities.raise(saved, hotel)).isEqualTo(101)
        assertThat(Priorities.raise(saved, cafe)).isEqualTo(11)
        assertThat(Priorities.lower(saved, phone)).isEqualTo(9)
        assertThat(Priorities.lower(saved, hotel)).isEqualTo(-1)
    }

    @Test
    fun `nothing above the top or below the bottom`() {
        assertThat(Priorities.raise(saved, phone)).isNull()
        assertThat(Priorities.lower(saved, cafe)).isNull()
    }

    @Test
    fun `with a tie, raise moves past the network shown above`() {
        val twin = Network(uuid = "d", name = "Airport", priority = 10)
        val list = saved + twin
        // Shown: Phone 100, Airport 10, Hotel 10, Cafe 0.
        assertThat(Priorities.raise(list, hotel)).isEqualTo(11)
        assertThat(Priorities.raise(list, twin)).isEqualTo(101)
        assertThat(Priorities.lower(list, twin)).isEqualTo(9)
    }
}
