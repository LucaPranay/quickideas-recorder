<p align="center">
  <img src="docs/pictures/watch-recording.png" alt="The watch while recording: a timer, a Pause button and a red Stop button" width="220">
  <img src="docs/pictures/watch-keep.png" alt="The watch after recording: the question Keep this idea?, with the buttons Keep and Discard" width="220">
  <img src="docs/pictures/watch-tags.png" alt="The watch showing a list of tags to tick, with a green Done button on top" width="220">
</p>

<p align="center"><strong>
  <a href="https://github.com/LucaPranay/quickideas-recorder/releases">Download</a> ·
  <a href="https://github.com/LucaPranay/quickideas-recorder/issues">Report a bug</a>
</strong></p>

# QuickIdeas Recorder for Android Wear & Android Phone

QuickIdeas Recorder saves spoken ideas from your wrist. Open it on the watch and it starts recording. When you stop, you keep or discard the idea and can add tags. The recording then moves to your phone.

There are two apps that work together, one for the watch and one for the phone. On the device, both are called "Quick Ideas".

**This is an early version (0.1.0).** It was made for one person and has been used only on a Galaxy Watch 8 with a Galaxy S24. Long recordings and battery use over several days have not been measured.

## On the watch

- "Record idea" starts recording as soon as it opens. There is also a tile with a record button.
- You can pause and go on. Recording continues with the screen off.
- After Stop, choose Keep or Discard, then tick any tags you want. The tags in the picture are one person's own list; the app starts with general ones, and you can change them on the phone.
- "Ideas list" shows the ideas still waiting on the watch. Tap one to play it.
- The phone can be away while you record. Ideas wait on the watch and are sent when the phone is connected again. The watch deletes its copy after the phone confirms that the idea arrived.

If you close the screen without choosing Keep or Discard, the idea counts as kept after 30 minutes.

On a Galaxy Watch you can choose "Record idea" for the double press of the Home button, in the watch settings.

## On the phone

<p align="center">
  <img src="docs/pictures/phone-ideas.png" alt="The phone app: a red button called Record an idea, and below it a list of ideas, each with its date, length, tag and the buttons Play and Delete" width="320">
</p>

The picture is from the author's own copy, which also sends ideas to a PC. The app you download saves them on the phone only.

- Ideas from the watch appear in a list, where you can play or delete them.
- "Record an idea" records on the phone too, with the same tags.
- The "Tags" tab is where you add, remove and reorder tags. The watch copies the new list when it is connected.

Every idea is saved in the phone folder `Documents/QuickIdeas` as two files: the recording (`.ogg`) and a small text file (`.json`) with its tags, date and length.

Neither app asks for internet access. The watch sends recordings only to a phone connected directly to it.

## Turning ideas into text

The apps do not write out what you said. Because the recordings are ordinary audio files in an ordinary folder, you can give them to a transcription program.

One way that works: copy the folder to a computer with [Syncthing](https://syncthing.net/), and transcribe the recordings there with [faster-whisper](https://github.com/SYSTRAN/faster-whisper), which is free and runs on your own computer. A small script can then send the text and the tags to a notes app such as Notion. That script is not part of this project.

## Install

You need a phone with Android 11 or newer and a watch with Wear OS 4 or newer. Install both files from the same release, because the watch and the phone accept each other only when both apps are signed with the same key.

**Phone:** download `QuickIdeas-phone-0.1.0.apk` on the phone and open it. Android will ask you to allow installing from that source.

**Watch:** this needs a computer with Google's [Platform Tools](https://developer.android.com/tools/releases/platform-tools), and the computer and watch on the same Wi-Fi.

1. On the watch, open Settings, then the "About watch" page, and tap the build number (called "Software version" on some watches) seven times. This turns on "Developer options".
2. In "Developer options", turn on "Wireless debugging" and choose "Pair new device". The watch shows a code and an address.
3. On the computer, run these commands with the addresses shown on your watch. The address for `connect` is on the main "Wireless debugging" screen and has a different number at the end.

```
adb pair ADDRESS_FROM_THE_PAIRING_SCREEN
adb connect ADDRESS_FROM_THE_MAIN_SCREEN
adb -s ADDRESS_FROM_THE_MAIN_SCREEN install QuickIdeas-watch-0.1.0.apk
```

4. Turn "Wireless debugging" off again when you are done.

Google explains the same steps in [Debug a Wear OS app](https://developer.android.com/training/wearables/get-started/debugging).

## Build it yourself

You need JDK 21 and the Android SDK, platform 36.

```
./gradlew :mobile:assembleRelease :wear:assembleRelease
```

The watch app is in `wear`, the phone app in `mobile`. Both are written in Kotlin with Jetpack Compose. Build both on the same computer, so that they share a signing key.

## License

[GNU AGPL v3](LICENSE). You can use, change and share the apps for free. If you share a changed version, you must share its source code too.
