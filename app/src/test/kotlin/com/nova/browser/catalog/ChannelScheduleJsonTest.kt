package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelScheduleJsonTest {

    private val sample = """
        {"version":1,"updated":"2026-12-04","programs":[
          {"title":"ليل","start":"20:00","seconds":600,"url":"https://cdn.net/a.mp4"},
          {"title":"صباح","start":"08:00","seconds":600,"url":"https://cdn.net/b.m3u8"},
          {"start":"9:30","url":"https://cdn.net/d.mp4"},
          {"start":"25:00","url":"https://cdn.net/e.mp4"},
          {"start":"10:00","url":"javascript:alert(1)"},
          {"start":"10:30","url":"https://cdn.net/f.mp4","seconds":0}
        ]}
    """

    @Test fun `parses a channel's programmes, sorted by start`() {
        val schedule = ChannelScheduleJson.parse(sample)!!
        // 09:30, 10:30 and 20:00 survive; 25:00, the script url and the bad minute do not
        assertEquals(4, schedule.slots.size)
        assertEquals(listOf(480, 570, 630, 1200), schedule.slots.map { it.startMinute })
        assertEquals("https://cdn.net/f.mp4", schedule.slots[2].url)
        assertEquals(ChannelScheduleJson.DEFAULT_SLOT_SECONDS, schedule.slots[2].seconds)
    }

    @Test fun `a schedule with nothing playable is no schedule`() {
        assertNull(ChannelScheduleJson.parse("""{"programs":[]}"""))
        assertNull(ChannelScheduleJson.parse("""{"programs":[{"start":"25:00","url":"https://x/a.mp4"}]}"""))
        assertNull(ChannelScheduleJson.parse("not json"))
    }

    @Test fun `the older "schedule" key still reads`() {
        val schedule = ChannelScheduleJson.parse(
            """{"schedule":[{"start":"07:15","url":"https://x/a.mp4","seconds":60}]}"""
        )!!
        assertEquals(435, schedule.slots[0].startMinute)
    }

    @Test fun `seconds of day carry a schedule that does not land on the minute`() {
        assertEquals(60184, ChannelScheduleJson.secondsOfDay("16:43:04"))
        assertEquals(60184, ChannelScheduleJson.secondsOfDay(" 16:43:04 "))
        assertEquals(510 * 60, ChannelScheduleJson.secondsOfDay("08:30"))
        assertEquals(510, ChannelScheduleJson.minutesOf("08:30:59"))
        assertNull(ChannelScheduleJson.secondsOfDay("16:43:60"))
        assertNull(ChannelScheduleJson.secondsOfDay("16:43:04:01"))
        val schedule = ChannelScheduleJson.parse(
            """{"programs":[{"start":"16:43:04","url":"https://x/a.mp4","seconds":1444}]}"""
        )!!
        assertEquals(60184, schedule.slots[0].startSecond)
        assertEquals(1003, schedule.slots[0].startMinute)
    }

    @Test fun `minutes of day`() {
        assertEquals(510, ChannelScheduleJson.minutesOf("08:30"))
        assertEquals(510, ChannelScheduleJson.minutesOf(" 8:30 "))
        assertEquals(0, ChannelScheduleJson.minutesOf("00:00"))
        assertEquals(1439, ChannelScheduleJson.minutesOf("23:59"))
        assertNull(ChannelScheduleJson.minutesOf("24:00"))
        assertNull(ChannelScheduleJson.minutesOf("8"))
        assertNull(ChannelScheduleJson.minutesOf(""))
        assertNull(ChannelScheduleJson.minutesOf(null))
    }

    @Test fun `a 60-programme day with ad breaks keeps every entry`() {
        // Nelly: 30 episodes plus 30 breaks; the old 48-slot cap cut the day's last episodes.
        val programs = (0 until 60).joinToString(",") { i ->
            val minute = i * 10
            val start = "%02d:%02d".format(minute / 60, minute % 60)
            """{"title":"p$i","start":"$start","seconds":600,"url":"https://cdn.net/p$i.mp4"}"""
        }
        val schedule = ChannelScheduleJson.parse("""{"programs":[$programs]}""")!!
        assertEquals(60, schedule.slots.size)
    }

    @Test fun `a schedule survives a round trip through the cache format`() {
        val parsed = ChannelScheduleJson.parse(sample)!!
        val again = ChannelScheduleJson.parse(ChannelScheduleJson.toJson(parsed))!!
        assertEquals(
            parsed.slots.map { it.startMinute to it.url },
            again.slots.map { it.startMinute to it.url }
        )
    }
}
