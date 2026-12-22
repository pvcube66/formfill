# FormFill

Fills job application forms in Chrome using your saved details and Groq.

## Set up
1. Build the app (see **Build** below) and install the APK on the phone. Android 9 or later.
2. Get a free API key at https://console.groq.com/keys.
3. Open FormFill, paste the key, import your resume, correct the details, tap **Save**.
   Write one detail per line, such as `Email: you@example.com`. Links are read from lines starting `LinkedIn:`, `GitHub:` or `Portfolio:`.
4. Turn FormFill on under Settings > Accessibility.
   If Android says "Restricted setting": Settings > Apps > FormFill > ⋮ > Allow restricted settings.

## Use
1. Open a form in Chrome (also Brave, Edge or Samsung Internet). Switch on **Show the Fill button** in the FormFill app; a small Fill button then stays on screen until you switch it off. Tap it on a form.
2. Check every answer, complete what was left, and submit yourself. To have your resume attached, keep it in its own folder (such as Documents/Resume) and tap **Choose your resume folder** in FormFill once. The newest PDF in that folder is attached.
3. Typed or corrected an answer? Hold **Fill** to reuse it next time.

It fills text, numbers, dates, dropdowns, radio buttons and checkboxes on the whole page, including parts off screen.
It never submits, never ticks legal declarations and skips passwords.
Sensitive questions (visa, salary, criminal record and similar) are answered only if your details cover them.

## Limits
- One page at a time: tap Next yourself, then Fill again.
- Month, week and time boxes are yours to do. Attaching a resume needs Android 10 or later.
- Groq's free plan has a per-minute limit, so forms filled back to back may pause to wait.
- Tested in an emulator with Chrome 113, on the practice forms and on live Greenhouse and Lever forms (not submitted).
  Tried on one real phone (Xiaomi). Xiaomi phones may freeze the app so the button stops responding.
  Not yet tested on other browsers, Workday, Naukri, Google/Microsoft Forms or government portals.

## Build
`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew testDebugUnitTest assembleRelease`
Use `assembleDebug` for a build that logs each field and its answer.

Practice forms: `python3 -m http.server 8765 -d practice`, then `adb reverse tcp:8765 tcp:8765`.
Stand-in for Groq: `python3 practice/fake_groq.py`.
