# Third-party components

| Component | Used for | License |
|---|---|---|
| [Lucide](https://lucide.dev) icons | App icons | ISC, see [Lucide-ISC.txt](Lucide-ISC.txt) |
| [libadb-android](https://github.com/MuntashirAkon/libadb-android) | Built-in access: pairing with and using this phone's Wireless debugging | GPL-3.0-or-later or Apache-2.0 |
| [spake2-java](https://github.com/MuntashirAkon/spake2-java) | Pairing code exchange | LGPL-3.0 |
| [Bouncy Castle](https://www.bouncycastle.org) | Pairing certificate | MIT-style |
| [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) | Binder protocol between the app and its helper, or the Shizuku app | MIT |
| [libsu](https://github.com/topjohnwu/libsu) | Root access | Apache-2.0 |

The built-in helper (`app/src/main/java/dev/bluehouse/enablevolte/builtin`) is this project's own code. It implements the
part of Shizuku's protocol the app needs and contains no code from the Shizuku app.
