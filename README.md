![](./logo.png)

![](./main.jpg)

# Rattlegram Plus

[![License](https://img.shields.io/badge/License-0BSD-blue.svg)](LICENSE)
[![Language](https://img.shields.io/badge/Language-Java-orange)](https://www.java.com/)
[![API](https://img.shields.io/badge/API-24%2B-brightgreen)](https://developer.android.com/)
[![Platform](https://img.shields.io/badge/Platform-Android-green)](https://www.android.com/)
[![JNI](https://img.shields.io/badge/JNI-C%2B%2B-blue)](https://github.com/BI3BJU/Rattlegram_Plus)
[![GitHub last commit](https://img.shields.io/github/last-commit/BI3BJU/Rattlegram_Plus)](https://github.com/BI3BJU/Rattlegram_Plus)

Rattlegram Plus is an Android app for short text messaging over sound. It encodes a message into a COFDM audio signal that can be played through the phone's speaker (or fed into a radio's audio input) and decoded from the microphone, so two devices can exchange text without Wi‑Fi, Bluetooth or cellular networks.

It is a continuation of the original Rattlegram (the COFDMTV modem by Ahmet Inan / aicodix). Rattlegram Plus adds end-to-end encryption, a radio beacon, an APRS-IS network beacon, a contact list and a bilingual (English / Simplified Chinese) minimal Material interface.

## Features

- 📡 **Audio-based messaging** – send and receive text through sound (speaker and microphone).
- 🔐 **End-to-end encryption** – optional AES-256-GCM using transmission modes 17, 18 and 19. The key is derived with PBKDF2-HMAC-SHA256 (600,000 iterations, 32-byte output) from the password and a per-message 8-byte random salt. Each message uses a 12-byte random nonce and a 16-byte GCM tag; the salt is passed as AAD so it is authenticated by the tag. Payload layout: `nonce(12) + salt(8) + ciphertext + tag(16)`.
- 📶 **Spectrum analyzer** – real-time FFT (spectrum) and waterfall (spectrogram) display for signal tuning.
- 📻 **Radio beacon** – single-tap the bell to send one empty-message ping (or stop a running loop), double-tap to start the automatic loop (1–10 minutes, default 1 minute), long-press for beacon settings; the button turns green while looping.
- 🌐 **Network beacon** – sends and receives APRS-IS beacons (direct or relay) carrying APRS position, fixed-width frequency and tone fields, for wide-area presence detection. Filtered by radius (1–20000 km) and time window (10–1440 minutes).
- 🎚️ **Flexible audio settings** – sample rate, channel selection, audio source, carrier frequency, leading noise, fancy header.
- 📨 **Message history** – persistently stored (max 1000 entries), displayed with sent/received styling.
- 👤 **Contacts** – received callsigns are saved automatically (`ANONYMOUS` and blank excluded, max 100), with notes, modify and delete support; tapping a contact fills `@[callsign] ` in the compose box.
- 🔑 **Password management** – supports 8–256-byte passwords or generates a 32-byte random hex password; the password is kept in memory only and must be re-entered after restart.
- 🔵 **Callsign highlight** – received messages whose body contains your own callsign anywhere are shown in blue.
- 🌍 **Bilingual UI** – English and Simplified Chinese, following the system language; on Android 13+ the app language can also be chosen in system settings.

## Transmission Modes

| Mode | Type | Plaintext capacity | On-air payload | Polar code K (N = 2048, includes 32-bit CRC) |
| --- | --- | ---: | ---: | ---: |
| 16 | plaintext, strongest | 85 B | 85 B | 712 |
| 15 | plaintext, balanced | 128 B | 128 B | 1056 |
| 14 | plaintext, fastest | 170 B | 170 B | 1392 |
| 19 | encrypted, strongest | 49 B | 85 B | 712 |
| 18 | encrypted, balanced | 92 B | 128 B | 1056 |
| 17 | encrypted, fastest | 134 B | 170 B | 1392 |

- Mode 0 is the beacon (preamble only, no payload).
- The encrypted modes are chosen automatically from the message length: the plaintext is padded with spaces to 49 / 92 / 134 bytes, and the 36-byte nonce/salt/tag overhead brings the payload to 85 / 128 / 170 bytes — exactly the capacity of the corresponding plaintext mode.

## Message Color Hints

| Color | Meaning |
| --- | --- |
| Green | Messages you sent (sent / encrypted sent / own ping) |
| Red | Failure or error messages (highest priority) |
| Blue | Received messages containing your own callsign anywhere in the body (case-sensitive) |
| Default | Any other received message |

## How It Works

The modem is a native C++ COFDM implementation (header-only templates under `app/src/main/cpp/`, built into `librattlegram.so`).

- **Waveform** – 256 payload subcarriers spaced 6.25 Hz apart, giving an occupied bandwidth of about 1.6 kHz (default carrier frequency 1500 Hz). Each symbol is 160 ms followed by a 20 ms guard interval; a frame carries four payload symbols.
- **Modulation and coding** – differential QPSK (2 bits per subcarrier per symbol). The payload is a polar code (N = 2048) protected by a 32-bit CRC and decoded with CA-SCL list decoding; the preamble is a BCH(255,71) code plus CRC-16 carrying a 55-bit header (base37 callsign + 8-bit mode), decoded with order-2 OSD.
- **Synchronization** – Schmidl-Cox correlation for symbol timing and carrier frequency offset, followed by per-carrier phase compensation (Theil–Sen estimator).
- **Fancy header** – optionally draws the callsign as a 37×11 bitmap over 11 extra OFDM symbols (visible on the waterfall).
- **Leading noise** – optionally prepends 0/1/3/6/11/22 noise symbols (about 0/¼/½/1/2/4 s).
- **Compatibility** – plaintext modes 14/15/16 interoperate with the original Rattlegram; upstream receives modes 17/18/19 as unsupported and ignores them, which is the intended behaviour for encrypted messages.

### Encryption

- **Encrypt** – the plaintext is padded with `0x20` to 49, 92 or 134 bytes, encrypted with AES-256-GCM, and the 36-byte header (nonce + salt + tag) is prepended. Transmission modes 17/18/19 carry 85/128/170-byte ciphertext payloads.
- **Decrypt** – the receive path takes 85/128/170 bytes according to the mode, derives the key from the password and the 8-byte salt, verifies the GCM tag, and strips trailing spaces. A tag mismatch (wrong password, tampered salt, corrupted ciphertext) makes decryption fail and nothing is displayed.
- The legacy single-SHA-256 / no-salt format has been removed; only the PBKDF2 + AES-GCM format is accepted.

## Beacons

### 📻 Radio Beacon

- **Single-tap** the bell button: if the loop is not running, send exactly one ping; if the loop is running, stop it. A single ping does not enter the loop, so the button stays in its normal color.
- **Double-tap** the bell button to start the automatic loop (one ping immediately, then once per interval, 1–10 minutes, default 1 minute). Double-tapping while the loop is already running is ignored.
- **Long-press** the bell button to open **Beacon Configuration**; the loop state is not changed. The first section is **Radio beacon** with the checkbox **Send radio beacon** (default on); each ping, single or loop, sends audio only when it is checked.
- The three beacon switches start from their defaults on every app launch: **Send radio beacon** on, **Send network beacon** off, **Receive network beacon** on. They are not restored from saved settings; all other beacon parameters (interval, frequencies, tone, position, radius, time window, direct/relay) are saved.
- If both **Send radio beacon** and **Send network beacon** are off, single/double tap does nothing and shows "No beacon enabled". While running, turning both off in the dialog stops the loop.

### 🌐 Network Beacon

- Long-press the beacon button to open **Beacon Configuration**.
- **Send network beacon** (off by default): choose **Direct** or **Relay**, enter frequency and tone (direct) or uplink/downlink frequencies and downlink tone (relay), APRS position, and the shared send interval. Frequencies are sent as six-digit kHz (`003000`–`999999`); tones as four-digit 0.1 Hz (`0500`–`3000`, i.e. 50.0–300.0 Hz) or empty for no tone. A 3–9 character call sign is required.
- **Receive network beacon** (on by default): beacons are pushed by an APRS-IS server over a persistent TCP connection, filtered by receive radius (1–20000 km); the time window (10–1440 minutes) is applied locally. The server-side filter uses the receiver's position and radius, so a beacon is delivered only when it lies within the receiver's radius.
- The network beacon is sent only when a position is known: if latitude/longitude are 0,0 (no GPS fix), it is skipped and a hint is shown. On every app launch the app requests one fresh location fix and also keeps periodic location updates.
- If the position or the receive radius changes significantly, the APRS-IS filter is refreshed automatically (throttled to once per 30 seconds; the connection reconnects with a ~5 s delay).
- The radio and network beacons coexist and are controlled independently.

## Storage

Configuration and data are kept as plain JSON text files:

- `Documents/Rattlegram_Plus/settings.txt` – settings (audio, carrier, callsign, draft, beacon configuration, position). The three beacon on/off switches are not saved and reset to defaults on each launch.
- `Documents/Rattlegram_Plus/contacts.txt` – contacts.
- `Documents/Rattlegram_Plus/history.txt` – message history (max 1000 entries).

On Android 10+ the files are written through MediaStore; on Android 9 and below through the storage permissions. If the public directory is not available, the app falls back to its own external files directory.

## Installation

1. Download the latest APK from the [Releases page](https://github.com/BI3BJU/Rattlegram_Plus/releases).
2. Enable **Install from unknown sources** in Android settings.
3. Install and launch the app.
4. Grant microphone and location permissions when prompted.

> ⚠️ This app requires Android 7.0 (API 24) or higher. Encrypted messages use Android's built-in `javax.crypto` (AES-GCM) and PBKDF2-HMAC-SHA256.

## Building from Source

```bash
git clone https://github.com/BI3BJU/Rattlegram_Plus.git
cd Rattlegram_Plus
```

- Requirements: Android Studio Ladybug (2024.2) or newer with JDK 17, Android SDK 36, NDK 28.2.13676358 and CMake 3.22.1.
- Open the project in Android Studio; the native library is built automatically from `app/src/main/cpp/CMakeLists.txt`.
- Or build from the command line:

```bash
./gradlew assembleDebug
```

- **Release signing**: create `keystore.properties` in the project root (UTF-8) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleRelease`. Without that file the release build falls back to the debug signature. Never commit `keystore.properties`, `*.jks` or `*.keystore`.

## Usage Guide

### 🗣️ Sending Messages

1. Tap the compose button (📝) at the bottom-right.
2. Enter text:
   - **Plain**: up to 170 bytes;
   - **Encrypted**: up to 134 plaintext bytes. The payload is padded to 49 / 92 / 134 bytes and the 36-byte nonce/salt/tag overhead brings the on-air payload to 85 / 128 / 170 bytes (modes 19 / 18 / 17).
3. Optionally check **Encrypt** (requires a password set in the menu).
4. Tap **Send** – the audio plays and the message appears as "Sent".
5. Tapping a message in the history pre-fills it in the compose box; long-pressing it re-transmits it immediately.

### 📶 Spectrum Analyzer

- Choose **Spectrum Analyzer** from the menu.
- A dialog shows the real-time FFT spectrum and waterfall.
- Use it to fine-tune the carrier frequency or check signal quality.

### 🔐 Setting a Password

- Open menu → **Password**.
- Enter a password (8–256 bytes) or tap **Generate random password** to create a 64-character hex string from 32 random bytes.
- Once set, outgoing messages can be encrypted (modes 17/18/19) and received encrypted messages are decrypted automatically; a wrong or missing password discards the message.
- The password is kept in memory only and must be re-entered after the app restarts.
- Clear the password field and confirm to disable encryption.

### 👤 Contacts

- Open menu → **Contacts**.
- Any received callsign (except `ANONYMOUS` and blank callsigns) is automatically added with note "Auto-added at …", up to 100 contacts.
- Long-press a list item to highlight it, then use **Modify** or **Delete**.
- Tapping a contact fills `@[callsign] ` in the compose box.
- Received messages containing your own callsign anywhere in the body are highlighted in blue.

## Permissions

| Permission | Purpose |
| --- | --- |
| `RECORD_AUDIO` | Microphone access (required). |
| `INTERNET` | APRS-IS network beacon. |
| `ACCESS_FINE_LOCATION` | Precise GPS location for the network beacon position. |
| `ACCESS_COARSE_LOCATION` | Approximate location for the network beacon position. |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | Settings, contacts and history files on Android 9 and below only. |

## Configuration Options (Menu)

| Option | Description |
| --- | --- |
| Output / recording sample rate | 8, 16, 32, 44.1, 48 kHz |
| Channel selection | Default / first / second / sum (receive only) / analytic signal |
| Audio source | Default, microphone, camcorder, voice recognition, unprocessed (API 24+) |
| Carrier frequency | 1000–3000 Hz in normal mode with 50 Hz steps; analytic mode supports −3000–3000 Hz |
| Leading noise | Prepend 0, ¼, ½, 1, 2 or 4 seconds of noise (0/1/3/6/11/22 symbols) |
| Fancy header | Draw the callsign bitmap over 11 extra OFDM symbols |
| Spectrum analyzer | Open the real-time spectrum/spectrogram dialog |
| Password | Set, clear or generate an encryption password (memory only) |
| Contacts | View, add, modify and delete contacts |
| Delete messages | Clear the message history |
| Force exit | Save and fully exit the app |

## Localization

The app ships with English (default) and Simplified Chinese (`values-zh-rCN`). The language follows the system setting; on Android 13+ the per-app language can be changed in system settings. All user-visible strings are kept in `res/values*/strings.xml`, including plurals.

## Libraries and Dependencies

- **AndroidX** – AppCompat, Material Components, ConstraintLayout and Activity.
- **Native C++ library** – COFDM modem, polar coding and DSP (adapted from aicodix Rattlegram / modem / code / dsp, 0BSD).
- **No external GMS / Play Services** – location uses only Android's built-in `LocationManager`.
- **No external crypto libraries** – encryption uses the platform's `javax.crypto` (AES-GCM) and `java.security` (PBKDF2-HMAC-SHA256, `SecureRandom`).
- **APRS-IS** – plain TCP sockets in `Aprs.java`, no third-party client library.

## Contributing

Contributions are welcome! Please open an issue or submit a pull request.

- Use the GitHub issue tracker to report bugs and feature requests.
- Follow the code style of the existing source code.

## License

This project is licensed under the 0BSD License – see the [LICENSE](LICENSE) file for details.

## Acknowledgments

- Original Rattlegram and the COFDMTV modem by Ahmet Inan <inan@aicodix.de> (0BSD).
- Polar list decoding, ordered statistics decoding and DSP primitives adapted from aicodix (0BSD).
- Fancy header font based on Terminus Font (SIL Open Font License).
- Rattlegram Plus maintained by BI3BJU <guerilla1949@gmail.com>.

## Disclaimer

This app is provided "as is" for experimental and educational purposes. The author is not responsible for any misuse or damage caused by this software.
