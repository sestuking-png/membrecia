@file:OptIn(ExperimentalMaterial3Api::class)

package com.miorganizador.membresias

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

class MainVM(app: Application) : AndroidViewModel(app) {
    val store = Store(File(app.filesDir, "data.json"))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { Root() } }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF5EEAD4), onPrimary = Color(0xFF00201C))
    } else {
        lightColorScheme(primary = Color(0xFF0F766E), onPrimary = Color.White)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

fun Estado.color(): Color = when (this) {
    Estado.AL_DIA -> Color(0xFF2E9D57)
    Estado.PENDIENTE -> Color(0xFFE0A100)
    Estado.VENCIDO -> Color(0xFFD64545)
}

@Composable
fun Root(vm: MainVM = viewModel()) {
    val store = vm.store
    val data by store.state.collectAsState()
    var route by rememberSaveable { mutableStateOf("home") }

    BackHandler(enabled = route != "home") {
        route = if (route.startsWith("edit:") && route != "edit:new") {
            "detail:" + route.removePrefix("edit:")
        } else {
            "home"
        }
    }

    when {
        route == "settings" -> SettingsScreen(data, store) { route = "home" }
        route == "stats" -> StatsScreen(data) { route = it }
        route == "edit:new" -> EditScreen(null, data, store, onDone = { route = "home" }, onCancel = { route = "home" })
        route.startsWith("edit:") || route.startsWith("detail:") -> {
            val id = route.substringAfter(":")
            val m = data.members.find { it.id == id }
            if (m == null) {
                LaunchedEffect(route) { route = "home" }
            } else if (route.startsWith("edit:")) {
                EditScreen(m, data, store, onDone = { route = "detail:$id" }, onCancel = { route = "detail:$id" })
            } else {
                DetailScreen(m, data, store, onBack = { route = "home" }, onEdit = { route = "edit:$id" })
            }
        }
        else -> HomeScreen(
            data, store,
            onOpen = { route = "detail:$it" },
            onAdd = { route = "edit:new" },
            onSettings = { route = "settings" },
            onNav = { route = it },
        )
    }
}

@Composable
fun EstadoChip(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun StatCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun MemberCard(
    m: Member,
    i: Logic.Info,
    onClick: () -> Unit,
    onPay: () -> Unit,
    onUndo: () -> Unit,
) {
    val sub = when {
        !m.activo -> "Socio inactivo"
        i.estado == Estado.VENCIDO ->
            "Debe ${i.adeudados.size} ${if (i.adeudados.size == 1) "cuota" else "cuotas"} · ${Fmt.money(m.monto * i.adeudados.size)}"
        i.estado == Estado.PENDIENTE -> "Vence el ${Fmt.fecha(i.proximoVenc)} · ${Fmt.money(m.monto)}"
        else -> "Próx. venc. ${Fmt.fecha(i.proximoVenc)} · ${Fmt.money(m.monto)}"
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${m.apellido}, ${m.nombre}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "DNI ${m.dni} · ${m.plan}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (!m.activo) {
                    EstadoChip("Inactivo", Color.Gray)
                } else {
                    EstadoChip(i.estado.label, i.estado.color())
                    Spacer(Modifier.height(8.dp))
                    if (i.pagoActual) {
                        OutlinedButton(onClick = onUndo, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text("Deshacer")
                        }
                    } else {
                        Button(onClick = onPay, contentPadding = PaddingValues(horizontal = 16.dp)) {
                            Text("Cobrar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    data: AppData,
    store: Store,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onNav: (String) -> Unit,
) {
    val hoy = remember { LocalDate.now() }
    val actual = YearMonth.from(hoy)
    var query by rememberSaveable { mutableStateOf("") }
    var filtro by rememberSaveable { mutableStateOf(0) }
    var payTarget by remember { mutableStateOf<Pair<Member, YearMonth>?>(null) }

    val rows = remember(data) { data.members.map { it to Logic.info(it, data.payments, hoy) } }
    val activos = rows.filter { it.first.activo }
    val cobrado = data.payments
        .filter { p -> p.periodo == actual.toString() && data.members.any { it.id == p.memberId && it.activo } }
        .sumOf { it.monto }
    val porCobrar = activos.filter { !it.second.pagoActual }.sumOf { it.first.monto }
    val vencidos = activos.count { it.second.estado == Estado.VENCIDO }

    val q = query.trim().lowercase()
    val lista = rows.filter { (m, i) ->
        val okF = when (filtro) {
            1 -> m.activo && i.estado == Estado.AL_DIA
            2 -> m.activo && i.estado == Estado.PENDIENTE
            3 -> m.activo && i.estado == Estado.VENCIDO
            4 -> !m.activo
            else -> true
        }
        val okQ = q.isEmpty() || m.dni.contains(q) ||
            m.nombre.lowercase().contains(q) || m.apellido.lowercase().contains(q)
        okF && okQ
    }.sortedWith(
        compareBy<Pair<Member, Logic.Info>>(
            { !it.first.activo },
            {
                when (it.second.estado) {
                    Estado.VENCIDO -> 0
                    Estado.PENDIENTE -> 1
                    Estado.AL_DIA -> 2
                }
            },
            { it.first.apellido.lowercase() },
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // LOGO: para cambiarlo reemplazá res/drawable/logo_app.xml
                        Image(
                            painter = painterResource(R.drawable.logo_app),
                            contentDescription = "Logo",
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(data.clubName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                Fmt.mes(actual),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Ajustes") }
                },
            )
        },
        bottomBar = { BottomNav("home", onNav) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nuevo socio") },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Cobrado este mes", Fmt.money(cobrado), Estado.AL_DIA.color(), Modifier.weight(1f))
                        StatCard("Por cobrar", Fmt.money(porCobrar), Estado.PENDIENTE.color(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Socios activos", activos.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        StatCard("Con deuda", vencidos.toString(), Estado.VENCIDO.color(), Modifier.weight(1f))
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar por DNI, nombre o apellido") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                )
            }
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Todos", "Al día", "Pendientes", "Vencidos", "Inactivos").forEachIndexed { idx, label ->
                        FilterChip(selected = filtro == idx, onClick = { filtro = idx }, label = { Text(label) })
                    }
                }
            }
            if (lista.isEmpty()) {
                item {
                    Text(
                        if (data.members.isEmpty()) "Todavía no cargaste socios. Tocá \"Nuevo socio\" para empezar."
                        else "No hay socios para este filtro.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(lista, key = { it.first.id }) { (m, i) ->
                MemberCard(
                    m, i,
                    onClick = { onOpen(m.id) },
                    onPay = { payTarget = m to (i.adeudados.firstOrNull() ?: actual) },
                    onUndo = { store.removePaymentFor(m.id, actual) },
                )
            }
        }
    }

    payTarget?.let { (m, ym) ->
        PayDialog(
            m, ym,
            onDismiss = { payTarget = null },
            onConfirm = { monto, metodo ->
                store.addPayment(m.id, ym, monto, metodo)
                payTarget = null
            },
        )
    }
}
