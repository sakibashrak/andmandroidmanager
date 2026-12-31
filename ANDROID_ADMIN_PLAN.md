# MDM Admin for Android: plan

This app is the Android version of `mdm_frontend`, the Vue admin dashboard in `/home/shr/c/mdm_frontend`. It talks to the same backend (`/home/shr/c/mdmserver`) with the same login, the same permission rules and the same error handling. A user should be able to do on the phone everything they can do in the web dashboard.

Where this file and the backend docs disagree, the backend docs win: `mdmserver/API.md` (endpoints) and `mdmserver/BACKEND_USERS_ORGS_POLICIES.md` (users, organizations, policies, sessions). The frontend's `README.md` describes what each page does.

## How the web pieces map to Android

| Web frontend (`mdm_frontend/src`)            | Android (`app/src/main/java/com/example/admandroidmanager`) |
| --------------------------------------------- | ------------------------------------------------------------ |
| Vue 3 + Vite                                  | Kotlin + Jetpack Compose + Material 3, one activity          |
| `api/client.ts` (`apiFetch`, error mapping)   | `data/api/ApiClient.kt`, `data/api/ApiException.kt`          |
| `api/auth.ts`                                 | `data/api/AuthApi.kt`                                        |
| `types.ts`                                    | `data/api/Models.kt` (kotlinx.serialization)                 |
| `composables/useSession.ts` (module state)    | `data/session/SessionRepository.kt` (one per app, `StateFlow`) |
| `localStorage["mdmSession"]`                  | `data/session/SessionStore.kt`: SharedPreferences, encrypted with an Android Keystore key, excluded from backups |
| `App.vue` (which screen to show)              | `ui/AppRoot.kt`                                              |
| `App.vue` (header nav, hash router)           | `ui/MainShell.kt`: drawer, top bar, Navigation Compose       |
| `composables/useApi.ts`                       | `SessionRepository.authorized { token -> ... }`              |
| `components/LoginForm.vue`                    | `ui/login/LoginScreen.kt`, `LoginViewModel.kt`               |
| `components/ErrorAlert.vue`                   | `ui/components/ErrorAlert.kt`                                |
| `composables/useHealth.ts` + header pill      | `ui/components/BackendStatus.kt`                             |
| `views/AccountView.vue` (summary part)        | `ui/account/AccountScreen.kt`                                |
| `views/DevicesView.vue`, `DeviceRow.vue`, `useDevices.ts` | `ui/devices/DevicesScreen.kt`, `DevicesViewModel.kt` |
| `api/devices.ts`, `api/organizations.ts`      | `data/api/DevicesApi.kt`, `data/api/OrganizationsApi.kt`     |
| `utils/format.ts`, `utils/lockState.ts`       | `ui/devices/DeviceFormat.kt`                                 |
| `StatusBadge.vue`, badge colours in `style.css` | `ui/components/StatusBadge.kt`, `Tone` in `ui/theme/Color.kt` |
| `.env` → `config.js`                          | `.env` → `BuildConfig` at build time                         |

Libraries: OkHttp, kotlinx.serialization, AndroidX lifecycle (ViewModel, `collectAsStateWithLifecycle`), Navigation Compose 2.9 (type-safe routes). There is no DI framework: `MdmApp` (the `Application`) creates the API clients and the session once, and screens get them from it. Icons are vector drawables in `res/drawable`, because Material3 1.4 no longer ships an icon set.

## Configuration

Backend settings come from `.env` in the project root. It uses the same names as the frontend's `.env`, so you can copy that file:

```bash
VITE_API_BASE_URL=http://192.168.50.114:3000
DEVICE_API_KEY=...
DEVICE_API_SECRET=...
```

- An environment variable with the same name wins over `.env`.
- Values are baked into `BuildConfig` at build time. After changing `.env`, rebuild.
- `.env` is git-ignored; `.env.example` shows the names.
- The key and secret end up in the APK, just as they end up in the frontend bundle. They identify the app; the login session is what guards admin calls.
- Debug builds may use plain `http://` (`app/src/debug/AndroidManifest.xml`), so a backend on the LAN works. Release builds keep Android's default of HTTPS only.
- Reaching the backend: from the emulator, use the PC's LAN IP or `http://10.0.2.2:3000` (the emulator's alias for the PC's `localhost`). From a phone, use the PC's LAN IP, with the phone on the same Wi-Fi.

## Rules carried over from the frontend and backend

1. Every request sends `X-API-Key` and `X-API-Secret`. Every request except login and health also sends `Authorization: Bearer <session token>`.
2. Error bodies are `{"error":"error","code":"EXXXX"}`. The message comes from the HTTP status only; the code is shown beside it, as in `Not found. (EDET2)`, and never interpreted.
3. A `401` on any call after login ends the session and returns to the login screen with "Your session has ended. Log in again."
4. A failed login is always the same `401`, so the message is "Wrong email or password, or the account is deactivated."
5. A network failure says "Backend unreachable at `<base URL>`".
6. Every screen and button depends only on the `permissions` object from login and `GET /api/auth/me`. The server enforces the same rules; hiding a button only spares the user a `403`.
7. A command result says "Sent", never "Locked": a `201` means Firebase accepted the push, not that the phone acted on it.
8. Device IDs are URL-encoded in paths.
9. Device names and telemetry come from phones and are untrusted. Show them with `Text` only, never in a `WebView` or as HTML.

## Steps

Each step ends with a successful `./gradlew :app:assembleDebug :app:testDebugUnitTest` and a check on the emulator against a running backend (`nvm use lts` then `npm run dev` in `mdmserver`).

1. **Foundation and login** (done). Config from `.env`, the API client and error mapping, the encrypted session store, login, restoring a saved session on launch (with "Couldn't load your account" plus Try again and Log out when the backend can't be reached), logout, the backend online/offline pill, and an account summary as the signed-in screen.
2. **App shell and navigation** (done). `SessionRepository.authorized { token -> ... }`, the equivalent of `useApi.ts`: it runs a call with the token and ends the session on a `401`. A navigation drawer with the user's name and organization, only the pages they may open, and Log out; Back closes it. The top bar shows the page title and the backend pill. Users with no `viewDevices` land on Account. Later steps add their page to the `Page` list in `MainShell.kt`: Users (`manageUsers`), Organizations (`manageOrganizations`), Policies (`managePolicies`), API logs (`viewApiLogs`).
3. **Device list** (done). `GET /api/devices`. Each row shows only the name (or deviceId) as the title with the lock badge beside it (Locked, Unlocked, Trying to lock the device, Trying to unlock the device), coloured by how far the latest command got: blue once the backend received it (`cmd_received_to_backend`), yellow once it was sent to the device (`cmd_send_to_android_device`), green once the device acknowledged it (`android_device_ack_to_server`). The web's three step checks are not shown, and the description under both at full width. The status badge (`online` green, `registered`/`pending` amber, `offline`/`failed` red, others neutral), deviceId, model, app version, organization and last seen are left for the device detail. The web's empty-state wording, pull to refresh. Root admins can filter by organization or "Unassigned". Search runs on the server: `GET /api/devices?search=` matches the name only (case-insensitive substring; devices with no name never match), sent 300 ms after typing stops or at once on the keyboard's search key, and combined with `organizationId`. A new search or filter scrolls the list back to the top. Only the first page is loaded (the backend's default of 50); the count reads "Showing 50 of N devices" when there are more. Loading further pages (`page`, `limit` up to 200, `totalPages`) is still to do.
4. **Commands** (Lock and Unlock done). On a device's page, Lock (red) and Unlock, each shown only if the policy allows it (`lockDevices`, `unlockDevices`). Lock opens its own screen: the device name, then the lock screen message (the web's default text, up to 500 characters, blank sends a plain lock), a "Play warning tone" switch (on by default; off sends `pywrtn: false`, a silent lock) with the tone to play (`wrntn_key`; the choices come from `app/src/main/assets/warning_tones.json`, which must match the phone app's; "Biohazard alarm", the phone's own default, is selected at first) and Lock device; on success it closes back to the device page, on failure it stays with the choices kept. Unlock asks "Unlock <name>?" first. While a command is on its way both buttons wait, with "Sending command…". Results show as snackbars, the web's toasts: "LOCK sent to Pixel 1", or "UNLOCK to Pixel 4 failed. Device has no push target; it must re-register. (ECMD9)". Commands are sent from an app-wide `Commands` object, so one keeps going when its screen closes. The device page reloads at once and again 3 s later to pick up the acknowledgement, and the list reloads quietly when you come back to it. Ping (`pingDevices`) is the "Check status" button beside the date the device was added; it reloads the page the same way. Still to do: the session-only command log (the server keeps no history).
5. **Device detail** (done, kept short on purpose). Tapping a device in the list opens its page (`GET /api/devices/{deviceId}`; a 404 shows "Device not found"), with pull to refresh. It shows only: the name, then the description; the command buttons; "Lock state", then only the lock badge, coloured as in the list (no step checks, no text beside it); a device that was never locked or unlocked has no Lock state section; "Lock screen message" with `telemetry.lockStateObj.message` when the latest command was a lock with a message (an unlock replaces it); "Device added to system" with the created date; and, once the device was pinged, "Last status check" from `telemetry.pingStateObj`: a badge ("Waiting for the device" blue then yellow as for locks, "Device answered" green, "Couldn't be sent" red when Firebase refused the push) and the time of the latest step. Not shown, though the web has them: the status badge, the other fields (deviceId, organization, model, platform, app version, updated, last seen) and the telemetry. Admins (`manageUsers`) get an Edit button beside the name, which opens "Edit device" for the name and description (`PATCH /api/devices/{deviceId}`, only the changed fields, blank clears one). The backend accepts `description` but has no `name` yet: it ignores it and answers 200, so the app compares the returned device and says when the name wasn't changed. Still to do if wanted: root admins assign the organization (same `PATCH`).
6. **Account.** Add change password to the account screen (it ends the user's other sessions).
7. **Users** (`manageUsers`). Add, edit, set policy, deactivate, reset password. Nobody can change their own policy or deactivate themselves.
8. **Organizations** (root). Add, rename, delete and restore (a soft delete).
9. **Policies** (root). Add and edit; there is no delete.
10. **API logs** (`viewApiLogs`). The list, plus one entry's headers and bodies.
11. **Release.** The old dashboard's colours as the theme (bg `#0f1115`, panel `#161923`, accent `#5b8def`, ok `#3ec776`, warn `#e0a537`, err `#e0525a`), an HTTPS backend URL, R8 and signing.

Out of scope, as in the frontend: talking to Firebase from the app, the Android device endpoints (`/register`, `/heartbeat`, `/ack`), and command history (the backend doesn't store it).

## Step 1: how login works

- **On launch**, if a token is stored, the app calls `GET /api/auth/me` while showing "Loading your account…". A `401` (the session expired while the app was closed) just shows the login form. Any other failure keeps the token and offers Try again or Log out.
- **Login** sends `POST /api/auth/login` with the trimmed email. On success it stores the token and shows the signed-in screen with the user from the response. On failure it shows the error, clears the password and moves focus back to it. An empty field gets focus instead of a request.
- **Logout** forgets the token at once, then tells the server (`POST /api/auth/logout`). If that call fails, the user is still logged out locally.
- Only the token is stored. The user and permissions are fetched again on every launch, so a changed policy shows up the next time the app starts.
