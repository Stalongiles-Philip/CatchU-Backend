# Google, Facebook and phone sign-in on the server

The Android app gets a token from Google, Facebook or, for a phone number, Firebase, and sends it here. The server checks the token with the provider, finds or creates the account, and answers with a CatchU session. The app setup is in the Android repo: [docs/setup/social-sign-in.md](https://github.com/Stalongiles-Philip/CatchU-Android/blob/main/docs/setup/social-sign-in.md) (in [Android PR #4](https://github.com/Stalongiles-Philip/CatchU-Android/pull/4) until it is merged).

```
App ── Google / Facebook SDK ──► ID token or access token
App ── Firebase Authentication: SMS code ──► Firebase ID token
App ── POST /v1/auth/google, /facebook or /phone ──► server checks the token with Google, Facebook or Firebase
                                                  ◄── AuthSession: tokens, user, isNewUser
App ── bearer access token (15 min) ──► every other /v1 call
App ── POST /v1/auth/refresh ──► new token pair; each refresh token works once
```

## The values, and how they match the app

| Server (`.env` or environment) | Android app (`local.properties`) | Secret? | Where it comes from |
|---|---|---|---|
| `CATCHU_GOOGLE_CLIENT_IDS` | `catchu.googleWebClientId` (the same value) | No | Google Cloud: the **Web application** OAuth client |
| `CATCHU_GOOGLE_ANDROID_CLIENT_IDS` (optional) | – | No | Google Cloud: the **Android** OAuth clients, one per package name and SHA-1 |
| `CATCHU_FACEBOOK_APP_ID` | `catchu.facebookAppId` (the same value) | No | Meta for Developers: App settings → Basic |
| `CATCHU_FACEBOOK_APP_SECRET` | – (never in the app) | **Yes** | Meta for Developers: App settings → Basic → App secret |
| – | `catchu.facebookClientToken` | No | Only the app uses it |
| `CATCHU_FIREBASE_PROJECT_ID` | `app/src/prod/google-services.json` (its `project_id`) | No | Firebase console: Project settings → General → Project ID |
| `CATCHU_JWT_PRIVATE_KEY` | – | **Yes** | Generated: `./gradlew signInSetup` |

A provider with blank values is switched off: its sign-in call answers `503` with code `SIGN_IN_NOT_CONFIGURED`. At startup the server logs which providers are on.

## Where the SHA-1 fits

The server never sees a SHA-1. Google and Facebook check it before they issue a token:

- **Google** issues an ID token only to an app whose package name and SHA-1 match an Android OAuth client of the project. The token's `aud` is the web client and its `azp` is that Android client. The server always checks `aud`. Set `CATCHU_GOOGLE_ANDROID_CLIENT_IDS` to check `azp` too, so that only builds with a registered SHA-1 can sign in.
- **Facebook** checks the app's key hash, which comes from the SHA-1. The server then asks `debug_token` whether the token was issued to `CATCHU_FACEBOOK_APP_ID`, so a token that another app obtained for the same person is refused.

To get the SHA-1 and key hash of each build, run `./gradlew :app:signingKeys` in the Android project.

## Phone sign-in (Firebase)

The app texts the code and checks it with Firebase Authentication (plan decision 1), so this server sends no SMS and needs no SMS provider. After the code is right, the app sends the Firebase ID token to `POST /v1/auth/phone`. The server accepts it only if:

- it is signed by one of Firebase's keys (fetched from Google and cached);
- `iss` is `https://securetoken.google.com/<project>` and `aud` is `<project>`, for `CATCHU_FIREBASE_PROJECT_ID`;
- it has not expired, and `iat` and `auth_time` are not in the future;
- it comes from a sign-in with a phone number (`firebase.sign_in_provider` is `phone`, and `phone_number` is set).

The account is found by Firebase's user id (`sub`), stored as a `PHONE` identity. The server does not store the number. Firebase does: it keeps the number for as long as the Firebase user exists, so the privacy policy has to say that numbers go to Google.

Firebase console, once per project:

1. Add the Android apps `com.catchu.app` and `com.catchu.app.debug`, each with its SHA-1 and SHA-256 (`./gradlew :app:signingKeys` in the Android project). Download `google-services.json` for the app (see the Android guide).
2. Authentication → Sign-in method: turn on **Phone**.
3. Authentication → Settings → **SMS region policy**: allow India and any other country users sign in from. New projects allow none.
4. For testing without SMS, add numbers under **Phone numbers for testing**, each with a fixed code.
5. Set `CATCHU_FIREBASE_PROJECT_ID` on the server to the project ID.

## Set it up for local development

1. Set up the app first (the Android guide above). Its `local.properties` then has the Google web client ID and the Facebook app ID.
2. In `java-spring`, run:

   ```bash
   ./gradlew signInSetup
   ```

   It writes `java-spring/.env`, which is not committed and readable only by you:
   - It generates `CATCHU_JWT_PRIVATE_KEY` if there is none.
   - It copies the Google web client ID and the Facebook app ID from `../../CatchU-Android/local.properties`. For a different folder, add `-PandroidDir=<path>`.
   - It reports what is missing, and any value that differs from the app's. It never prints a secret.
3. Add `CATCHU_FACEBOOK_APP_SECRET` to `.env` by hand. `.env.example` explains each line.
4. For phone sign-in, add `CATCHU_FIREBASE_PROJECT_ID` to `.env` too.
5. Restart `./gradlew bootRun` and check the log for `Google sign-in: on`, `Facebook sign-in: on` and `Phone sign-in: on`.

`bootRun` reads `.env` through the `local` profile. Without a key in it, the server makes up a temporary one and says so; access tokens then stop working at every restart, and the app recovers by refreshing.

## Production

- Set the same variables in the environment. `.env` is only read by the `local` profile.
- The server refuses to start without `CATCHU_JWT_PRIVATE_KEY`. Generate a separate key for each environment, once, and keep it: `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 | openssl pkcs8 -topk8 -nocrypt -outform DER | base64 | tr -d '\n'` prints one as a single line. A new key invalidates all access tokens; the app then refreshes, so nobody is signed out.
- Keep `CATCHU_FACEBOOK_APP_SECRET` and the JWT key in the host's secret store.
- In Meta for Developers, turn on **Require App Secret** (App settings → Advanced). Every Graph API call from this server carries `appsecret_proof`.
- Once the app is on Google Play, add the Android client for the Play App Signing SHA-1 to `CATCHU_GOOGLE_ANDROID_CLIENT_IDS`, if you use that check.

## Sessions

| | |
|---|---|
| Access token | RS256 JWT, 15 minutes (`catchu.auth.access-token-lifetime`). Claims: `iss` catchu, `aud` catchu-app, `sub` user id |
| Refresh token | 32 random bytes, stored only as a SHA-256 hash. 30 days from its last use (`catchu.auth.refresh-token-lifetime`) |
| Refresh | Uses up the token and issues the next one in the same family. A used token presented again revokes the whole family, so the user signs in again |
| Logout | Revokes the family of the given refresh token, if it is the caller's |
| Logout everywhere | Revokes all of the user's refresh tokens |

Access tokens cannot be revoked. After a logout they keep working until they expire, at most 15 minutes.

## Accounts

- The first sign-in with a Google or Facebook account creates a CatchU account. The provider's name, email and photo fill it in, and onboarding is still needed (`onboardingCompleted: false`).
- The first phone sign-in creates an account with no name, email or photo. The app asks for a name before anything else.
- A new Google account whose **verified** email matches a verified email of an existing account joins that account instead (`isNewUser: false`). Facebook does not say whether it checked an email, so Facebook sign-ins never join accounts this way.
- Linking a second provider on purpose (`POST /v1/me/identities`) is not built yet.

## Troubleshooting

| Symptom | Cause |
|---|---|
| `503 SIGN_IN_NOT_CONFIGURED` | The provider's values are blank on the server |
| `503 PROVIDER_UNAVAILABLE` | Google's keys or the Graph API could not be reached. The log says which |
| Google `401`, log `Rejected a Google ID token: ... audience` | The app asks for tokens for a web client that is not in `CATCHU_GOOGLE_CLIENT_IDS`. `./gradlew signInSetup` reports the mismatch |
| Google `401`, log `requested by client ...` | `CATCHU_GOOGLE_ANDROID_CLIENT_IDS` is set, but this build's Android client is not in it |
| Facebook `401`, log `Facebook answered 400: ... signature` | Wrong `CATCHU_FACEBOOK_APP_SECRET` |
| Facebook `401`, log `issued to app ...` | The app and the server use different Facebook app IDs |
| Phone `401`, log `Rejected a Firebase ID token: ... audience` or `issuer` | `CATCHU_FIREBASE_PROJECT_ID` is not the project of the app's `google-services.json` |
| Phone `401`, log `not from phone sign-in` | The token is from another kind of Firebase sign-in, such as anonymous |
