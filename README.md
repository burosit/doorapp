# Doorboard

A weather board for an old Android tablet by the front door. Landscape only, built for Android 6 and up.

It shows:

- the time and date
- the weather right now
- rain for the next 90 minutes, from MET Norway's radar forecast
- temperature and rain for each of the next 24 hours (8 on screen, swipe sideways for the rest)
- the wind for the weekday bike ride from Emdrup station to Nordhavn station and back: tailwind, headwind or
  side wind, with speed and gusts (leaving times are set in Settings)
- the cheapest times in the next 24 hours for a 4-hour wash (three options) and a 1-hour wash, with grid tariffs,
  taxes and VAT included, plus a strip of the coming 24 hours' prices. Tap the card for two pages: a timeline of
  the coming week's prices, and "When to wash": the three cheapest start times for a 1-hour wash, a 4-hour wash and
  an 8-hour wash and dry, with weekday and date
- the battery level, always (and a red banner when it's below 20% and not charging)
- things to remember: tap the card and type them on the tablet's keyboard, one per line. They stay on the
  board until you delete them, and never leave the tablet

There are four looks to choose from in Settings: Dusk, Linen, Sky and Pop. The screen can switch itself on and off on a schedule.

## Install

1. On the tablet: **Settings > Security > Unknown sources** on.
2. Download and open the newest `Doorboard.apk` from the `apk` branch of this repo, then tap Install.
3. Turn **Unknown sources** off again.
4. Open Doorboard. Settings open the first time.

## Updates

**Settings > Updates > Check for updates** downloads the newest build and opens Android's install screen.
Unknown sources must be on for that moment; the button takes you there if it's off.

## Set up

- **MET Norway's terms.** The forecast is free, but a person has to read and accept the terms first:
  https://docs.api.met.no/doc/TermsOfService . Tick the box in settings and add your email.
- **Screen schedule.** Add the times when the screen should stay on. At the start of each time the app switches the
  screen on by itself. Outside the times the screen goes dark, or dims to a clock if you choose that.
- **For the screen to switch itself on:** Settings > Security > Screen lock > None.
- **So it goes dark soon after a time ends:** Settings > Display > Sleep > 1 minute.

Keeping a tablet plugged in all the time wears the battery. Stop using it if the back bulges or the screen lifts.

## What the app sends, and where

- **api.met.no**, for the weather: the location (at most 4 decimals) and, in the request header, the contact email
  MET's terms ask for. Only while the board is showing.
- **stromligning.dk**, for electricity prices, at most once an hour while the board is showing: the electricity
  plan picked in Settings, and the location (at most 4 decimals) once, to find the grid company.
- **raw.githubusercontent.com**, only when you tap Check for updates: nothing about you.

No accounts, no tracking, no ads. The app makes outgoing requests only and can't be reached from the internet.
It asks for no camera, microphone, location, contacts or file access. Its permissions are internet, keeping the
screen awake, starting after a restart, switching the screen on, and (on Android 8 and newer) installing its own update.

## Build

Every push to `main` builds the APK on GitHub Actions and puts it, with `version.json`, on the `apk` branch.

The signing key is kept in this repo (`signing/doorboard.p12`), so every build installs as an update over the one
before. Because the repo is public, anyone could sign an app file with it. That only matters if you install an app
file yourself from somewhere else: the update button only downloads from this repo, which only its owner can change.

## Credits

- Weather data from MET Norway (api.met.no), licensed under CC BY 4.0
  (https://creativecommons.org/licenses/by/4.0/). Shown as graphs and rounded, otherwise unchanged.
  Doorboard is not made by or linked to MET Norway, NRK or Yr.
- Electricity prices from Strømligning (https://stromligning.dk), under CC BY-NC 4.0, for personal non-commercial
  use. Prices after the published day-ahead prices are Strømligning's forecast, marked "est." on the board.
- Fonts: Manrope, DM Sans, Fraunces, Figtree and Plus Jakarta Sans, under the SIL Open Font License
  (copies in `app/src/main/assets/licenses`).
