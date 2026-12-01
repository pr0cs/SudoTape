# SudoTape

Measure something, take a photo of it, and draw the measurement on the picture.

SudoTape is an Android app for notes with pictures. Drag a line across a photo, and label it with the measurement
you took. SudoTape never computes a measurement; every label is what you typed or said. It can be anything: 30 cm,
6 ft, or a note.

It is free, with no ads, no account and no tracking, and it is not on the Play Store. You build it yourself, or
have a coding agent build it for you, from code you can read first.

| Projects | Measure a window | Draw, lift, speak |
|---|---|---|
| <img src="docs/home.png" width="250" alt="The home screen: the SudoTape title art above two projects"> | <img src="docs/editor.png" width="250" alt="The editor: a window with its width and height marked, and the colour choices open below"> | <img src="docs/dictate.gif" width="250" alt="A line is drawn across a photo, its label reads Listening, then 6 ft"> |

## Watch it

The basics, 90 seconds, without sound:

https://github.com/user-attachments/assets/d4baa34d-a356-4b08-8134-5e4ed53e6885

Importing a project, 50 seconds, without sound:

https://github.com/user-attachments/assets/1e1e612d-c8a6-4531-9659-bb33410b4fee

Both are also in [docs](docs), with a picture of the [settings](docs/settings.png). The photos in the pictures and
videos are AI-generated.

## What it does

- **Draw markers on photos.** One finger draws, two fingers pan and zoom. Handles move either end or the whole line.
- **Style them.** Colour, width, solid or dashed, six end caps, and where the label sits. The star makes a style the
  default for new markers.
- **Dictate labels.** With *Dictate new values* on, draw a line, lift, and say "30 cm". The label reads what was heard.
- **Keep projects.** A project holds several photos and saves itself. Undo and Redo work while a photo is open.
- **Export and share.** Save marked-up photos to the gallery as JPEGs, or share them with another app.
- **Move whole projects.** Share a project as a ZIP archive, and import it into SudoTape on another phone.

## Requirements

Android 16 (API 36) or newer. It was developed on a Pixel 10, the only phone it has been tested on.

## Build it

**With a coding agent:** clone this repository, open it in your agent, and ask it to build and install SudoTape.
[AGENTS.md](AGENTS.md) tells it the tools, the versions and the commands.

**By hand:** open the folder in a current Android Studio, let it sync, connect your phone with USB debugging on, and
press Run. The command-line steps are in [AGENTS.md](AGENTS.md).

Good to know:

- A debug build is signed with a key made on your computer. An update must be built with the same key to install
  over the old one.
- **Uninstalling SudoTape deletes your projects.** Share the ones you want to keep as archives first.

## Privacy and risks

What you can check for yourself, and where:

- **No internet permission.** SudoTape cannot open a network connection
  (`app/src/main/AndroidManifest.xml`).
- **One Android permission: the microphone.** It is asked for only when you turn dictation on.
- **No access to your photo library.** You pick photos in Android's own photo picker, or share them to SudoTape.
  *Take photo* opens the phone's own camera app.
- **Dictation uses your phone's speech recogniser, and your speech may leave the phone.** SudoTape keeps no sound and
  cannot send any. It asks the phone's on-device recogniser first. If that lacks your language or its language
  pack, SudoTape uses the phone's ordinary recogniser (Speech Services by Google, on a Pixel), a separate app that may
  send speech to its maker's servers. SudoTape cannot tell whether it does. On the Pixel 10 it was tested on, the
  ordinary one is used, and it also works in airplane mode. If this matters to you, leave dictation off, which it is
  until you turn it on, or make it on-device only: the comments in
  `app/src/main/java/net/pixelsystems/sudotape2/ui/editor/ValueListener.kt` say how, and what changes.
- **No cloud backup.** Android's app backup is off. A direct transfer to a new phone may still copy projects. If
  you lose the phone, you lose the projects you have not shared.
- **Archives hold original photos.** A project's ZIP contains its photos as they came in, including any details
  stored in them, such as the date or place. Exported JPEGs are drawn afresh, without those details.
- **Importing.** An archive's paths cannot place files outside the new project, and an archive that unpacks to too much
  is refused, with nothing kept. Photos in it are opened by Android's own decoder. Still, import archives only from
  people you trust.

## History

SudoTape first came out in 2012. This is a new app with the same idea, written in Kotlin with Jetpack Compose and
Material 3. The code was written with Claude, an AI coding agent, directed and tested by Will May using the
original 2012 source as a guide.

## Credits and licence

Title art and logo by [Jesse Virgil](https://www.behance.net/jessevirgil), who drew them for the 2012 app.

Copyright 2026 Will May. Licensed under the [Apache License 2.0](LICENSE); see also [NOTICE](NOTICE).
