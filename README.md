![](./logo.png)

![](./main.jpg)

# Rattlegram Plus

[![License](https://img.shields.io/badge/License-0BSD-blue.svg)](LICENSE)
[![Language](https://img.shields.io/badge/Language-Java-orange)](https://www.java.com/)
[![API](https://img.shields.io/badge/API-24%2B-brightgreen)](https://developer.android.com/)
[![Platform](https://img.shields.io/badge/Platform-Android-green)](https://www.android.com/)
[![JNI](https://img.shields.io/badge/JNI-C%2B%2B-blue)](https://github.com/BI3BJU/Rattlegram_Plus)
[![GitHub last commit](https://img.shields.io/github/last-commit/BI3BJU/Rattlegram_Plus)](https://github.com/BI3BJU/Rattlegram_Plus)

**English | [简体中文](自述.md)**

Rattlegram Plus is an Android app for short text messaging over sound. It encodes a message into a COFDM audio signal that is played through the phone speaker (or fed into a radio's audio input) and decoded from the microphone, so two devices can exchange text without Wi-Fi or cellular networks.

This build is based on [Rattlegram Plus Plus](https://github.com/doodlecomms/Rattlegram_Plus_Plus) by doodlecomms and keeps its main features. Two changes are especially important:

- **Encryption uses the current Rattlegram Plus scheme** — transmission modes 17/18/19, AES-256-GCM, PBKDF2-HMAC-SHA256 and a per-message salt/AAD — instead of the older Rattlegram Plus Plus format.
- **A network beacon has been added** — APRS-IS beacon sending and receiving, with direct or relay parameters, position, radius and time-window filtering.

It builds on [Rattlegram Plus](https://github.com/BI3BJU/Rattlegram_Plus) by BI3BJU and the original [Rattlegram](https://github.com/aicodix/rattlegram) by aicodix. It uses the Rattlegram Plus application ID (`com.bi3bju.rattlegram_plus`), so installing it updates or replaces an existing Rattlegram Plus installation instead of installing alongside it.

**Current source version: 1.18.270101 (versionCode 24).**

## Main features

- 📡 **Audio messaging** — plaintext transmission modes 14/15/16, with up to 170 bytes per message, interoperable with the original Rattlegram.
- 🔐 **Encrypted messaging** — modes 17/18/19, automatic by message length, using AES-256-GCM and PBKDF2-HMAC-SHA256.
- 📻 **Radio beacon** — single-tap, double-tap and long-press gestures on the bell button for a single ping, a timed loop and the beacon settings.
- 🌐 **Network beacon (new)** — APRS-IS send and receive, direct or relay, position, fixed-width frequency/tone fields, radius and time-window filters.
- 📍 **Location messages** — the 📍 button fills the editor with the current position; received locations open in a map app with a pin labelled with the sender's call sign and contact note.
- 👤 **Contacts and history** — callsigns are added to Contacts automatically, with notes; received locations, call signs and messages are handled from the top-bar Contacts icon and the message list.
- ⚡ **Quick messages** — saved messages, with optional label, *Add my location* and *Encrypt*, open from the compose window.
- 🖼️ **Pictures** — send a photo as several ordinary messages with spare parts, optionally Robust or Encrypt.
- 🪖 **SALUTE reports** — a form for Size, Activity, Location, Unit, Time and Equipment, with a live capacity counter.
- 🔔 **Background listening and notifications** — optional receiving with the screen off and optional new-message notifications.
- 🧹 **Receive filters and input level** — ignore duplicate copies, unencrypted messages, non-contacts or your own call sign; optional microphone input-level meter.
- 🛡️ **Replay protection, app lock and hidden call sign** — optional anti-replay window, biometric app lock and anonymous encrypted transmissions.
- 🔑 **Password tools** — generate a random password, show/scan it as a QR code, optionally remember it on the phone, and unlock late-arriving encrypted messages.
- 📻 **Bluetooth radio and Hamlib rig control** — BTech UV-Pro / Vero VR-N76 audio over Bluetooth, and optional CAT frequency/PTT control over USB serial with Hamlib.
- 🎚️ **Audio and display options** — sample rates, channels, audio sources, carrier frequency, leading noise, fancy header, spectrum analyzer, night mode and more.
- 🌍 **Bilingual UI** — English and Simplified Chinese; on Android 13+ the app language can be chosen in system settings.

## Encryption

Rattlegram Plus uses the current Rattlegram Plus v1 encryption format.

- **Algorithm** — AES-256-GCM; the key is derived with PBKDF2-HMAC-SHA256 from the password and a random 8-byte salt.
- **Parameters** — 600,000 PBKDF2 iterations, 256-bit key, 12-byte random nonce and 16-byte GCM tag per message.
- **Salt authentication** — the 8-byte salt is sent with the message and is also passed to GCM as AAD, so tampering with it makes decryption fail.
- **Payload layout** — `nonce(12) || salt(8) || ciphertext || tag(16)`.
- **Buckets** — plaintext is padded with spaces to 49, 92 or 134 bytes; the 36-byte nonce/salt/tag overhead produces the 85, 128 or 170-byte encrypted payloads carried by modes 19, 18 or 17.
- **Legacy format** — the old single-SHA-256, no-salt / no-AAD format used by Rattlegram Plus Plus has been removed. Encrypted messages from that legacy format are not compatible with this app.

Plaintext modes 14/15/16 remain compatible with the original Rattlegram. Encrypted messages use modes 17/18/19, which the original Rattlegram ignores.

## Transmission modes

| Mode | Type | Plaintext capacity | On-air payload | Polar code K (N = 2048, includes 32-bit CRC) |
| --- | --- | ---: | ---: | ---: |
| 16 | plaintext, strongest | 85 B | 85 B | 712 |
| 15 | plaintext, balanced | 128 B | 128 B | 1056 |
| 14 | plaintext, fastest | 170 B | 170 B | 1392 |
| 19 | encrypted, strongest | 49 B | 85 B | 712 |
| 18 | encrypted, balanced | 92 B | 128 B | 1056 |
| 17 | encrypted, fastest | 134 B | 170 B | 1392 |

The encrypted mode is selected automatically from the message length. Optional hidden-call-sign and replay-protection data use some of the encrypted plaintext space, and the message capacity line in the composer shows what still fits.

## Beacons

### 📻 Radio beacon

- **Single-tap** the bell button at the bottom-left: if the loop is not running, send one ping; if the loop is running, stop it. A single ping does not start the loop; the button shows light green briefly during the single send and then returns to gray. The automatic loop keeps the button deep green.
- **Double-tap** the bell button to start the automatic loop: one ping immediately, then once per configured interval (1–1440 minutes, default 1 minute). Double-tapping while looping is ignored.
- **Long-press** the bell button to open **Beacon Configuration**; this does not change the loop state.
- The **Send radio beacon** checkbox (default on) controls whether single-tap and loop pings transmit audio.
- The three beacon switches start from defaults on every launch: **Send radio beacon** on, **Send network beacon** off, **Receive network beacon** on. The remaining beacon parameters (interval, frequencies, tone, position, radius, time window, direct/relay) are saved.
- If both radio and network sending are off, tapping the bell does nothing and reports "No beacon enabled". Turning both off while looping stops the loop.

### 🌐 Network beacon

- Open **Beacon Configuration** with a long-press on the bell.
- **Send network beacon** (off by default): choose **Direct** or **Relay**, then enter the frequency and tone (direct), the uplink/downlink frequencies and downlink tone (relay), the APRS position and the shared send interval. Frequencies are sent as six-digit kHz (`003000`–`999999`); tones are four-digit 0.1 Hz values (`0500`–`3000`, i.e. 50.0–300.0 Hz), or empty for no tone. Sending requires a 3–9 character call sign.
- **Receive network beacon** (on by default): the app receives beacons pushed by an APRS-IS server over a persistent TCP connection, filtered by receive radius (1–20 km; default 20 km). The time window (4–1440 minutes; default 4 minutes) is applied locally. The server-side filter also uses the receiver's position and radius, so only beacons inside the radius are delivered. Existing saved values of these settings are not migrated; values outside the new ranges are limited to the allowed ranges.
- A network beacon is sent only when a position is known. If latitude/longitude are 0,0 (no GPS fix), the send is skipped and a hint is shown. On every app launch the app requests one fresh location fix and keeps periodic location updates.
- When the position or receive radius changes significantly, the APRS-IS filter is refreshed automatically (throttled to once per 30 seconds; reconnects after about 5 seconds).
- Radio and network beacons coexist and are controlled independently.
- The network/APRS channel is independent of the audio channel (microphone, speaker and Bluetooth radio): sending or receiving network beacons alone does not start, stop or block audio transmission or reception. When the audio and network channels have different active modes, the shared bell button follows the network channel.

## How the modem works

The modem is the native C++ COFDM implementation in `app/src/main/cpp/`, built into `librattlegram.so`.

- **Waveform** — 256 payload subcarriers spaced 6.25 Hz apart, with about 1.6 kHz occupied bandwidth (default carrier 1500 Hz). Each symbol is 160 ms plus a 20 ms guard interval; a frame carries four payload symbols.
- **Modulation and coding** — differential QPSK with a polar code (N = 2048) and a 32-bit CRC, decoded with CA-SCL list decoding. The preamble is BCH(255,71) plus CRC-16 carrying a 55-bit header (base37 call sign + 8-bit mode), decoded with order-2 OSD.
- **Synchronization** — Schmidl-Cox correlation for timing and carrier-frequency offset, followed by per-carrier phase compensation with a Theil–Sen estimator.
- **Fancy header** — optionally draws the call sign as a 37×11 bitmap over 11 extra OFDM symbols.
- **Leading noise** — optionally prepends 0/1/3/6/11/22 noise symbols (about 0/¼/½/1/2/4 seconds).

## Message colour hints

| Colour | Meaning |
| --- | --- |
| Green | Sent messages (sent / encrypted sent / own ping) |
| Red | Failure or error messages (highest priority) |
| Blue | Received messages whose body contains your own call sign (case-sensitive) |
| Default | Other received messages |

## Quick messages

- The ⚡ button in the compose window opens the quick-message list. Tap an item to fill the message box with it (this replaces the current text); hold an item to edit or delete it.
- **Add** creates a new quick message. Each has an optional button name, message text, **Add my location** and **Encrypt**.
- The optional location is inserted into the message when the quick message is filled; a quick message is not transmitted automatically.
- The ⚡ list is also reachable after you start composing; the filled message can still be edited and sent with the normal **Send** button.

## Pictures and SALUTE reports

### 🖼️ Pictures

- Compose → **Picture**, then take a photo or choose one from the gallery. The preview shows the image size, the number of parts (plus spare parts) and the estimated sending time.
- **Small** is usually enough; **Medium** and **Large** send more detail. **Robust** is slower but tolerates weaker signals. **Encrypt picture** uses the same password-based encryption scheme.
- A picture is sent as a series of ordinary Rattlegram messages with spare parts, so a few lost parts can be rebuilt automatically. If too many parts are missing, the receiving bubble says how many are still needed; the sender can tap the picture and choose **Send again**.
- The receiver needs a build that includes the picture protocol. Other Rattlegram clients show the individual parts as text.

### 🪖 SALUTE reports

- **SALUTE Report** opens a form for **S – Size**, **A – Activity**, **L – Location**, **U – Unit**, **T – Time** and **E – Equipment**.
- Location can come from GPS as lat/long, Maidenhead grid or MGRS, or can be typed. Time can be UTC or local, using the current time or a typed value. MGRS falls back to lat/long at latitudes where it is unavailable.
- A live byte counter shows whether the report fits, including when encryption is enabled. The report is inserted into the compose box for the normal send action.

## Contacts, history and resending

- The **Contacts** icon is in the top bar, next to the call sign.
- The main call sign accepts 1–9 characters from `0-9` and `A-Z`; spaces and lowercase letters are rejected. The APRS network beacon additionally requires 3–9 characters.
- Any received call sign other than `ANONYMOUS` or blank is added automatically, with a note of the form "Auto-added at …", up to 100 contacts. This does not happen while the contacts-only receive filter is active.
- Tap a contact to fill `@CALL ` in the compose box (`CALL` is replaced by the contact's call sign). Long-press to select a contact, then modify or delete it.
- Tap a location message to open it in a map app; the sender's call sign and contact note are used for the map pin title. Tap a text message to fill the compose box. Tap a picture to view it.
- Long-press a message to resend it. The app asks for confirmation and, when a password is set, offers to send it encrypted; without a password it warns that the resend will be unencrypted. Messages that are still encrypted and unreadable cannot be resent.
- Received messages whose body contains your own call sign anywhere are shown in blue. Message history is limited to 100 entries.

## Security and privacy controls

- **Replay protection** (Danger Zone → Replay Protection, off by default) puts the time inside encrypted messages. Incoming encrypted messages are accepted only within the chosen window (30 seconds, 2 minutes, 10 minutes or 1 hour) and only once. Every station in the group must enable it; messages without a timestamp and repeats are rejected. It applies to encrypted text messages, not pictures.
- **Hide my call sign** (Danger Zone → Password) makes encrypted messages, locations, pictures and acknowledgments go out as `ANONYMOUS`. The real call sign is carried inside the encryption, so only stations with the password can reveal it. The encryption payload has slightly less room for text. Use it only where the local radio regulations allow it.
- **App lock** (Danger Zone → Lock App on Open) covers the app with the phone's fingerprint, face or screen lock when it is opened fresh. It also blocks screenshots and the recent-apps preview. It needs a screen lock; it is off by default.
- **Password** (Danger Zone → Password): set an 8–256-byte password, clear it, or generate a random 32-byte password shown as hexadecimal. **Show QR** / **Scan QR** transfer the password between two phones. The password stays in memory only unless **Remember password on this phone** is ticked; the remembered password is encrypted with an Android Keystore key and excluded from backups.
- Encrypted messages that arrive while the password is missing or wrong remain locked and can be unlocked later when the correct password is entered.
- **Delete Messages**, **Delete Messages on Close**, **Force Quit** and **Privacy Policy** remain in the menu. Wipe All Data from Rattlegram Plus Plus is not part of this build.

## Notifications, background listening and receive filters

- **New-message notifications** (Menu → Notifications, off by default) are shown only while the app is not on screen. The lock screen only says "New message"; with App lock on, sender and text are omitted. The menu links to the Android notification channel for sound and vibration settings.
- **Background listening** (Menu → Background Listening) keeps receiving with the screen off or another app in the foreground, while configured acknowledgments, repeats and beacons still work. A notification is shown while it listens and includes a **Stop** action. It uses more battery; some manufacturers, including Samsung, need the app set to *Unrestricted* in system battery settings. Closing the app stops it.
- **Receive filters** (Menu → Receive Filters) can ignore repeated copies of the same message from the same station within 10 minutes, ignore unencrypted messages, accept only messages from contacts, or ignore messages carrying your own call sign. Filtered messages are not shown, acknowledged or relayed by Repeater mode; the status line explains why. A call sign is only typed text, so filters reduce clutter but are not authentication — encryption is.
- **Show Input Level** (Decoder Settings) adds a live microphone input-level bar with a "too loud" warning for setting audio levels.
- **Acknowledgments** (Menu → Acknowledgments) can be off, sent only for messages starting with `@your call sign `, or sent for all messages. An acknowledgment is a short transmission sent under your call sign; the sender's message gets a "✓ Acknowledged by …" note.

## Radio integration

### 📻 Bluetooth radio audio

- Menu → **Bluetooth Radio** connects to a paired **BTech UV-Pro**; the **Vero VR-N76** uses the same protocol. The radio must be paired once in Android's Bluetooth settings and shows up as `UV-PRO`.
- While connected, receive and transmit use the radio's Bluetooth audio instead of the phone microphone/speaker. The microphone is off and audio-rate/channel settings are locked.
- A connected radio keys itself for transmission. Optional **Mute radio speaker** mutes the radio's speaker while connected and restores it on disconnect.
- Only one app can use the radio at a time; close HTCommander or similar apps before connecting.

### 📻 Rig control with Hamlib (optional)

- Off by default. Enable **Rig Control (Hamlib)** in the menu to control a radio on a **USB serial (CAT) cable**.
- Choose the Hamlib radio model, the USB adapter and the baud rate; Android asks for USB access when you tap Connect. The connection is not restored automatically after the app restarts.
- The status line shows the radio frequency while connected, and tapping it opens tuning (steps, typed frequency and saved frequencies). The app reads the radio frequency periodically while connected and on screen, never while transmitting or in the background.
- When CAT PTT is enabled, every transmission is keyed through the radio and unkeyed after audio finishes; if the radio is not connected, the transmission is refused instead of falling back to VOX. An optional setting switches the radio to a data mode on connect and restores the previous mode on disconnect.
- Release builds use a prebuilt `libhamlib.so`. If the library is not present in a source checkout, build it with the helper described in [hamlib/README.md](hamlib/README.md). CAT PTT only (not RTS/DTR), one radio at a time, adapter port 0. Software cannot guarantee an unkeyed radio if the phone loses power or Android kills the app; set the radio's own timeout timer.

## Audio, display and other inherited features

- **Spectrum Analyzer** (Decoder Settings) opens a real-time FFT spectrum and waterfall display for tuning.
- Encoder and decoder settings include output/recording sample rate, channel selection, audio source, carrier frequency, leading noise and fancy header.
- **Repeater Mode** can forward received messages after a configurable delay, with debounce options. Forwarding obeys the receive filters.
- **Night Mode**, **Delete Messages on Close**, **Force Quit**, **Ultrasonic** transmission and **Privacy Policy** are in the menu.
- **Callsign highlight**, message history and automatic contacts are included. The app starts with callsign `ANONYMOUS` until you set a valid one.
- The app has an optional built-in privacy policy.

## Storage and privacy

- Settings, message history (maximum 100 entries), contacts, quick messages, message drafts, beacon parameters and radio settings are stored in the app's private `SharedPreferences`. Received pictures are cached in app-private files. The app does not write settings files to a public Documents folder.
- The app's main preferences file, received pictures, and the remembered-password file are excluded from Android cloud backup and device-to-device transfer. `PasswordStore` encrypts the remembered password with an Android Keystore key that does not leave the phone.
- The optional password is kept in memory only unless **Remember password on this phone** is enabled. Message history and received pictures stay on the phone.
- Clearing the app's data or uninstalling it removes the private settings, history, contacts and cached pictures. **Delete Messages** clears the message history; **Delete Messages on Close** clears stored messages on the next fresh launch.

## Installation

1. Download an APK from the [Releases page](https://github.com/BI3BJU/Rattlegram_Plus/releases).
2. Allow installation from unknown sources in Android settings.
3. Install and open the app.
4. Grant microphone and location permissions when prompted.

The app requires Android 7.0 (API 24) or newer. Because it uses the Rattlegram Plus application ID, it updates/replaces Rattlegram Plus rather than installing beside it. The current source version is 1.18.270101.

## Building from source

```bash
git clone https://github.com/BI3BJU/Rattlegram_Plus.git
cd Rattlegram_Plus
```

- Requirements: Android Studio Ladybug (2024.2) or newer, JDK 17, Android SDK 36, NDK 28.2.13676358 and CMake 3.22.1.
- Open the project in Android Studio; the native library builds from `app/src/main/cpp/CMakeLists.txt`.
- Or build from the command line:

```bash
./gradlew assembleDebug
```

- **Release signing**: create a UTF-8 `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleRelease`. Without that file, release builds fall back to the debug signature. Never commit `keystore.properties`, `*.jks` or `*.keystore`.
- **Hamlib** is not rebuilt by Gradle: release builds use the prebuilt `app/src/main/jniLibs/<abi>/libhamlib.so`. If it is missing from your checkout, build it with [hamlib/README.md](hamlib/README.md).
- Unit tests: `./gradlew testDebugUnitTest`.

## Permissions

| Permission | Purpose |
| --- | --- |
| `RECORD_AUDIO` | Receive messages through the microphone (required). |
| `POST_NOTIFICATIONS` | Optional new-message and background-listening notifications; asked for when enabled. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` / `WAKE_LOCK` | Optional background listening with the screen off. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Location messages, SALUTE reports and the APRS-IS beacon position. |
| `INTERNET` | APRS-IS network beacon and map links. |
| `BLUETOOTH` / `BLUETOOTH_CONNECT` | BTech UV-Pro / Vero VR-N76 Bluetooth radio audio. |
| `CAMERA` | Scan a password QR code (provided by the QR-code library). |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | Optional app lock. |
| USB host access | Optional Hamlib rig control; Android asks for access to the USB CAT adapter when connecting. No app permission is added. |

Storage permissions are not requested; the app uses its private storage and MediaStore for saved pictures.

## Localization

The app ships with English (default) and Simplified Chinese (`values-zh-rCN`). The language follows the system setting; on Android 13+ the per-app language can be changed in system settings. All user-visible strings are kept in `res/values*/strings.xml`, including plurals.

## Libraries and dependencies

- **AndroidX** — AppCompat, Material Components and related AndroidX libraries.
- **Native C++ library** — COFDM modem, polar coding and DSP adapted from aicodix Rattlegram / modem / code / dsp (0BSD).
- **libsbc** — Bluetooth SBC audio codec (Apache 2.0).
- **ZXing / zxing-android-embedded** — QR-code generation and scanning (Apache 2.0).
- **libhamlib** — optional rig control (LGPL 2.1 or later; release APKs use the prebuilt library, and the source tree includes its build script and patches).
- **usb-serial-for-android** — USB serial CAT adapters (MIT).
- **No external GMS / Play Services** — location uses Android's built-in `LocationManager`.
- **No external crypto libraries** — encryption uses the platform's `javax.crypto` (AES-GCM) and `java.security` (PBKDF2-HMAC-SHA256, `SecureRandom`).
- **APRS-IS** — plain TCP sockets in `Aprs.java`; no third-party client library.

Third-party notices and license texts are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Contributing

Contributions are welcome. Please open an issue or submit a pull request.

- Use the [GitHub issue tracker](https://github.com/BI3BJU/Rattlegram_Plus/issues) to report bugs and feature requests.
- Report the app version (Menu → About), phone model and Android version, and, if a radio is involved, the radio model and connection method.
- Follow the code style of the existing source code.

## License and credits

- **Rattlegram** — Copyright 2022 aicodix GmbH, BSD Zero Clause License. Modem, polar codes and DSP: [aicodix/modem](https://github.com/aicodix/modem), [aicodix/code](https://github.com/aicodix/code), [aicodix/dsp](https://github.com/aicodix/dsp).
- **Rattlegram Plus** — BI3BJU: the Rattlegram Plus app, encryption scheme, beacons, APRS-IS, contacts and Material UI.
- **Rattlegram Plus Plus** — doodlecomms: the independent fork whose main features this build is based on. See [doodlecomms/Rattlegram_Plus_Plus](https://github.com/doodlecomms/Rattlegram_Plus_Plus).
- **Bluetooth protocol details** were learned from [HTCommander](https://github.com/Ylianst/HTCommander) by Ylian Saint-Hilaire (Apache 2.0); the implementation in `RadioLink.java` is independent.
- Library notices and licenses: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

This project is released under the BSD Zero Clause License; see [LICENSE](LICENSE).

## Disclaimer

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHORS DISCLAIM ALL WARRANTIES WITH REGARD TO THIS SOFTWARE. Transmit only on frequencies and with content you are licensed for. Many amateur radio rules do not allow encrypted messages — check your local regulations.
