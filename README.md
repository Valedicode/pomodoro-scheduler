# Pomodoro-Scheduler

## Overview
The **Pomodoro-Scheduler** plans your day around what is already fixed (meals, gym, appointments) and walks you through it with an **integrated Pomodoro timer**. It started as a text scheduler that printed a day plan to the console. It is now a **desktop app** with a setup screen, a timetable, a timer ring and a break prompt.

The plan is a **frame to lean on, not a minute-exact schedule**: the timer walks through the queue of focus and break blocks in order and re-plans the rest of the day whenever you take more time or skip something.

## Features
- **Daily plan from the time you open it** until the time you want to finish. Fixed blocks (meals, gym, one-off events, a leisure window) stay where they are, and focus sessions flow into the gaps between them. Anything already over is left out.
- **Flexible rhythm**: focus 25 / 35 / 50 / 90 min, breaks 5 / 10 / 15 min, a buffer after meals and the gym, and a **long break** (default 30 min, or your own length) after a unit of sessions in a row (default 4, your choice). The defaults are 50 / 10 / 30.
- **Core and stretch sessions**: core sessions make a good day, stretch sessions are a bonus and are dropped first when time is short. Normal days aim for 6 + 2, light days 4 + 0, off days 2 + 0 (all editable).
- **Using a gap well**: full sessions first. If slightly shorter breaks let one more full session fit, they shrink just enough. A leftover of at least half a session becomes a shortened session that still counts. **No break is planned right before a meal, the gym or an event**: that block is the rest, so the time goes to a longer or shortened session instead.
- **Integrated timer** with a progress ring. When a block ends the session is counted automatically and a prompt asks whether to **start the break** (or the next session) or **add more minutes** to the block that just ended. Added time, and time spent waiting on the prompt, delays the rest of the day.
- **Skipping** a block does not count it and does not leave a break owed, so the next block starts right now. **Finish early** ends a session you did sooner than planned: it counts and offers the break.
- **Meals are respected**: a block never starts on top of a meal, the gym or an event. If one is in the way, the prompt says so and Start waits until it is over. Adding time on purpose is still allowed, but the prompt **warns** when it would run into the next meal, gym or event (the buttons that would are marked with a warning sign).
- **Adjust today**: change the day type, move the start, push the day back, drop stretch sessions, skip a meal, or add one-off events. The rest of the day re-flows.
- **Edit by hand**: click **Edit** on an upcoming session in the timetable to give it its own length (a shorter one that fits a gap the usual one cannot), or on a one-off event to change its name, start and length, or remove it. **Fill gap** sets a session to exactly the time before the next meal, gym or event. The rest of the day re-flows.
- **A topic per session** ("What will you work on?") shown in the timetable and under the timer.
- **A little celebration**: when a session is done, Pomo (a small tomato drawn in code) pops up with sparkles and a game-style dialogue box that types out your progress. When the whole day is done it wears a crown and the confetti falls. Click anywhere to close it, or it goes by itself after a few seconds.
- **Mini timer**: a small always-on-top window with the time, Start/Pause, Skip, **Finish early**, the break prompt and the celebration, so you can work in other apps. Drag its edges or corners to resize it; the time scales with the width.
- **Dark mode**: follows your system setting at start, and a **Dark** switch in the header changes it for the session.
- **A chime** when a block ends (switch it off in the header) and **Space** to start and pause.
- **A pop-up** on top of your other apps when a block ends and the app does not have focus, with start, add time and open app.
- Progress lives **in memory only** for now and is lost when you close the app.

## Motivation
This tool was inspired by the **challenges of exam preparation**, where a consistent yet flexible schedule is crucial. Instead of manually planning the same structured day with different time slots, the program builds it for you, and because real days do not go to plan, it keeps adjusting as you go.

## Running it
You need **Java 23** and **Maven**.

```
mvn javafx:run                          # run the app
mvn javafx:run -Dpomodoro.speed=60      # demo: one second is one minute
mvn test                                # run the tests
```

On the setup screen, enter when you eat and train and when you want to finish, then click **Build my day**. The day screen starts the plan from the current time.

### As a desktop app (Windows)
To start it from an icon instead of a terminal:

```
powershell -ExecutionPolicy Bypass -File packaginguild-app.ps1 -Install
```

This builds an app with its own Java and JavaFX, installs it to `%LOCALAPPDATA%\PomodoroScheduler` and adds a desktop and a Start menu shortcut. Run it again after changing the code (close the app first). To remove it, delete that folder and the two shortcuts.

## Project layout
| Package | What it does |
|---|---|
| `pomodoro.core` | The planner: pure Java with no UI, printing or clock. Time comes in as parameters. |
| `pomodoro.timer` | The timer state machine (idle, running, paused, prompt) with an injectable clock. |
| `pomodoro.session` | A `SessionStore` interface with an in-memory implementation, so a file or database store can be added later. |
| `pomodoro.ui` | The JavaFX screens and controls. Screen logic lives in plain classes (`SetupForm`, `DayState`) so it can be tested without JavaFX. |

Every planner change is covered by tests, including the example day from the spec and the bugs of the first version (the clock running backwards after lunch, an endless loop when gym time equals a meal time, and sessions fixed at 50 minutes).

## Not yet
Weekly goals, long-term history and saving between runs.

## Credits
Uses the [Inter](https://rsms.me/inter/) and [Space Grotesk](https://github.com/floriankarsten/space-grotesk) fonts under the SIL Open Font License (see `Inter-LICENSE.txt` and `SpaceGrotesk-LICENSE.txt` in `src/main/resources/pomodoro/ui/fonts/`).
