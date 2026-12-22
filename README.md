<h1 align="center">FormFill</h1>

<p align="center"><b>Fill job application forms in your own Chrome, in one tap.</b><br>
An Android app that reads the form on screen, answers it from <i>your</i> details using Groq, and leaves Submit to you.</p>

<p align="center"><img src="docs/demo.gif" width="300" alt="Tapping Fill completes a job application form"></p>

| Before | After one tap | The app |
|:---:|:---:|:---:|
| <img src="docs/form-before.png" width="260" alt="Empty form"> | <img src="docs/form-after.png" width="260" alt="Filled form, declaration left unticked"> | <img src="docs/app.png" width="260" alt="FormFill settings screen"> |

<sub>Real captures from an Android emulator, using a made-up person and the demo form in `practice/demo.html`.</sub>

## What it does

- **Fills the whole page**, including parts off screen: text, numbers, dates, dropdowns, radio buttons, checkboxes.
- **Writes the long answers**, such as "Why do you want this job?", from your experience.
- **Attaches your newest resume** when the form asks for one.
- **Learns your corrections**: hold **Fill** to reuse what you typed.
- **Works in the browser you already use**, so you stay logged in: Chrome, Brave, Edge, Samsung Internet.

## What it never does

- Press **Submit**.
- Tick a legal declaration or touch a password.
- Answer visa, salary, criminal record and similar questions unless your details cover them.

## Set up

You need an Android 9+ phone (Android 10+ for resume attaching) and a free [Groq API key](https://console.groq.com/keys).

1. **Get the app.** There is no ready-made download yet, so [build it](#build) and install the APK.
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

## Privacy

- When you tap **Fill**, the form's questions, page title and your saved details are sent to Groq. Nothing is sent otherwise.
- Your key, details and resume are stored in the app's private storage on your phone, with Android backup turned off.
- Your resume file goes only to the form you attach it to.
- The accessibility permission lets an app read and control the screen. FormFill uses it to read and fill the page when you tap Fill; read the code if you want to check.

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

## Build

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

## Licence

[MIT](LICENSE)
