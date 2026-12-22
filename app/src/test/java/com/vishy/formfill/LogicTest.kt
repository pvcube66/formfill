package com.vishy.formfill

import org.junit.Assert.assertEquals
import org.junit.Test

class LogicTest {
    private val fields = listOf(Field(0, "Name", "text", ""), Field(1, "Country", "select", ""))

    @Test fun keepsOnlyKnownNonEmptyAnswers() {
        val reply = """{"fills":[{"id":0,"value":" Asha "},{"id":1,"value":null},{"id":9,"value":"x"}]}"""
        assertEquals(mapOf(0 to "Asha"), Logic.parseFills(reply, fields))
    }

    @Test fun matchesDropdownOptions() {
        val options = listOf("Select", "India", "United States of America")
        assertEquals(1, Logic.matchOption("india", options))
        assertEquals(2, Logic.matchOption("United States", options))
        assertEquals(-1, Logic.matchOption("No", listOf("Not sure", "North")))
    }

    @Test fun spotsUnchosenDropdowns() {
        assertEquals(true, Logic.isPlaceholder("Select..."))
        assertEquals(false, Logic.isPlaceholder("India"))
    }

    @Test fun newerAnswerReplacesOlder() {
        val first = Logic.remember("Name: Asha", mapOf("Notice period" to "60 days"))
        val second = Logic.remember(first, mapOf("Notice period" to "30\ndays"))
        assertEquals("Name: Asha\n\n# Learned from your corrections\nNotice period => 30 days", second)
    }

    @Test fun longListsKeepWhatTheProfileMentions() {
        val colleges = List(200) { "Institute $it of Arts" } + "Andhra Institute of Technology"
        val field = Field(0, "College", "select", "", colleges)
        val sent = Logic.userPrompt("B.Tech, Andhra Institute of Technology", "Apply", listOf(field))
        assertEquals(true, "[\"Andhra Institute of Technology\"]" in sent)
    }

    @Test fun veryLongListsAreNotSent() {
        val long = Field(0, "College", "select", "", List(5000) { "College $it" })
        val short = Field(1, "Relocate", "select", "", listOf("Yes", "No"))
        val sent = Logic.userPrompt("Name: Asha", "Apply", listOf(long, short))
        assertEquals(false, "College 7" in sent)
        assertEquals(true, "\"Yes\"" in sent)
    }
}
