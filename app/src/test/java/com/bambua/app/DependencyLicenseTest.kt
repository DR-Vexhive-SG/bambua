// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Hanry Franco
// Modificaciones © 2026 operador Bambua: licencias de lo que entra en el APK (carta §3: AGPL obligatoria).
package com.bambua.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Lo que entra en el APK además del código AGPL de este repositorio.
 *
 * Cada dependencia del catálogo (`gradle/libs.versions.toml`) tiene que estar en la lista de abajo con
 * su licencia conocida: una dependencia nueva no entra sin que alguien mire su licencia y la anote.
 * Y las que no son libres tienen que ser una lista explícita y corta (hoy, solo Google Play Billing).
 *
 * De dónde sale cada licencia: las de AndroidX y Kotlin son Apache-2.0 según el repositorio de cada
 * proyecto (DECLARADO). La de Play Billing se leyó del POM y del AAR de
 * `com.android.billingclient:billing:9.1.0`, que la declaran como "Android Software Development Kit
 * License" (MEDIDO, 2026-12-04). Ver NOTICE.
 */
class DependencyLicenseTest {
    private val root = File("..").canonicalFile

    private val libre = setOf("Apache-2.0")

    /** Solo para probar; no van en el APK. */
    private val soloPrueba = setOf(
        "junit:junit", "org.robolectric:robolectric", "io.github.takahirom.roborazzi:roborazzi",
        "io.github.takahirom.roborazzi:roborazzi-compose", "androidx.compose.ui:ui-test-junit4",
        "androidx.compose.ui:ui-test-manifest",
    )

    /** `grupo:nombre` tal como está en el catálogo → licencia. */
    private val licencia = mapOf(
        "androidx.core:core-ktx" to "Apache-2.0",
        "androidx.activity:activity-compose" to "Apache-2.0",
        "androidx.lifecycle:lifecycle-runtime-compose" to "Apache-2.0",
        "androidx.lifecycle:lifecycle-viewmodel-compose" to "Apache-2.0",
        "androidx.lifecycle:lifecycle-process" to "Apache-2.0",
        "androidx.navigation:navigation-compose" to "Apache-2.0",
        "androidx.compose:compose-bom" to "Apache-2.0",
        "androidx.compose.ui:ui" to "Apache-2.0",
        "androidx.compose.ui:ui-graphics" to "Apache-2.0",
        "androidx.compose.ui:ui-tooling-preview" to "Apache-2.0",
        "androidx.compose.ui:ui-tooling" to "Apache-2.0",
        "androidx.compose.material3:material3" to "Apache-2.0",
        "androidx.compose.material:material-icons-extended" to "Apache-2.0",
        "androidx.room:room-runtime" to "Apache-2.0",
        "androidx.room:room-ktx" to "Apache-2.0",
        "androidx.room:room-compiler" to "Apache-2.0",
        "androidx.work:work-runtime-ktx" to "Apache-2.0",
        "androidx.datastore:datastore-preferences" to "Apache-2.0",
        "androidx.biometric:biometric" to "Apache-2.0",
        "androidx.fragment:fragment-ktx" to "Apache-2.0",
        // Propietaria de Google: el cliente de un servicio del sistema, no código AGPL. La única no libre del APK.
        "com.android.billingclient:billing-ktx" to "Android Software Development Kit License",
        "junit:junit" to "EPL-1.0",
        "org.robolectric:robolectric" to "MIT",
        "io.github.takahirom.roborazzi:roborazzi" to "Apache-2.0",
        "io.github.takahirom.roborazzi:roborazzi-compose" to "Apache-2.0",
        "androidx.compose.ui:ui-test-junit4" to "Apache-2.0",
        "androidx.compose.ui:ui-test-manifest" to "Apache-2.0",
    )

    /** Lo único que puede ir en el APK sin ser software libre. */
    private val noLibresEnElApk = listOf("com.android.billingclient:billing-ktx")

    private val catalogo by lazy { File(root, "gradle/libs.versions.toml").readText() }

    private fun declaradas(): List<String> {
        val bibliotecas = catalogo.substringAfter("[libraries]").substringBefore("[plugins]")
        val linea = Regex("""(?m)^[\w.-]+\s*=\s*\{\s*group\s*=\s*"([^"]+)",\s*name\s*=\s*"([^"]+)"""")
        return linea.findAll(bibliotecas).map { "${it.groupValues[1]}:${it.groupValues[2]}" }.toList()
    }

    @Test fun cadaDependenciaTieneLicenciaAnotada() {
        val declaradas = declaradas().toSet()
        assertEquals("Dependencias del catálogo sin licencia anotada en DependencyLicenseTest", emptyList<String>(), (declaradas - licencia.keys).sorted())
        assertEquals("Licencias anotadas de dependencias que ya no están en el catálogo", emptyList<String>(), (licencia.keys - declaradas).sorted())
    }

    @Test fun loUnicoNoLibreDelApkEsPlayBilling() {
        val noLibres = licencia.filterKeys { it !in soloPrueba }.filterValues { it !in libre }.keys.sorted()
        assertEquals("Si entra otra dependencia no libre es decisión del operador: anótala aquí y en NOTICE", noLibresEnElApk, noLibres)
    }

    @Test fun playBillingEnUnaVersionQuePlayAcepta() {
        // Tabla oficial de obsolescencia (developer.android.com/google/play/billing/deprecation-faq):
        // cada versión mayor deja de aceptarse para apps nuevas y actualizaciones dos años después de
        // la siguiente, con dos meses más de extensión. La 7 venció el 2026-11-01; la 8 vence el 2027-11-01.
        val version = Regex("""(?m)^billing\s*=\s*"(\d+)\.(\d+)\.(\d+)"""").find(catalogo)?.groupValues
            ?: throw AssertionError("No encontré la versión de billing en gradle/libs.versions.toml")
        val mayor = version[1].toInt()
        assertTrue("Play Billing $mayor ya no la acepta Play: hace falta la 8 o más", mayor >= 8)
    }

    @Test fun laLicenciaDePlayBillingQuedaDichaEnNoticeYReadme() {
        for (archivo in listOf("NOTICE", "README.md")) {
            val texto = File(root, archivo).readText()
            assertTrue(
                "$archivo no dice que Play Billing es de Google y no es AGPL",
                "Play Billing" in texto && "Android Software Development Kit License" in texto,
            )
        }
    }
}
