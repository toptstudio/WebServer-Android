# Third-Party Notices

## jsch-2.28.2.jar

Bundled in the project root, used by `SshTunnelManager` for the SSH Tunnel /
Serveo "internet mode" feature. This is a custom-compiled subset of JSch, a
pure Java SSH2 implementation.

- Upstream project: https://github.com/mwiede/jsch - an actively maintained
  fork of the original `com.jcraft.jsch` (unmaintained upstream since 2018).
  Same package name (`com.jcraft.jsch`) and API - a drop-in replacement,
  not a fork requiring source changes on the consuming side.
- Tag used: `jsch-2.28.2`
- Commit: `2616ef6e900b66e1acd4ae6cc3ccddb696ed58b9`
- License: Revised BSD (`LICENSE.txt` in the upstream repo). Two bundled
  upstream components carry their own compatible licenses: JZlib (Revised
  BSD, `LICENSE.JZlib.txt`) and jBCrypt (ISC, `LICENSE.jBCrypt.txt`).

### Why a custom build instead of the published artifact

The published artifact is on Maven Central only. This project's build has
no network dependency at build time (see `build.sh` - it only checks for
locally installed tools and reads jars already sitting in this repo), and a
Termux/offline build environment typically has no path to Maven Central
either. So `jsch-2.28.2.jar` here was built directly from the tagged source
with plain `javac`, deliberately excluding files that pull in optional
dependencies this app doesn't need:

- `com/jcraft/jsch/bc/**` (27 files) - Bouncy Castle-backed algorithms
  (Ed25519, X25519/curve25519, ChaCha20-Poly1305, post-quantum KEX, Argon2,
  etc.). Needs `bcprov-jdk18on` on the classpath, which isn't bundled.
  `SshTunnelManager` explicitly restricts its advertised algorithm list to
  RSA-SHA2 / ECDSA / AES / SHA-2 - all implemented in the retained core
  code, no extra dependency needed, nothing lost for this app's use case.
- `PageantConnector.java`, `JUnixSocketFactory.java`,
  `SSHAgentConnector.java` - desktop SSH-agent integration (PuTTY's Pageant
  on Windows, Unix domain sockets on Linux/Mac). Needs JNA / junixsocket.
  Not applicable on Android; this app doesn't do agent forwarding.
- `Log4j2Logger.java`, `Slf4jLogger.java` - optional logging bridges. Needs
  log4j / slf4j. Unused - the app's own `AppLogger` is used instead.

None of the retained code references these by import - `JSch.java` only
holds their class names as string-literal config entries, resolved via
`Class.forName(...)` lazily, only if that specific algorithm is actually
negotiated. The app's explicit allowlist (in `SshTunnelManager`) means that
never happens, so excluding them is safe rather than just "probably fine."

### Reproducing this jar yourself

If you prefer to build this from source rather than use the bundled JAR,
here is the reproduction recipe.
Needs internet once (to fetch source), then the actual `javac` compile step
is fully offline:

```
curl -L -o jsch.tar.gz https://github.com/mwiede/jsch/archive/refs/tags/jsch-2.28.2.tar.gz
tar xzf jsch.tar.gz && cd jsch-jsch-2.28.2

sed 's/${versionWithoutMinus}/2.28.2/' \
    src/main/java-templates/com/jcraft/jsch/Version.java \
    > src/main/java/com/jcraft/jsch/Version.java

javac -d out -source 1.8 -target 1.8 -encoding UTF-8 \
    $(find src/main/java -name "*.java" \
        ! -path "*/jcraft/jsch/bc/*" \
        ! -name "JUnixSocketFactory.java" \
        ! -name "Log4j2Logger.java" \
        ! -name "PageantConnector.java" \
        ! -name "Slf4jLogger.java" \
        ! -name "SSHAgentConnector.java")

cd out && jar cf ../jsch-2.28.2.jar com
```

That's the entire dependency footprint added by the SSH Tunnel feature -
nothing else in this project reaches out to GitHub, Maven, or anywhere
else, at build time or runtime.

## AndroidX DocumentFile 1.0.1

The project includes the `androidx.documentfile:documentfile` runtime library
(version 1.0.1, identified from the bundled JAR metadata). It is distributed
under the Apache License, Version 2.0. The license text is included at
`third_party_licenses/Apache-2.0.txt`.

## Included license texts

The applicable license texts for the bundled JSch components are included in
`third_party_licenses/`:

- `JSch-LICENSE.txt` — JSch BSD-style license.
- `JZlib-LICENSE.txt` — JZlib BSD-style license.
- `jBCrypt-LICENSE.txt` — jBCrypt ISC-style license.
- `Apache-2.0.txt` — AndroidX DocumentFile license.
