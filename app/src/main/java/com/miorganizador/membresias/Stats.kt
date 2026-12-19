@file:OptIn(ExperimentalMaterial3Api::class)

package com.miorganizador.membresias

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun BottomNav(route: String, onGo: (String) -> Unit) {
    NavigationBar {
        NavigationBarItem(
            selected = route == "home",
            onClick = { onGo("home") },
            icon = { Text("👥", fontSize = 20.sp) },
            label = { Text("Socios") },
        )
        NavigationBarItem(
            selected = route == "stats",
            onClick = { onGo("stats") },
            icon = { Text("📊", fontSize = 20.sp) },
            label = { Text("Ingresos") },
        )
    }
}

private fun corto(d: Double): String {
    val loc = Locale("es", "AR")
    return when {
        d >= 1_000_000 -> String.format(loc, "%.1fM", d / 1_000_000)
        d >= 10_000 -> String.format(loc, "%.0fk", d / 1_000)
        d >= 1_000 -> String.format(loc, "%.1fk", d / 1_000)
        else -> String.format(loc, "%.0f", d)
    }
}

@Composable
fun StatsScreen(data: AppData, onNav: (String) -> Unit) {
    val hoy = remember { LocalDate.now() }
    val actual = YearMonth.from(hoy)
    var n by rememberSaveable { mutableStateOf(6) }

    val meses = (n - 1 downTo 0).map { actual.minusMonths(it.toLong()) }
    // Ingresos por fecha en que se cobró (lo que realmente entró)
    val totales = meses.map { ym ->
        data.payments.filter { it.fechaPago.startsWith(ym.toString()) }.sumOf { it.monto }
    }
    val porCobrar = data.members
        .filter { it.activo }
        .filter { !Logic.info(it, data.payments, hoy).pagoActual }
        .sumOf { it.monto }

    val esteMes = totales.last()
    val anterior = if (totales.size >= 2) totales[totales.size - 2] else 0.0
    val totalPeriodo = totales.sum()
    val promedio = totalPeriodo / n
    val mejorIdx = totales.indices.maxByOrNull { totales[it] } ?: 0
    val maxV = maxOf(esteMes + porCobrar, totales.maxOrNull() ?: 0.0, 1.0)

    val inicio = meses.first().atDay(1).toString()
    val enPeriodo = data.payments.filter { it.fechaPago >= inicio }
    val porMetodo = enPeriodo.groupBy { it.metodo }
        .map { it.key to it.value.sumOf { p -> p.monto } }
        .sortedByDescending { it.second }

    val verde = Estado.AL_DIA.color()
    val rojo = Estado.VENCIDO.color()
    val primary = MaterialTheme.colorScheme.primary
    val barArea = 150.dp

    Scaffold(
        topBar = { TopAppBar(title = { Text("Ingresos", fontWeight = FontWeight.Bold) }) },
        bottomBar = { BottomNav("stats", onNav) },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 6, 12).forEach { k ->
                    FilterChip(selected = n == k, onClick = { n = k }, label = { Text("Últimos $k meses") })
                }
            }

            // Resumen
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Cobrado en ${Fmt.mes(actual).substringBefore(' ')}", Fmt.money(esteMes), verde, Modifier.weight(1f))
                StatCard("Promedio mensual", Fmt.money(promedio), primary, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Total del período", Fmt.money(totalPeriodo), primary, Modifier.weight(1f))
                StatCard("Mejor mes", if (totales[mejorIdx] > 0) "${Fmt.mes(meses[mejorIdx]).substringBefore(' ')} · ${Fmt.money(totales[mejorIdx])}" else "—", verde, Modifier.weight(1f))
            }

            // Comparación con el mes anterior
            val comp = if (anterior > 0) {
                val pct = (esteMes - anterior) / anterior * 100
                val sube = pct >= 0
                Pair(
                    (if (sube) "▲ " else "▼ ") + String.format(Locale("es", "AR"), "%.0f%%", kotlin.math.abs(pct)) + " vs mes anterior (${Fmt.money(anterior)})",
                    if (sube) verde else rojo,
                )
            } else {
                Pair("Sin cobros el mes anterior para comparar", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(comp.first, color = comp.second, fontWeight = FontWeight.Medium)

            // Gráfico de barras
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Lo que cobraste por mes", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().height(200.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        meses.forEachIndexed { idx, ym ->
                            val v = totales[idx]
                            val esActual = idx == meses.lastIndex
                            val extra = if (esActual) porCobrar else 0.0
                            val hCobrado = (barArea * (v / maxV).toFloat()).coerceAtLeast(if (v > 0) 3.dp else 0.dp)
                            val hExtra = barArea * (extra / maxV).toFloat()
                            val mesCorto = ym.month.getDisplayName(TextStyle.SHORT, Locale("es", "AR")).trimEnd('.').take(3)
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text(corto(v), fontSize = 9.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(2.dp))
                                if (extra > 0) {
                                    Box(
                                        Modifier.fillMaxWidth().height(hExtra)
                                            .background(Estado.PENDIENTE.color().copy(alpha = 0.35f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    )
                                }
                                Box(
                                    Modifier.fillMaxWidth().height(hCobrado)
                                        .background(
                                            if (esActual) primary else primary.copy(alpha = 0.5f),
                                            if (extra > 0) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                        )
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(mesCorto, fontSize = 10.sp, fontWeight = if (esActual) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(primary, RoundedCornerShape(2.dp)))
                        Text("  Cobrado", fontSize = 12.sp)
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.size(10.dp).background(Estado.PENDIENTE.color().copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
                        Text("  Por cobrar este mes (${Fmt.money(porCobrar)})", fontSize = 12.sp)
                    }
                }
            }

            // Por método de pago
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cómo te pagan", fontWeight = FontWeight.Bold)
                    val totalM = porMetodo.sumOf { it.second }
                    if (porMetodo.isEmpty()) {
                        Text("Todavía no hay cobros registrados en este período.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    porMetodo.forEach { (metodo, monto) ->
                        val frac = if (totalM > 0) (monto / totalM).toFloat() else 0f
                        Column {
                            Row(Modifier.fillMaxWidth()) {
                                Text(metodo, Modifier.weight(1f))
                                Text("${Fmt.money(monto)} · ${(frac * 100).toInt()}%", fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            Text(
                "Los ingresos se cuentan por la fecha en que registraste el cobro.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
