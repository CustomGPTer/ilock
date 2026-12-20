# iLock security

This page explains how iLock locks your apps, in plain terms, with pointers to the code so anyone can check it.

## What iLock does

- **Locks the apps you choose.** When a locked app opens, iLock shows its own lock screen first (`ui/LockActivity.kt`, `ui/LockScreen.kt`).
- **Your PIN, pattern or password is never stored.** Only a salted PBKDF2-HMAC-SHA256 hash with 210,000 rounds is kept (`core/Hasher.kt`).
- **Wrong tries slow down.** After repeated wrong tries, iLock makes you wait before the next one.
- **Settings backups are encrypted.** An exported settings file is encrypted with AES-256-GCM using a key made from your passphrase with PBKDF2 (210,000 rounds) (`core/BackupCrypto.kt`).
- **Leaks through the system.** iLock's screens are hidden from screenshots and the recent-apps preview, and Android backup is switched off.

An app locker sits on top of Android: it cannot protect against a phone that is already compromised, or against someone with the phone's own PIN who can change Android's settings.

## Permissions

Usage access and the app list (to see which app has opened), display over other apps (for the lock screen), start at boot, fingerprint and camera (both optional) and notifications. iLock has no internet permission, so it cannot send logs or passwords anywhere. No adverts, trackers or analytics.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds iLock from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "iLock security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
