# BT Typer
Phone = Bluetooth keyboard. Paste text, set WPM, it types letter by letter on your PC.

## Get the APK without a computer (GitHub Actions)
1. Create a free GitHub account, make a new repository.
2. Upload all files from this folder (keep the folder structure, including .github/workflows/build.yml).
3. Open the Actions tab -> "Build APK" -> wait ~3 min -> download the "BtTyper-apk" artifact.
4. Unzip, install the .apk on your phone (allow "install unknown apps").

## Use
1. Pair phone and PC in Bluetooth settings first.
2. Open app, pick your PC, tap Connect (if it fails, connect from the Windows side).
3. Paste text, set WPM, tap Start, then click the target text field on the PC within the countdown.
Stop releases all keys, so nothing gets stuck.

## Features
- Speed slider 10-300 WPM, adjustable while typing
- Random typo every 30-40 words (wrong neighbouring key, short "oops" pause, backspace, correct letter)
- Slight pause before/after special characters
- Remembers your text, speed, options and last PC (auto-connects on launch)
