# Java source compaction

Files scanned: 51
Bytes before: 801311
Bytes after: 645296
Bytes saved: 156015 (19.47%)
Mode: write

Java literals and comments are preserved; original line terminators are retained.
Every input passes lexical-safety and idempotence checks before files are written.

## Per-file results

| File | Bytes before | Candidate bytes | Bytes saved | Result |
|---|---:|---:|---:|---|
| app/src/studio/topt/webserver/GlobalVars.java | 3748 | 3210 | 538 | compacted |
| app/src/studio/topt/webserver/SettingsManager.java | 9591 | 8029 | 1562 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareApiClient.java | 23788 | 18933 | 4855 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareConfigStore.java | 6391 | 5495 | 896 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareConnector.java | 37637 | 29766 | 7871 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareHostingService.java | 22116 | 17862 | 4254 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareLogger.java | 4303 | 3738 | 565 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareSecretStore.java | 16343 | 14046 | 2297 | compacted |
| app/src/studio/topt/webserver/cloudflare/CloudflareSetupActivity.java | 81149 | 64370 | 16779 | compacted |
| app/src/studio/topt/webserver/receiver/MainReceiver.java | 3157 | 2620 | 537 | compacted |
| app/src/studio/topt/webserver/receiver/NotificationActionReceiver.java | 2139 | 1943 | 196 | compacted |
| app/src/studio/topt/webserver/server/AuthManager.java | 13847 | 11371 | 2476 | compacted |
| app/src/studio/topt/webserver/server/ChunkedUploadManager.java | 15276 | 11972 | 3304 | compacted |
| app/src/studio/topt/webserver/server/CustomDomainManager.java | 6652 | 5428 | 1224 | compacted |
| app/src/studio/topt/webserver/server/DebArchiveReader.java | 17948 | 14402 | 3546 | compacted |
| app/src/studio/topt/webserver/server/DiscoveryCache.java | 8380 | 6639 | 1741 | compacted |
| app/src/studio/topt/webserver/server/DiscoveryService.java | 23506 | 18576 | 4930 | compacted |
| app/src/studio/topt/webserver/server/DuplicateDetector.java | 420 | 368 | 52 | compacted |
| app/src/studio/topt/webserver/server/IdenticalFileChecker.java | 5274 | 4223 | 1051 | compacted |
| app/src/studio/topt/webserver/server/KeystoreProvider.java | 5586 | 5329 | 257 | compacted |
| app/src/studio/topt/webserver/server/LocalDnsServer.java | 8414 | 6749 | 1665 | compacted |
| app/src/studio/topt/webserver/server/MimeMap.java | 25955 | 22983 | 2972 | compacted |
| app/src/studio/topt/webserver/server/NetworkMonitor.java | 12792 | 9897 | 2895 | compacted |
| app/src/studio/topt/webserver/server/ProbeHelper.java | 4506 | 3734 | 772 | compacted |
| app/src/studio/topt/webserver/server/RangeHelper.java | 3738 | 2876 | 862 | compacted |
| app/src/studio/topt/webserver/server/Server.java | 6484 | 5121 | 1363 | compacted |
| app/src/studio/topt/webserver/server/ServerHandler.java | 113276 | 88200 | 25076 | compacted |
| app/src/studio/topt/webserver/server/ServerService.java | 29252 | 22457 | 6795 | compacted |
| app/src/studio/topt/webserver/server/UploadHandler.java | 38958 | 29336 | 9622 | compacted |
| app/src/studio/topt/webserver/server/WebAuthSessionManager.java | 3447 | 3005 | 442 | compacted |
| app/src/studio/topt/webserver/storage/StaticTreeProvider.java | 7106 | 4627 | 2479 | compacted |
| app/src/studio/topt/webserver/storage/StorageHelper.java | 32303 | 25113 | 7190 | compacted |
| app/src/studio/topt/webserver/storage/StorageItem.java | 654 | 585 | 69 | compacted |
| app/src/studio/topt/webserver/ui/CustomDomainsDialogHelper.java | 12834 | 9877 | 2957 | compacted |
| app/src/studio/topt/webserver/ui/HelpDialogHelper.java | 4773 | 3721 | 1052 | compacted |
| app/src/studio/topt/webserver/ui/IconTextButton.java | 2272 | 1913 | 359 | compacted |
| app/src/studio/topt/webserver/ui/LegacyFolderPicker.java | 10203 | 8055 | 2148 | compacted |
| app/src/studio/topt/webserver/ui/MainActivity.java | 66894 | 52783 | 14111 | compacted |
| app/src/studio/topt/webserver/ui/SafFolderPicker.java | 1040 | 888 | 152 | compacted |
| app/src/studio/topt/webserver/ui/SettingsActivity.java | 10453 | 8800 | 1653 | compacted |
| app/src/studio/topt/webserver/ui/SingleLineTextView.java | 726 | 668 | 58 | compacted |
| app/src/studio/topt/webserver/ui/SingleLineTextView2.java | 724 | 666 | 58 | compacted |
| app/src/studio/topt/webserver/util/AppLogger.java | 4965 | 3961 | 1004 | compacted |
| app/src/studio/topt/webserver/util/RootChecker.java | 806 | 622 | 184 | compacted |
| app/src/studio/topt/webserver/util/RootHelper.java | 2967 | 2140 | 827 | compacted |
| app/src/studio/topt/webserver/util/RootShell.java | 1095 | 925 | 170 | compacted |
| app/src/studio/topt/webserver/util/UrlUtils.java | 781 | 633 | 148 | compacted |
| app/src/studio/topt/webserver/web/WebIcons.java | 2740 | 2558 | 182 | compacted |
| app/src/studio/topt/webserver/web/WebUiCss.java | 59537 | 53204 | 6333 | compacted |
| app/src/studio/topt/webserver/web/WebUiHtml.java | 23437 | 20050 | 3387 | compacted |
| app/src/studio/topt/webserver/web/WebUiJs.java | 928 | 829 | 99 | compacted |
