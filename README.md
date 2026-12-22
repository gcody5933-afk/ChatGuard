# ChatGuard 1.0.1

A client-side Fabric chat moderation helper. It flags messages for human review and does not
send commands, punish players, mute players, or submit reports.

## Target

- Minecraft Java Edition 26.2
- Fabric Loader 0.19.5+
- Fabric API 0.161.2+26.2
- Java 25
- Fabric Loom 1.17 line; Gradle 9.6.1 in the included GitHub Actions workflow

Minecraft 26.2 uses Mojang's unobfuscated names, so this project does not declare a mappings
dependency. OneClient compatibility has not been tested; it requires a OneClient profile that
supports ordinary Fabric client mods for Minecraft 26.2.

## Features in this source

- Scans player chat and optionally system chat.
- Flags configured categories and custom words/phrases.
- Normalizes common punctuation, spacing, leetspeak, and selected look-alike characters.
- Stores original received message, sender label, timestamp, category, reason, and review status.
- Right Shift opens the client moderation screen.
- Search, category/status filters, reviewed/false-positive marking, and individual flag removal.
- Clear all reviewed entries.
- Custom filter list, trusted username list, category toggles, and persistent settings.
- Keeps the newest 2,000 flags.
- Suppresses duplicate sender/message pairs received within five seconds.

## Build with GitHub Actions (phone-friendly)

1. Create a GitHub repository.
2. Upload the contents of this project into the repository root. Alternatively, upload
   `ChatGuard-source.zip` to the root and keep the workflow file at
   `.github/workflows/build.yml`.
3. Commit the files.
4. Open the repository's **Actions** tab and run or wait for **Build ChatGuard**.
5. If the workflow succeeds, open its run, download the `ChatGuard` artifact, and extract
   `ChatGuard.jar` from it.
6. If it fails, open the failed step and share the complete error log.

The workflow installs Java 25 and Gradle, compiles the project, runs the included checks, tests
the JAR archive, and verifies its Fabric metadata and client entrypoint class.

## Local build

With JDK 25 and Gradle 9.6.1 installed, run:

```sh
gradle clean build
```

The mod JAR should be in `build/libs/`.

## Install

Use a Minecraft 26.2 Fabric client profile. Put `ChatGuard.jar` and the matching Fabric API
0.161.2+26.2 JAR in that profile's `mods` folder, then launch the profile. Open the menu with
Right Shift. If OneClient does not expose a compatible Fabric 26.2 mods environment, this mod
will not load there.

## Data

ChatGuard stores its files in `.minecraft/config/chatguard/` (or the active instance's
equivalent config directory).

## Known limitations

- This is a word/phrase rules engine, not an AI classifier. It can miss new slang, context,
  sarcasm, and coded language, and it can flag quoted text or jokes.
- Detection is primarily English.
- System chat parsing is best-effort. Custom server chat formats can result in `Server/unknown`
  as the sender; server-formatted names can also be imitated.
- Marking a message as a false positive records the review decision; it does not train or alter
  the detector.
- Standalone core checks do not prove Minecraft integration or OneClient runtime compatibility.
  Those require a successful Gradle build and an in-game test.
\n\nFilter policy: ordinary profanity (including common swear words) is not included in built-in rules. Hate speech, threats, bullying, sexual-content terms, and custom filters remain configurable.\n

Version 1.2 additions: per-player chat flood and repeated-message detection, spam toggle, sound-alert toggle, and refreshed dark moderation panel. Sound uses the game's UI note-block notification. Ordinary profanity remains excluded from built-in word rules.
