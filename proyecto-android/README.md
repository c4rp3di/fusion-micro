Descomprime este zip DENTRO de proyecto-android/ (settings.gradle.kts en la raiz, modulo en app/).
Ejecuta Gradle en esa raiz: gradle assembleDebug (Gradle 8.9, JDK 17).
Sin gradlew: "gradle wrapper --gradle-version 8.9".
Los modelos de voz (~50 MB) se descargan en el primer arranque; luego todo es offline.
