<h1 align="center">Bambua</h1>

<p align="center"><b>Tu dinero, claro y en orden.</b><br>
Una app de finanzas personales para Android: simple de usar, completa y de código abierto. Funciona sin conexión.
Bambua empezó como un fork de la app de finanzas personales de Hanry Franco (H3yK0),
y desde entonces se renombró, se reformuló y se amplió para la marca Bambua.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <b>Español</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/es-ES/images/phoneScreenshots/1.png" width="19%" alt="Inicio">
  <img src="../../fastlane/metadata/android/es-ES/images/phoneScreenshots/2.png" width="19%" alt="Registro rápido">
  <img src="../../fastlane/metadata/android/es-ES/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Atribución: basado en el proyecto de Hanry Franco (H3yK0), con licencia AGPL-3.0. Ver [NOTICE](../../NOTICE).
> Esta traducción se hizo con ayuda de IA. Si algo suena raro en tu idioma, [abre un issue](https://github.com/DR-Vexhive-SG/bambua/issues).

## Qué hace

- **Registra escribiendo o hablando.** Escribe o di «almuerzo 12,50 con débito» o «tele 500 en 10 cuotas con tarjeta de crédito». Bambua entiende el monto, la categoría, la cuenta, la fecha y las cuotas. Tú solo revisas y guardas.
- **Pronóstico de fin de mes.** Mira cuánto debería sobrar a tu ritmo actual y cuánto puedes gastar por día.
- **Cuentas y transferencias.** Efectivo, bancos y billeteras en un solo lugar, con transferencias entre cuentas (la «caja» de la v0.1).
- **Exportación a CSV** en un formato fijo (la interfaz con el sistema Coach): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Importación de extractos bancarios.** OFX, CSV, hoja de cálculo (XLSX) o PDF: revisas la lista antes de que entre algo.
- **Consentimiento en el primer arranque** (Ley 1581 de Colombia, de protección de datos personales o habeas data): el recorrido de bienvenida explica qué se queda en el teléfono y qué envía Saldito si lo activas, y pide consentimiento explícito, con un interruptor de «tono colombiano» (cercano-neutral por defecto).
- **Saldito, tu asistente de dinero (opcional).** Pregunta con tus palabras y te propone los cambios; no se escribe nada hasta que confirmas en pantalla, donde ves a qué cuenta, categoría o movimiento va cada cambio. Está apagado hasta que lo enciendes. Plan gratuito: 2 propuestas al día. Saldito Pro: 10 al día, como suscripción en Google Play.
- **Tarjetas de crédito, deudas, planificación, presupuestos, metas e inversiones**, todo heredado de de la base original.
- **10 idiomas y tu moneda.** Inglés, portugués, español, francés, alemán, italiano, japonés, coreano, chino e hindi.
- **Material You**, temas claro y oscuro y animaciones fluidas.

## Privacidad

- Tus datos financieros se quedan en tu teléfono. **La única parte de la app que usa internet es Saldito, y solo si lo enciendes.**
- **Lo que envía Saldito:** lo que le escribes y un resumen agregado de tus finanzas (estado, meses de cobertura, balance e ingresos de la semana, racha de días), los nombres de tus categorías y metas, y el tipo de cada cuenta. Nunca envía los nombres de tus cuentas o tarjetas, ni tus movimientos, ni tus notas. El servidor de Bambua lo procesa con un proveedor de modelos de IA y no conserva nada: solo contadores de uso, durante 30 días.
- Sin registro, sin anuncios, sin rastreo, sin analítica. La librería de Google Play Billing que se usa para la suscripción Pro se compila sin su registro de uso, que de otro modo informaría a Google.
- Bloqueo con huella, rostro o el bloqueo de pantalla del teléfono.
- **Copia de seguridad automática** en una carpeta del teléfono o en tu nube, cada día, cada semana o cada mes.
- El registro por voz usa el reconocedor de voz instalado en tu dispositivo, y solo después de que aceptes en pantalla. Escribir siempre funciona.
- Bambua organiza, analiza y recomienda hábitos. **No otorga crédito ni reemplaza a un contador o asesor financiero.**

## Compilar desde el código fuente

Requisitos: JDK 21 y el SDK de Android (plataforma 36).

```bash
./gradlew assembleDebug      # APK de depuración
./gradlew assembleRelease    # APK de publicación (sin firmar si no hay keystore)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # pruebas automáticas, ejecutadas de verdad
```

(El `testDebugUnitTest` a secas suele responder «up-to-date» o «from cache» sin ejecutar nada.)

Paquete: `com.bambua.app`. Licencia: [AGPL-3.0](../../LICENSE): el código fuente de Bambua debe permanecer público bajo AGPL-3.0. Para firmar con tu propia clave, crea `keystore/keystore.properties` con `storeFile`, `storePassword`, `keyAlias` y `keyPassword` (nunca publicados).

### Cómo está organizado el código

| Carpeta | Contenido |
|---|---|
| `domain/` | Reglas sin Android: saldos, pronóstico, flujo del dinero, el intérprete de frases y la exportación CSV del Coach (`CoachCsv.kt`) |
| `importer/` | Lectura de extractos (OFX, CSV, XLSX, PDF) |
| `data/` | Base de datos (Room), ajustes, copias de seguridad, categorías predeterminadas, cliente de Saldito |
| `ui/` | Pantallas en Jetpack Compose con Material 3 (consentimiento del recorrido de bienvenida, Saldito y su hoja de confirmación) |
| `notify/` | Recordatorios (WorkManager) |

Los documentos del proyecto original (PRD, guía visual, importación de extractos) están en [docs/](../), escritos en portugués.

El motor de IA de Saldito no está en este repositorio: la app solo habla con el servidor de Bambua, que guarda la clave del proveedor del modelo. Los prompts y el servidor son el componente propietario del operador.

## Licencia

Copyright © 2026 Hanry Franco (código original). Modificaciones © 2026 el operador de Bambua.

Este programa es software libre: puedes redistribuirlo y/o modificarlo bajo los términos de la [GNU Affero General Public License](../../LICENSE) publicada por la Free Software Foundation, ya sea la versión 3 de la Licencia o (a tu elección) cualquier versión posterior. Se distribuye con la esperanza de que sea útil, pero **sin ninguna garantía**.

### Componentes de terceros

El código fuente de este repositorio es AGPL-3.0. El APK publicado en Google Play también enlaza la **Google Play Billing Library** (© Google LLC, bajo la licencia propietaria Android Software Development Kit License), usada solo para la suscripción opcional Saldito Pro. No es parte del código de Bambua y no está en este repositorio: Gradle la descarga al compilar. Su registro de uso, que informa a Google del uso de la API, está excluido de la compilación. Detalles en [NOTICE](../../NOTICE).
