# Bambua Base — guía del fork (para cualquier asistente de código)

> **Fuente de verdad de alcance:** `PROMPT-FORK.md` en el repo raíz del operador
> (`/home/padmin/Bambua/PROMPT-FORK.md`) y `AGENTS.md` junto a él. Este archivo describe el
> código; el alcance y las prohibiciones viven en PROMPT-FORK. Desviación → reportar, no improvisar.

> **Nota de vigencia (2026-12-04).** Las decisiones del operador D1–D15 (registradas en
> `DIARIO-DECISIONES.md` del repo privado del operador) cambiaron tres cosas de la carta v0.1:
>
> 1. La app **sí usa internet**: solo Saldito, solo si el usuario lo activa, y solo hacia el backend
>    del operador (D10). Permisos: `INTERNET`, `POST_NOTIFICATIONS`, `USE_BIOMETRIC`.
> 2. Hay **suscripción** (D8/D9): Saldito Pro por Google Play Billing (2 propuestas al día gratis,
>    10 al día de pago). El plan lo activa el servidor al validar el recibo; el teléfono nunca se
>    vuelve Pro solo.
> 3. El motor de IA y los prompts **no están en este repo** (AGPL): viven en el backend propietario.
>    El estado anterior del código (con el respaldo directo al proveedor) quedó en la rama privada
>    `respaldo/saldito-con-dev` del repo privado, no en el público.
>
> Todo lo demás de esta guía sigue vigente: marca, paquete, colores, AGPL intacta, formato del CSV
> del Coach, privacidad (sin analytics, sin trackers), evidencia MEDIDO/DECLARADO.
> Lo que sigue describe además la v0.1; donde contradiga lo de arriba, manda lo de arriba.

## 1. Qué es

Base: el proyecto original de Hanry Franco (H3yK0, AGPL-3.0), renombrado a **Bambua** (atribución
formal en `NOTICE`). App Android de finanzas personales, Kotlin + Jetpack Compose (Material 3), Room,
WorkManager, 10 idiomas (base pt-BR heredada, es incluido). Todo funciona sin red; lo único
que la usa es Saldito, y solo si se activa.

- Package: `com.bambua.app` (debug: `com.bambua.app.debug`).
- Remote `upstream` = repositorio original de Hanry Franco (conservado para traer correcciones).
- Licencia: **AGPL-3.0-or-later, intacta**. Headers SPDX `AGPL-3.0-or-later` + copyright en cada
  `.kt`: **no borrar el copyright de Hanry Franco** al modificar archivos; agregar la línea de
  modificación debajo si se desea.
- Nombres técnicos heredados que **se quedan** por compatibilidad y no se ven en la app: la marca de
  las copias de la versión anterior que acepta `Backup.import` y la clave de importación heredada del importador
  (son los archivos que ya están en los teléfonos). La atribución formal vive en `NOTICE`.

## 2. Addiciones propias del fork (v0.1)

| Pieza | Dónde |
|---|---|
| Onboarding con consentimiento Ley 1581 + toggle de tono | `ui/screens/Onboarding.kt` (paso CONSENT), `data/Settings.kt` (`consentAccepted`, `colombianTone`) |
| Export CSV formato Coach | `domain/CoachCsv.kt` (puro, testeable) + botón en `ui/screens/SettingsScreens.kt` |
| Saldito: pantalla, hoja de confirmación, conexión al servidor del operador, plan y cupos | `ui/screens/SalditoScreen.kt` (ruta `Routes.SALDITO`), `ui/components/QuickConfirmSheet.kt`, `data/SalditoHttpGateway.kt`, `data/SalditoPlanSync.kt`, `ui/screens/SalditoPlanScreen.kt` |
| Acerca de con atribución y no-asesoría | sección "Sobre" de `SettingsScreens.kt` |

## 3. Build y tests

```bash
./gradlew assembleDebug        # JDK 21, compileSdk 36
./gradlew assembleRelease      # sin keystore: APK unsigned
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # tests de verdad: el comando simple responde "up-to-date"
```

`PrdConformanceTest` recorre el código y exige: mismas keys de strings en los 10 idiomas, mismos
marcadores, headers de licencia, sin permisos extra. `DependencyLicenseTest` fija la licencia de
cada dependencia: la única no libre es Google Play Billing (ver `NOTICE`). Al tocar strings,
permisos o dependencias, correrlos.

## 4. Reglas del fork

1. Feature branch (`feature/bambua-*`); nada directo a la rama principal.
2. Prohibido: analytics, trackers, gamificación, facturación de pymes. (La red y el paywall de
   Saldito dejaron de estar prohibidos el 2026-12-04: ver la nota de vigencia.)
3. El export CSV es interfaz oficial con el Coach: **no variar un carácter** del formato.
4. Español en comunicación y en los strings del fork; los otros 9 idiomas siguen el catálogo del
   upstream (claves idénticas).
5. El repo raíz del operador (`/home/padmin/Bambua`) guarda PROMPT-FORK.md y AGENTS.md; este
   subdirectorio `bambua/` es el repo git del fork.
