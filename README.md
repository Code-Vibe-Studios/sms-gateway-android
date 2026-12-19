# SMS Gateway – Android app

Turns one dedicated, always-plugged-in phone into the sending end of an SMS gateway, as specified in the
*SMS Gateway Android App PRD*. The phone receives a Firebase wake-up push carrying only a message id, fetches the
job from your server over HTTPS, sends the SMS from its SIM, and reports the result. It never talks to TMT directly.

Kotlin · Jetpack Compose · Foreground service · WorkManager · Room · OkHttp/Retrofit · Firebase Cloud Messaging.
Min SDK 26, target SDK 35. Distributed as a sideloaded APK.

## Build

1. **Firebase:** create a Firebase project, add an Android app with package `com.codevibe.smsgateway`, and put the
   downloaded `google-services.json` in `app/` (it is git-ignored). Without it the app builds but push cannot work.
2. **Signing (release):** create one keystore and **back it up** – updates only install over the old version if every
   build uses the same key. Then create `keystore.properties` in the repo root (git-ignored):
   ```
   storeFile=/path/to/gateway.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
3. Build with Android Studio, or:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
   The APK is at `app/build/outputs/apk/release/`. Copy it to the phone and install it.

## Server contract (HTTPS, JSON)

Every request carries `X-Device-Id` and `X-Device-Secret`. Base URL is the server address entered at setup.

| Call | Purpose |
|---|---|
| `POST api/device/register` `{fcmToken}` | Register the Firebase token (first launch, every refresh, and retries). |
| `POST api/device/jobs/{id}/ack` | Push received (best effort). |
| `GET api/device/jobs/{id}` → `{messageId, to, body, expiresAt}` | Fetch the job. `to` must be E.164; `expiresAt` is epoch ms. 404/410 → app reports `FAILED/JOB_NOT_FOUND`. |
| `POST api/device/jobs/{id}/result` `{status, reason?, at}` | `status` is `SENT`, `DELIVERED`, `FAILED` or `EXPIRED`. Retried with backoff until accepted. |
| `POST api/device/heartbeat` `{battery, charging, signal, simState, appVersion, at}` → `{pendingMessageIds: []}` | Every 60 s (configurable). Listed ids are processed like pushes, covering delayed or lost pushes. |

**Push:** a high-priority FCM **data** message `{"messageId": "<id>"}` (no `notification` block).

**Pairing QR code:** JSON `{"server":"https://…","deviceId":"…","secret":"…"}`.

Failure reasons the app reports: `SIM_ABSENT`, `INVALID_NUMBER`, `EMPTY_BODY`, `NO_PERMISSION`, `JOB_NOT_FOUND`,
`SEND_EXCEPTION`, `GENERIC_FAILURE`, `NO_SERVICE`, `RADIO_OFF`, `NULL_PDU`, `DELIVERY_FAILED`, `ERROR_<code>`.

## How it maps to the PRD

| PRD | Where |
|---|---|
| A-1 register token | `core/TokenRegistrar`, `GatewayMessagingService.onNewToken` |
| A-2/A-3 push, ack, fetch, expiry | `GatewayMessagingService`, `core/SendEngine` |
| A-4 send from chosen SIM with sent/delivered callbacks | `SendEngine.send`, `SimHelper`, `SmsResultReceiver` |
| A-5 report + offline retry | `ResultUploader` (Room + WorkManager exponential backoff) |
| A-6 never send twice | `SendEngine.process` (message id is the primary key of the job table) |
| A-7 heartbeat | `GatewayService.heartbeatOnce` |
| A-8 foreground service at launch and boot | `GatewayService`, `BootReceiver` |
| A-9 log of last 200 jobs, no OTP, last 4 digits only | `data/Db.kt`, `ui/LogScreen` |
| A-10 warnings | `ui/StatusScreen` |
| Staying alive | foreground service, FCM wake, battery exemption, boot receiver, 15-min `Watchdog`, wake lock only while sending |
| 20 messages / 30 min cap | `SendEngine` + `ConfigStore.sendCap`; extra ids stay `QUEUED` and are retried |

## Decisions to confirm on the real phone (PRD "first spike")

- **Foreground service type:** declared as `specialUse` (no Android 15 time limit, startable from boot). Confirm it
  behaves on the target Android version.
- **SMS permission for a sideloaded app:** newer Android may block it ("restricted setting"). If the Allow button does
  nothing, open *App info → ⋮ → Allow restricted settings*, then grant it.
- Delivery reports are sent (`DELIVERED`); the server may ignore them if sent status is enough.

## Not verified

This code was written without an Android SDK available, so it has **not been compiled or run**. Open it in Android
Studio, sync, and run the spike (send one SMS on the real phone) before relying on it.
