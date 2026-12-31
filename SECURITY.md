# Security

Private Call Blocker holds a record of who rings you, so reports of security
problems are very welcome.

## Reporting a problem

Email **hello@torusapps.com** with "Private Call Blocker security" in the
subject. Please include the version (Settings › About), what you found and how
to reproduce it. Please don't open a public issue for a security problem until
it has been fixed.

## What to look at

- `call/` – the call screening service, the card shown after a call, the
  notifications, the widget and the quick settings tile.
- `data/` – how each call is decided, and the lists and history.
- `security/` – the encrypted store, the app lock and the password-protected
  backups (Argon2id and AES-256-GCM).

The app has no internet permission. If anything goes wrong while a call is being
decided, the call rings. Tests are in `app/src/test`.

## Supported versions

Only the latest release gets fixes. Updates are on
https://torusapps.com/privatecallblocker/ and in the Torus Apps app.
