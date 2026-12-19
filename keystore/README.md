# Signing key — keep this

`release.jks` and `credentials.txt` are the local signing key and password for the DuoAImon sideload APK. They are **not** included in the repository (`.gitignore` excludes them).

- Same key = later builds can **upgrade** an installed copy.
- Lost key = you must **uninstall** the app before installing a new build (Android refuses a different
  signature), and readers lose local data (theme, stars, read marks).
- `credentials.txt` is chmod 600; do not commit or paste it anywhere. Back both files up together.

Certificate fingerprint (SHA-256), needed if you host `/.well-known/assetlinks.json` for App Links:

```
51:67:9F:61:CE:57:DA:76:90:32:1A:F9:B3:41:93:93:48:65:4F:66:03:75:AC:28:E3:55:42:82:56:BB:C4:47
```

Regenerate (only if you deliberately want a new identity — this breaks upgrades):

```bash
rm -rf keystore/ && bash tools/gen-keystore.sh
```

For Google Play, use your own upload key instead of this one; Play App Signing would re-sign the
bundle anyway.
