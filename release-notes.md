# QR code scanability improvements

## Improvements

- QR code display size increased from 280dp to 500dp for easier scanning
- Error correction raised from Level L to Level M (15% correction) for better reliability on tablet screens with glare
- Explicit quiet zone and size hints added to QR generation for cleaner scanner detection

## Install

Install over the existing app using the same signing key to preserve Settings, tablet identity and login cookies.

```
adb install -r app-release.apk
```
