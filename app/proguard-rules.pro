# Room: o banco é criado por reflexão a partir da classe gerada *_Impl
-keep class * extends androidx.room.RoomDatabase { <init>(); }
# WorkManager instancia os workers por reflexão
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# Play Billing referencia com.google.android.datatransport.cct.CCTDestination, pero
# app/build.gradle.kts excluye transport-backend-cct a propósito: es el artefacto que sube
# a Google el registro de uso de la librería (MEDIDO 2026-12-04). La clase falta solo al
# compilar; en ejecución el logger de billing atrapa el fallo y sigue. Sin esta regla el
# AAB de release no compilaba (MEDIDO 2026-12-05: minifyReleaseWithR8 FAILED).
-dontwarn com.google.android.datatransport.cct.**
