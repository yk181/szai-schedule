package cn.edu.szai.schedule.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekGridLayoutTest {
    private fun course(name: String, start: Int, end: Int, week: Int = 16, day: Int = 2) =
        Course(name = name, dayOfWeek = day, startSection = start, endSection = end, weeks = listOf(week))

    @Test
    fun selectedWeekWinsEvenWhenAnOlderCourseStartsEarlier() {
        val actual = course("手绘", 2, 4)
        val older = course("模型", 1, 2, week = 15)
        val later = course("设计", 4, 6, week = 17)
        val courses = listOf(older, actual, later)

        val selected = buildWeekGrid(courses, 16, 7, 12, showOtherWeeks = true).single()
        assertEquals(listOf(actual), selected.courses)
        assertEquals(2, selected.startSection)
        assertEquals(4, selected.endSection)
        assertFalse(selected.isOtherWeek)
        assertEquals(listOf(older), buildWeekGrid(courses, 15, 7, 12).single().courses)
    }

    @Test
    fun otherWeeksAreOptInAndRepeatedTuesdaySlotsShareOneCard() {
        val first = course("周二上午", 1, 5, week = 13)
        val second = course("周二调课", 1, 4, week = 15)
        val third = course("周二下午", 8, 9, week = 2)
        val courses = listOf(third, second, first)
        assertTrue(buildWeekGrid(courses, 16, 7, 12).isEmpty())

        val cards = buildWeekGrid(courses, 16, 7, 12, showOtherWeeks = true)
        assertEquals(2, cards.size)
        assertTrue(cards.all { it.isOtherWeek })
        assertEquals(listOf(first, second), cards.first().courses)
        assertEquals(5, cards.first().endSection)
        assertEquals(listOf(third), cards.last().courses)
    }

    @Test
    fun partialOverlapsFormOneGroupButAdjacentPeriodsAndOtherDaysDoNot() {
        val first = course("A", 1, 2)
        val second = course("B", 2, 3)
        val third = course("C", 3, 4)
        val next = course("D", 5, 6)
        val tomorrow = course("E", 1, 2, day = 3)
        val cards = buildWeekGrid(listOf(tomorrow, next, third, first, second), 16, 7, 12)
        assertEquals(3, cards.size)
        assertEquals(listOf(first, second, third), cards[0].courses)
        assertEquals(1, cards[0].startSection)
        assertEquals(4, cards[0].endSection)
        assertEquals(listOf(next), cards[1].courses)
        assertEquals(listOf(tomorrow), cards[2].courses)
    }

    @Test
    fun hiddenEveningClassesNeverMoveToTheLastVisiblePeriod() {
        val partial = course("跨界", 7, 10)
        val courses = listOf(
            partial, course("晚课", 11, 12), course("其他周晚课", 9, 10, week = 4),
            course("周六", 2, 4, day = 6), course("无效", 3, 1), course("无效日期", 1, 1, day = 0)
        )
        val card = buildWeekGrid(courses, 16, 5, 8, showOtherWeeks = true).single()
        assertEquals(listOf(partial), card.courses)
        assertEquals(8, card.endSection)
        assertEquals(10, card.courses.single().endSection)
    }
}
