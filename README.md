# WebServer for Android — Source

This repository contains the Java source, Android resources, and build scripts for WebServer for Android.

## Build requirements

- Bash
- A Java JDK (the source is compiled for Java 8 bytecode)
- Android SDK Build Tools providing `aapt2` and, when signing, `apksigner`
- `zip` and `unzip`
- `android.jar` from an installed Android SDK platform
- `r8.jar` containing the R8/D8 compiler

The Android SDK platform JAR and R8/D8 JAR are build tools, not application source, and are intentionally not included in this public source package. Place them in the project root as `android.jar` and `r8.jar` before building.

The project includes the `AndroidX DocumentFile` runtime JAR and the JSch runtime JAR used by the SSH tunnel feature. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and `third_party_licenses/` for attribution and license texts.

## Build an unsigned APK

```bash
bash build.sh
```

By default, the script produces `bin/app-unsigned.apk`. It does not create or embed a signing key. An unsigned APK cannot be installed directly; sign it with a key you control before distributing it.

## Sign with your own private keystore

Keep the keystore outside the repository and do not put passwords in source files, shell scripts, commits, or issue reports. Set the signing values in your shell environment:

```bash
export SIGNING_KEYSTORE="/absolute/path/to/your-release-key.p12"
export SIGNING_KEY_ALIAS="your-key-alias"
export SIGNING_STORE_PASSWORD="your-keystore-password"
export SIGNING_KEY_PASSWORD="your-key-password"
bash build.sh
```

When signing is enabled, the output is `bin/app-release.apk`. The script reads passwords from environment variables and does not print them. Do not reuse a publicly exposed or debug signing key for a production release.

## Build outputs

Generated files are written under `bin/`, `gen/`, and `obj/`. These paths are excluded by `.gitignore`.

## License

The project source is distributed under the MIT License. Third-party components retain their own licenses; see the notices and license files.
