# Pinterest Clone Android

## Requisitos locales
- Android Studio
- JDK 17

## CI en GitHub Actions
- Workflow: `.github/workflows/android-ci.yml`
- Ejecuta:
  - `testDebugUnitTest`
  - `assembleDebug`
- Publica el APK debug como artifact del workflow.

## Firebase (`google-services.json`)
- El workflow acepta el secret `GOOGLE_SERVICES_JSON`.
- Si existe ese secret, crea `app/google-services.json` durante CI.
- Si no existe y tampoco está el archivo en repo, el workflow falla con mensaje claro.

## Recomendación para repos públicos
- No versionar `app/google-services.json`.
- Guardar su contenido en el secret `GOOGLE_SERVICES_JSON` del repo.
