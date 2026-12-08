# Escucha Inteligente (Android nativo, Kotlin + Compose)

Transcripcion local (Vosk, basado en Kaldi) + identificacion de voces + estadisticas.
- Abre la carpeta en Android Studio (Koala o superior), deja que sincronice Gradle y pulsa Run, o Build > Build APK.
- El APK es ligero: los modelos (~50 MB) se descargan SOLO la primera vez; luego todo es offline.
- Ajustes: tema, color, tamano de texto, sensibilidad de voces, maximo de voces, idioma/modelo (cambia la URL por otro modelo Vosk).
- Si falta el gradle wrapper, Android Studio lo genera; por CLI usa `gradle wrapper` y luego `./gradlew assembleRelease`.
