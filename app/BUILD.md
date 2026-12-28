# Android APK Build

This build runs directly from this directory. Treat `app/` as the project root: all source directories, project JARs, the debug keystore, and generated output paths are relative to this directory.

The build compiles Android resources, compiles Java source, converts compiled classes to DEX using R8/D8, packages the APK, and signs it.

## Requirements

- **JDK:** `javac`, `java`, `keytool`
- **APK tools:** `aapt2`, `apksigner`
- **Utilities:** `zip`, `unzip`, `find`
- **Project JARs:**
  - `android.jar`
  - `r8.jar`
  - `documentfile/classes.jar`

Bash is required to run the scripts. Each command-line tool must be available in the current environment. When a tool is missing, the build reports the exact command and what to install. Use binaries compatible with the host, such as Termux-compatible tools on Android/Termux or Linux binaries on a Linux machine.

## Expected layout

```text
app/
├── BUILD.md
├── AndroidManifest.xml
├── android.jar
├── r8.jar
├── documentfile/
│   └── classes.jar
├── res/
├── src/
├── build.sh
├── gen-debug-key.sh
└── debug.keystore
```

The build script checks the three JAR dependencies before starting. By default it expects the paths shown above; you can override each path with an environment variable. It does not scan directories or detect an Android SDK.

## Build

Run the commands from this directory:

```bash
./gen-debug-key.sh
./build.sh
```

The key-generation script keeps an existing valid debug keystore. If the existing keystore is invalid or lacks the expected alias, it removes that invalid file, generates a replacement, and verifies it.

The build script does not create a keystore. It stops with an error and directs you to `./gen-debug-key.sh` when `debug.keystore` is missing or invalid.

Both scripts resolve their paths from their own location, so they can also be invoked by path from another working directory.

## Optional settings

| Variable | Purpose | Default |
|---|---|---|
| `AAPT2` | Executable name or path for `aapt2`. | `aapt2` |
| `APKSIGNER` | Executable name or path for `apksigner`. | `apksigner` |
| `APK_NAME` | Output APK filename prefix; use letters, numbers, dots, underscores, or hyphens. | `WebServer-Android` |
| `D8_MAX_HEAP` | Maximum Java heap for D8. | `1024m` |
| `ANDROID_JAR` | Path to the Android platform API JAR. | `./android.jar` |
| `DOCUMENTFILE_JAR` | Path to the DocumentFile library JAR. | `./documentfile/classes.jar` |
| `R8_JAR` | Path to the R8/D8 JAR. | `./r8.jar` |

## Output

Successful builds place the APK files in this directory's `bin/` folder:

- `WebServer-Android-unsigned.apk`
- `WebServer-Android-signed.apk`

The filename prefix changes when `APK_NAME` is set.

**Build cleanup:** every run deletes and recreates this directory's `gen/`, `obj/`, and `bin/` folders. Keep personal files out of those generated directories.

The signed APK uses the local debug keystore. Use a separately protected release key and release-signing process for production distribution.
