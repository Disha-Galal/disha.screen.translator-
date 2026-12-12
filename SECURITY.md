# Security · 1.0

Please report security issues privately through [GitHub private reporting](https://github.com/Disha-Galal/disha-screen-transli/security/advisories/new) if enabled. Otherwise request a private channel from [Disha-Galal](https://github.com/Disha-Galal) without posting vulnerability details. Include affected version, Android version and a sanitized reproduction. Never include keys, private text, keystores or screenshots with personal data.

Use official releases only. Compare the SHA-256 checksum and signing certificate against the owner’s independently published fingerprint. Revoke compromised Gemini keys in AI Studio. An unbilled project and local limits reduce risk. The app cannot verify a project’s billing status.

## Maintainer release procedure

1. Review [the audit](TESTING.md), approve or revise the draft license, clear redistribution obligations and test the signed candidate on an ARM64 phone. Keep this repository private pending explicit owner authorization.
2. Reuse the existing permanent release key if one exists. Otherwise the owner should generate a dedicated long-lived Android signing key offline, keep encrypted backups and retain the same key for updates. Never commit or paste it into chat. A Debug install uses a different signer.
3. In GitHub create a protected environment named `release`, restrict it to main and require owner review where available. Add environment secrets `KEYSTORE_B64` (single-line base64 of the keystore), `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Set environment variable `CERT_SHA256` to the signing certificate SHA-256 from keytool, 64 hex digits without colons. Base64 is not encryption.
4. After merge, review the workflow on main and run Disha Android manually on main. Pull requests only build and test. The separate signing job uses a temporary file outside the checkout, rejects missing values, debug certificates and fingerprint mismatches, verifies the signature and prepares an **unpublished** GitHub draft with APK and checksum. Never upload a Debug or unsigned APK for distribution.
5. Check the draft assets, certificate and measured size. Update README measurements with signed values. Obtain owner release and visibility approval separately. Nothing in CI publishes the draft or changes visibility.
