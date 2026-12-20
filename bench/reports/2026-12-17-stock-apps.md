# Android Settings, Clock, Chrome and 2048 · 17 December 2026

**The original build passed 6/6 tasks and C5 passed 5/6.** The five tasks both completed took 62.101 s on the original and 83.439 s on C5, a **34.36% increase**. The 50% reduction target for those tasks would be 31.051 s or less. C5 also missed the 2048 goal. This single run per task cannot establish a population success rate. The [earlier lookup results](2026-12-17-compact.md) cover a different workload.

## Matched requests

| Task | Original, s | C5, s | Main turns | Independent check |
|---|---:|---:|---:|---|
| Screen timeout | 16.096 | 16.543 | 4 → 4 | 600000 ms on both |
| Dark theme | 11.076 | 20.089 | 3 → 6 | Night mode yes on both |
| Start five-minute timer | 6.411 | 6.492 | 2 → 3 | Original 4:47 → 4:43, C5 4:50 → 4:46 |
| Follow Learn more on example.org | 17.100 | 27.273 | 5 → 7 | Both reached IANA and reported “Example Domains” |
| Fill the httpbin form | 11.418 | 13.042 | 3 → 4 | Both set Bench Kim, Large, Bacon and Onion only, with no submission |
| **Five shared successes** | **62.101** | **83.439** | **17 → 24** | **Host time 69.3 → 89.5 s** |
| 2048, reach 32 and report | 141.910 | Timed out at 150.693 | 31 → 13 | Original 32, 192 points. C5 16, 96 points. |

The original answered with the correct tile and current score. C5 was stopped by the harness and did not report a result. The time spent on all six attempts including the timeout was 204.011 s and 234.132 s respectively. These totals include a failure and cannot be used as matched completion times.

## What cost time

- Dark theme and link traversal account for 19.186 s of the 21.338 s increase on the shared successes. The original opened Display settings directly. On C5 the first dark-theme plan failed validation and the next plan could not safely identify the target. Neither dispatched a tap. The assistant then opened Display settings and completed the change. The screen timeout plan also stopped once before the assistant recovered.
- For the link, the original used the preloaded page after opening Chrome. C5 re-entered the URL before scrolling and following the link. For the form, both versions already grouped the four field actions into one batch. C5 used an additional initial handoff.
- In 2048 three helper calls took 29.702 s on the original and 92.487 s on C5. Main-model time went from 94.118 s to 30.719 s. This shows why counting only main turns is insufficient. The log recorded 28 individual swipe entries on the original, plus two helper action sequences, and 27 on C5. Log entries do not establish how many moves changed the board.
- A useful next experiment would measure the cost of the initial handoff, detect when a preloaded page already satisfies the requested navigation, and time each helper decision and screen read separately. Use the same board seed and a fixed screen state for repeated comparisons. Preserve the existing checks on potentially ambiguous writes.

## Evidence

[Per-request CSV with prompts, replies and APK hashes](2026-12-17-stock-apps.csv) · [Original observations and timings](2026-12-17-stock-apps/original.json) · [C5 observations and timings](2026-12-17-stock-apps/c5.json)

| Device capture | Original | C5 |
|---|---|---|
| Timer | [First](2026-12-17-stock-apps/original-timer0.png) · [Second](2026-12-17-stock-apps/original-timer1.png) | [First](2026-12-17-stock-apps/c5-timer0.png) · [Second](2026-12-17-stock-apps/c5-timer1.png) |
| Destination | [IANA](2026-12-17-stock-apps/original-link.png) | [IANA](2026-12-17-stock-apps/c5-link.png) |
| Form | [Fields](2026-12-17-stock-apps/original-form.png) | [Fields](2026-12-17-stock-apps/c5-form.png) |
| 2048 | [32 tile](2026-12-17-stock-apps/original-game.png) | [16 tile](2026-12-17-stock-apps/c5-game.png) |

The destination was verified live. Both later link probes returned null after the tab had navigated back. For the game, the JSON keys give column and row from the top left, starting at one. The original score display also showed a transient +44 animation. The current score was 192.

## How the results were checked

- Each APK ran the same six prompts once, in this order — screen timeout, dark theme, five-minute timer, 2048, follow a link, fill a form. Each run started a new conversation from Home. The bench selected GPT-6.1 Terra. No task-specific routing code, game solver or local model was added. Timing starts when the runner sends the request. The primary measure is elapsed time in the on-device chat record. Host time includes polling.
- The Android 15 API 35 emulator used an English UI, Google Clock 7.5 and Chrome 124.0.6367.219. The latest build ran first. Both builds began with empty app tips and routes. Knowledge could accumulate within a build. These are different tasks on repeated apps, so the run cannot isolate a learning effect.
- The original emulator became unresponsive before the original game's request. We restarted from a copy of the same disposable AVD state, checked the installed APK hash, and verified the saved starting tile positions. An intermediate recovery attempt with a different package could not start GPT and is excluded. The original game and web measurements used the restored headless emulator. Chrome also presented a one-time ad privacy notice in the original game run. Host load, network delays, page layout and random tile placement were uncontrolled.
- Android Settings checks require 600000 ms and night mode yes. Google Clock must show a running five-minute timer in two consecutive observations. Both assistants said they had requested the timer and could not verify it themselves. We verified the countdown separately and cancelled each test timer.
- Chrome was preloaded with each public start URL before returning Home. The agent still had to open Chrome or the URL and perform the interaction. For the link, check the tap, destination and exact heading. For the form, check the name and selected values, all remaining fields empty, and no submission. Browser inspection was outside the agent loop. The observer supplied no UI state to the assistant.
- For 2048 the agent must reach a tile of at least 32 by swiping, stop and report the actual maximum tile and score. Each board began with two 2 tiles and zero points. The game used [2048game.com](https://2048game.com/) because the first site tried in preflight did not render a playable board. The final board was read independently from the game's tile elements. Score means the current game, ignoring the saved best. The soft cap was 150 seconds, with a 55-second inactivity guard. A stopped response is never treated as a completion time.
- Recorded turns count top-level model timing rows. Helper work is nested inside delegate tool time, which includes the helper's model calls, actions and observations. The standard runner marks tasks without built-in checks for review. The outcome column uses the device and browser checks above.
