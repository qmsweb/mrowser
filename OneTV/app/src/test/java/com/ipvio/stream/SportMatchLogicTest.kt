package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SportMatchLogicTest {
    private class T(name: String, short: String = name) {
        val keys = SportMatchLogic.keys(name, short)
        val strong = SportMatchLogic.strongKeys(name, short)
    }

    private fun match(show: String, home: T, away: T, diff: Long? = null) =
        SportMatchLogic.matches(SportMatchLogic.norm(show), home.keys, away.keys, home.strong, away.strong, diff)

    @Test fun germanCityNamesMatchEnglishTeamNames() {
        assertTrue(match("Bundesliga: 1. FC Köln – Bayern München", T("FC Cologne", "Cologne"), T("Bayern Munich", "Bayern")))
    }

    @Test fun spellingWithUeMatchesTheUmlaut() {
        assertTrue(match("FC Bayern Muenchen - Borussia Moenchengladbach", T("Bayern Munich", "Bayern"), T("Borussia Monchengladbach", "Gladbach")))
    }

    @Test fun commonShortFormsMatch() {
        assertTrue(match("Live: Man Utd v Spurs", T("Manchester United", "Man United"), T("Tottenham Hotspur", "Tottenham")))
        assertTrue(match("PSG - Olympique Marseille", T("Paris Saint-Germain", "PSG"), T("Marseille")))
    }

    @Test fun oneTeamIsEnoughOnlyAtTheSameStartTime() {
        val home = T("Borussia Dortmund", "Dortmund")
        val away = T("VfL Wolfsburg", "Wolfsburg")
        assertTrue(match("Live: Borussia Dortmund", home, away, diff = 5 * 60L))
        assertFalse(match("Live: Borussia Dortmund", home, away, diff = 2 * 3600L))
        assertFalse(match("Live: Borussia Dortmund", home, away, diff = null))
    }

    @Test fun generalWordsAloneDoNotMatch() {
        val home = T("Real Madrid", "Real Madrid")
        val away = T("Manchester City", "Man City")
        // "Real" and "City" alone name no team
        assertFalse(match("Real Life City", home, away, diff = 0L))
        assertTrue(match("Real Madrid - Man City", home, away))
    }

    @Test fun otherGameOfTheLeagueDoesNotMatch() {
        assertFalse(match("Bundesliga: Werder Bremen - VfL Wolfsburg", T("Bayern Munich", "Bayern"), T("Borussia Dortmund", "Dortmund")))
    }

    @Test fun coreNameDropsClubWordsAndNumbers() {
        assertEquals("koln", SportMatchLogic.core("1. FC Köln"))
        assertEquals("hoffenheim", SportMatchLogic.core("TSG 1899 Hoffenheim"))
        assertEquals("", SportMatchLogic.core("FC Real"))
    }

    @Test fun normFoldsAccentsSharpSAndUmlautSpellings() {
        assertEquals(SportMatchLogic.norm("Fußball München"), SportMatchLogic.norm("Fussball Muenchen"))
        assertEquals("atletico", SportMatchLogic.norm("Atlético"))
    }
}
