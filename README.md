# FormFill

Fills job application forms in your own browser using your saved details and Groq.

## Set up
1. Install `FormFill.apk` on the phone.
2. Open FormFill, paste your Groq key, import your resume, correct the details.
3. Turn FormFill on under Settings > Accessibility.
   If Android says "Restricted setting": Settings > Apps > FormFill > ⋮ > Allow restricted settings.

## Use
**Built-in browser (fastest):** in FormFill tap **Open form browser**, or share a form link to FormFill, then tap **Fill**.
It fills text, dates, dropdowns, radio buttons and checkboxes on the whole page at once.
It never submits, and leaves legal declarations and passwords to you.

**Backup, inside Chrome:** open a form, tap **Fill**, check every answer, submit yourself.
Type or correct an answer and tap **Remember** to reuse it next time.

## Limits
- In Chrome, checkboxes and file uploads (resume) are yours to do; Chrome does not say whether a box is ticked.
- "Remember" does not learn Yes/No buttons, for the same reason.
- The built-in browser does not yet turn pages, attach files or handle custom-made dropdowns and calendars.
- Tested only on sample forms in an emulator, with a stand-in for Groq.

## Build
Phone: `JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew testPhoneDebugUnitTest assemblePhoneRelease`
Emulator: the same with `Emulator` in place of `Phone`. Use `Debug` in place of `Release` for test logging.
Needs Android platform 37.2 (`sdkmanager "platforms;android-37.2"`).

Practice forms: `python3 -m http.server 8765 -d practice`, then `adb reverse tcp:8765 tcp:8765`.
Page-script checks: `practice/check.sh`. Stand-in for Groq: `python3 practice/fake_groq.py`.
