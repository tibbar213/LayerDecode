# LayerDecode

LayerDecode decodes text locally on Android. Select text in an app, tap
**Decode**, and inspect or copy the result. It can find several encoded
fragments inside one selection, keep their order, show alternative readings,
and copy the selected result without changing the original selection.
The optional **AI format assistant is off by default**.

[Download LayerDecode 1.5.1](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1.apk) ·
[Release notes](https://github.com/tibbar213/LayerDecode/releases/tag/v1.5.1) ·
[Demo video](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1-demo.mp4) ·
[SHA-256](https://github.com/tibbar213/LayerDecode/releases/download/v1.5.1/LayerDecode-1.5.1.apk.sha256)

The interface follows the system language by default. Use the language button
beside the title to choose Follow system, 中文, or English. The choice is saved
locally. Supports Android 6.0 and later.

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

Try selecting this entire line.

~~~text
Greeting: 5L2g5aW9, device: JUU4JTkzJTlEJUU3JTg5JTk5. Short form: UVE=
~~~

The expected results are 你好, 蓝牙, and QQ. The third fragment also has A as
an alternative. UVE= intentionally stops at QQ by default to avoid decoding
meaningful short labels too aggressively.

## Choose a format manually

If the format is unclear, check that the selection is complete. Tap
[Choose format](docs/images/choose-format-en.png) on the result screen
or **Auto detect** on the home screen. Both open the same list of formats
for the first decoding step.

- **Form URL** reads the plus in `Hello+World` as a space to give `Hello World`.
- **Morse code** reads `... --- ... / .---- ..--- ...--` as `SOS 123`. Use
  spaces between characters and a slash or newline between words.
- **Caesar · known shift** is at the bottom of the list. Enter the known
  right shift from 1 to 25. Only A–Z and a–z change. With a known shift of
  3, `VJn=` becomes `SGk=` and the next layer decodes as Base64 to `Hi`.
  [See both decoding steps](docs/images/caesar.png).

## Optional AI format assistant

1. Open **AI format assistant**, enable it and choose **Chat Completions**
   or **Responses API**. Enter a trusted HTTPS base URL such as
   `https://api.example.com/v1` or a complete endpoint, the model ID and your
   API key. A bare host defaults to `/v1`. Leave the key blank for a keyless
   service. Changing the base URL requires entering a new key or clearing
   the existing configuration first.
2. Tap **Save**. Saving makes no network request. **Test connection** sends
   one fixed example's features after confirmation. Provider fees may apply.
3. Select `Hello+World`, tap **Decode → Ask AI** and choose **Web form**.
   Tap **Preview features** to review the data before deciding whether to
   send it. If the app already found a result, use **Ask AI about the full
   selection**. Each request covers the entire original selection.
4. If the model suggests **Form URL**, the app previews `Hello World`
   locally. Tap **Use result** to inspect the steps or copy the output.
   Canceling, a failed request or an unreadable result leaves your previous
   choice intact. You can also select **Form URL** directly without AI.

The model can suggest one supported text encoding for the first layer. It can
be wrong or return no suggestion. The app never treats arbitrary model output
as decoded text or tries to guess keys.

The AI flow in the [feature preview](docs/images/ai-features.png),
[local result preview](docs/images/ai-preview.png) and demo video uses a local
HTTPS mock service. Actual recommendations depend on your model. Your service
should accept the non-streaming JSON form of
[Chat Completions or Responses](https://developers.openai.com/api/docs/guides/migrate-to-responses)
with `store: false` and either `max_completion_tokens` or `max_output_tokens`,
respectively. An incompatible service produces an error without automatic retry.

## Privacy

LayerDecode ships as one APK. Since 1.5.0, it declares only the
[INTERNET permission](https://developer.android.com/develop/connectivity/network-ops/connecting).
No runtime permission prompt is needed. AI is off on new installations and
upgrades from 1.4.0. Upgrading from 1.5.0 preserves your settings.
Local decoding works without an account or network.
There is no accessibility service, overlay, background listener, analytics
SDK or history database. The app reads the clipboard only when you tap Paste.

Each AI request needs confirmation. Your provider receives the model ID,
fixed instructions, selected source category and structural features such
as length, character classes, grouping and padding. The selected text and
decoded results stay on the device. Features can reveal information about
short inputs. Avoid using AI for sensitive data. The provider sees your IP
address and any API key you supply, and may log or bill requests. Canceling
cannot recall data already sent.

Only HTTPS endpoints are accepted and redirects are blocked. A key managed by
[Android Keystore](https://developer.android.com/privacy-and-security/keystore)
encrypts the saved API key. The address and model ID are stored in private
app preferences, so keep secrets out of those fields. Turning AI off and
saving keeps existing settings. **Clear AI settings** removes them.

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

The unit tests cover the decoder, known shifts, Morse, endpoint validation,
feature extraction and both API protocols without calling a model. The
Android app uses platform APIs only. The JSON dependency is for JVM tests.

The optional qa/selection-host module exercises real selection, sharing,
copy-and-return, large text, and batch flows. The release APK is signed by the
local tools/sign-release.ps1 workflow. Signing materials are ignored and are
not part of the source archive.

## License and thanks

Original code is released under the [MIT License](LICENSE). See
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for bundled sources.

Thanks to the [LINUX DO](https://linux.do/) community for sharing practical
open-source tools and development experience.
