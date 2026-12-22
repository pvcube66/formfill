<p align="center">
  <img src="docs/banner.svg" alt="FormFill: one tap fills the job application in your own browser" width="100%">
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-2B5CD3.svg" alt="Licence: MIT"></a>
  <img src="https://img.shields.io/badge/Android-9%2B-3DDC84.svg?logo=android&logoColor=white" alt="Android 9 or later">
  <img src="https://img.shields.io/badge/Kotlin-native-7F52FF.svg?logo=kotlin&logoColor=white" alt="Written in Kotlin">
  <img src="https://img.shields.io/badge/AI-Groq-F55036.svg" alt="Uses Groq">
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#set-up-on-your-phone">Set up</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#build-and-test">Build</a>
</p>

---

**FormFill** fills job application forms on your Android phone, in the browser you already use. It reads the form on screen, answers from **your** details with **your** Groq key, attaches your newest resume and leaves **Submit** to you.

## Features

| | |
|:--|:--|
| ⚡ **One tap, whole page** | Text, numbers, dates, dropdowns, radio buttons and checkboxes, including the parts you have not scrolled to yet. |
| ✍️ **Writes the long answers** | "Why do you want this job?" is drafted from your experience, never invented. |
| 📄 **Attaches your resume** | The newest PDF in the folder you choose, so you never re-upload an updated CV. |
| 🔗 **Fills your links** | Portfolio, GitHub and LinkedIn boxes get the links from your details. |
| 🧠 **Learns your corrections** | Fix an answer, then hold **Fill**. It is reused next time. |
| 🔒 **Careful by design** | Never presses **Submit**, never ticks a legal declaration, never touches a password. |
| 🌐 **Your own browser** | Chrome, Brave, Edge and Samsung Internet, so you stay logged in to job sites. |

## How it works

1. **Switch on** *Show the Fill button* in the FormFill app.
2. **Open a form** in your browser. A small **Fill** button stays on screen.
3. **Tap Fill**, check every answer, complete what is left, and submit it yourself.

## See it working

<table>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/form-before.png" width="100%" alt="An empty job application form with the Fill button">
      <br><sub><b>Before</b>: an empty application, with the Fill button</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/form-after.png" width="100%" alt="The same form filled in, with the declaration left unticked">
      <br><sub><b>After one tap</b>: filled in, declaration left for you</sub>
    </td>
  </tr>
  <tr>
    <td colspan="2" align="center" valign="top">
      <img src="docs/demo.gif" width="300" alt="Tapping Fill fills a job application">
      <br><sub><b>The whole thing</b>, recorded on an emulator</sub>
    </td>
  </tr>
  <tr>
    <td colspan="2" align="center" valign="top">
      <img src="docs/app.png" width="300" alt="The FormFill settings screen">
      <br><sub><b>The app</b>: your key, your details, the Fill button switch</sub>
    </td>
  </tr>
</table>

<sub>Captured on an Android emulator. The person and details are made up, and the form is <code>practice/demo.html</code>.</sub>

---

## Set up on your phone

You need an Android 9+ phone (Android 10+ for resume attaching) and a free [Groq API key](https://console.groq.com/keys).

1. **Get the app.** There is no ready-made download yet, so [build it](#-build-and-test) and install the APK.
2. **Open FormFill** and paste your Groq key.
3. **Add your details**, one per line, or tap **Import resume (PDF)** and correct the result. Tap **Save**.

   ```
   Full name: Alex Kumar
   Email: alex.kumar@example.com
   Phone: +91 90000 00000
   Location: Pune, Maharashtra, India
   LinkedIn: https://linkedin.com/in/alex-example
   GitHub: https://github.com/alex-example
   Portfolio: https://alex.example.com
   Notice period: 30 days
   ```

4. **Choose your resume folder** (optional), for example `Documents/Resume`. The newest PDF in it gets attached.
5. **Turn on FormFill** under Settings > Accessibility.

## Use

1. Switch on **Show the Fill button** in the app.
2. Open a form in your browser and tap **Fill**.
3. Check every answer, complete what is left, and submit yourself.

Switch the button off when you are done.

---

## Privacy

- When you tap **Fill**, the form's questions, page title and your saved details are sent to Groq. Nothing is sent otherwise.
- Your key, details and resume are stored in the app's private storage on your phone, with Android backup turned off.
- Your resume file goes only to the form you attach it to.
- The accessibility permission lets an app read and control the screen. FormFill uses it to read and fill the page when you tap Fill; read the code if you want to check.

---

## 🧰 Tech stack

- Kotlin, native Android, no web view
- Android Accessibility Service to read and fill the page
- Groq: `openai/gpt-oss-120b` to answer, `qwen/qwen3.8-27b` to check and retry
- Gradle

## Tech stack

- Kotlin, native Android, no embedded browser
- Android Accessibility Service to read and fill the page
- Groq: `openai/gpt-oss-120b` for answers, `qwen/qwen3.8-27b` to check and retry

## Troubleshooting

| Problem | Try |
|---|---|
| Android says **Restricted setting** | Settings > Apps > FormFill > ⋮ > Allow restricted settings |
| Play Protect blocks the install | Expected for a self-built app; install over `adb` |
| Button shows but does nothing (seen on Xiaomi) | Settings > Apps > FormFill: turn on **Autostart** and set Battery saver to **No restrictions**. Not yet confirmed to cure it |
| A form takes a while | Groq's free plan has a per-minute limit, so FormFill waits and retries |

## Limits

- One page at a time: tap **Next** yourself, then **Fill** again.
- Month, week and time boxes are yours to do.
- Some custom dropdowns are missed, so always check the result.
- Tried on the practice forms, live Greenhouse and Lever forms, and one real Xiaomi phone. Not yet tried on Workday, Naukri, Google or Microsoft Forms, or government portals.

## Build and test

Needs JDK 17, the Android SDK (platform 36) and a phone with debugging on.

---

## 📝 Fills the whole form

Text, numbers, dates, dropdowns, radio buttons and checkboxes, including parts off screen. Long answers such as "Why do you want this job?" are written from your experience.

## 📄 Resume and links

Attaches the newest PDF in the folder you choose. Portfolio, GitHub and LinkedIn boxes get the links straight from your details.

## 🧠 Learns your corrections

Fix an answer, then hold **Fill**. It is reused next time.

## 🔒 Careful by design

It never presses **Submit**, ticks a legal declaration or touches a password. Visa, salary, criminal record and similar questions are answered only if your details cover them.

## 🌐 Your own browser

Works in Chrome, Brave, Edge and Samsung Internet, so you stay logged in to job sites.

---

## 📱 Set up on your phone

You need an Android 9+ phone (Android 10+ for resume attaching) and a free [Groq API key](https://console.groq.com/keys).

1. **Get the app.** There is no ready-made download yet, so [build it](#-build-and-test) and install the APK.
2. **Open FormFill** and paste your Groq key.
3. **Add your details**, one per line, or tap **Import resume (PDF)** and correct the result. Tap **Save**.

   ```
   Full name: Alex Kumar
   Email: alex.kumar@example.com
   Phone: +91 90000 00000
   Location: Pune, Maharashtra, India
   LinkedIn: https://linkedin.com/in/alex-example
   GitHub: https://github.com/alex-example
   Portfolio: https://alex.example.com
   Notice period: 30 days
   ```

4. **Choose your resume folder** (optional), for example `Documents/Resume`. The newest PDF in it gets attached.
5. **Turn on FormFill** under Settings > Accessibility.

### Use

1. Switch on **Show the Fill button** in the app.
2. Open a form in your browser and tap **Fill**.
3. Check every answer, complete what is left, and submit yourself.

Switch the button off when you are done.

---

## 🔐 Privacy

- When you tap **Fill**, the form's questions, page title and your saved details are sent to Groq. Nothing is sent otherwise.
- Your key, details and resume are stored in the app's private storage on your phone, with Android backup turned off.
- Your resume file goes only to the form you attach it to.
- The accessibility permission lets an app read and control the screen. FormFill uses it to read and fill the page when you tap Fill; read the code if you want to check.

---

## 🧰 Tech stack

- Kotlin, native Android, no web view
- Android Accessibility Service to read and fill the page
- Groq: `openai/gpt-oss-120b` to answer, `qwen/qwen3.8-27b` to check and retry
- Gradle

## 🩹 Troubleshooting

| Problem | Try |
|---|---|
| Android says **Restricted setting** | Settings > Apps > FormFill > ⋮ > Allow restricted settings |
| Play Protect blocks the install | Expected for a self-built app; install over `adb` |
| Button shows but does nothing (seen on Xiaomi) | Settings > Apps > FormFill: turn on **Autostart** and set Battery saver to **No restrictions**. Not yet confirmed to cure it |
| A form takes a while | Groq's free plan has a per-minute limit, so FormFill waits and retries |

## 🚧 Limits

- One page at a time: tap **Next** yourself, then **Fill** again.
- Month, week and time boxes are yours to do.
- Some custom dropdowns are missed, so always check the result.
- Tried on the practice forms, live Greenhouse and Lever forms, and one real Xiaomi phone. Not yet tried on Workday, Naukri, Google or Microsoft Forms, or government portals.

## 🔨 Build and test

Needs JDK 17 and the Android SDK (platform 36).

```sh
./gradlew testDebugUnitTest assembleRelease
adb install app/build/outputs/apk/release/*.apk
```

`assembleDebug` makes a build that records each field and its answer, for finding bugs.

Practice forms:

```sh
python3 -m http.server 8765 -d practice
adb reverse tcp:8765 tcp:8765      # then open http://localhost:8765/demo.html on the phone
python3 practice/fake_groq.py      # optional stand-in for Groq
```

## Contributing

Issues and pull requests are welcome.

## Contributing

Issues and pull requests are welcome.

## Licence

[MIT](LICENSE). Use it, change it, share it, with the copyright notice kept.
