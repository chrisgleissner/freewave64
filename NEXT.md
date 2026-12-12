# Remaining work

- Test English and German speech end to end with a real microphone and the
  downloaded models. Measure startup time, performance and recognition accuracy
  for addresses and shortcut names on lower-memory devices.
- Investigate website voice input independently. Android WebView support for
  microphone capture and the Web Speech API varies by implementation. Any
  microphone prompt must identify the secure origin and be limited to that page.
- Exercise read-aloud with an installed offline Android speech synthesis engine,
  and direct downloads and fullscreen video on a range of devices.
- Expand end-to-end coverage for document picker import and export, physical
  keypad navigation, consent screens and signed upgrades.
- Verify account-only site functions with an authorized test account. Offer a
  normal browser handoff for compatible installed handlers if a site rejects
  embedded WebView sign-in.
