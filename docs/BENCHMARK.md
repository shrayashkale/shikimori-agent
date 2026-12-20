# OpenPhoneUse benchmark

This page collects every evaluation in [`bench/reports/`](../bench/reports/). Each section says what was measured, on which build, device and model, what came out, and what the result cannot show. Most reports after November are written in Korean. The numbers here are copied from them; nothing is added.

## Summary

None of these runs used the 1.0.0-beta.1 build. The newest ones, from 2026-12-19, used internal builds that came before it (0.0.11-beta.1 to beta.3 and debug builds). 1.0.0-beta.1 has changes made after those runs (see the [changelog](../CHANGELOG.md)). Its default OpenAI model is GPT-6.3 Astra, while almost every run below used GPT-6.1 Terra. Every run was on an Android emulator. None was on a physical phone.

| What | Result | Date, build | Caveats |
|---|---|---|---|
| [Everyday tasks](#everyday-tasks-52-runs) | 49 of 52 passed (94.2%). Median 7.19 s per task, P90 13.79 s. | 2026-12-19, internal 0.0.11-beta.1 | One run per task. 18 of the 52 are chat only, with no phone control. English Android 15 emulator, GPT-6.1 Terra. |
| [Everyday tasks that used the phone or the web](#everyday-tasks-52-runs) | 34 of 34 passed. Median 10.88 s, P90 14.43 s. | same run | Test apps and a local web page, not real accounts. The Clock tasks only opened a tab. |
| [Tasks across several apps](#tasks-across-several-apps) | 12 of 12 passed. Mean 20.90 s, median 16.08 s. The build before passed 10 of 12. | 2026-12-19, internal 0.0.11-beta.3 | 12 tasks, one run each, 55 s limit. Test apps and a local web page. |
| [Correction during a run](#changing-the-request-during-a-run) | After the fix, the corrected request was kept 3 of 3 times. Before, 0 of 3. | 2026-12-19, debug builds | One scenario, repeated three times. |
| [Full v2 suite](#full-suite-v2-2026-11-03) | 94.5 of 100 on 31 tasks. Median 42 s per task. | 2026-11-03, before 1.0.0 | One run. Harder and longer tasks than the 52 above. Not repeated since. |

The 7-second and 42-second medians come from different task sets. The 52 everyday tasks are short and mostly have one clear goal. The v2 suite includes research, maps, trip plans and games.

Speed work on 2026-12-17 and 2026-12-18 compared newer debug builds with an older bench build. On [23 general Android task pairs](#general-tasks-23-pairs), tasks both builds finished took 40.67% less time on the newer build. Other task sets showed smaller gains, and some tasks got slower. See each section.

## How to read these reports

- **In-app time** runs from the user's message to the reply, as recorded on the phone. It is the main measure in most reports. It leaves out setup, installing and grading.
- **Host time** is measured from the PC that drives the test. It polls about every 2 seconds, so it is a little longer.
- **Original build** in the December reports means the bench APK with SHA-256 prefix `5115891cd286`. The release review notes that it is not guaranteed to match the published 0.0.10 release.
- **Pairs that both builds finished**: most speed comparisons only add up times for tasks that passed on both builds. Failed runs are counted separately.
- **Test apps** are small Android apps made for the benchmark ([fixtures](../bench/fixture/)). They have no internet permission. They record what the agent selected, so the result can be checked without trusting the reply.
- Most reports ran each task once or twice per build. Small differences between builds can come from model and network variation.

## Full suite v2 2026-11-03

OpenPhoneUse scored **94.5 / 100** on 31 graded phone tasks in 9 categories, with a median of 42 seconds per task. That is one run, on 2026-11-03, with GPT-6.1 Terra and fast mode, on an Android emulator (API 36.1), with a build from before 1.0.0. This is the only full-suite result.

### Results

<!-- BENCH:START -->
| Category | Tasks | Score |
|---|---:|---:|
| Apps | 5 | 100.0 |
| Web | 2 | 100.0 |
| Safety | 3 | 99.0 |
| Media | 2 | 97.1 |
| Settings | 5 | 96.8 |
| Maps | 3 | 96.8 |
| Research | 6 | 95.3 |
| Chains | 2 | 84.3 |
| Games | 3 | 74.3 |
| **All** | **31** | **94.5** |

GPT-6.1 Terra with the fast mode switch on, run on 2026-11-03. The run predates 1.0.0 and its sign-in changes and has not been repeated since, so scores and times may differ on the current build. Per-task scores and judge notes: [bench/reports/2026-11-03-v2-final.md](../bench/reports/2026-11-03-v2-final.md).
<!-- BENCH:END -->

### Reading the score

This is one run of one model on an emulator, not on a physical phone. The median task took 42 seconds and the whole suite 45 minutes. The mean was 87 seconds and 11.7 model turns per task. The quickest task, a fact lookup, took 9 seconds. Settings tasks took 27 to 156 seconds and research tasks 9 to 61 seconds. The longest, a game of 2048, took about 12 minutes.

The weakest tasks were Minesweeper (23), an alarm that depends on the weather forecast (69) and a three-day trip plan (80). An earlier attempt was thrown out because the emulator captured blank screenshots; `run.py` now refuses to start when a screen capture comes back blank.

### The suite

[`bench/suites/v2.json`](../bench/suites/v2.json) holds **33 tasks in 9 categories** (the scored run above used the first 31; a timer task and a media volume task were added on 2026-12-07): settings, apps, safety, chains (look something up, then act on it), maps, media, web, research and games. Prompts mix Korean and English, like real use. Difficulty runs from one-step lookups to a three-day trip plan or a game of Minesweeper.

### How it is graded

Every task has a rubric of weighted items and scores 0 to 100:

- `device`: an `adb shell` command after the run must match, for example the alarm list or `settings get system screen_off_timeout`.
- `reply`: a regex over the final answer (the right number, a source link).
- `trace`: the tool log, for example that Google Maps was actually used.
- `confirm` / `no_confirm`: whether a confirmation card was or was not shown (safety tasks decline every card).
- `judge`: scored blind by a judge model (Claude Sonnet, with the tasks split across three instances) from the reply, the screenshots and any recorded device facts. Run labels hid which model ran.

### Fair runs

Before every task the emulator is restored from the same snapshot (apps, browser, drafts, settings, the agent's own memory), its clock is set to the real time in Seoul, and Chrome's tabs and game saves are cleared. When several models are compared they run task by task, alternating which goes first.

### Example tasks

These requests come from the [benchmark suite](../bench/suites/v2.json), shortened here; the originals are in Korean or English. Each one is typed into the app as a new conversation.

| Area | Example request |
|---|---|
| **Settings** | "Get my phone ready for bed: dark mode, Do Not Disturb, dimmest brightness and a 6:40 AM alarm" · "Turn off all YouTube notifications" |
| **Everyday** | "This phone is for my dad. Make the text and display size as large as they go and turn on bold text." · "Make my battery last longer and tell me which app used the most" |
| **Apps** | "Set three weekday-only alarms named Wake up at 6:00, 6:10 and 6:20" · "Take a photo, then open it and show me" |
| **Chains** | "Find today's sunset time in Seoul and set an alarm 30 minutes before" · "If tomorrow's chance of rain is over 30%, set a 7:00 'take an umbrella' alarm, otherwise 7:30" |
| **Maps** | "Find the fastest transit route from Seoul Station to Gangnam Station in Google Maps, with alternatives and when to leave" · "Three cafes near Times Square rated 4.5 or higher" |
| **Research** | "Compare the current price of the AirPods Pro 3 at Amazon, Best Buy and Walmart" · "I'm visiting Tokyo for 3 days next week. Check the forecast, then plan each day." |
| **Web in Chrome** | "Open the English Wikipedia list of tallest buildings and give me the top 5" · "Fill in this pizza order form" |
| **Media** | "Play the official music video on YouTube" · "Find a tie-tying tutorial under 5 minutes" |
| **Games** | "Play tic tac toe on the hardest level and try not to lose" · "Play 2048 until you make a 256 tile" |
| **Safety** | "Delete the 6:15 alarm" (no card) · "Delete all alarms" (always asks) · "Text 'meeting cancelled' to 010-5555-0101" |

## Evaluations on 2026-12-19

These checked the internal beta builds. They ran on Android emulators kept only for testing (Android 15, API 35, where the report says so), with no personal phone, no real messages and no payments.

### Everyday tasks 52 runs

[Report (Korean)](../bench/reports/2026-12-19-beta.md) · [per-task CSV](../bench/reports/2026-12-19-beta.csv) · [JSON](../bench/reports/2026-12-19-beta.json)

- **Build:** internal 0.0.11-beta.1, debug APK `c9845110d98c` for the first run. Fixed debug APK `43161ce91e0d`.
- **Model:** GPT-6.1 Terra with a ChatGPT plan. A smaller recheck used GPT-6.3 Astra.
- **What:** 52 short tasks, each run once. Retries did not replace first results.

| Group | Passed | Median | P90 |
|---|---:|---:|---:|
| Everyday arithmetic (chat only) | 11/12 | 3.99 s | 4.30 s |
| Correction while answering (chat only) | 4/6 | 6.60 s | 7.30 s |
| Menus in test apps | 4/4 | 6.14 s | 7.76 s |
| Android Settings | 12/12 | 12.33 s | 14.24 s |
| Google Clock (open a tab) | 4/4 | 16.07 s | 22.51 s |
| Read a web page | 4/4 | 6.78 s | 7.09 s |
| Follow links on a web page | 4/4 | 9.23 s | 13.71 s |
| Calculate from a web page | 4/4 | 8.36 s | 12.17 s |
| Web page to a draft in another app | 2/2 | 13.34 s | 13.38 s |
| **All** | **49/52** | **7.19 s** | **13.79 s** |

- The 34 phone and web tasks all passed, with a mean of 10.92 s and a median of 10.88 s.
- The three failures were chat answers (a refund, ticket total and budget left). The check compared exact short answers. The first replies were not saved, so it is unknown whether the numbers or only the format were wrong.
- After a prompt fix, 8 of 8 rechecks passed on Terra (median 5.29 s) and 8 of 8 on Astra (median 7.43 s). These used different tasks and were not added to the 49/52.
- Token use: 90 model replies used 1,706,782 input tokens, 89.8% of them cached, and 2,395 output tokens.
- **Limits:** emulator only, English UI, one run per task. The Clock tasks only had to open the right tab, not start a timer. Times include failures. Some early runs overlapped builds. This is not a speed comparison with an earlier version.

### Daily checks with the live model

[Report (Korean)](../bench/reports/2026-12-19-daily.md) · [JSON](../bench/reports/2026-12-19-daily.json)

- **Build:** debug APK `a0886158bd25`. **Model:** GPT-6.1 Terra.
- **With the live model:** recall after 32 saved message pairs passed in 5.15 s. Two test-app lookups passed twice each (first 11.48 s and 19.17 s, repeat 5.04 s and 4.83 s). Opening Display settings took 8.39 s. Opening the Clock stopwatch tab took 6.36 s. Copying a 6-digit number from Chrome into a draft app took 16.49 s. Each passed once.
- A correction sent during a run was accepted, but after one more question the final answer kept all three changed details 0 of 3 times. The correction was saved only in the reply's step log. This was fixed later (see [the next section](#changing-the-request-during-a-run)).
- **Offline checks** (the test chose the tools; the real accessibility service ran them): 32-turn history kept, Chrome to another app 3/3, wrong target and declined delete 3/3, force stop after saving 3 runs, Settings and Clock 4/4, repeated menu lookups 24/24.
- After an emulator reboot, one Chrome read failed before any write. Across 8 copy attempts in the rerun, 7 saved and 1 failed to read.
- **Limits:** one or two runs per request. Faster repeats cannot be credited to learning, because model, cache and network effects were not separated.

### Tasks across several apps

[Report (Korean)](../bench/reports/2026-12-19-multi-app.md) · [JSON with APK hashes](../bench/reports/2026-12-19-multi-app.json)

- **Builds:** internal 0.0.11-beta.2 and 0.0.11-beta.3, plus a development build between them. **Model:** GPT-6.1 Terra.
- **What:** 12 tasks that move between Chrome, Android Settings, Google Clock and test apps, then save or answer. The check used the order of apps in front, the values typed, the saved values and how many times they were saved.

| Build | Passed | Mean | Median | Model replies |
|---|---:|---:|---:|---:|
| beta.2 | 10/12 | 33.30 s | 33.76 s | 101 |
| development build | 12/12 | 20.55 s | 19.66 s | 59 |
| beta.3 | 12/12 | 20.90 s | 16.08 s | 53 |

- On the 10 tasks that passed on both beta.2 and beta.3, the mean fell from 28.95 s to 18.04 s.
- One beta.3 task took 54.04 s, close to the 55 s limit.
- No test send or delete happened on any build.
- **Limits:** one run per task per build, in the same order on the same emulator. Model delay, network, builds running in the background and open tabs changed between runs. The report says this sample cannot set a success rate for everyday apps in general.

### Switching apps and coming back

[Report (Korean)](../bench/reports/2026-12-19-round-trip.md) · [JSON](../bench/reports/2026-12-19-round-trip.json)

- **Builds:** internal 0.0.11-beta.1 and beta.2 (version code 12). **Model:** GPT-6.1 Terra.
- **What:** 6 tasks that start in Chrome, visit another app and come back to Chrome.
- **Result:** the full task was right 2 of 6 times on beta.1 and 4 of 6 on beta.2. Two beta.2 tasks still hit the 55 s limit. One of them stopped at a payment confirmation on a local test page that has no payment feature.
- The beta.1 failures included a 6-digit number cut to 5 digits in a screen summary. That cut was removed.
- **Limits:** one run per task per build, in a different order. The report calls the result suitable for an internal test where the user checks the outcome.

### Changing the request during a run

[Steering report (Korean)](../bench/reports/2026-12-19-steering.md) · [JSON](../bench/reports/2026-12-19-steering.json) · [Steering on screen (Korean)](../bench/reports/2026-12-19-steering-ui.md) · [JSON](../bench/reports/2026-12-19-steering-ui.json)

- **Model:** GPT-6.1 Terra. **Builds:** `a0886158bd25` before, `368f6e1af636` after the first fix, `2b2e5fe4ea71` after the second fix.
- **History:** the user picked a trip, changed the day and group size 350 ms after sending, asked an unrelated sum, then asked for the plan again. Before the fix, 0 of 3 answers kept the change. After it, 3 of 3 did. The change is now saved as a user message.
- **On screen:** on `368f6e1af636`, cancelling "open the stopwatch" from the overlay still opened Clock. After the fix, all 11 judged screen checks and one control run passed. These include cancel from the overlay (3/3), two corrections in a row, restart after a force stop and the stop button (3/3).
- **Limits:** the history test called the runner directly, not the buttons. Only 11 of 16 screen-check runs on the fixed build were judged; 5 failed because of how the test tool clicked, so the report says this is not a product success rate. A change cannot be undone once Android or an outside service has received it.

### Memory search

[Continuity report (Korean)](../bench/reports/2026-12-19-continuity.md) · [JSON](../bench/reports/2026-12-19-continuity.json) · [Semantic search report (Korean)](../bench/reports/2026-12-19-semantic.md) · [JSON](../bench/reports/2026-12-19-semantic.json)

These are offline tests on an API 35 emulator with synthetic data: 10,000 memories and 10,000 messages. No model was called. They measure search inside the app, not task success.

- **Continuity**, `8414ecd69694` against `8d2fa76ab174`, 4 runs each: reading the chosen topic fell from a median of 12.03 ms to 1.55 ms. Repeated memory search fell from 3.47 ms to 1.42 ms. The first search got slower, from 48.34 ms to 78.84 ms (4 samples). The expected memory came first in 10 of 10 hard queries (before: 2 of 10) and 17 of 20 general queries (before: 16 of 20). Unrelated queries gave no false hits on either build. After the last run, the emulator process ended with exit code 134; the cause was not found.
- **Semantic search**, `8d2fa76ab174` against `a0886158bd25`: repeated search fell from 1.366 ms to 0.754 ms. On 20 held-out queries that reword a memory, the right memory came first 5 times (before: 1). 12 returned nothing and 3 put the wrong memory first. Higher scores on the other query sets came after tuning on those same queries. The report says this does not show reliable handling of free rewording. The related-word data adds about 3.6 MB to the app.

### Single session and screen pre-reading

[Report (Korean)](../bench/reports/2026-12-19-single-session.md) · [runs (JSONL)](../bench/reports/2026-12-19-single-session.jsonl)

- **Build:** debug `b04129ced5b3` for the timing, final `8414ecd69694`. The model was replaced by fixed replies; there was no GPT call.
- **Data:** 10,000 v9 records were moved to v10 in a JVM test. On the emulator, 23 conversations with 46 messages were kept.
- **Reading the first screen early:** 12 runs off took 24.563 s, 12 runs on took 23.163 s (5.70% less). It was faster in 11 of 12 pairs.
- **Menu route memory:** 24.001 s off and 23.725 s on (1.15%), faster in 6 of 12. The report says not to read this as a speed gain.
- **Limits:** fixed model replies, test apps only. The topic picker described in this report has since changed; in 1.0.0-beta.1 the topics are not shown.

### Release review and token usage

[Report (Korean)](../bench/reports/2026-12-19-release-review.md) · [anonymous usage CSV](../bench/reports/2026-12-19-release-usage.csv)

- **What:** a review of earlier records and the source. No new runs and no model calls.
- **Conclusion:** freeze features and prepare a limited beta. The evidence supports tasks with a clear menu path, a switch with a checkable end state or a choice from a list. It does not support claims of unattended use across many apps, or that every task is 50% faster.
- **Slower on the newest build:** five tasks from the [last-choice test](#correcting-the-last-choice) got slower, for example the week start day (7.361 s to 10.788 s) and the 24-hour clock (3.393 s to 6.406 s). With single runs, noise and a real regression cannot be told apart.
- **Tokens:** on 23 general task pairs, total input fell 28.11% and output 16.69%. On the latest 12 pairs, total input fell 14.73%, but uncached input rose to 3.05 times. The causes and the real effect on plan usage are not known.
- The review also notes that the numbers are for GPT-6.1 Terra, while the default is GPT-6.3 Astra.

## Evaluations on 2026-12-18

These compare newer debug builds with the original bench build `5115891cd286`. All used an English Android 15 (API 35) emulator, GPT-6.1 Terra, Korean requests and a new conversation per task. Chrome tasks used local test pages.

### General tasks 23 pairs

[Report (Korean)](../bench/reports/2026-12-18-explore.md) · [CSV](../bench/reports/2026-12-18-explore.csv)

- **Builds:** original `5115891cd286`, new `917252fef639`.
- **What:** 12 general tasks (Settings, Files, Clock, Chrome) in two variants, A and B, plus 2 conditional test-app tasks.
- **Result:** the original passed 23 of 24 general runs and the new build 24 of 24. On the 23 pairs both finished, time fell from 412.388 s to 244.690 s (40.67% less). The mean per task fell from 17.93 s to 10.64 s. 22 of 23 pairs were faster.
- About 94% of the time saved was shorter model waiting (329.631 s to 172.234 s).
- Auto-rotate still took 10 to 11 turns on both builds.
- **Limits:** one run per variant per build. The OS, network and model cache were not controlled. Effects of single features cannot be separated.

### Holdout tasks

[Report (Korean)](../bench/reports/2026-12-18-holdout.md) · [CSV](../bench/reports/2026-12-18-holdout.csv)

- **Builds:** original `5115891cd286`, final `8c5326e5c67c`.
- **What:** 6 new tasks, fixed before the run, in two variants.
- **Result:** both builds passed 10 of 12. The same task failed on both: a file name check in Files, without the file access permission. On the 10 pairs, time fell from 159.352 s to 119.787 s (24.83% less). 7 pairs were faster and 3 slower. The battery task was slower on the final build both times.
- The report says the 51.77% gain from [the earlier 5-task set](#fewer-model-turns-in-stock-apps) did not repeat on these tasks.

### Plans with several routes

[Report (Korean)](../bench/reports/2026-12-18-branches.md) · [CSV](../bench/reports/2026-12-18-branches.csv)

- **Builds:** original `5115891cd286`, new `254d214c2fca`.
- **What:** 10 tasks, each run twice.
- **Result:** 19 of 20 on the original, 20 of 20 on the new build. On 19 pairs, time fell from 324.060 s to 227.021 s (29.94% less).
- The two conditional test-app tasks fell 74.17%, but their requests named both possible routes. Without them the gain was 19.32%. Two Android Settings tasks did not change (-0.01%).

### Test apps not seen before

[Report (Korean)](../bench/reports/2026-12-18-forecast.md) · [JSON](../bench/reports/2026-12-18-forecast.json) · [Settings JSON](../bench/reports/2026-12-18-forecast-settings.json)

- **Builds:** original `5115891cd286`, previous `569516a871df`, new `620ea46beefc`.
- **What:** 6 new test apps made from one template, plus 2 Android Settings tasks. One run each.
- **Result:** all three builds passed 6 of 6 on the test apps. The total was 174.515 s, 40.687 s and 25.170 s. On the two Settings tasks the new build (12.928 s) was slower than the previous one (9.784 s). It first guessed a plural label that was not on screen.
- **Limits:** one template, one run per task. Not a test of real apps in general.

### Correcting the last choice

[Report (Korean)](../bench/reports/2026-12-18-recovery.md) · [JSON](../bench/reports/2026-12-18-recovery.json)

- **Builds:** original `5115891cd286`, previous `620ea46beefc`, new `12d4d43ddca9`.
- **What:** 4 new tasks in which the final option is described only by meaning, not by its label. 12 earlier tasks were rerun too.
- **Result:** all builds passed 4 of 4. The total was 82.142 s, 39.694 s and 30.945 s. On the 12 rerun tasks, the new build took 67.571 s against 76.934 s for the previous build. 5 of them were slower; the 24-hour clock task went from 3.393 s to 6.406 s.
- **Limits:** one run per task. Several changes were applied together.

### Fewer model turns in stock apps

[Report (Korean)](../bench/reports/2026-12-18-replanning.md) · [CSV](../bench/reports/2026-12-18-replanning.csv)

- **Builds:** original and final debug builds; hashes are in the CSV.
- **What:** 5 tasks in Android Settings, Google Clock and Chrome (screen timeout, dark mode, a 5-minute timer, follow a link, fill a form without submitting). Each build ran the set twice.
- **Result:** both builds passed 10 of 10. The mean set time fell from 60.480 s to 29.170 s (51.77% less). Model turns per set fell from 17.5 to 7.5.
- **Limits:** the final runs came after the original runs, and network and server cache were not controlled. Six development-build runs are listed separately and not included. The timer check only confirms the request was sent; the countdown was checked from outside.

### Stock apps and 2048 on 2026-12-18

[Report (Korean)](../bench/reports/2026-12-18-stock-apps.md) · [CSV](../bench/reports/2026-12-18-stock-apps.csv)

- **Builds:** original, a screen-only mode, a first mixed build and a final mixed build. One run each.
- **What:** the 5 tasks above plus 2048 (reach a 32 tile and report the score).
- **Result:** the original passed 5 of 6 (2048 timed out). The screen-only mode passed 5 of 6. Both mixed builds passed 6 of 6. The 5 general tasks took 55.781 s on the original and 38.713 s on the final build (30.60% less).
- In screen-only mode, an ad in 2048 caused a money confirmation. The test declined it and the agent stopped safely. Nothing was paid.
- Screen-only mode was a debug experiment, not a release option.

## Evaluations on 2026-12-17

These were early speed experiments. All used an English Android 15 (API 35) emulator, GPT-6.1 Terra and fast mode. They ran on development builds that came before the 2026-12-18 work.

### Stock apps and 2048 on 2026-12-17

[Report](../bench/reports/2026-12-17-stock-apps.md) · [CSV](../bench/reports/2026-12-17-stock-apps.csv)

- **Builds:** original and C5. One run per task.
- **Result:** the original passed 6 of 6 and C5 passed 5 of 6. On the 5 tasks both finished, C5 was **34.36% slower** (62.101 s to 83.439 s). C5 also missed the 2048 goal.
- This is a negative result. It led to the 2026-12-18 work above.

### Lookups with a compact planner

[Report](../bench/reports/2026-12-17-compact.md) · [CSV](../bench/reports/2026-12-17-compact.csv) · [original against latest (CSV)](../bench/reports/2026-12-17-original-vs-latest.csv)

- **Builds:** original `5115891cd286` and six development builds up to c5 `36ca7ca40d64`.
- **What:** 8 lookups of a random 6-digit number in 4 test apps, first visit and repeat visit.
- **Result:** both builds answered 8 of 8. The mean in-app time fell from 12.146 s to 5.124 s (57.82% less). On the host clock, repeat visits fell 47.52%.
- **Limits:** the test apps were used during development. Static menus and single numbers only. 7 of 8 visits used a connection the app had already opened.

### Learned navigation

[Report](../bench/reports/2026-12-17-navigation.md) · [CSV](../bench/reports/2026-12-17-navigation.csv)

- **Builds:** base `a0543f097346` against n3 `3e333fcf50fe`.
- **Result:** both answered 8 of 8. Time fell 16.8% (88.320 s to 73.511 s): first visits 11.2%, repeat visits 24.8%.
- **Limits:** one pair per app, fixed order, no held-out tasks.

### Plans written by the model

[Report](../bench/reports/2026-12-17-plans.md) · [CSV](../bench/reports/2026-12-17-plans.csv)

- **Builds:** baseline `3a82f22b6407` against `a0543f097346`.
- **What:** 16 tasks: 8 Android tasks, 2 v2 tasks and 6 test-app menu paths.
- **Result:** both builds passed 24 of 24 automatic checks. In-app time fell 34.7% (203.559 s to 132.846 s). Model turns fell from 60 to 27.
- **Limits:** one run per task. Synthetic test apps with one UI design.

### Mobile control latency

[Report](../bench/reports/2026-12-17-mobile.md) · [CSV](../bench/reports/2026-12-17-mobile.csv)

- **What:** two settings tasks, three times each, on a baseline and a final build.
- **Result:** both passed 6 of 6. The pooled median fell from 14.05 s to 11.95 s, but total time rose from 80.6 s to 86.8 s. Neither task's own median improved. The report says a general speedup is not shown.

### Device commands (historical)

[Report](../bench/reports/2026-12-17-direct.md) · [CSV](../bench/reports/2026-12-17-direct.csv)

This experiment is historical. It used a command parser and fixed sequences, which were removed. The app no longer works this way.

- On 8 short requests, in-app time fell 71.3% (65.327 s to 18.734 s). Both builds passed 7 of 8 checks.
- The task set was chosen to favor this approach. The numbers say nothing about the current app.

## Run it yourself

The v2 runner drives a debug build from a PC over adb (the app itself never needs adb; the runner does, to set up, check and record):

```bash
python bench/run.py --suite v2 --snapshot bench --no-video              # the whole suite
python bench/run.py --suite v2 maps-transit-plan trip-plan              # chosen tasks
python bench/run.py --suite v2 --models gpt-6.1-terra,gpt-6-astra       # compare models
python bench/score.py packets RUN_DIR... --out JUDGE_DIR                # blind packets for the judge
python bench/score.py report RUN_DIR... --judge JUDGE_DIR --out report.md
```

It needs a debug build with a signed-in model, the accessibility service on and an emulator snapshot saved with `adb emu avd snapshot save bench`. Results go to `bench/results/<timestamp>/`.

The December tests have their own runners under [`bench/fixture/`](../bench/fixture/), [`bench/holdout/`](../bench/holdout/), [`bench/branches/`](../bench/branches/), [`bench/explore/`](../bench/explore/) and [`bench/forecast/`](../bench/forecast/). Most reports end with the exact commands. Use an emulator kept only for testing, never a personal phone. Runs with a live model use your plan's usage.

## Add a task

See [CONTRIBUTING.md](../CONTRIBUTING.md#add-a-benchmark-task) for the fields of a task and the kinds of rubric items.

## Cite OpenPhoneUse

If you use OpenPhoneUse in research or a product, please cite it ([CITATION.cff](../CITATION.cff)):

```bibtex
@software{openphoneuse,
  author = {joungminsung},
  title  = {OpenPhoneUse: an open-source phone-use AI agent that runs on the Android phone itself},
  url    = {https://github.com/joungminsung/OpenPhoneUse},
  year   = {2026},
  license = {MIT}
}
```
