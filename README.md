<!--
DRAFT. Before you ship on Phantom:
1. Rewrite this in your own words. Phantom turns down AI-written READMEs: https://phantom.hackclub.com/guides/readme
2. Fill in every "YOUR WORDS" spot.
3. Delete this comment.
-->

# Squish

An Android mood tracker where your year is a board of squishy tiles.

**[Try it in your browser](https://aethor1.github.io/squish/)** or **[download the APK](https://aethor1.github.io/squish/squish.apk)** (Android 8 or newer)

| Your year | A rough day | Dark | Widget |
|---|---|---|---|
| ![Full board](screenshots/year.png) | ![March 3 marked Awful](screenshots/rough-day.png) | ![Dark theme](screenshots/dark.png) | ![Home screen widget](screenshots/widget.png) |

![Sliding across the tile and letting go](screenshots/squish.gif)

![Four pages of the year recap](screenshots/recap.png)

The days in these screenshots are made up.

## Why I made it

> **YOUR WORDS:** What made you want this? You found the idea in [this reel](https://www.instagram.com/reel/Dhi3yHwCCq-/).

## What it does

- Slide across the big tile to pick one of 7 moods. The face changes as you go. Let go and it lands on the board.
- Add a few words about why.
- See the photos you took on any day, and attach more, including ones that are only in Google Photos.
- Drag across the board to look back through your days.
- Get a recap where the tile tells you the story of your year, using your own notes and photos. On phones with Gemini Nano, the letter at the end is written on the phone.
- Play your year from January, with the face acting out every day.
- Put the whole year on your home screen as a widget.
- Get a nightly reminder, only if today is still blank.
- Share your year as a picture. Notes are left out.
- Save and load backups.

A day ends at 4 AM, so logging at 1 AM still counts for the day you just had.

Everything stays on your phone. There's no account and the app can't use the internet.

## How it was made

- [Kotlin](https://kotlinlang.org) and [Jetpack Compose](https://developer.android.com/compose)
- The board is one canvas. Each tile has its own spring, which is where the wobble and the wave come from.
- Days are saved in one JSON file with [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization)
- The recap letter uses [ML Kit's Prompt API](https://developers.google.com/ml-kit/genai) when the phone supports it, and a built-in letter when it doesn't
- The site is plain HTML, CSS and JavaScript
- The font is [Bricolage Grotesque](https://github.com/ateliertriay/bricolage) ([license](licenses/BricolageGrotesque-OFL.txt))

> **YOUR WORDS:** What was hard? What did you change or fix after trying it? What would you do next?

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

For the site, open `docs/index.html` in a browser.

## AI use

> **YOUR WORDS:** Say plainly what AI did here and what you did. Phantom asks the same question when you ship, and its reviewers check the code.
