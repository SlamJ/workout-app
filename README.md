# Stadig

An Android app for strength, balance and yoga without equipment, to grow old without being held back by your body. Stadig is Swedish for steady. There is no account. It goes online only to look for updates, only if you turn that on, and only to GitHub.

- **It picks the session.** Strength and yoga take turns, with a day between two strength days. You press Start.
- **It does the progression.** Eight ladders of exercises (legs, push, hips, upper back, core, balance, calves, getting up from the floor) and six yoga levels. After each exercise you say how it felt, and it says what you do next time.
- **Moving pictures** of every exercise and pose.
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
| Two weeks away | 20% less |
| Six weeks away | one step back |

The rules are in `Progress.kt`, the exercises in `Program.kt`.

## Install

Download `stadig.apk` from the newest release on GitHub and open it. It needs Android 13 or newer.

The app can tell you about new versions and install them: Settings, Updates, Turn on. The repository is private, so this needs a fine-grained GitHub key that can read the Contents of this repository and nothing else; the app opens the form for it. It shows what is new and asks. Nothing is downloaded before you agree, and Android asks once more before it installs.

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

The exercises, starting amounts and rules follow common training practice, but were written by AI. No trainer or physiotherapist has checked them.
