# Third-Party Notices

This repository contains third-party software. The root `LICENSE` (MIT) applies to ToptStudio's original project code only; it does not replace or override the licenses of third-party components listed below.

## Android SDK Platform 36 (local build dependency; not redistributed)

- **Component:** Android SDK Platform 36, including its `android.jar` API stubs.
- **Use:** Compile-time Android API classes required by `app/build.sh`.
- **License:** Google's Android Software Development Kit License Agreement (`android-sdk-license`), accepted by each person who obtains and uses the SDK package.
- **Upstream package:** `platforms;android-36`.
- **Official terms:** https://developer.android.com/studio/terms
- **Installation:** https://developer.android.com/tools/sdkmanager

This repository does not distribute the SDK platform JAR. Obtain it directly from the official Android SDK distribution and comply with its terms. The root `.gitignore` excludes `android.jar`, including `app/android.jar`, so a local copy can be used for building without being committed. A notice in this repository is not a grant of permission to redistribute Google's SDK components.

## AndroidX DocumentFile

- **Component:** `androidx.documentfile:documentfile`
- **Version:** `1.0.1` (identified by the version marker inside `app/documentfile/classes.jar`)
- **Copyright:** Copyright 2018 The Android Open Source Project.
- **License:** Apache License 2.0 (`Apache-2.0`).
- **License text:** `app/documentfile/LICENSE`.
- **Upstream:** https://developer.android.com/jetpack/androidx/releases/documentfile
- **Source:** https://android.googlesource.com/platform/frameworks/support/

The DocumentFile JAR is redistributed under the Apache License 2.0. The accompanying license text is provided alongside the JAR.

## R8 / D8

- **Component:** R8 and D8 dexer/shrinker.
- **Version:** `8.1.56` (the `r8-version.properties` commit identifier in `app/r8.jar` matches upstream R8 tag `8.1.56`).
- **Copyright:** Copyright (c) 2016, the R8 project authors.
- **License:** BSD 3-Clause.
- **Upstream license:** https://r8.googlesource.com/r8/+/refs/tags/8.1.56/LICENSE
- **Upstream source:** https://r8.googlesource.com/r8/+/refs/tags/8.1.56/

The distributed `app/r8.jar` also contains an embedded `LICENSE` archive entry. Retain that entry when redistributing the JAR; it carries the license information bundled with that R8 distribution.

The upstream R8 8.1.56 source also provides a `LIBRARY-LICENSE` inventory. A copy is included at `app/R8-LIBRARY-LICENSE`. It records the bundled third-party components and their license families: Guava, FailureAccess, ListenableFuture, Gson, fastutil, Kotlin standard libraries, kotlinx-metadata-jvm, and JetBrains annotations (Apache 2.0); JOpt Simple and Checker Qual (MIT); and ASM Core, Commons, Tree, Util, and Analysis (BSD). Preserve that inventory when redistributing the R8 JAR.

### R8 BSD 3-Clause License Notice

Copyright (c) 2016, the R8 project authors.
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.
3. Neither the name of Google Inc. nor the names of its contributors may be used
   to endorse or promote products derived from this software without specific
   prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
