# Java source minification

Files scanned: 54
Bytes before: 851128
Bytes after: 665036
Bytes saved: 186092 (21.86%)
Mode: write

String, character, and text-block literals are preserved exactly. License notices, API documentation, compiler directives, security notes, TODO/FIXME markers, and useful code explanations are retained; nontechnical narration is removed.
Every input passes lexical-safety and idempotence checks before files are written. Insignificant spaces, tabs, and line breaks are removed.

## Per-file results

| File | Bytes before | Candidate bytes | Bytes saved | Result |
|---|---:|---:|---:|---|
| app/src/studio/topt/webserver/GlobalVars.java | 3859 | 3208 | 651 | minified |
| app/src/studio/topt/webserver/SettingsManager.java | 9870 | 8027 | 1843 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java | 24605 | 19018 | 5587 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareApiTokenGuideActivity.java | 4354 | 3583 | 771 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareConfigStore.java | 6391 | 5316 | 1075 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java | 37757 | 28837 | 8920 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareHostingService.java | 24530 | 19236 | 5294 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java | 5727 | 4624 | 1103 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java | 25313 | 20717 | 4596 | minified |
| app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java | 86729 | 66693 | 20036 | minified |
| app/src/studio/topt/webserver/receiver/MainReceiver.java | 3157 | 2543 | 614 | minified |
| app/src/studio/topt/webserver/receiver/NotificationActionReceiver.java | 2139 | 1886 | 253 | minified |
| app/src/studio/topt/webserver/server/AuthManager.java | 13846 | 10999 | 2847 | minified |
| app/src/studio/topt/webserver/server/ChunkedUploadManager.java | 15276 | 11529 | 3747 | minified |
| app/src/studio/topt/webserver/server/CustomDomainManager.java | 6652 | 5224 | 1428 | minified |
| app/src/studio/topt/webserver/server/DebArchiveReader.java | 17948 | 13935 | 4013 | minified |
| app/src/studio/topt/webserver/server/DiscoveryCache.java | 8371 | 6388 | 1983 | minified |
| app/src/studio/topt/webserver/server/DiscoveryService.java | 23506 | 17929 | 5577 | minified |
| app/src/studio/topt/webserver/server/DuplicateDetector.java | 420 | 355 | 65 | minified |
| app/src/studio/topt/webserver/server/IdenticalFileChecker.java | 5274 | 4063 | 1211 | minified |
| app/src/studio/topt/webserver/server/KeystoreProvider.java | 5586 | 5271 | 315 | minified |
| app/src/studio/topt/webserver/server/LocalDnsServer.java | 8414 | 6496 | 1918 | minified |
| app/src/studio/topt/webserver/server/MimeMap.java | 25955 | 22381 | 3574 | minified |
| app/src/studio/topt/webserver/server/NetworkMonitor.java | 12792 | 9532 | 3260 | minified |
| app/src/studio/topt/webserver/server/ProbeHelper.java | 4506 | 3609 | 897 | minified |
| app/src/studio/topt/webserver/server/RangeHelper.java | 3738 | 2773 | 965 | minified |
| app/src/studio/topt/webserver/server/Server.java | 6484 | 4936 | 1548 | minified |
| app/src/studio/topt/webserver/server/ServerHandler.java | 113029 | 85008 | 28021 | minified |
| app/src/studio/topt/webserver/server/ServerService.java | 29101 | 21524 | 7577 | minified |
| app/src/studio/topt/webserver/server/UploadHandler.java | 38958 | 28336 | 10622 | minified |
| app/src/studio/topt/webserver/server/WebAuthSessionManager.java | 3447 | 2906 | 541 | minified |
| app/src/studio/topt/webserver/storage/LogFileStorage.java | 10582 | 8506 | 2076 | minified |
| app/src/studio/topt/webserver/storage/StaticTreeProvider.java | 7106 | 4377 | 2729 | minified |
| app/src/studio/topt/webserver/storage/StorageHelper.java | 32303 | 24197 | 8106 | minified |
| app/src/studio/topt/webserver/storage/StorageItem.java | 654 | 565 | 89 | minified |
| app/src/studio/topt/webserver/ui/CustomDomainsDialogHelper.java | 12834 | 9574 | 3260 | minified |
| app/src/studio/topt/webserver/ui/HelpDialogHelper.java | 4773 | 3560 | 1213 | minified |
| app/src/studio/topt/webserver/ui/IconTextButton.java | 2272 | 1838 | 434 | minified |
| app/src/studio/topt/webserver/ui/LegacyFolderPicker.java | 10203 | 7782 | 2421 | minified |
| app/src/studio/topt/webserver/ui/MainActivity.java | 69903 | 53436 | 16467 | minified |
| app/src/studio/topt/webserver/ui/SafFolderPicker.java | 1040 | 855 | 185 | minified |
| app/src/studio/topt/webserver/ui/SettingsActivity.java | 10453 | 8553 | 1900 | minified |
| app/src/studio/topt/webserver/ui/SingleLineTextView.java | 726 | 643 | 83 | minified |
| app/src/studio/topt/webserver/ui/SingleLineTextView2.java | 724 | 641 | 83 | minified |
| app/src/studio/topt/webserver/util/AppLogger.java | 5177 | 4045 | 1132 | minified |
| app/src/studio/topt/webserver/util/LogMerger.java | 12353 | 9823 | 2530 | minified |
| app/src/studio/topt/webserver/util/RootChecker.java | 806 | 589 | 217 | minified |
| app/src/studio/topt/webserver/util/RootHelper.java | 2967 | 2044 | 923 | minified |
| app/src/studio/topt/webserver/util/RootShell.java | 1095 | 888 | 207 | minified |
| app/src/studio/topt/webserver/util/UrlUtils.java | 781 | 603 | 178 | minified |
| app/src/studio/topt/webserver/web/WebIcons.java | 2740 | 2509 | 231 | minified |
| app/src/studio/topt/webserver/web/WebUiCss.java | 59537 | 52623 | 6914 | minified |
| app/src/studio/topt/webserver/web/WebUiHtml.java | 23437 | 19702 | 3735 | minified |
| app/src/studio/topt/webserver/web/WebUiJs.java | 928 | 801 | 127 | minified |
