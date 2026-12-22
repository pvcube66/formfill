<p align="center">
  <img src="docs/logo.svg" width="96" alt="FormFill logo">
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="Licence: MIT"></a>
  <img src="https://img.shields.io/badge/Android-9%2B-3DDC84.svg?logo=android&logoColor=white" alt="Android 9 or later">
  <img src="https://img.shields.io/badge/Kotlin-7F52FF.svg?logo=kotlin&logoColor=white" alt="Written in Kotlin">
  <img src="https://img.shields.io/badge/AI-Groq-F55036.svg" alt="Uses Groq">
</p>

---

# FormFill

**Open-source, one-tap job application filling for Android.**

FormFill reads the form open in your own Chrome, answers it from your saved details using your own Groq key, fills every kind of box, attaches your newest resume and leaves **Submit** to you. An open-source take on browser autofill agents, built for job hunting on a phone.

**[Screenshots](#-screenshots)** · **[Quick Start](#-quick-start)** · **[Set up](#-set-up-on-your-phone)** · **[Privacy](#-privacy)** · **[Limits](#-limits)**

---

## 📸 Screenshots

Click any screenshot for the full-size view.

<table>
  <tr>
    <td width="50%" align="center" valign="top">
      <a href="docs/demo.gif"><img src="docs/demo.gif" width="70%" alt="Tapping Fill completes a form"></a><br>
      <sub><b>Fill</b>: one tap, whole page</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <a href="docs/app.png"><img src="docs/app.png" width="70%" alt="FormFill settings screen"></a><br>
      <sub><b>Your details</b>: key, details, resume folder and the on/off switch</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center" valign="top">
      <a href="docs/form-before.png"><img src="docs/form-before.png" width="70%" alt="Empty job application form"></a><br>
      <sub><b>Before</b>: an empty application</sub>
    </td>
    <td width="50%" align="center" valign="top">
      <a href="docs/form-after.png"><img src="docs/form-after.png" width="70%" alt="Filled form with the declaration left unticked"></a><br>
      <sub><b>After</b>: filled, with the declaration left for you</sub>
    </td>
  </tr>
</table>

<sub>Real captures from an Android emulator, using a made-up person and the demo form in <code>practice/demo.html</code>.</sub>

---

## 🚀 Quick Start

```sh
git clone https://github.com/pvcube66/formfill.git
cd formfill
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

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

## License

This repository's source code is available under the [MIT licence](LICENSE).
