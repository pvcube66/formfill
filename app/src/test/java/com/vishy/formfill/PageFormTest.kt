package com.vishy.formfill

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageFormTest {
    private fun f(id: Int, label: String, kind: String = "text", value: String = "", options: List<String> = emptyList(), max: Int = 0) =
        Field(id, label, kind, value, options, max = max)
    private val page = PageForm("Apply", "", listOf(
        f(0, "Name"), f(1, "City", value = "Pune"), f(2, "I agree to the terms", "checkbox"),
        f(3, "Gender", "select", options = listOf("Female", "Other")),
        f(4, "Languages", "checks", options = listOf("C", "C++", "Kotlin")), f(5, "Born", "date"), f(6, "Code", max = 3)))

    private fun reply(vararg fills: Pair<Int, String>) =
        JSONObject().put("fills", fills.map { mapOf("id" to it.first, "value" to it.second) }).toString()

    @Test fun offersOnlyEmptyFieldsAndNeverDeclarations() {
        assertEquals(listOf("Name", "Gender", "Languages", "Born", "Code"), page.fillable().map { it.label })
        assertEquals(emptyMap<Int, String>(), page.answers(reply(2 to "true", 1 to "Delhi"), ""))
    }

    @Test fun rejectsAnswersThatDoNotFit() {
        assertEquals(emptyMap<Int, String>(), page.answers(reply(3 to "Male", 5 to "07/04/1999", 6 to "ABCD"), ""))
        assertEquals(mapOf(4 to "C++ | Kotlin", 5 to "1999-04-07"),
            page.answers(reply(4 to "c++ | kotlin | Rust", 5 to "1999-04-07"), ""))
    }

    @Test fun linkBoxesComeFromYourDetails() {
        val form = PageForm("", "", listOf(f(0, "Portfolio / GitHub / LinkedIn"), f(1, "GitHub profile"), f(2, "Referrer's LinkedIn")))
        val me = "LinkedIn: linkedin.com/in/me\nGitHub: https://github.com/me\nPortfolio: https://me.dev"
        val got = form.answers(reply(0 to "I like building things."), me)
        assertEquals(mapOf(0 to "https://me.dev", 1 to "https://github.com/me"), got)
    }

    @Test fun aNumberPicksItsRange() {
        val years = listOf("0 - 1 year (Fresher)", "1 - 3 years", "3 - 5 years", "8+ years")
        assertEquals("1 - 3 years", Logic.inRange("2", years))
        assertEquals("8+ years", Logic.inRange("9", years))
        assertEquals(null, Logic.inRange("3", years))
        assertEquals(null, Logic.inRange("two", years))
    }

    @Test fun optionsMustSayTheSameThing() {
        assertNull(Logic.sameOption("Male", listOf("Female", "Other")))
        assertEquals("C", Logic.sameOption("C", listOf("C++", "C", "C#")))
        assertNull(Logic.sameOption("C-", listOf("C++", "C", "C#")))
        assertEquals("30 days", Logic.sameOption("30-Days", listOf("Immediate", "30 days")))
    }

    @Test fun neverGuessesLegalOrPersonalAnswers() {
        val visa = Field(0, "Will you require sponsorship for a visa?", "radio", "", listOf("Yes", "No"))
        assertEquals(true, PageForm.isUnstated(visa, "Lives in India"))
        assertEquals(false, PageForm.isUnstated(visa, "Visa sponsorship: not needed"))
        assertEquals(true, PageForm.isUnstated(Field(1, "Gender", "combo", ""), "Name: Asha"))
        assertEquals(false, PageForm.isUnstated(Field(2, "Email", "text", ""), ""))
    }

    @Test fun checkingOnlyTouchesWrittenAnswers() {
        val form = PageForm("", "", listOf(f(0, "Name"), f(1, "Why?", "long"), f(2, "Work?", "long")))
        val before = mapOf(0 to "Asha", 1 to "I like it. I led 9 teams.", 2 to "Made up.")
        assertEquals(mapOf(0 to "Asha", 1 to "I like it."), form.checked(before, reply(0 to "Bob", 1 to "I like it.")))
    }

    @Test fun removesInventedFigures() {
        val known = "Cut turn delay from 1.2 s to under 800 ms."
        assertEquals("I cut it from 1.2 seconds to 800 ms. It was hard.",
            PageForm.onlyKnownNumbers("I cut it from 1.2 seconds to 800 ms. I reduced latency by over 30%. It was hard.", known))
    }
}
