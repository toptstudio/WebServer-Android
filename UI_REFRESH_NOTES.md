# UI refresh — December 2026

## Native Android dashboard (latest pass)

- Replaced the full-width promotional gradient header with a compact, theme-aware app header that matches the redesigned Go Online screen.
- Grouped server address and port into one connection card, with a clearer address surface and a compact port input.
- Simplified the shared-folder card and reduced redundant borders and elevation shadows.
- Rebuilt Host HTML, HTTPS, and High Speed as simple, full-row settings with icons, subtitles, and switches; removed duplicate ON/OFF text badges because the switch itself already conveys the state.
- Moved Custom Domains into the same preference surface with a consistent secondary action.
- Changed the main Start/Stop action from a capsule to a rounded rectangle that matches Go Online, with distinct blue start and red stop states.
- Refined secondary tool buttons and the Go Online entry card.
- Updated server-state chips for running/stopped contrast in both themes.
- Corrected status-bar and navigation-bar icon contrast to follow light and dark theme surfaces.
- Preserved the existing MainActivity view IDs and the server, storage, switch, discovery, and Go Online interactions.

## Go Online / SSH tunnel screen

- Replaced the oversized gradient hero with a compact, app-native heading and concise description.
- Combined connection status, live progress, and public-link display in one focused card.
- Added theme-aware running/stopped status chips and a bordered public-link surface.
- Replaced oversized capsule actions with a single prominent Connect/Disconnect button and a compact secondary Close action.
- Styled the dynamically-created Copy URL action to match the new control system.
- Added a concise privacy reminder at the bottom of the screen.
- Preserved existing activity view IDs, service actions, state broadcasts, and clipboard behavior.

## Browser file manager

- Matched light/dark surface, border, foreground, and accent tokens to the Android application.
- Reworked the primary New action to use a clear, theme-aware primary button instead of a fixed white pill.
- Increased toolbar control hit areas and added visible keyboard-focus states.
- Updated the browser theme-color metadata and 404 fallback styling to match both themes.

## Cleanup

- Removed obsolete home-screen banner, nested-card, and duplicate toggle-badge drawables after confirming they had no remaining references.
- Excluded generated APK, resource, Java class, and DEX build folders from the source package. `build.sh` recreates these directories when needed.
- Retained Android platform/build JARs, DocumentFile, JSch, third-party notices, and the signing key because they are needed for reproducible builds or future in-place APK updates.

## Validation

- All Android resource XML files parse successfully.
- `aapt2` resource compilation/linking passed.
- `javac` compilation passed.
- R8/D8 dexing passed.
- APK packaging passed.
- `apksigner verify` passed for v1, v2, and v3 signatures.
- New APK uses the same signing certificate as the prior Go Online APK, so it can be installed as an in-place update without changing the signing identity.
- APK ZIP integrity check passed.

A physical Android device or emulator was not available, so on-device visual and interaction checks remain outstanding.

## Home-screen button alignment polish — December 2026

- Added a reusable `IconTextButton` that draws its SVG/vector icon and label as a single centered group, preserving the underlying button text for accessibility and existing Java state logic.
- Applied a consistent 8dp icon-to-label gap to Start/Stop, Change Folder, Secure Mode, and Find Servers actions; discovery labels remain centered when their text changes.
- Restored the compact ON/OFF status chip beside the Host HTML switch only. It follows the saved toggle state and updates immediately when the row or switch is tapped.
- Kept the existing home-screen cards, other preferences, Go Online UI, settings, and server behavior unchanged.
- Rebuilt the APK and verified v1/v2/v3 signature schemes, ZIP integrity, and an exact signing-certificate match with the preceding Home Professional APK.

## Preference indicators and Android system-bar safe areas (December 13, 2026)

- Kept the switches hidden and displayed green `ON` / red `OFF` text in compact, rounded outlined status badges for Host HTML, HTTPS, and High Speed Mode. The full row remains the tap target and saved preference behavior is retained.
- Changed the dark theme's main surfaces to neutral charcoal/graphite rather than blue-tinted navy, while retaining the existing blue brand accent for primary actions.
- Reworked the home screen's insets so the full scrollable content is padded for status bars, navigation bars, and display cutouts on Android 11+ / Android 15+ edge-to-edge devices. Older Android versions use normal non-overlapping system-bar layout.
- Applied the same system-bar safe-area handling to the Go Online / SSH tunnel screen.
- Set system-bar icon appearance to match light/dark mode and used the app's surface color behind system bars wherever the platform allows.
- Verified XML resource parsing, Android resource compilation, Java compilation, R8/D8, APK signing, APK archive integrity, and signing-certificate continuity with the preceding APK.


## Dialog and action polish — December 13, 2026

- Added subtle rounded outlined ON/OFF badges with matching green and red surfaces/borders in both light and dark themes for Host HTML, HTTPS, and High Speed Mode. No switch or separate toggle button is shown.
- Refined the Change Folder action with a filled-tonal rounded button and aligned edit icon. Rebuilt the storage-method chooser as two descriptive, touch-friendly option cards and redesigned the legacy folder browser with a location breadcrumb, clearer folder rows, and consistent bottom actions. The Android SAF picker remains the system-provided interface.
- Updated the Manage Domains action with a centered globe icon and redesigned the domain manager, Local DNS section, upstream DNS field, saved-domain rows, remove action, and Add Domain form.
- Reworked Secure Mode into a credential-focused authentication form with clearer labels, explanatory security copy, and validation that keeps the dialog open when only one credential is entered.
- Replaced the basic Find Servers list dialog with a local-network discovery panel, live scan status/empty state, structured server result cards, and separate Stop Scan / Close actions. HTTP and HTTPS readiness are presented as compact protocol badges. This feature continues to discover services on the local network; it does not scan the public internet.
- Standardized floating dialog surfaces, width, keyboard resizing, titles, messages, and action-button colors for light and dark themes.
- Used Material Design component guidance for clear action hierarchy, explicit containment, status communication, and dialog anatomy: https://developer.android.com/design/ui/mobile/guides/components/material-overview and https://github.com/material-components/material-components-android/blob/master/docs/components/Dialog.md.
- Resource compilation, Java compilation, R8/D8, APK signing, signature continuity, and APK archive integrity passed. Physical device/emulator visual validation remains outstanding.


## Browser dark-mode and reliability audit — December 13, 2026

- Replaced the blue-tinted browser dark palette with neutral near-black surfaces: near-black page background, graphite cards/sidebar, neutral borders and muted surfaces. Kept the existing blue brand accent for primary actions and keyboard focus rather than tinting the entire UI blue.
- Kept browser appearance selection aligned with Light, Dark, and System/Device preference. System preference is not written as a manual override; theme changes continue to follow the operating system until the user explicitly selects a theme. If browser storage is blocked, the page still initializes and follows the system theme.
- Added consistent safe-area handling for the hosted web UI, mobile sidebar, modal dialogs, preview/details panels, and floating upload panel. Updated dynamic viewport sizing and scroll bounds for mobile browser chrome and gesture areas.
- Fixed browser Back/Forward navigation so popstate loads the selected folder without adding another history entry. Added request sequencing and cancellation so slow earlier folder requests cannot overwrite a later navigation.
- Prevented duplicate Load more requests, added timeout/error feedback, and discard stale pagination responses after folder changes.
- Guarded asynchronous text previews and folder-size details against stale responses after the user opens a different item.
- Fixed Starred item navigation: folders open directly, while files navigate to their real parent folder and then open the preview. Added keyboard activation and accessible labels to file/folder cards.
- Improved file-manager touch targets, card pointer/selected/focus feedback, sort-select dimensions, and selected-card contrast in dark mode.
- Simplified the sort comparator while retaining the visible ascending/descending state.
- Left the working public tunnel/provider implementation unchanged.
- Validation: JavaScript syntax check passed; generated browser CSS parsed with zero stylesheet or declaration errors; Android resource compilation/linking, Java compilation, R8/D8, APK signing, package metadata, APK integrity, and exact signing-certificate continuity passed. No physical Android device or browser-emulator visual run was available in this environment.


## Screenshot-guided action polish — December 14, 2026

- Matched the home-screen Change Folder action to the approved neutral outlined button treatment.
- Restyled the Add Domain folder chooser, Custom Domains Manage action, discovery Stop Scan / Close actions, Go Online Copy URL / Close actions, and the folder picker's Internal Storage action to use consistent outlined secondary controls.
- Changed Copy URL from a full-width bar into a centered, compact control; retained its clipboard behavior.
- Kept primary actions (Start/Stop Server and Use this folder) visually prominent.
- Removed the home-screen “Local sharing · Private by default” footer and the settings note about automatic saving / stopping the server.
- Preserved all click handlers, folder selection behavior, discovery controls, and tunnel connect/disconnect behavior.
