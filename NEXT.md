# Follow-up prompt

Improve FreeWave 64 as a compact browser for small Android screens. Preserve
the package ID, shortcuts, bookmarks and signing compatibility.

1. Make voice address and search useful on devices without a system speech
   service. Evaluate an opt-in offline recognizer for German and English.
   Match spoken shortcut names, handle spoken dots and show editable results.
   Request microphone access only on demand, visibly indicate recording, stop
   on cancellation or backgrounding and never upload audio without consent.
   Evaluate website speech input separately, including WebView support and
   per-origin permissions. Document any unsupported cases.
2. Handle DNS failures, offline connections and TLS errors with readable
   messages, Retry, Edit address and Home. Distinguish a failed lookup from
   a confirmed restriction. Check YouTube using normal system networking and
   report whether loading and playback work. Preserve device policy and TLS.
3. Test navigation, shortcut import/reset, bookmarks, tabs, focus and physical
   keypad use on a 480 × 640 display. Verify Lemon64, Wikipedia, Tagesschau and
   The Guardian. Report actual results separately from assumptions.
4. Add automated tests and keep APK CI green. Keep device details, private
   logs, screenshots, credentials and signing material out of the repository.
