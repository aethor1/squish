# Squish

An Android mood tracker where your year is a board of squishy tiles. just because why not

**[Try it in your browser](https://aethor1.github.io/squish/)** or **[download the APK](https://github.com/aethor1/squish/releases/latest/download/squish.apk)** (Android 8 or newer)

| Your year | A rough day | Dark | Widget |
|---|---|---|---|
| ![Full board](screenshots/year.png) | ![March 3 marked Awful](screenshots/rough-day.png) | ![Dark theme](screenshots/dark.png) | ![Home screen widget](screenshots/widget.png) |

![The year's recap](screenshots/recap.png)

The days in these screenshots are random and completely made up

## Why I made it

i thought it'd be nice to look back on the year w/ all the notes i wrote about each day + all the pics i took

## How to use it (it's super intuitive and doesnt have anything extra so you dont really need this)

- slide across the big tile to pick one of 7 moods. The face changes as you go. Let go and it lands on the board.
- add a few words about why.
- see the photos you took on any day, and attach more, including ones that are only in Google Photos.
- drag across the board to look back through your days.
- get a recap where the tile tells you the story of your year, using your own notes and photos. On phones with Gemini Nano, the letter at the end is written on the phone.
- play your year from January, with the face acting out every day.
- put the whole year on your home screen as a widget.
- get a nightly reminder, only if today has no color or no note.
- share your year as a picture. Notes are left out.
- save and load backups.

a day ends at 4 AM, so logging at 1 AM still counts for the day you just had (for all my people with the late nights). You can also go back on any day and change the note if you want

everything stays on your phone. There's no account and the app cant even use the internet. this stays free, always. 

## How it was made 

- [Kotlin](https://kotlinlang.org) and [Jetpack Compose](https://developer.android.com/compose)
- The board is one canvas. Each tile has its own spring, which is where the wobble and the wave come from.
- Days are saved in one JSON file with [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)
- The recap letter uses [ML Kit's Prompt API](https://developers.google.com/ml-kit/genai) when the phone supports it, and a built-in letter when it doesn't
- The site is plain HTML, CSS and JavaScript
- The font is [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) ([license](licenses/BricolageGrotesque-OFL.txt))


## Run it yourself

You need [JDK 21](https://adoptium.net/temurin/releases/?version=21) and the [Android SDK](https://developer.android.com/studio) with platform 37.2. Set `ANDROID_HOME` to your SDK folder, or open the project in Android Studio.

1. Clone it
   ```sh
   git clone https://github.com/aethor1/squish.git
   cd squish
   ```
2. Install it on a connected phone or emulator
   ```sh
   ./gradlew installDebug
   ```
3. Run the tests
   ```sh
   ./gradlew testDebugUnitTest
   ```

For the site, run `python -m http.server -d docs` and open http://localhost:8000. Its tests run with `node --test tests/site.test.mjs`.

## AI use

- AI wrote all the code for this, but the ideas + design were all me