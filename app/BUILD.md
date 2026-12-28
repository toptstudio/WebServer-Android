# Android APK Build

This build runs directly from this directory.

Treat `app` as the project root:

all source directories, project JARs, the debug keystore, and generated output paths are relative to this directory.

The build compiles Android resources, compiles Java source, converts compiled classes to DEX using R8/D8, packages the APK, and signs it. The build script normalizes its working directory to `app/`, so R8 reports are always written to `app/gen/removed-code.txt` and `app/gen/mapping.txt`, regardless of the directory from which the script is launched. The removed-code report is created before R8 so a valid empty report is retained when no code is removed.

## Requirements

- **APK tools:** `aapt2`, `apksigner`
- **JDK 17:** `javac`, `java`, `keytool`. The JDK is required to compile Java source and run D8; `android.jar` does not replace it.
- **Android SDK Build Tools 37.0.0:** `aapt2` and `apksigner`.
- **Utilities:** `zip`, `unzip`, `find`.
- **Project JARs:**

  - `android.jar` — Android Platform 37 API stubs used by `javac` and D8. It is not a JDK and does not include `aapt2` or `apksigner`.
  - `r8.jar`
  - `documentfile/classes.jar`

Do not commit or publicly redistribute the Android SDK platform JAR. Google's SDK terms restrict redistribution of the SDK and its parts except where a component is governed by a separate open-source license. The GitHub Actions workflow downloads Platform 36 with Google's `sdkmanager` on every fresh runner, so no checked-in `android.jar` is needed.

The root `.gitignore` intentionally ignores `android.jar`, including `app/android.jar`. Keep this SDK file local and do not force-add it to Git. Obtain it through the official Android SDK package and accept Google's SDK license when prompted. See [Android SDK terms](https://developer.android.com/studio/terms) and [SDK Manager instructions](https://developer.android.com/tools/sdkmanager).

On Termux, when you already have `sdkmanager` available, install the required platform with:

```bash
sdkmanager --sdk_root="$HOME/android-sdk" --licenses
sdkmanager --sdk_root="$HOME/android-sdk" "platforms;android-37"
```

Then copy the local platform JAR into this project's `app/` directory:

```bash
cp "$HOME/android-sdk/platforms/android-36/android.jar" ./android.jar
```

Alternatively, set `ANDROID_JAR` to the SDK platform JAR's full path when running `build.sh`; the file does not need to be copied into the project. This changes only the Android API JAR location; a JDK and Android Build Tools are still required.

Bash is required to run the scripts. Each command-line tool must be available in the current environment. When a tool is missing, the build reports the exact command and what to install. Use binaries compatible with the host, such as Termux-compatible tools on Android or Termux APK or Linux binaries on a Linux machine.

## Expected layout

```text
app/
├── android.jar
├── r8.jar
├── AndroidManifest.xml
├── documentfile/
│   └── classes.jar
├── res/
├── src/
├── BUILD.md
├── build.sh
├── debug.keystore
└── gen-debug-key.sh
```

The build script checks the three JAR dependencies before starting. By default it expects the paths shown above; you can override each path with an environment variable. It does not scan directories or detect an Android SDK.

## Build

Run the commands from this directory:

```bash
bash gen-debug-key.sh
```


The key-generation script keeps an existing valid debug keystore.

If the existing keystore is invalid or lacks the expected alias, it removes that invalid file, generates a replacement, and verifies it.


```bash
bash build.sh
```


The build script does not create a keystore.

It stops with an error and directs you to generate keystore when `debug.keystore` is missing or invalid.

Both scripts resolve their paths from their own location, so they can also be invoked by path from another working directory.

## Build with GitHub Actions

The repository includes an **Android APK Build** workflow on the `Online-Mode` branch.

- To build automatically, push changes to `app/src/`, `app/res/`, the Android manifests, the build scripts, or the project JAR dependencies.
- To start a build manually, open the repository's **Actions** tab, select **Android APK Build**, choose the `Online-Mode` branch, and select **Run workflow**.
- The workflow installs Android SDK Platform 37 and Build Tools 37.0.0 on the runner. It does not require `android.jar` to be committed to the repository.
- On success, download the signed APK from the workflow run's **Artifacts** section. Artifacts are retained for 7 days.

The workflow runs the same `app/build.sh` script documented above, verifies the APK signature and package, and uploads the signed APK with its build information.

## Output

Successful builds place the APK files in this directory's `bin/` folder:

- `WebServer-Android-unsigned.apk`
- `WebServer-Android-signed.apk`

The filename prefix changes when `APK_NAME` is set.

**Build cleanup:** every run deletes and recreates this directory's `gen/`, `obj/`, and `bin/` folders.

Keep personal files out of those generated directories.

The signed APK uses the local debug keystore.

Use a separately protected release key and release-signing process for production distribution.
