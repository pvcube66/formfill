# FormFill

Fills job application forms in Chrome using your saved details and Groq.

## Set up
1. Install `FormFill.apk` on the phone.
2. Open FormFill, paste your Groq key, import your resume, correct the details, tap **Save**.
3. Turn FormFill on under Settings > Accessibility.
   If Android says "Restricted setting": Settings > Apps > FormFill > ⋮ > Allow restricted settings.

## Use
1. Open a form in Chrome (also Brave, Edge or Samsung Internet). A small **Fill** button appears only on pages with a form; tap it.
2. Check every answer, complete what was left, attach your resume, and submit yourself.
3. Typed or corrected an answer? Hold **Fill** to reuse it next time.

It fills text, numbers, dates, dropdowns, radio buttons and checkboxes on the whole page, including parts off screen.
It never submits, never ticks legal declarations and skips passwords.
Sensitive questions (visa, salary, criminal record and similar) are answered only if your details cover them.

## Limits
- One page at a time: tap Next yourself, then Fill again.
- Resume upload, and month, week and time boxes, are yours to do.
- Groq's free plan has a per-minute limit, so forms filled back to back may pause to wait.
- Tested in an emulator with Chrome 113, on the practice forms and on live Greenhouse and Lever forms (not submitted).
  Not yet tested on a real phone, other browsers, Workday, Naukri, Google/Microsoft Forms or government portals.

## Build
`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew testDebugUnitTest assembleRelease`
Use `assembleDebug` for a build that logs each field and its answer.

Practice forms: `python3 -m http.server 8765 -d practice`, then `adb reverse tcp:8765 tcp:8765`.
Stand-in for Groq: `python3 practice/fake_groq.py`.
