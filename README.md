# remateTaller (APK)

La app de Android de el panel interno de remateTaller: un WebView que abre `https://rematetaller.github.io/remate/interno/`, hecha con la plantilla de https://github.com/maurogasta-crypto/casaverde-apk.

- **Se actualiza sola**: abre la página publicada; sólo hace falta una APK nueva cuando cambia la parte de Android, y la app avisa cuando hay una.
- Lo propio de la app está en `app.properties`.
- **La firma** vive sólo en los secretos del repo (`FIRMA_JKS`, `FIRMA_STORE_PASS`, `FIRMA_KEY_PASS`; alias `remate`). No hay llave en el código: sin los secretos, no se publica nada.
- Se instala bajando `RemateTaller.apk` del release `ultimo`: https://github.com/maurogasta-crypto/remate-apk/releases/download/ultimo/RemateTaller.apk
