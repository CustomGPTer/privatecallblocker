<p align="center"><img src="screens/privatecallblocker-icon.svg" width="96" height="96" alt="Private Call Blocker icon"></p>

<h1 align="center">Private Call Blocker</h1>

<p align="center"><b>Your phone. Your rules.</b><br>A free Android app. No adverts, no tracking, no account and no internet permission.</p>

<p align="center"><a href="https://torusapps.com/privatecallblocker/"><b>Download Private Call Blocker APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/privatecallblocker/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/privatecallblocker-1.webp" width="200" alt="Home, with how many calls were stopped this week"> <img src="screens/privatecallblocker-2.webp" width="200" alt="The card shown after a call"> <img src="screens/privatecallblocker-3.webp" width="200" alt="Blocking a number"> <img src="screens/privatecallblocker-5.webp" width="200" alt="Calls, each with a reason"></p>

## Open source

Private Call Blocker is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`PrivateCallBlocker/`](PrivateCallBlocker/) folder.
- **Security problems:** [SECURITY.md](SECURITY.md) says how to report one and where to look.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds Private Call Blocker from this code and confirms the published APK matches it file for file. Only the signature may differ, and two start-up speed hints that hold no code.
- **Forks are welcome,** but they must keep the credit "Based on Private Call Blocker by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd PrivateCallBlocker
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
python3 ../.github/verify_apk.py PrivateCallBlocker.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

The wording for each language is in `tools/lang/`. After changing one, run `python3 tools/lang/build.py`. The list of UK numbers in use is made from Ofcom's own files by `tools/ofcom/build.py`.

## About Private Call Blocker

Private Call Blocker stops the numbers you choose before your phone rings. Type one in, paste it, or tap Block on the card that appears after a nuisance call.

Your own list comes first. If you want more, you can also stop withheld, foreign, premium rate or made-up numbers. The app has no internet permission, so your calls and lists stay on your phone.

### Your own numbers

- **Block in seconds:** Type, paste or share a number, pick a recent caller, or choose someone from your contacts.
- **Whole runs of numbers:** Block every number that starts the same way. The app shows how many that covers before you agree.
- **Spots a pattern:** When numbers you've blocked start the same, it offers to block the rest. It never does so by itself.
- **Cut off or ring silently:** Choose for each number. A call that's cut off usually goes to your voicemail.
- **Always allow:** Your doctor, a carer or the school will ring whatever else you switch on.

### Extras, if you want them

- **Withheld numbers:** Callers who hide who they are.
- **Calls from abroad:** Stop them all, or tick the countries that can still ring.
- **Premium rate numbers:** Costly ones, such as 09 numbers in the UK.
- **Numbers that can't be real:** Made-up numbers, checked against world numbering rules. UK numbers are also checked against Ofcom's list of numbers in use, dated 23 December 2026.
- **Everyone not in your contacts:** Only people you've saved can ring.
- **Hours:** Each extra can work all the time or only at certain hours, such as overnight.

### Never miss a call that matters

- **Expecting a call?** One tap lets unknown callers through for an hour or for the day. Numbers you've blocked stay blocked.
- **People who ring twice:** A second call within five minutes gets past the extras, but not from a withheld or made-up number, or one you've blocked.
- **Numbers you've rung:** Anyone you've called in the last 30 days can ring you back.
- **Emergency numbers:** They can't be blocked, even by accident.
- **Test a number:** See what would happen if a number rang you now, and why.

### Easy to live with

- **A clear reason for every call:** The Calls page says why each one was stopped or let through.
- **Simple mode:** Bigger words and buttons with only what's needed, for anyone who finds a busy app hard work.
- **Widget and quick settings tile:** See that you're protected, or pause blocking, without opening the app.
- **App lock:** Fingerprint or phone PIN. Calls are still stopped while it's locked.
- **Backups and lists:** One password-locked file for a new phone. Bring in numbers from another call blocker, a spreadsheet or a text file.
- **Tablets and foldables:** Your list and the details side by side on a big screen.
- **Eleven languages:** English, German, Spanish, French, Italian, Portuguese (Brazil), Russian, Turkish, Indonesian, Hindi and Simplified Chinese. It follows your phone, or pick one in Settings > Language.

## What it can't do

It works on ordinary phone calls, not calls inside apps such as WhatsApp. No call blocker can stop every unwanted call, and callers can show a number that isn't theirs. After a restart, blocking starts once the phone has been unlocked for the first time.

## Download the Private Call Blocker APK

- **Official download:** [torusapps.com/privatecallblocker](https://torusapps.com/privatecallblocker/), with the app's release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/privatecallblocker/releases).
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Account | Internet |
| :---: | :---: | :---: | :---: |
| None | None | None | No permission |

Full details: [privacy policy](https://torusapps.com/privatecallblocker/privacy/) and [terms of use](https://torusapps.com/privatecallblocker/terms/).

---

Developed by Jonathan Jackson · [hello@torusapps.com](mailto:hello@torusapps.com)
