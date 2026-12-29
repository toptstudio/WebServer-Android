# CodeQL alert inventory

- Repository: `toptstudio/WebServer-Android`
- Branch scanned: `Online-Mode`
- Source commit for this report run: `9a25c53632e9a2e9632d16a06b7b2d6d32d90ede`
- Generated (UTC): `2026-12-29T10:29:11Z`
- Total alert records: **92**
- Open: **5** | Dismissed: **10** | Fixed: **77**

## Open alert severity

- high: 4
- medium: 1

## Alert details

| Alert | State | Severity | Rule ID | Location | Description |
|---:|---|---|---|---|---|
| [#1](https://github.com/toptstudio/WebServer-Android/security/code-scanning/1) | fixed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1` | Use of a broken or risky cryptographic algorithm |
| [#2](https://github.com/toptstudio/WebServer-Android/security/code-scanning/2) | fixed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1` | Use of a broken or risky cryptographic algorithm |
| [#3](https://github.com/toptstudio/WebServer-Android/security/code-scanning/3) | fixed | high | `java/insecure-trustmanager` | `app/src/studio/topt/webserver/server/ProbeHelper.java:1` | `TrustManager` that accepts all certificates |
| [#4](https://github.com/toptstudio/WebServer-Android/security/code-scanning/4) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1` | Use of RSA algorithm without OAEP |
| [#5](https://github.com/toptstudio/WebServer-Android/security/code-scanning/5) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1` | Use of RSA algorithm without OAEP |
| [#6](https://github.com/toptstudio/WebServer-Android/security/code-scanning/6) | fixed | critical | `java/command-line-injection` | `app/src/studio/topt/webserver/storage/StorageHelper.java:1` | Uncontrolled command line |
| [#7](https://github.com/toptstudio/WebServer-Android/security/code-scanning/7) | fixed | high | `java/improper-intent-verification` | `app/src/studio/topt/webserver/receiver/MainReceiver.java:1` | Improper verification of intent by broadcast receiver |
| [#8](https://github.com/toptstudio/WebServer-Android/security/code-scanning/8) | fixed | high | `java/android/sensitive-communication` | `app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java:1` | Leaking sensitive information through an implicit Intent |
| [#9](https://github.com/toptstudio/WebServer-Android/security/code-scanning/9) | fixed | high | `java/potentially-weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:1` | Use of a potentially broken or risky cryptographic algorithm |
| [#10](https://github.com/toptstudio/WebServer-Android/security/code-scanning/10) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/AuthManager.java:1` | User-controlled bypass of sensitive method |
| [#11](https://github.com/toptstudio/WebServer-Android/security/code-scanning/11) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#12](https://github.com/toptstudio/WebServer-Android/security/code-scanning/12) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#13](https://github.com/toptstudio/WebServer-Android/security/code-scanning/13) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#14](https://github.com/toptstudio/WebServer-Android/security/code-scanning/14) | fixed | high | `java/toctou-race-condition` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:1` | Time-of-check time-of-use race condition |
| [#15](https://github.com/toptstudio/WebServer-Android/security/code-scanning/15) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/DebArchiveReader.java:1` | User-controlled data in arithmetic expression |
| [#16](https://github.com/toptstudio/WebServer-Android/security/code-scanning/16) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#17](https://github.com/toptstudio/WebServer-Android/security/code-scanning/17) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#18](https://github.com/toptstudio/WebServer-Android/security/code-scanning/18) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/UploadHandler.java:1` | User-controlled data in arithmetic expression |
| [#19](https://github.com/toptstudio/WebServer-Android/security/code-scanning/19) | fixed | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:1` | Android missing certificate pinning |
| [#20](https://github.com/toptstudio/WebServer-Android/security/code-scanning/20) | fixed | high | `java/sensitive-log` | `app/src/studio/topt/webserver/util/AppLogger.java:68` | Insertion of sensitive information into log files |
| [#21](https://github.com/toptstudio/WebServer-Android/security/code-scanning/21) | fixed | high | `java/sensitive-log` | `app/src/studio/topt/webserver/util/AppLogger.java:69` | Insertion of sensitive information into log files |
| [#22](https://github.com/toptstudio/WebServer-Android/security/code-scanning/22) | fixed | critical | `java/unsafe-cert-trust` | `app/src/studio/topt/webserver/server/ProbeHelper.java:1` | Unsafe certificate trust |
| [#23](https://github.com/toptstudio/WebServer-Android/security/code-scanning/23) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/storage/StorageHelper.java:1` | Executing a command with a relative path |
| [#24](https://github.com/toptstudio/WebServer-Android/security/code-scanning/24) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/storage/StorageHelper.java:1` | Executing a command with a relative path |
| [#25](https://github.com/toptstudio/WebServer-Android/security/code-scanning/25) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/storage/StorageHelper.java:1` | Executing a command with a relative path |
| [#26](https://github.com/toptstudio/WebServer-Android/security/code-scanning/26) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/ui/LegacyFolderPicker.java:1` | Executing a command with a relative path |
| [#27](https://github.com/toptstudio/WebServer-Android/security/code-scanning/27) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/util/RootHelper.java:1` | Executing a command with a relative path |
| [#28](https://github.com/toptstudio/WebServer-Android/security/code-scanning/28) | fixed | high | `java/android/cleartext-storage-filesystem` | `app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java:113` | Cleartext storage of sensitive information in the Android filesystem |
| [#29](https://github.com/toptstudio/WebServer-Android/security/code-scanning/29) | fixed | high | `java/android/cleartext-storage-filesystem` | `app/src/studio/topt/webserver/ui/MainActivity.java:1` | Cleartext storage of sensitive information in the Android filesystem |
| [#30](https://github.com/toptstudio/WebServer-Android/security/code-scanning/30) | fixed | medium | `java/log-injection` | `app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java:43` | Log Injection |
| [#31](https://github.com/toptstudio/WebServer-Android/security/code-scanning/31) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#32](https://github.com/toptstudio/WebServer-Android/security/code-scanning/32) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#33](https://github.com/toptstudio/WebServer-Android/security/code-scanning/33) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#34](https://github.com/toptstudio/WebServer-Android/security/code-scanning/34) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#35](https://github.com/toptstudio/WebServer-Android/security/code-scanning/35) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#36](https://github.com/toptstudio/WebServer-Android/security/code-scanning/36) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#37](https://github.com/toptstudio/WebServer-Android/security/code-scanning/37) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#38](https://github.com/toptstudio/WebServer-Android/security/code-scanning/38) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#39](https://github.com/toptstudio/WebServer-Android/security/code-scanning/39) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#40](https://github.com/toptstudio/WebServer-Android/security/code-scanning/40) | fixed | critical | `java/unsafe-cert-trust` | `app/src/studio/topt/webserver/server/ProbeHelper.java:1` | Unsafe certificate trust |
| [#41](https://github.com/toptstudio/WebServer-Android/security/code-scanning/41) | fixed | medium | `java/relative-path-command` | `app/src/studio/topt/webserver/storage/StorageHelper.java:1` | Executing a command with a relative path |
| [#42](https://github.com/toptstudio/WebServer-Android/security/code-scanning/42) | fixed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:340` | Use of a broken or risky cryptographic algorithm |
| [#43](https://github.com/toptstudio/WebServer-Android/security/code-scanning/43) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:315` | Use of RSA algorithm without OAEP |
| [#44](https://github.com/toptstudio/WebServer-Android/security/code-scanning/44) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:323` | Use of RSA algorithm without OAEP |
| [#45](https://github.com/toptstudio/WebServer-Android/security/code-scanning/45) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#46](https://github.com/toptstudio/WebServer-Android/security/code-scanning/46) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#47](https://github.com/toptstudio/WebServer-Android/security/code-scanning/47) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#48](https://github.com/toptstudio/WebServer-Android/security/code-scanning/48) | fixed | high | `java/tainted-arithmetic` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled data in arithmetic expression |
| [#49](https://github.com/toptstudio/WebServer-Android/security/code-scanning/49) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#50](https://github.com/toptstudio/WebServer-Android/security/code-scanning/50) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#51](https://github.com/toptstudio/WebServer-Android/security/code-scanning/51) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#52](https://github.com/toptstudio/WebServer-Android/security/code-scanning/52) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#53](https://github.com/toptstudio/WebServer-Android/security/code-scanning/53) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#54](https://github.com/toptstudio/WebServer-Android/security/code-scanning/54) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#55](https://github.com/toptstudio/WebServer-Android/security/code-scanning/55) | fixed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:377` | Use of a broken or risky cryptographic algorithm |
| [#56](https://github.com/toptstudio/WebServer-Android/security/code-scanning/56) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:366` | Use of RSA algorithm without OAEP |
| [#57](https://github.com/toptstudio/WebServer-Android/security/code-scanning/57) | dismissed | high | `java/potentially-weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:3` | Use of a potentially broken or risky cryptographic algorithm |
| [#58](https://github.com/toptstudio/WebServer-Android/security/code-scanning/58) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/AuthManager.java:1` | User-controlled bypass of sensitive method |
| [#59](https://github.com/toptstudio/WebServer-Android/security/code-scanning/59) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#60](https://github.com/toptstudio/WebServer-Android/security/code-scanning/60) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#61](https://github.com/toptstudio/WebServer-Android/security/code-scanning/61) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#62](https://github.com/toptstudio/WebServer-Android/security/code-scanning/62) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#63](https://github.com/toptstudio/WebServer-Android/security/code-scanning/63) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1` | User-controlled bypass of sensitive method |
| [#64](https://github.com/toptstudio/WebServer-Android/security/code-scanning/64) | fixed | high | `java/toctou-race-condition` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:3` | Time-of-check time-of-use race condition |
| [#65](https://github.com/toptstudio/WebServer-Android/security/code-scanning/65) | fixed | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:2` | Android missing certificate pinning |
| [#66](https://github.com/toptstudio/WebServer-Android/security/code-scanning/66) | dismissed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:379` | Use of a broken or risky cryptographic algorithm |
| [#67](https://github.com/toptstudio/WebServer-Android/security/code-scanning/67) | dismissed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:367` | Use of RSA algorithm without OAEP |
| [#68](https://github.com/toptstudio/WebServer-Android/security/code-scanning/68) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/AuthManager.java:1` | User-controlled bypass of sensitive method |
| [#69](https://github.com/toptstudio/WebServer-Android/security/code-scanning/69) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:7` | User-controlled bypass of sensitive method |
| [#70](https://github.com/toptstudio/WebServer-Android/security/code-scanning/70) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:9` | User-controlled bypass of sensitive method |
| [#71](https://github.com/toptstudio/WebServer-Android/security/code-scanning/71) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:11` | User-controlled bypass of sensitive method |
| [#72](https://github.com/toptstudio/WebServer-Android/security/code-scanning/72) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:13` | User-controlled bypass of sensitive method |
| [#73](https://github.com/toptstudio/WebServer-Android/security/code-scanning/73) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:16` | User-controlled bypass of sensitive method |
| [#74](https://github.com/toptstudio/WebServer-Android/security/code-scanning/74) | dismissed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:19` | User-controlled bypass of sensitive method |
| [#75](https://github.com/toptstudio/WebServer-Android/security/code-scanning/75) | dismissed | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:3` | Android missing certificate pinning |
| [#76](https://github.com/toptstudio/WebServer-Android/security/code-scanning/76) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/AuthManager.java:3` | User-controlled bypass of sensitive method |
| [#77](https://github.com/toptstudio/WebServer-Android/security/code-scanning/77) | fixed | high | `java/weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:363` | Use of a broken or risky cryptographic algorithm |
| [#78](https://github.com/toptstudio/WebServer-Android/security/code-scanning/78) | fixed | high | `java/rsa-without-oaep` | `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:354` | Use of RSA algorithm without OAEP |
| [#79](https://github.com/toptstudio/WebServer-Android/security/code-scanning/79) | fixed | high | `java/potentially-weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:230` | Use of a potentially broken or risky cryptographic algorithm |
| [#80](https://github.com/toptstudio/WebServer-Android/security/code-scanning/80) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:226` | User-controlled bypass of sensitive method |
| [#81](https://github.com/toptstudio/WebServer-Android/security/code-scanning/81) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:300` | User-controlled bypass of sensitive method |
| [#82](https://github.com/toptstudio/WebServer-Android/security/code-scanning/82) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:534` | User-controlled bypass of sensitive method |
| [#83](https://github.com/toptstudio/WebServer-Android/security/code-scanning/83) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:544` | User-controlled bypass of sensitive method |
| [#84](https://github.com/toptstudio/WebServer-Android/security/code-scanning/84) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1739` | User-controlled bypass of sensitive method |
| [#85](https://github.com/toptstudio/WebServer-Android/security/code-scanning/85) | fixed | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1756` | User-controlled bypass of sensitive method |
| [#86](https://github.com/toptstudio/WebServer-Android/security/code-scanning/86) | fixed | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:495` | Android missing certificate pinning |
| [#87](https://github.com/toptstudio/WebServer-Android/security/code-scanning/87) | fixed | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:499` | Android missing certificate pinning |
| [#88](https://github.com/toptstudio/WebServer-Android/security/code-scanning/88) | open | high | `java/potentially-weak-cryptographic-algorithm` | `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:230` | Use of a potentially broken or risky cryptographic algorithm |
| [#89](https://github.com/toptstudio/WebServer-Android/security/code-scanning/89) | open | medium | `java/android/missing-certificate-pinning` | `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:481` | Android missing certificate pinning |
| [#90](https://github.com/toptstudio/WebServer-Android/security/code-scanning/90) | open | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:226` | User-controlled bypass of sensitive method |
| [#91](https://github.com/toptstudio/WebServer-Android/security/code-scanning/91) | open | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1739` | User-controlled bypass of sensitive method |
| [#92](https://github.com/toptstudio/WebServer-Android/security/code-scanning/92) | open | high | `java/user-controlled-bypass` | `app/src/studio/topt/webserver/server/ServerHandler.java:1756` | User-controlled bypass of sensitive method |

## Full finding messages

### Alert #1 — java/weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/1

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #2 — java/weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/2

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #3 — java/insecure-trustmanager

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ProbeHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/3

This uses TrustManager, which is defined in ProbeHelper$ and trusts any certificate.

### Alert #4 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/4

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #5 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/5

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #6 — java/command-line-injection

- State: fixed
- Severity: critical
- Location: `app/src/studio/topt/webserver/storage/StorageHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/6

This command line depends on a user-provided value.

### Alert #7 — java/improper-intent-verification

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/receiver/MainReceiver.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/7

This reciever doesn't verify intents it receives, and it is registered to receive the system action action.

### Alert #8 — java/android/sensitive-communication

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/8

This call may leak sensitive information.

### Alert #9 — java/potentially-weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/9

Cryptographic algorithm SHA-1 may not be secure. Consider using a different algorithm.

### Alert #10 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/AuthManager.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/10

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #11 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/11

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #12 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/12

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #13 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/13

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #14 — java/toctou-race-condition

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/14

This uses the state of fragments which is checked at a previous call. But these are not jointly synchronized.

### Alert #15 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/DebArchiveReader.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/15

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #16 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/16

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #17 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/17

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #18 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/UploadHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/18

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #19 — java/android/missing-certificate-pinning

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/19

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #20 — java/sensitive-log

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/util/AppLogger.java:68`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/20

This potentially sensitive information is written to a log file.
This potentially sensitive information is written to a log file.

### Alert #21 — java/sensitive-log

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/util/AppLogger.java:69`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/21

This potentially sensitive information is written to a log file.
This potentially sensitive information is written to a log file.

### Alert #22 — java/unsafe-cert-trust

- State: fixed
- Severity: critical
- Location: `app/src/studio/topt/webserver/server/ProbeHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/22

Unsafe configuration of trusted certificates.

### Alert #23 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/storage/StorageHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/23

Command with a relative path 'su' is executed.

### Alert #24 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/storage/StorageHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/24

Command with a relative path 'su' is executed.

### Alert #25 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/storage/StorageHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/25

Command with a relative path 'su' is executed.

### Alert #26 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/ui/LegacyFolderPicker.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/26

Command with a relative path 'su' is executed.

### Alert #27 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/util/RootHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/27

Command with a relative path 'su' is executed.

### Alert #28 — java/android/cleartext-storage-filesystem

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java:113`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/28

This stores the local file new FileOutputStream(...) containing sensitive data which was previously added.

### Alert #29 — java/android/cleartext-storage-filesystem

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/ui/MainActivity.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/29

This stores the local file new FileOutputStream(...) containing sensitive data which was previously added.
This stores the local file new FileOutputStream(...) containing sensitive data which was previously added.

### Alert #30 — java/log-injection

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java:43`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/30

This log entry depends on a user-provided value.
This log entry depends on a user-provided value.
This log entry depends on a user-provided value.
This log entry depends on a user-provided value.

### Alert #31 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/31

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #32 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/32

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #33 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/33

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #34 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/34

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #35 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/35

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #36 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/36

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #37 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/37

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #38 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/38

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #39 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/39

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #40 — java/unsafe-cert-trust

- State: fixed
- Severity: critical
- Location: `app/src/studio/topt/webserver/server/ProbeHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/40

Unsafe configuration of trusted certificates.

### Alert #41 — java/relative-path-command

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/storage/StorageHelper.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/41

Command with a relative path 'su' is executed.

### Alert #42 — java/weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:340`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/42

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #43 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:315`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/43

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #44 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:323`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/44

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #45 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/45

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #46 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/46

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #47 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/47

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #48 — java/tainted-arithmetic

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/48

This arithmetic expression depends on a user-provided value, potentially causing an overflow.

### Alert #49 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/49

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #50 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/50

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #51 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/51

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #52 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/52

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #53 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/53

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #54 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/54

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #55 — java/weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:377`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/55

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #56 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:366`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/56

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #57 — java/potentially-weak-cryptographic-algorithm

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:3`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/57

Cryptographic algorithm SHA-1 may not be secure. Consider using a different algorithm.

### Alert #58 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/AuthManager.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/58

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #59 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/59

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #60 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/60

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #61 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/61

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #62 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/62

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #63 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/63

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #64 — java/toctou-race-condition

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:3`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/64

This uses the state of currentFragments which is checked at a previous call. But these are not jointly synchronized.

### Alert #65 — java/android/missing-certificate-pinning

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:2`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/65

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #66 — java/weak-cryptographic-algorithm

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:379`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/66

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #67 — java/rsa-without-oaep

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:367`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/67

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #68 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/AuthManager.java:1`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/68

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #69 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:7`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/69

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #70 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:9`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/70

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #71 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:11`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/71

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #72 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:13`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/72

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #73 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:16`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/73

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #74 — java/user-controlled-bypass

- State: dismissed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:19`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/74

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #75 — java/android/missing-certificate-pinning

- State: dismissed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:3`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/75

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #76 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/AuthManager.java:3`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/76

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #77 — java/weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:363`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/77

Cryptographic algorithm AES/CBC/PKCS5Padding is insecure. CBC mode with PKCS#5 or PKCS#7 padding is vulnerable to padding oracle attacks. Consider using GCM instead.

### Alert #78 — java/rsa-without-oaep

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java:354`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/78

This specification is used to initialize an RSA cipher without OAEP padding.

### Alert #79 — java/potentially-weak-cryptographic-algorithm

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:230`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/79

Cryptographic algorithm SHA-1 may not be secure. Consider using a different algorithm.

### Alert #80 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:226`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/80

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #81 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:300`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/81

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #82 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:534`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/82

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #83 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:544`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/83

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #84 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1739`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/84

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #85 — java/user-controlled-bypass

- State: fixed
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1756`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/85

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #86 — java/android/missing-certificate-pinning

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:495`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/86

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #87 — java/android/missing-certificate-pinning

- State: fixed
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:499`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/87

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #88 — java/potentially-weak-cryptographic-algorithm

- State: open
- Severity: high
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java:230`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/88

Cryptographic algorithm SHA-1 may not be secure. Consider using a different algorithm.

### Alert #89 — java/android/missing-certificate-pinning

- State: open
- Severity: medium
- Location: `app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java:481`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/89

This network call does not implement certificate pinning. (no explicitly trusted domains)

### Alert #90 — java/user-controlled-bypass

- State: open
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:226`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/90

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #91 — java/user-controlled-bypass

- State: open
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1739`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/91

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

### Alert #92 — java/user-controlled-bypass

- State: open
- Severity: high
- Location: `app/src/studio/topt/webserver/server/ServerHandler.java:1756`
- Alert: https://github.com/toptstudio/WebServer-Android/security/code-scanning/92

Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.
Sensitive method may not be executed depending on a this condition, which flows from user-controlled value.

