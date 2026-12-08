# Televoi

Minimal, battery-efficient Android app in Kotlin that monitors Telegram notifications with zero idle network/CPU usage and auto-plays incoming voice messages when any selected Bluetooth audio device is connected.

## Architecture

- **Zero-Idle Listener (`TelegramNotificationListener`)**: Fast-fail checks against Telegram package names, cached DataStore settings (no disk I/O on the notification thread), active phone/VoIP call state, active Bluetooth audio outputs (`A2DP`, `BLE Headset`, `SCO`) matching any selected trigger device, and voice notification keywords (including `MessagingStyle` latest-message inspection and group summary filtering).
- **On-Demand Foreground Service (`VoicePlaybackService`)**: Starts only when triggered, acquires a ref-counted TDLib session (`TdLibManager`), fetches/streams voice notes via `GetChats` + `UpdateNewMessage`, downloads `.ogg` files, plays them via Media3 ExoPlayer (`VoicePlayer`) with `AUDIOFOCUS_GAIN_TRANSIENT` (pausing/resuming background music), syncs listened state via `OpenMessageContent` (and optionally marks read via `ViewMessages`), cleans up downloaded files, and tears down cleanly after the configured idle grace period.
- **Speaker-Leak Protection**: Immediately stops playback via `setHandleAudioBecomingNoisy(true)` and `AudioDeviceCallback` if no selected Bluetooth device remains connected mid-message.
- **Playback Controls**: Silent low-importance foreground notification includes **Skip** and **Stop** actions.

## Setup

1. Obtain your `api_id` and `api_hash` from [my.telegram.org](https://my.telegram.org).
2. Optionally copy `local.properties.example` to `local.properties` and set:
   ```properties
   TELEGRAM_API_ID=123456
   TELEGRAM_API_HASH=your_api_hash
   ```
   (You can also enter or override credentials directly in the app's **API Keys** section.)
3. Build and run unit tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```

## Required Runtime Permissions

Grant all four items in the **Permissions** card on first launch:
- **Notification Access** (`NotificationListenerService`)
- **Bluetooth Connect** (`BLUETOOTH_CONNECT`)
- **Notifications** (`POST_NOTIFICATIONS` on Android 13+)
- **Battery Optimization Exemption** (required on Android 12–15+ to start the `mediaPlayback` foreground service while the screen is locked)

## Device Verification Checklist

- Screen locked + target BT headphones connected → voice note auto-plays within ~2–4s and marks as listened in Telegram.
- Target BT disconnected → service never starts; disconnecting mid-playback halts playback immediately without falling back to the phone speaker.
- Music playing → pauses during voice note and resumes automatically afterward.
- Consecutive voice notes → queued immediately via `UpdateNewMessage` without TDLib cold-start; service tears down after the idle timeout (default 30s).
