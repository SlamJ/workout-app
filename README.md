# Stadig

An Android app for strength, balance, yoga and walking without equipment, to grow old without being held back by your body. Stadig is Swedish for steady. There is no account. It goes online only to look for updates, only to GitHub, and you can turn that off.

- **You pick the days**, such as Monday, Wednesday and Friday. The app suggests how many: three to begin with, then two to four, depending on what you kept up over the last four weeks.
- **It picks the session.** Strength and yoga take turns, with a day between two strength days. With fewer than four sessions a week, strength comes first until it had two days. You press Start.
- **It does the progression.** Eight ladders of exercises (legs, push, hips, upper back, core, balance, calves, getting up from the floor) and six yoga levels. After each exercise you say how it felt, and it says what you do next time.
- **Moving pictures** of every exercise and pose.
- **Warm-up and cool-down** around every strength session: seven gentle moves before, four stretches after. The ten-minute session has two moves.
- **Ten minutes** when time is short: one round of what you did longest ago, or a thinned-out yoga level.
- **Not this one**: swap, leave out or pause an exercise, or switch off kneeling, weight on your hands, deep knee bends or rounding your back (for osteoporosis). An easier one stands in and your progress waits.
- **Walking** with a timer, steps and a weekly goal.
- **A resistance band**, if you have one: five pulling exercises for the upper back.
- **A reminder** on your days, at a time you pick, unless you have already trained.
- **Monthly check**: chair stands, one-leg stand, getting up from the floor, reaching for your toes. This shows whether it works.

## How you move up

| After an exercise | Next time |
| - | - |
| Easy | 2 more, or 10 seconds longer |
| Just right | 1 more, or 5 seconds longer |
| Hard | the same |
| Less than the target | the same; the second time in a row a bit less, or one step back |
| It hurt | one step back |
| At the top of a step, easy once or just right twice | the next exercise |
| Three weeks away | 20% less |
| Six weeks away | one step back |

The rules are in `Progress.kt`, the exercises in `Program.kt`.

## Battery

- A walk keeps only the moment it began. Steps come from the phone's own low-power step counter, in batches of up to five minutes, and only during a walk. There is no GPS and no wake lock. A forgotten walk stops counting after four hours.
- The reminder wakes the phone only on your days, for a moment.
- Without a reminder or a walk, nothing runs in the background. It looks for updates only while it is open.
- In a session the screen stays on, but not when nothing has happened for ten minutes.

## Install

Download `stadig.apk` from the newest release on GitHub and open it. It needs Android 13 or newer.

When you open the app and there is a new version, a popup says so. Tap Update. You can turn this off under Settings.

Android installs an update from inside an app only if that app has "Install unknown apps" switched on. The switch is separate for each app: on for Stadig, it stays off for the browser and everything else, and Stadig only accepts its own updates.

## Build

Needs Linux with podman.

```
tools/build-apk.sh      # makes dist/stadig.apk, for Android 13 or newer
```

**Back up `stadig.keystore` and `keystore.properties`.** The first build creates them and git ignores them. Android only installs an update signed with the same key. The version is the number of commits, so commit first.

## Release

Commit first: the version is 1.0. and the number of commits.

```
V=v1.0.$(git rev-list --count HEAD)
tools/build-apk.sh && git push origin main && gh release create "$V" dist/stadig.apk --target "$(git rev-parse HEAD)" --title "Stadig ${V#v}"
```

## Test

```
tools/gradle.sh testDebugUnitTest
tools/emulator.sh       # starts a test phone, needs /dev/kvm
tools/figures.sh        # draws all pictures on sheets in build/
```

## Add exercises or equipment

Add a step or a ladder in `Program.kt` and a picture with the same id in `app/src/main/assets/figures.txt`, which explains its own format. Never change the id of a step: saved progress points to it.

## How far to trust it

The program was written by AI and checked by AI against the sources below, partly from summaries of them. No trainer or physiotherapist has checked it. The exact starting amounts, step sizes and the order of the ladders are common training practice, not something a study has shown.

| What the app does | Why |
| - | - |
| Two strength days a week, all big muscle groups | [WHO](https://www.ncbi.nlm.nih.gov/books/NBK566048/), [ACSM 2026](https://acsm.org/resistance-training-guidelines-update-2026/) |
| 2 rounds, 3 if you want, and "just right" stops before you have to | ACSM 2026: 2 to 3 sets for strength, and training to failure is not needed. Its 80% loads are out of reach without equipment. |
| Three days a week to begin with | Two strength days and one yoga day meet the advice above and below. When to suggest more or fewer is our own rule of thumb. |
| Balance in every strength session and in yoga from level 2 | WHO: balance and strength on 3 or more days a week for older adults. [Cochrane](https://pubmed.ncbi.nlm.nih.gov/30703272/): balance and functional exercise means 24% fewer falls. |
| Slowly down, briskly up in the first squats | [Balachandran 2022](https://pmc.ncbi.nlm.nih.gov/articles/PMC9096601/): fast lifting helps daily function a little more. The certainty is low. |
| 150 minutes of walking | WHO: 150 to 300 minutes of moderate activity |
| Stretches of 30 seconds | [ACSM](https://www.acsm.org/blog-detail/acsm-certified-blog/2021/03/18/stretching-and-flexibility-guidelines-update): 10 to 30 seconds, 30 to 60 for older people |
| Less after three weeks away | [Four weeks off](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11341597/) cost older adults measurable strength. Three weeks is a careful guess below that. |
| Rounding your back can be switched off | [UK consensus on osteoporosis](https://pmc.ncbi.nlm.nih.gov/articles/PMC9304091/): avoid repeated or end-range bending of the spine |
| Chest lifts leave the legs on the floor | A precaution. [Callaghan 1998](https://pubmed.ncbi.nlm.nih.gov/9442191/): of the back exercises tested, lifting the trunk loads the lower back most. [McGill](https://www.ideafit.com/the-painful-lumbar-spine): a superman on a gym ball loads it twice as much as a bird dog. |
| Chair stands, ten seconds on one leg | [CDC](https://stacks.cdc.gov/view/cdc/157303/cdc_157303_DS1.pdf), [Araujo 2022](https://bjsm.bmj.com/content/56/17/975.info) |

Two known limits: without a band there is no real pulling exercise, and calves and getting up take turns to keep sessions short, so each comes only every second strength day.

## Contributions

This is a family app. The code is public so that the app can fetch its updates without a key. Issues and pull requests are turned off.
