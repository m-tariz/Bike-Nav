# BikeNav

This repository contains:
- The original BikeNav Android application source (`app/`).
- The latest laptop display simulator (`simulator/`).
- A GitHub Actions workflow that builds a debug APK.

## Build the Android APK on GitHub
1. Upload the contents of this repository to GitHub.
2. Open the **Actions** tab.
3. Select **Build BikeNav APK** and run the workflow (or push to `main`/`master`).
4. Open the completed workflow run and download the `BikeNav-debug-apk` artifact.

## Run the laptop simulator
```bash
cd simulator
python -m pip install Pillow
python fake_screen.py
```

The simulator listens on TCP port 5000. The Android app and laptop should be on the same Wi-Fi network.
