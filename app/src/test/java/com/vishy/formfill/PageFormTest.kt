package com.vishy.formfill

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageFormTest {
    private val scan = JSONObject("""{"frames":[
        {"frameId":0,"title":"Apply","fields":[
            {"id":0,"kind":"text","label":"Name","value":""},
            {"id":1,"kind":"text","label":"City","value":"Pune"},
            {"id":2,"kind":"checkbox","label":"I agree to the terms","value":""}]},
        {"frameId":6442450945,"title":"Inner","fields":[
            {"id":0,"kind":"select","label":"Gender","value":"","options":["Female","Other"]},
            {"id":1,"kind":"checks","label":"Languages","value":"","options":["C","C++","Kotlin"]},
            {"id":2,"kind":"date","label":"Born","value":""},
            {"id":3,"kind":"text","label":"Code","value":"","max":3}]}]}""")
    private val page = PageForm.read(scan)

    private fun reply(vararg fills: Pair<Int, String>) =
        JSONObject().put("fills", fills.map { mapOf("id" to it.first, "value" to it.second) }).toString()

    @Test fun offersOnlyEmptyFieldsAndNeverDeclarations() {
        assertEquals("Apply", page.title)
        assertEquals(listOf("Name", "Gender", "Languages", "Born", "Code"), page.fillable().map { it.field.label })
        assertEquals(1, page.declarations())
        assertEquals(emptyMap<Int, String>(), page.answers(reply(2 to "true", 1 to "Delhi"), ""))
    }

    @Test fun rejectsAnswersThatDoNotFit() {
        assertEquals(emptyMap<Int, String>(), page.answers(reply(3 to "Male", 5 to "07/04/1999", 6 to "ABCD"), ""))
        assertEquals(mapOf(4 to "C++ | Kotlin", 5 to "1999-04-07"),
            page.answers(reply(4 to "c++ | kotlin | Rust", 5 to "1999-04-07"), ""))
    }

    @Test fun sendsEachFrameOnlyItsOwnAnswers() {
        val out = page.toFrames(mapOf(0 to "Asha", 3 to "Other"))
        assertEquals("Asha", out.getJSONObject("0").getString("0"))
        assertEquals("Other", out.getJSONObject("6442450945").getString("0"))
        assertEquals(1, out.getJSONObject("0").length())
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
        val form = PageForm.read(JSONObject("""{"frames":[{"frameId":0,"fields":[
            {"id":0,"kind":"text","label":"Name","value":""},{"id":1,"kind":"long","label":"Why?","value":""},
            {"id":2,"kind":"long","label":"Work?","value":""}]}]}"""))
        val before = mapOf(0 to "Asha", 1 to "I like it. I led 9 teams.", 2 to "Made up.")
        assertEquals(mapOf(0 to "Asha", 1 to "I like it."), form.checked(before, reply(0 to "Bob", 1 to "I like it.")))
    }

    @Test fun removesInventedFigures() {
        val known = "Cut turn delay from 1.2 s to under 800 ms."
        assertEquals("I cut it from 1.2 seconds to 800 ms. It was hard.",
            PageForm.onlyKnownNumbers("I cut it from 1.2 seconds to 800 ms. I reduced latency by over 30%. It was hard.", known))
    }

    @Test fun attachesOnlyToResumeUploads() {
        val files = PageForm.read(JSONObject("""{"frames":[{"frameId":0,"fields":[
            {"id":0,"kind":"file","label":"Resume/CV* Attach resume","value":"","hint":".pdf,.doc"},
            {"id":1,"kind":"file","label":"Cover Letter Attach cover letter","value":"","hint":".pdf"},
            {"id":2,"kind":"file","label":"CV","value":"","hint":"image/png"}]}]}"""))
        assertEquals(listOf(0), files.resumes().map { it.field.id })
        assertEquals(emptyList<PageField>(), files.fillable())
    }
}
