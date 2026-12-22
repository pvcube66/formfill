package com.vishy.formfill

import org.junit.Assert.assertEquals
import org.junit.Test

class ChromePageTest {
    private fun words(t: String) = Snap("staticText", t)
    private fun box(hint: String, text: String = "", role: String = "textField") = Snap(role, text, hint, editable = true)
    private fun pick(role: String, t: String, on: Boolean = false) = Snap(role, t, checked = on)
    private fun read(vararg s: Snap) = ChromePage.read(s.toList()).map { it.field }

    @Test fun readsTextBoxes() {
        val f = read(words("Name"), box("Name *"), words("Phone"), box(""), box("City", "Pune"), box("Secret").copy(usable = false), box(""))
        assertEquals(listOf("Name *", "Phone", "City"), f.map { it.label })
        assertEquals(listOf("", "", "Pune"), f.map { it.current })
        assertEquals(true, f[0].required)
    }

    @Test fun usesTheQuestionNotThePrompt() {
        val f = read(words("Preferred name"), box("Type your response"), words("Start date"), box("MM/DD/YYYY"))
        assertEquals(listOf("Preferred name", "Start date"), f.map { it.label })
        assertEquals("MM/DD/YYYY", f[1].hint)
    }

    @Test fun keepsTheQuestionWhenTheBoxOnlyShowsASample() {
        val f = read(words("Full Name"), words("*"), box("John Doe"), words("Email"), box("Email *"))
        assertEquals(listOf("Full Name (box shows: John Doe)", "Email *"), f.map { it.label })
    }

    @Test fun knowsAFormFromAnOrdinaryPage() {
        assertEquals(false, ChromePage.isForm(listOf(words("News"), box("Search", role = "searchBox"))))
        assertEquals(false, ChromePage.isForm(listOf(words("Subscribe"), box("Email"), pick("checkBox", "Yes"))))
        assertEquals(true, ChromePage.isForm(listOf(box("Name"), box("Email"))))
    }

    @Test fun findsWhereTheResumeGoes() {
        fun at(vararg s: Snap) = ChromePage.resumeButton(s.toList())
        val button = { t: String -> Snap("button", t) }
        assertEquals(2, at(words("Resume/CV"), words("*"), button("Attach")))
        assertEquals(1, at(words("Resume *"), button("Click to attach your resume"), words("PDF, DOC, or DOCX. Max 4 MB.")))
        assertEquals(null, at(words("Resume/CV"), button("Attach"), words("Cover Letter"), button("Attach")).takeIf { it != 1 })
        assertEquals(null, at(words("Cover Letter"), button("Attach")))
        assertEquals(null, at(words("Resume"), words("vishnu.pdf"), button("Upload new file")))
        assertEquals(null, at(words("Profile photo"), button("Upload")))
    }

    @Test fun readsCustomDropdowns() {
        val f = read(
            words("Based here?"), words("*"), words("Select..."), box("Based here? Select...", role = "textFieldWithComboBox"),
            words("Gender"), words("Male"), box("Gender", role = "textFieldWithComboBox"),
            words("Country"), box("Country", role = "textFieldWithComboBox"))
        assertEquals(listOf("Based here?", "Gender", "Country"), f.map { it.label })
        assertEquals(listOf("", "Male", ""), f.map { it.current })
    }

    @Test fun aDropdownIsOnlyFilledWhenItShowsAValue() {
        fun holds(vararg s: Snap) = ChromePage.holdsValue(s.toList(), s.size - 1)
        val combo = "textFieldWithComboBox"
        assertEquals(false, holds(words("Country"), words("Select..."), box("Country", role = combo)))
        assertEquals(false, holds(words("Country"), words("Select..."), box("Country", "India", combo)))
        assertEquals(false, holds(words("Country"), box("Country", role = combo)))
        assertEquals(true, holds(words("Country"), words("+91"), box("Country", role = combo)))
        assertEquals(true, holds(words("Country"), box("Country", "India", combo)))
    }

    @Test fun readsValueAndLabelTogether() {
        val f = read(words("Years "), box("", "Years", "spinButton"), words("Years "), box("", "4, Years", "spinButton"),
            words("Country "), Snap("comboBoxSelect", "Country"), words("Country "), Snap("comboBoxSelect", "India, Country"))
        assertEquals(listOf("", "4", "", "India"), f.map { it.current })
        assertEquals(listOf("Years", "Years", "Country", "Country"), f.map { it.label })
    }

    @Test fun groupsChoicesUnderTheirQuestion() {
        val f = read(
            words("Relocate?"), pick("radioButton", "Yes", true), words("Yes"), pick("radioButton", "No"), words("No"),
            words("Notice period"), pick("radioButton", "Now"), words("Now"), pick("radioButton", "30 days"), words("30 days"),
            words("Languages"), pick("checkBox", "C"), pick("checkBox", "C++", true),
            words("LinkedIn"), box("LinkedIn"), pick("checkBox", "I agree to the terms"))
        assertEquals(listOf("Relocate?", "Notice period", "Languages", "LinkedIn", "I agree to the terms"), f.map { it.label })
        assertEquals(listOf("radio", "radio", "checks", "text", "checkbox"), f.map { it.kind })
        assertEquals(listOf("Yes", "", "C++", "", ""), f.map { it.current })
        assertEquals(listOf("Now", "30 days"), f[1].options)
        assertEquals(true, PageForm.isDeclaration(f[4]))
    }

    @Test fun picksTheRightPlaceOrNone() {
        val want = "Visakhapatnam, Andhra Pradesh, India"
        assertEquals(2, ChromePage.bestPlace(want, listOf("Visakhapatnam, Kerala, IND", "Visakhapatnam, Vizag, Andhra Pradesh, IND", "Visakhapatnam, Andhra Pradesh, IND")))
        assertEquals(-1, ChromePage.bestPlace(want, listOf("Visakhapatnam, Kerala, IND")))
        assertEquals(-1, ChromePage.bestPlace("Springfield, USA", listOf("Springfield, Ohio, USA", "Springfield, Texas, USA")))
    }
}
