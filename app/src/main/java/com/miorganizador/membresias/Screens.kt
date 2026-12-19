@file:OptIn(ExperimentalMaterial3Api::class)

package com.miorganizador.membresias

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

// ---------- Utilidades ----------

fun launchSafe(ctx: Context, intent: Intent) {
    try {
        ctx.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(ctx, "No se pudo abrir la aplicación", Toast.LENGTH_SHORT).show()
    }
}

fun waNumber(tel: String): String {
    val d = tel.filter { it.isDigit() }.trimStart('0')
    return if (d.startsWith("54")) d else "549$d"
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(value.ifBlank { "—" }, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.6f))
    }
}

@Composable
fun PayDialog(m: Member, ym: YearMonth, onDismiss: () -> Unit, onConfirm: (Double, String) -> Unit) {
    var monto by remember { mutableStateOf(Fmt.plain(m.monto)) }
    var metodo by remember { mutableStateOf("Efectivo") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar pago") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${m.nombre} ${m.apellido} · ${Fmt.mes(ym)}")
                OutlinedTextField(
                    value = monto,
                    onValueChange = { monto = it },
                    label = { Text("Monto") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Efectivo", "Transferencia", "Tarjeta", "Otro").forEach { opt ->
                        FilterChip(selected = metodo == opt, onClick = { metodo = opt }, label = { Text(opt) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(monto.replace(',', '.').toDoubleOrNull() ?: m.monto, metodo) }) {
                Text("Confirmar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ---------- Detalle ----------

@Composable
fun DetailScreen(m: Member, data: AppData, store: Store, onBack: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val hoy = LocalDate.now()
    val actual = YearMonth.from(hoy)
    val info = Logic.info(m, data.payments, hoy)
    val pagos = data.payments.filter { it.memberId == m.id }.sortedByDescending { it.periodo }
    var payTarget by remember { mutableStateOf<YearMonth?>(null) }
    var delPay by remember { mutableStateOf<Payment?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val aCobrar: List<YearMonth> = when {
        info.adeudados.isNotEmpty() ->
            info.adeudados + (if (!info.pagoActual && actual !in info.adeudados) listOf(actual) else emptyList())
        !info.pagoActual -> listOf(actual)
        else -> emptyList()
    }

    val mensaje = if (info.estado == Estado.VENCIDO) {
        "Hola ${m.nombre}! Te escribimos de ${data.clubName}. Tenés ${info.adeudados.size} " +
            "${if (info.adeudados.size == 1) "cuota pendiente" else "cuotas pendientes"} " +
            "(${info.adeudados.joinToString { Fmt.mes(it) }}), ${Fmt.money(m.monto)} cada una. ¡Gracias!"
    } else {
        "Hola ${m.nombre}! Te recordamos que tu cuota de ${data.clubName} vence el " +
            "${Fmt.fecha(info.proximoVenc)} (${Fmt.money(m.monto)}). ¡Gracias!"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${m.nombre} ${m.apellido}") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Editar") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.activo) EstadoChip(info.estado.label, info.estado.color()) else EstadoChip("Inactivo", Color.Gray)
                    }
                    Text(
                        when {
                            !m.activo -> "Socio inactivo: no cuenta en los totales."
                            info.adeudados.isNotEmpty() ->
                                "Debe: ${info.adeudados.joinToString { Fmt.mes(it) }} (${Fmt.money(m.monto * info.adeudados.size)})"
                            info.pagoActual -> "Pagó ${Fmt.mes(actual)}. Próximo vencimiento: ${Fmt.fecha(info.proximoVenc)}"
                            else -> "Vence el ${Fmt.fecha(info.proximoVenc)}"
                        }
                    )
                }
            }

            if (m.activo) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Cuotas", fontWeight = FontWeight.Bold)
                        if (aCobrar.isEmpty()) {
                            Text("Todo al día ✓", color = Estado.AL_DIA.color())
                            OutlinedButton(onClick = { payTarget = actual.plusMonths(1) }) {
                                Text("Adelantar ${Fmt.mes(actual.plusMonths(1))}")
                            }
                        } else {
                            aCobrar.forEach { ym ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(Fmt.mes(ym), fontWeight = FontWeight.Medium)
                                        Text(
                                            "Vence ${Fmt.fecha(Logic.dueDate(ym, m.diaVencimiento))} · ${Fmt.money(m.monto)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Button(onClick = { payTarget = ym }) { Text("Cobrar") }
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (m.telefono.isNotBlank()) {
                    OutlinedButton(onClick = {
                        launchSafe(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:${m.telefono}")))
                    }) {
                        Icon(Icons.Default.Call, contentDescription = null)
                        Text("  Llamar")
                    }
                    OutlinedButton(onClick = {
                        val url = "https://wa.me/${waNumber(m.telefono)}?text=${Uri.encode(mensaje)}"
                        launchSafe(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }) { Text("WhatsApp") }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Datos", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    InfoRow("DNI", m.dni)
                    InfoRow("Teléfono", m.telefono)
                    InfoRow("Plan", m.plan)
                    InfoRow("Cuota", Fmt.money(m.monto))
                    InfoRow("Vence el día", m.diaVencimiento.toString())
                    InfoRow("Alta", Fmt.fechaCompleta(m.fechaAlta))
                    InfoRow("Último pago", info.ultimoPago?.let { Fmt.fechaCompleta(it) } ?: "")
                    if (m.notas.isNotBlank()) InfoRow("Notas", m.notas)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Historial de pagos", fontWeight = FontWeight.Bold)
                    if (pagos.isEmpty()) {
                        Text("Sin pagos registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    pagos.forEach { p ->
                        val ym = runCatching { YearMonth.parse(p.periodo) }.getOrNull()
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (ym != null) Fmt.mes(ym) else p.periodo, fontWeight = FontWeight.Medium)
                                Text(
                                    "${Fmt.money(p.monto)} · ${p.metodo} · ${Fmt.fechaCompleta(p.fechaPago)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { delPay = p }) {
                                Icon(Icons.Default.Delete, contentDescription = "Borrar pago")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { confirmDelete = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Estado.VENCIDO.color()),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Eliminar socio") }
        }
    }

    payTarget?.let { ym ->
        PayDialog(
            m, ym,
            onDismiss = { payTarget = null },
            onConfirm = { monto, metodo ->
                store.addPayment(m.id, ym, monto, metodo)
                payTarget = null
            },
        )
    }
    delPay?.let { p ->
        AlertDialog(
            onDismissRequest = { delPay = null },
            title = { Text("¿Borrar este pago?") },
            text = { Text("Se va a quitar el pago de ${p.periodo}.") },
            confirmButton = { TextButton(onClick = { store.removePayment(p.id); delPay = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { delPay = null }) { Text("Cancelar") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar a ${m.nombre} ${m.apellido}?") },
            text = { Text("Se borran también todos sus pagos. Si solo dejó de venir, mejor marcalo como inactivo.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; store.deleteMember(m.id); onBack() }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

// ---------- Alta / edición ----------

@Composable
fun EditScreen(existing: Member?, data: AppData, store: Store, onDone: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var dni by rememberSaveable { mutableStateOf(existing?.dni ?: "") }
    var nombre by rememberSaveable { mutableStateOf(existing?.nombre ?: "") }
    var apellido by rememberSaveable { mutableStateOf(existing?.apellido ?: "") }
    var tel by rememberSaveable { mutableStateOf(existing?.telefono ?: "") }
    var plan by rememberSaveable { mutableStateOf(existing?.plan ?: "Mensual") }
    var monto by rememberSaveable { mutableStateOf(existing?.let { Fmt.plain(it.monto) } ?: "") }
    var dia by rememberSaveable { mutableStateOf((existing?.diaVencimiento ?: 10).toString()) }
    var alta by rememberSaveable { mutableStateOf(existing?.fechaAlta ?: LocalDate.now().toString()) }
    var notas by rememberSaveable { mutableStateOf(existing?.notas ?: "") }
    var activo by rememberSaveable { mutableStateOf(existing?.activo ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Nuevo socio" else "Editar socio") },
                navigationIcon = { BackButton(onCancel) },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                dni, { dni = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth(),
                label = { Text("DNI *") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre *") }, singleLine = true)
            OutlinedTextField(apellido, { apellido = it }, Modifier.fillMaxWidth(), label = { Text("Apellido *") }, singleLine = true)
            OutlinedTextField(
                tel, { tel = it }, Modifier.fillMaxWidth(),
                label = { Text("Teléfono / WhatsApp") },
                supportingText = { Text("Con código de área, sin 0 ni 15. Ej: 1123456789") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            OutlinedTextField(plan, { plan = it }, Modifier.fillMaxWidth(), label = { Text("Plan") }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Mensual", "Básico", "Premium", "Familiar", "Estudiante").forEach { p ->
                    AssistChip(onClick = { plan = p }, label = { Text(p) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    monto, { monto = it }, Modifier.weight(1f),
                    label = { Text("Cuota ($)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    dia, { dia = it.filter { c -> c.isDigit() }.take(2) }, Modifier.weight(1f),
                    label = { Text("Vence el día") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            OutlinedButton(
                onClick = {
                    val d = runCatching { LocalDate.parse(alta) }.getOrDefault(LocalDate.now())
                    DatePickerDialog(ctx, { _, y, mo, day -> alta = LocalDate.of(y, mo + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Fecha de alta: ${Fmt.fechaCompleta(alta)}") }
            OutlinedTextField(notas, { notas = it }, Modifier.fillMaxWidth(), label = { Text("Notas") }, minLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Socio activo", Modifier.weight(1f))
                Switch(checked = activo, onCheckedChange = { activo = it })
            }
            error?.let { Text(it, color = Estado.VENCIDO.color()) }
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val d = dia.toIntOrNull()
                    when {
                        dni.isBlank() || nombre.isBlank() || apellido.isBlank() ->
                            error = "DNI, nombre y apellido son obligatorios."
                        data.members.any { it.dni == dni.trim() && it.id != existing?.id } ->
                            error = "Ya existe un socio con ese DNI."
                        d == null || d !in 1..31 ->
                            error = "El día de vencimiento tiene que estar entre 1 y 31."
                        else -> {
                            store.upsertMember(
                                Member(
                                    id = existing?.id ?: store.newId(),
                                    dni = dni.trim(),
                                    nombre = nombre.trim(),
                                    apellido = apellido.trim(),
                                    telefono = tel.trim(),
                                    plan = plan.trim().ifEmpty { "Mensual" },
                                    monto = monto.replace(',', '.').toDoubleOrNull() ?: 0.0,
                                    diaVencimiento = d,
                                    fechaAlta = alta,
                                    notas = notas.trim(),
                                    activo = activo,
                                )
                            )
                            onDone()
                        }
                    }
                },
            ) { Text("Guardar") }
        }
    }
}

// ---------- Ajustes ----------

@Composable
fun SettingsScreen(data: AppData, store: Store, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var nombre by remember { mutableStateOf(data.clubName) }
    var confirmImport by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = runCatching {
                ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            }.map { store.importJson(it) }.getOrDefault(false)
            Toast.makeText(ctx, if (ok) "Backup restaurado" else "El archivo no es un backup válido", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Ajustes") }, navigationIcon = { BackButton(onBack) }) },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Nombre del negocio", fontWeight = FontWeight.Bold)
            OutlinedTextField(nombre, { nombre = it }, Modifier.fillMaxWidth(), singleLine = true)
            Button(onClick = {
                store.setClubName(nombre.trim().ifEmpty { "Mi Club" })
                Toast.makeText(ctx, "Guardado", Toast.LENGTH_SHORT).show()
            }) { Text("Guardar nombre") }

            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("Exportar a Excel", fontWeight = FontWeight.Bold)
            Text(
                "Genera un archivo .csv que abre Excel o Google Sheets. Lo podés mandar por WhatsApp, mail o guardarlo.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { Exports.share(ctx, "socios.csv", "text/csv", Exports.sociosCsv(data)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Exportar lista de socios") }
            OutlinedButton(
                onClick = { Exports.share(ctx, "pagos.csv", "text/csv", Exports.pagosCsv(data)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Exportar historial de pagos") }

            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("Backup", fontWeight = FontWeight.Bold)
            Text(
                "Los datos viven solo en este teléfono. Hacé un backup seguido y guardalo en Drive o mandátelo por mail.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { Exports.share(ctx, "backup-membresias.json", "application/json", store.backupJson()) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Crear backup") }
            OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Restaurar backup")
            }

            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("Logo", fontWeight = FontWeight.Bold)
            Text(
                "El logo de ejemplo está en res/drawable/logo_app.xml (dentro de la app) y " +
                    "res/drawable/ic_launcher_foreground.xml (ícono del teléfono). Reemplazá esos archivos para cambiarlo.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Versión 1.0.0", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("¿Restaurar backup?") },
            text = { Text("Esto reemplaza todos los datos actuales por los del archivo.") },
            confirmButton = {
                TextButton(onClick = { confirmImport = false; importer.launch(arrayOf("*/*")) }) { Text("Elegir archivo") }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Cancelar") } },
        )
    }
}
