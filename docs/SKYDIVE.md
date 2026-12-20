# Skydive

Part of OpenPhoneUse from 1.0.0. It is optional: nothing connects until you sign in to it and give it an instruction.

OpenAI Skydive watches the screen as video, listens to the microphone, and answers by drawing on the screen and operating the phone. OpenAI ships it for macOS. OpenPhoneUse connects Android to it the way [freefall](https://github.com/colonelpanic8/freefall) does (MIT, Copyright (c) 2026 Ivan Malison; notice in [`LICENSE-freefall`](../app/src/main/java/com/phoneuse/skydive/LICENSE-freefall)).

## Before you use it

- **It is unofficial.** It uses an endpoint OpenAI has not published, and the request identifies itself as the macOS client. It can stop working at any time, and OpenAI could restrict the account you sign in with.
- **It sends a lot.** During a session, everything on screen in other apps goes to OpenAI, and so does the microphone while you talk. Nothing is sent while OpenPhoneUse itself is in front.
- **It needs a ChatGPT plan with Skydive** and uses that plan's limits. Its sign-in is separate from the app's own ChatGPT sign-in.

## Use

1. Turn on the OpenPhoneUse accessibility service.
2. Tap the dark **Skydive** button at the end of the empty message box. The first time it opens Skydive's own settings (sign-in, microphone, quick settings tile); after that it floats the orb over your other apps: a white circle with the light-blue Skydive character, ringed in black while it listens or works. The tile does the same from any app, and **Settings → Skydive** opens those settings again.
3. Use the orb:
   - **Tap** it to open the panel: type an instruction, or press **Talk**.
   - **Hold** it to start or stop talking at once.
   - **Drag** it anywhere; it settles on the nearer edge.
   - **Stop** in the panel ends the session and leaves the orb. **✕** takes the orb away too.

Nothing connects while the orb only floats: the first instruction starts a session, and later ones go to the same session. A session with no activity ends after 3 minutes, or 5 while you are talking, because an open session counts toward your plan even when nothing happens. Typing needs no microphone permission, and the microphone is opened only while you talk.

The orb hides over OpenPhoneUse itself, on the lock screen, and during a normal task.

Each time the orb comes up, its sessions are kept together in the app's one conversation: what you typed, what Skydive answered and what it did. Skydive's earlier remarks fold under its last reply. Spoken instructions are not transcribed; a session started by talking shows as **Skydive started**. The chat history button in the panel opens the conversation, and there a message you type during a session is passed on. Skydive gets only that session's messages, plus your confirmed memories. A later normal message does see the session, and treats Skydive's replies as text you did not write.

**Offline check** runs a fixed script inside the app, with no account and no network, to test capture, drawing, the confirmation and gestures.

## How it is put together

| Part | File (`app/src/main/java/com/phoneuse/skydive/`) |
|---|---|
| Protocol, WebRTC and sign-in, ported from freefall | `SkydiveAgent`, `SkydiveCommands`, `SkydivePeer`, `SkydiveSignaling`, `auth/` |
| Screen capture and gestures through the accessibility service | `AccessibilitySkydiveSession` |
| The floating orb, what it says, its panel and the confirmation | `bubble/` (`SkydiveBubble` is the window, `BubbleState` what it shows, `BubbleUi` how) |
| Drawing on the app: shapes, callouts and touches | `overlay/` (`InkScene` holds the marks, `InkGeometry` and `CalloutPlacement` the geometry, `InkLayer` draws) |
| Opening it from outside the app | `SkydiveLaunch` (the tile) |
| Start, stop, and giving way to normal tasks | `SkydiveRuntime`, `SkydiveService` |
| Sessions as chat messages | `SkydiveChat` |

- **Confirmation.** Skydive judges the risk of its own actions. The app does not check them; it shows the approval card when Skydive asks for one (`computer.confirm`).
- **OpenAI's own safety check** can block an action. The action is skipped, the reason is shown and the session goes on; three blocks with no input in between end it.
- **Password fields.** Fields Android marks as passwords are refused.
- **The orb.** On Android 14 and newer, the app under the orb is captured on its own and painted into the video, and gestures pass through it, so it never blocks Skydive. Where that is not possible, it moves aside and Skydive looks again. While you type in the panel, Skydive waits.
- **The microphone service** runs for as long as the orb floats, because Android lets an app use the microphone over other apps only from a service started while the app was on screen. It records nothing by itself.
- **A session ends** when the screen locks, when an app blocks capture, or when a normal OpenPhoneUse task starts.
- **Turning or folding the phone does not end it.** The video keeps the size Skydive was given at the start, and the new screen is fitted inside it with dark bars around it. Taps and drawings are mapped back to the screen, and a point in the bars is refused. A turned screen is smaller in the video, so small text is harder for Skydive to read.
