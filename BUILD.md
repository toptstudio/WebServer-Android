# Android APK Build Guide

This project builds the APK directly with `app/build.sh`. It compiles resources, compiles the Java sources, converts classes to DEX with R8/D8, packages the APK, and signs it.

The build does **not** require Gradle or a full Android SDK installation. It uses the JAR files supplied in the project and the tools listed below. It does not download or search for these dependencies.

## Requirements

- **JDK:** `javac`, `java`, `keytool`
- **APK tools:** `aapt2`, `apksigner`
- **Utilities:** `zip`, `unzip`, `find`
- **Project JARs:**
  - `android.jar` — project root
  - `r8.jar` — project root
  - `documentfile/classes.jar` — `documentfile/` directory

Bash is also required to run the build scripts. The commands must be available in the current environment. Use binaries compatible with the host environment (for example, Termux-compatible binaries in Termux and Linux binaries on a Linux machine).

## Project layout

The build expects these paths:

```text
project/
├── AndroidManifest.xml
├── android.jar
├── r8.jar
├── documentfile/
│   └── classes.jar
├── res/
├── src/
└── app/
    ├── build.sh
    ├── gen-debug-key.sh
    └── debug.keystore   # created by gen-debug-key.sh
```

Keep the three required JARs at the paths shown. The script does not scan for alternate JAR locations or detect an Android SDK.

## Build

From the project root, create or validate the local debug keystore, then run the build:

```bash
./app/gen-debug-key.sh
./app/build.sh
```

`gen-debug-key.sh` keeps an existing valid debug keystore. When the existing keystore is invalid or missing the expected alias, it removes that invalid file and creates and verifies a replacement. `build.sh` does not generate a keystore; it reports an error and exits when `app/debug.keystore` is missing or invalid.

You can also run the build from another working directory because the script resolves paths relative to its own location.

## Optional settings

Set these when needed:

| Variable | Purpose | Default |
|---|---|---|
| `JAVA_HOME` | Adds `$JAVA_HOME/bin` to the front of `PATH`. | Unset |
| `AAPT2` | Executable name or path for `aapt2`. | `aapt2` |
| `APKSIGNER` | Executable name or path for `apksigner`. | `apksigner` |
| `APK_NAME` | APK filename prefix. Use letters, numbers, dots, underscores, or hyphens. | `WebServer-Android` |
| `D8_MAX_HEAP` | Maximum Java heap for D8. | `1024m` |

Example:

```bash
AAPT2=/path/to/aapt2 APKSIGNER=/path/to/apksigner APK_NAME=MyApp ./app/build.sh
```

## Output

A successful build writes these files to the project-root `bin/` directory:

- `WebServer-Android-unsigned.apk`
- `WebServer-Android-signed.apk`

The filename prefix changes when `APK_NAME` is set. The script also creates intermediate resource and DEX files in `bin/`.

**Important:** each build deletes and recreates the project-root `gen/`, `obj/`, and `bin/` directories. Back up anything important stored in those directories before building.

The signed APK is signed with the local debug keystore. Use an appropriately protected release key and a separate release-signing process for production distribution.
