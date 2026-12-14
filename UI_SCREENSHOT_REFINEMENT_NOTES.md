# Screenshot correction notes — December 14, 2026

This correction is based on the user's clarification of Screenshots.zip and Screenshots2.zip.

## Server address row

- Restored the RUNNING/STOPPED text badge to its original top-right header position. Its labels, colors, drawables, state updates, and behavior are unchanged.
- Kept the small green/red status dot at the left of the server IP in the address chip.
- Fixed the running-address spacing bug: the live IP update previously prefixed the address with an extra literal space in addition to the XML start margin. It now sets the IP text without that extra character, making the dot-to-IP gap consistent for both `0.0.0.0` and a live `192.168.x.x` address.

## Secondary controls

- Kept secondary actions flat: no elevation and no platform state-list elevation animation.
- Used a neutral surface fill and a clearly visible neutral outline instead of colored/tinted fills or shadows.
- Unified the outlined style for Change, Go Online, Custom Domains > Manage, Add Domain > Choose folder, discovery Stop Scan / Close, Copy URL / Close, and the folder picker's Internal Storage action.
- Reduced icon-to-label gaps on Change, Manage, Choose folder, and Internal Storage to 2dp.
- Gave the Add Domain selected-folder field a subtle neutral surface and a visible outline; it is a field, not a filled button.

No server start/stop logic, server-state badge logic, IP discovery behavior, folder selection behavior, custom-domain behavior, discovery behavior, or tunnel behavior was changed.


## Screenshot 3 follow-up — December 14, 2026

- Removed both server-address helper sentences above the IP while preserving the SERVER ADDRESS caption, status dot, IP text, and the original RUNNING/STOPPED badge and behavior.
- Added explicit zero elevation and disabled state-list elevation animation to Secure Mode and Find Servers.
- Increased horizontal padding on the home Change button and Settings > Custom Domains > Manage button.
- Removed the decorative chevron glyphs from both shared-storage choice rows and from each legacy folder-browser row; parent row click/navigation behavior is unchanged.
- Removed default button elevation/state shadows from the shared-storage dialog Cancel action.
- Made the Go Online privacy note more distinct with a theme-aware amber warning surface, border, icon, and text. Its placement, text, public-link card, Copy URL, Connect/Disconnect, Close controls, and connection behavior are unchanged.
- No server start/stop behavior, IP discovery, tunnel behavior, or folder navigation/selection logic was changed.

## Settings card click-target correction — December 14, 2026

- The dashboard Settings & preferences card is informational and no longer has a card-wide click listener, clickable/focusable state, or full-card pressed ripple.
- The Configure label is now a dedicated clickable and focusable control with an accessible description.
- Only tapping Configure opens SettingsActivity; taps on the card background, icon, title, or subtitle do not navigate.
- Added `tests/check_settings_configure_click_target.py` to prevent the card-wide click target from being reintroduced.
