# FormFill

Fills job application forms in your own browser using your saved details and Groq.

## Set up
1. Install `FormFill.apk` on the phone.
2. Open FormFill, paste your Groq key, import your resume, correct the details.
3. Turn FormFill on under Settings > Accessibility.
   If Android says "Restricted setting": Settings > Apps > FormFill > ⋮ > Allow restricted settings.

## Use
Open a form in Chrome, tap **Fill**, check every answer, submit yourself.
Type or correct an answer and tap **Remember** to reuse it next time.

## Limits
- Checkboxes and file uploads (resume) are yours to do; Chrome does not say whether a box is ticked.
- "Remember" does not learn Yes/No buttons, for the same reason.
- Tested only on a sample form in an emulator, with a stand-in for Groq.

## Build
Phone: `JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew testPhoneDebugUnitTest assemblePhoneDebug`
Emulator: the same with `Emulator` in place of `Phone`.
Needs Android platform 37.2 (`sdkmanager "platforms;android-37.2"`).

Practice forms: `python3 -m http.server 8765 -d practice`, then `adb reverse tcp:8765 tcp:8765`.
