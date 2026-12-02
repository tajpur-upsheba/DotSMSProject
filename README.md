# Dot SMS Gateway (Dot.Solution, Bangladesh)

Native Android SMS Gateway application built with Kotlin, Jetpack Compose, Material 3, Room, and Retrofit/OkHttp for connecting your Android device's Airtel Bangladesh SIM directly to your own PHP/MySQL HTTPS backend.

## Architecture & Security Highlights

- **Minimum / Target SDK**: API 29 (Android 10) – API 36
- **UI**: Jetpack Compose + Material 3 with responsive `NavigationBar` / `NavigationRail`, Bangla (`বাংলা`) & English (`EN`) runtime localization, Green Connected / Red Disconnected indicators.
- **SIM & SMS Engine**:
  - `SimManagerHelper`: Uses Android `SubscriptionManager` to inspect real active SIM slots, carrier names, MCC/MNC (including Airtel BD), and multi-SIM selection.
  - `SmsDispatcher` & `SmsStatusReceiver`: Uses native `SmsManager` (`divideMessage`, `sendTextMessage`, `sendMultipartTextMessage`) with GSM-7 and Bangla Unicode (UCS-2) support and part-level `PendingIntent` callbacks.
  - **No unsafe auto-resend**: Uncertain or unconfirmed delivery reports never trigger automatic duplicate resending.
- **Persistence & Deduplication**:
  - Room database (`DotGatewayDatabase`) with `@PrimaryKey messageId` (`OnConflictStrategy.IGNORE`) and atomic `claimNextPending` transactions to prevent duplicate SMS sending.
  - Persistent audit log (`AuditLogEntity`) recording auth, sync, dispatch, callback, and security events.
- **Security**:
  - Android Keystore (`AES/GCM/NoPadding`, 256-bit) encrypted storage (`SecureTokenStorage`) for the Device API token.
  - Strict HTTPS-only enforcement (`android:usesCleartextTraffic="false"` + `HttpsAuthInterceptor`).
  - `CredentialRedactor` ensures API tokens never appear in logs or UI.
  - Explicit user activation dialog required before starting `SmsGatewayService`.

---

## PHP / MySQL HTTPS API Contract

Every request from the app includes:
- `Authorization: Bearer <DEVICE_API_TOKEN>`
- `X-Device-Id: <DEVICE_ID>`
- `Accept: application/json`

### 1. `POST /device/auth`
Verifies device registration & token.
```json
// Request
{
  "device_id": "dot-gw-a1b2c3d4",
  "app_version": "1.0",
  "device_model": "Samsung SM-A546E",
  "android_version": 14,
  "sim_slots": [
    { "slot_index": 1, "subscription_id": 2, "carrier_name": "Airtel", "country_iso": "BD" }
  ]
}

// Response
{ "authenticated": true, "message": "Device authorized", "server_time": "2026-12-02T12:00:00Z" }
```

### 2. `POST /device/heartbeat`
Reports gateway state, daily quota consumption, and SIM status.
```json
// Request
{
  "device_id": "dot-gw-a1b2c3d4",
  "gateway_active": true,
  "sent_today": 14,
  "daily_limit": 200,
  "queued_count": 2,
  "sim_slots": [...]
}

// Response
{ "ok": true, "pending_count": 3 }
```

### 3. `GET /sms/pending?device_id=<DEVICE_ID>&limit=20`
Fetches pending SMS jobs queued in MySQL. Each job **must** carry a globally unique `message_id`.
```json
// Response
{
  "ok": true,
  "jobs": [
    {
      "message_id": "msg_20261202_000184",
      "recipient": "+88016XXXXXXXX",
      "message": "আপনার অর্ডারটি নিশ্চিত হয়েছে। - Dot.Solution",
      "preferred_slot": 1
    }
  ]
}
```

### 4. `POST /sms/result`
Receives carrier sent/delivered/failed updates from the device.
```json
// Request
{
  "device_id": "dot-gw-a1b2c3d4",
  "message_id": "msg_20261202_000184",
  "status": "sent",
  "sim_slot": "SIM 1 · Airtel",
  "parts": 1,
  "error_code": null,
  "error_message": null,
  "timestamp": 1764680000000
}

// Response
{ "ok": true, "acknowledged": true }
```

---

## Setup & APK Build Instructions

1. Open the project in Android Studio (or build via Gradle CLI).
2. Connect a physical Android 10+ device with your Airtel Bangladesh SIM inserted (emulators cannot send real cellular SMS).
3. Build Debug APK:
   ```bash
   gradle :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
4. Build Release APK / AAB (with your upload keystore environment variables):
   ```bash
   gradle :app:assembleRelease
   gradle :app:bundleRelease
   ```
5. On first launch:
   - Grant **Send SMS**, **Phone State**, and **Notifications** permissions when prompted.
   - Open **Settings**, enter your `https://` PHP API base URL, Device ID, and Bearer token, then tap **Test HTTPS Auth**.
   - Return to **Dashboard**, confirm your SIM slot, and tap **Activate Gateway**.
