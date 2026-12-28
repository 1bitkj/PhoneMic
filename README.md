# PhoneMic

Use an Android phone as a microphone, as headphones for your Linux computer, or both at once. Connect over your local Wi-Fi or with a USB cable.

[Leia em português](README.pt-BR.md)

## Get started

### Linux

PhoneMic uses Python 3, GTK 3 with PyGObject, and the PulseAudio command-line tools (`pactl`, `pacat`, `parec`). PulseAudio and PipeWire with its PulseAudio compatibility service are supported. The optional `ip` command helps list network interfaces. USB also requires Android Platform Tools (`adb`) on your PATH.

Install the packages for your distribution. On Debian or Ubuntu:

```sh
sudo apt install python3 python3-gi gir1.2-gtk-3.0 pulseaudio-utils
# Optional, for USB
sudo apt install adb
```

On Fedora:

```sh
sudo dnf install python3-gobject gtk3 pulseaudio-utils
# Optional, for USB
sudo dnf install android-tools
```

If your desktop uses PipeWire, its PulseAudio compatibility service must be running. On Arch Linux with PipeWire:

```sh
sudo pacman -S python python-gobject gtk3 libpulse pipewire-pulse
# Optional, for USB
sudo pacman -S android-tools
```

From the repository directory, install for your current user:

```sh
./install-linux.sh
```

Open **PhoneMic** from the application menu, or run `~/.local/bin/phonemic`. You can also launch directly with `/usr/bin/python3 linux/phone_mic.py`. To remove the user installation, run `./uninstall-linux.sh`.

### Android

Install the Android APK from a release, or build it from source as described below. Android 8.0 or newer is required. Allow microphone access when using microphone mode. For wired or Bluetooth headphones, connect them to the phone and select the desired media output in Android.

### Connect over Wi-Fi

1. Put both devices on the same local network.
2. Open PhoneMic on Linux and select **Start server**.
3. In Android, choose an audio mode and Wi-Fi. Enter the address and session code shown on Linux.
4. Select **Connect**. In your Linux calling or recording app, select **PhoneMic** as the input device when using the phone as a microphone.

For PC audio on the phone, PhoneMic captures the current default Linux output. Choose the desired output in your desktop sound settings before connecting. The phone uses Android's selected media output.

### Connect over USB

1. Enable USB debugging on Android, connect a data-capable cable and authorize the computer on the phone.
2. Start the Linux server and expand **USB connection**, then select **Prepare USB**.
3. Choose USB in Android, enter the session code and select **Connect**.

The USB option uses ADB reverse forwarding. Wi-Fi and USB use the same audio formats. Actual latency depends on the devices, audio stack and connection.

## Audio settings

Android offers mono PCM microphone rates of 8, 16, 24 and 48 kHz, corresponding to 128, 256, 384 and 768 kb/s of raw audio. Changes take effect on the next connection. PC playback is stereo 48 kHz PCM. The virtual Linux microphone runs at 48 kHz.

The app shows a light snowfall each year from December 23 through 27, using the device's local date. System animation preferences are respected.

## Build Android

Install JDK 17 and Android SDK Platform 35, including the Android build tools. Set `ANDROID_HOME` to the SDK directory or configure the SDK location in `android/local.properties`.

```sh
cd android
./gradlew assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/`. For a public release, build and sign a release APK with your own signing key using Android's standard release workflow. Keep the key outside the repository.

## Project layout

- `linux/` contains the GTK application and desktop assets.
- `android/` contains the Android app and Gradle wrapper.
- `install-linux.sh` and `uninstall-linux.sh` manage the per-user Linux installation.

Audio travels between the devices over the local TCP connection or USB forwarding. The current transport does not encrypt audio. Use it on a trusted local network. The session code is displayed by the Linux app when the server starts.

## Credits and license

Created by 1bitkj. Android uses Material Components for Android. PhoneMic source is distributed under the [MIT license](LICENSE). Third-party dependencies retain their respective licenses.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).
