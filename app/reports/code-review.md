# Automated source cleanup and production optimization

- JavaScript, CSS, HTML, Java, Android XML, SVG, and documentation assets use language-aware minification.
- Java source is restored to readable formatting with a separate unminifier, then token-aware minification removes insignificant whitespace and nontechnical comments.
- Javadocs, legal notices, CodeQL/compiler directives, TODO/FIXME markers, and useful technical/security explanations are preserved.
- Java bytecode is independently shrunk, optimized, and obfuscated by R8 during APK compilation.
- AI editing narration is removed using language-aware lexers without editing string literals.

## Embedded CSS, HTML, and documentation minification

## Embedded CSS minification
- WebUiCss.CSS: 49346 -> 49346 characters.
- WebUiCss.ERROR_404_CSS: 1374 -> 1374 characters.

## Embedded HTML minification
- WebUiHtml.FRAG_HEAD: 948 -> 948 characters.
- WebUiHtml.FRAG_TOP: 4117 -> 4117 characters.
- WebUiHtml.FRAG_BOTTOM: 8176 -> 8176 characters.
- Embedded WebIcons expressions preserved: 23.

## Documentation HTML minification
- docs/index.html: 559145 -> 559145 bytes.

## JavaScript source minification
- app/res/raw/web_ui_script.js: 89239 -> 89239 bytes (candidate: 89239; original retained; candidate was not smaller).
- app/worker/worker.mjs: 9728 -> 9728 bytes (candidate: 9728; original retained; candidate was not smaller).
- docs/sw.js: 2665 -> 2665 bytes (candidate: 2665; original retained; candidate was not smaller).

## XML and SVG resource minification

- Files inspected: 99
- Files compacted: 54
- Files already compact: 45
- Bytes saved: 4,390
- `app/AndroidManifest.xml`: 5,130 -> 5,096 bytes
- `app/res/drawable/bg_action_danger.xml`: 329 -> 328 bytes
- `app/res/drawable/bg_action_danger_soft.xml`: 316 -> 315 bytes
- `app/res/drawable/bg_action_primary.xml`: 547 -> 546 bytes
- `app/res/drawable/bg_address_chip.xml`: 286 -> 285 bytes
- `app/res/drawable/bg_button_soft.xml`: 622 -> 621 bytes
- `app/res/drawable/bg_button_tonal.xml`: 622 -> 621 bytes
- `app/res/drawable/bg_card.xml`: 282 -> 281 bytes
- `app/res/drawable/bg_connection_card.xml`: 282 -> 281 bytes
- `app/res/drawable/bg_dialog_surface.xml`: 282 -> 281 bytes
- `app/res/drawable/bg_discovered_server.xml`: 348 -> 347 bytes
- `app/res/drawable/bg_domain_row.xml`: 283 -> 282 bytes
- `app/res/drawable/bg_field_container.xml`: 219 -> 218 bytes
- `app/res/drawable/bg_home_status_running.xml`: 226 -> 225 bytes
- `app/res/drawable/bg_home_status_stopped.xml`: 226 -> 225 bytes
- `app/res/drawable/bg_icon_container.xml`: 238 -> 237 bytes
- `app/res/drawable/bg_input_outlined.xml`: 284 -> 283 bytes
- `app/res/drawable/bg_picker_option.xml`: 347 -> 346 bytes
- `app/res/drawable/bg_protocol_pending.xml`: 292 -> 291 bytes
- `app/res/drawable/bg_protocol_plain.xml`: 282 -> 281 bytes
- `app/res/drawable/bg_protocol_secure.xml`: 288 -> 287 bytes
- `app/res/drawable/bg_secure_info.xml`: 283 -> 282 bytes
- `app/res/drawable/bg_secure_input.xml`: 546 -> 545 bytes
- `app/res/drawable/bg_selection_field.xml`: 296 -> 295 bytes
- `app/res/drawable/bg_setting_row_flat.xml`: 287 -> 286 bytes
- `app/res/drawable/bg_status_dot_running.xml`: 230 -> 229 bytes
- `app/res/drawable/bg_status_dot_stopped.xml`: 230 -> 229 bytes
- `app/res/drawable/bg_toggle_state_off.xml`: 290 -> 289 bytes
- `app/res/drawable/bg_toggle_state_on.xml`: 288 -> 287 bytes
- `app/res/drawable/bg_tunnel_tip.xml`: 285 -> 284 bytes
- `app/res/drawable/folder_icon.xml`: 531 -> 530 bytes
- `app/res/drawable/ic_add.xml`: 312 -> 311 bytes
- `app/res/drawable/ic_bolt.xml`: 315 -> 314 bytes
- `app/res/drawable/ic_brand_bars.xml`: 440 -> 439 bytes
- `app/res/drawable/ic_check.xml`: 323 -> 322 bytes
- `app/res/drawable/ic_delete.xml`: 352 -> 351 bytes
- `app/res/drawable/ic_edit.xml`: 442 -> 441 bytes
- `app/res/drawable/ic_folder_open.xml`: 401 -> 400 bytes
- `app/res/drawable/ic_globe.xml`: 803 -> 802 bytes
- `app/res/drawable/ic_internet_icon.xml`: 597 -> 596 bytes
- `app/res/drawable/ic_launcher_background.xml`: 292 -> 291 bytes
- `app/res/drawable/ic_launcher_foreground.xml`: 485 -> 484 bytes
- `app/res/drawable/ic_lock.xml`: 714 -> 713 bytes
- `app/res/drawable/ic_power.xml`: 535 -> 534 bytes
- `app/res/drawable/ic_search.xml`: 539 -> 538 bytes
- `app/res/drawable/ic_server.xml`: 559 -> 558 bytes
- `app/res/drawable/ic_shield.xml`: 409 -> 408 bytes
- `app/res/drawable/ic_storage.xml`: 412 -> 411 bytes
- `app/res/drawable/ic_visibility.xml`: 694 -> 693 bytes
- `app/res/drawable/ic_visibility_off.xml`: 787 -> 786 bytes
- `app/res/layout/activity_cloudflare_api_token_guide.xml`: 14,762 -> 10,471 bytes
- `app/res/values-night/styles.xml`: 619 -> 618 bytes
- `app/res/xml/network_security_config.xml`: 419 -> 418 bytes
- `docs/sitemap.xml`: 176 -> 162 bytes
- Readable Java formatting restored for the complete source tree using google-java-format 1.28.0.

## Java source minification
Files scanned: 52
Bytes before: 824987
Bytes after: 644409
Bytes saved: 180578 (21.89%)
Mode: write


Every Java file is preflighted before changes; insignificant whitespace and nontechnical narration comments are removed.
String, character, and text-block contents plus required legal, documentation, security, and tooling comments are preserved.
