# Stadig

An Android app for strength, balance and yoga without equipment, to grow old without being held back by your body. Stadig is Swedish for steady. There is no account, it asks for no permissions and it cannot go online.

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

## Build

Needs Linux with podman.

```
tools/build-apk.sh      # makes dist/stadig.apk, for Android 13 or newer
```

**Back up `stadig.keystore` and `keystore.properties`.** The first build creates them and git ignores them. Android only installs an update signed with the same key. The version is the number of commits, so commit first.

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
