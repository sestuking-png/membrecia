# Membresías

App Android para administrar socios y cuotas: DNI, nombre, apellido, teléfono, plan, monto,
día de vencimiento, estado (al día / pendiente / vencido), historial de pagos, recordatorios por
WhatsApp, exportación a Excel (CSV) y backup. Todo se guarda en el teléfono.

## Compilar sin Android Studio
1. Subí esta carpeta a un repositorio de GitHub (rama `main`).
2. En la pestaña **Actions** corre solo "Build APK". Al terminar, bajá el APK desde *Artifacts*.
3. Para publicar una versión: creá un tag `v1.0.0` y el APK queda en **Releases**.

## Cambiar el logo
- Dentro de la app: `app/src/main/res/drawable/logo_app.xml`
- Ícono del teléfono: `app/src/main/res/drawable/ic_launcher_foreground.xml`
  (fondo en `res/values/colors.xml`)
