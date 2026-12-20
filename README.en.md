# LayerDecode

LayerDecode is an offline Android text decoder. Select text in any app, tap
**Decode**, and inspect or copy the result. It can find several encoded
fragments inside one selection, keep their order, show alternative readings,
and copy the selected result back without changing the original selection.

[Download LayerDecode 1.4.0](https://github.com/tibbar213/LayerDecode/releases/download/v1.4.0/LayerDecode-1.4.0.apk) ·
[Release notes](https://github.com/tibbar213/LayerDecode/releases/tag/v1.4.0) ·
[Demo video](https://github.com/tibbar213/LayerDecode/releases/download/v1.4.0/LayerDecode-1.4.0-demo.mp4) ·
[SHA-256](https://github.com/tibbar213/LayerDecode/releases/download/v1.4.0/LayerDecode-1.4.0.apk.sha256)

The interface follows the system language by default. Use the language button
beside the title to choose Follow system, 中文, or English. English and
Simplified Chinese are included. The app supports Android 6.0 and later, requests no permissions, and
the choice is saved locally for future launches.
does not use the network, an accessibility service, an overlay, a background
listener, or a history database.

<p align="center">
  <img src="docs/images/home-en.png" width="30%" alt="LayerDecode home screen in English">
  <img src="docs/images/result-en.png" width="30%" alt="English decoding result and steps">
</p>

## Use it

1. Long-press text in another app and select the complete encoded text. You
   can include surrounding prose, punctuation, URL parameters, or multiple
   lines. Keep trailing equals signs and embedded plus signs.
2. Tap **Decode**. If it is hidden from the first row, expand **More**. You
   can also use the selection’s **Share → Decode** action, or paste text on the
   home screen.
3. Tap **Copy and return**. The source app’s selection is never rewritten. If
   several readings are available, choose the one you want first.
4. Expand **Decoding steps** to inspect or copy any intermediate layer. A
   batch keeps the original order, and **Copy all and return** joins the
   selected results with newlines.

Try this complete selection:

~~~text
Greeting: 5L2g5aW9, device: JUU4JTkzJTlEJUU3JTg5JTk5. Short form: UVE=
~~~

The expected results are 你好, 蓝牙, and QQ. The third fragment also has A as
an alternative. UVE= intentionally stops at QQ by default to avoid decoding
meaningful short labels too aggressively.

## Supported formats

Base64, Base64URL, Base32, short Base58, bounded Ascii85, hexadecimal, binary,
decimal and octal bytes, URL percent escapes, Unicode escapes, HTML entities,
Quoted-Printable, MIME encoded words, text Data URIs, Gzip and Zlib. Text
conversion prefers strict UTF-8 and documents a compatible Chinese fallback
when needed.

Automatic recognition is bounded. It accepts at most 65,536 UTF-16 code units,
shows at most 32 extracted fragments and 12 layers per fragment, and limits
decompressed output to 128 KiB. When recognition is ambiguous, use **Choose
format** or copy the correct intermediate layer from **Decoding steps**.

## Apps that hide the action

Android and the source app control the text-selection menu. If **Decode** is
missing, expand **More**, use **Share → Decode**, or copy and paste. LayerDecode
does not force a third-party app to expose an action.

## Build and test

Use JDK 17, Android SDK Platform 37, Build Tools 36.0.0, Gradle Wrapper 9.6.0,
and Android Gradle Plugin 9.5.3.

~~~sh
./gradlew :app:test :app:lintDebug :app:assembleDebug :app:assembleRelease
~~~

The optional qa/selection-host module exercises real selection, sharing,
copy-and-return, large text, and batch flows. The release APK is signed by the
local tools/sign-release.ps1 workflow. Signing materials are ignored and are
not part of the source archive.

## License and thanks

Original code is released under the [MIT License](LICENSE). See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for bundled sources.

Thanks to the [LINUX DO](https://linux.do/) community for sharing practical
open-source tools and development experience.
