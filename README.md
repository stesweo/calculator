# Calculator

A keypad calculator with a unit converter for the Qin F21 Pro (Android 11+).

## Keys
| Where | Keys |
|---|---|
| Calculator | 0-9 - *: + − × ÷ in turn - hold *: symbols - #: decimal point - OK/Call: result - Back: delete (hold: clear) - Up/Down: history - hold # (or Menu): symbols, copy, clear history |
| Converter | Up/Down: row - Left/Right: unit - OK: unit list - *: swap - hold *: negative temperature - Back: delete (hold: clear) - hold # (or Menu): more |
| Tabs | Left/Right on the calculator, category list, settings |

With Touch input on, the calculator and converter show on-screen keys (operators filled teal), and
tabs, rows, history lines and units can be tapped. Above the calculator history, … opens the symbols.

Holding the result on screen copies it, with Touch input on or off. Holding OK does the same from
the keypad; in the converter it copies the converted value.

The app works fully offline and has no internet permission.

## Releases
Pushes to `main` build and publish a signed APK. The repository needs the secrets
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` and `KEY_ALIAS`.

The font is Cascadia Mono by Microsoft, under the SIL Open Font License (`app/src/main/assets/OFL.txt`).
