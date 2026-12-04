# Aura — Product Truth

## What it is
Aura is a privacy-first Android web browser. Users add the sites they actually visit; each site stays
in their space permanently until they delete it manually. All security policy runs on-device: no
telemetry, no background services, no network reporting.

## Primary user & situation
A person who wants a clean, private place to browse the handful of sites they care about (video
sites, reading sites, tools), without ads, trackers, popups, or fingerprinting. They open the app
to get to a site and watch/read, not to manage settings. Sessions are short and task-oriented.

## Core mechanism
- A curated **space** of user-added sites (persistent, manual delete only).
- A hardened **WebView** that enforces: http/https only, localhost/loopback/private/reserved address
  rejection, cookie & storage isolation, all permission requests denied, downloads & popups blocked,
  anti-fingerprinting, ad/tracker blocking (EasyList + EasyPrivacy + StevenBlack merged rules plus
  a gkd-style CSS cosmetic subscription).
- **Video-aware browsing**: auto / short-video / normal-video modes per site, in-page video probing.
- **Visual enhancement** (contrast/saturation/sharpness) and auto-hiding chrome.

## Confirmed constraints
- Platform: **android** (native Kotlin + Jetpack Compose, Material 3, minSdk 26, targetSdk 35).
- Security baseline is non-negotiable and must not regress: UrlGuard rules, per-hop redirect
  validation, no `addJavascriptInterface`, WebView debug disabled in release, SQLCipher + Android
  Keystore for local data, `usesCleartextTraffic=false`.
- Signing material (`keystore/`, `signing.properties`) never enters the repository.
- The app must not look like a downloader or a browser-hijacker to endpoint security software.

## Brand commitments
- **Apple Liquid Glass design language** (user-pinned): frosted glass materials, specular edges,
  spring/water-drop press motion, restraint. This is a user-pinned aesthetic and overrides the
  Android-native-default look for surfaces, while Material 3 still governs structure (navigation,
  touch targets, system Back, insets).
- Light and dark are both first-class; neither is a quick invert.
- Chinese UI copy; concise, non-technical where possible.

## Success
A user opens Aura, taps a site, and the page loads with video playable and ads gone. Nothing in the
UI asks for attention it does not need.

## Open / inferred (not confirmed by user)
- No user research, analytics, or stated target demographic beyond the above.
- Internationalization beyond Chinese is not in scope.
