package com.miorganizador.membresias

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

data class Member(
    val id: String,
    val dni: String,
    val nombre: String,
    val apellido: String,
    val telefono: String = "",
    val plan: String = "Mensual",
    val monto: Double = 0.0,
    val diaVencimiento: Int = 10,
    val fechaAlta: String, // yyyy-MM-dd
    val notas: String = "",
    val activo: Boolean = true,
)

data class Payment(
    val id: String,
    val memberId: String,
    val periodo: String, // yyyy-MM
    val monto: Double,
    val fechaPago: String, // yyyy-MM-dd
    val metodo: String = "Efectivo",
)

data class AppData(
    val clubName: String = "Mi Club",
    val members: List<Member> = emptyList(),
    val payments: List<Payment> = emptyList(),
)

enum class Estado(val label: String) {
    AL_DIA("Al día"),
    PENDIENTE("Pendiente"),
    VENCIDO("Vencido"),
}

// ---------- Lógica de cuotas ----------

object Logic {
    data class Info(
        val estado: Estado,
        val adeudados: List<YearMonth>,
        val pagoActual: Boolean,
        val proximoVenc: LocalDate,
        val ultimoPago: String?,
    )

    fun dueDate(ym: YearMonth, dia: Int): LocalDate =
        ym.atDay(minOf(dia.coerceAtLeast(1), ym.lengthOfMonth()))

    fun info(m: Member, pagos: List<Payment>, hoy: LocalDate = LocalDate.now()): Info {
        val mios = pagos.filter { it.memberId == m.id }
        val pagados = mios.map { it.periodo }.toSet()
        val actual = YearMonth.from(hoy)
        val alta = runCatching { LocalDate.parse(m.fechaAlta) }.getOrDefault(hoy)

        var ym = YearMonth.from(alta)
        // si se anotó después del vencimiento de ese mes, empieza a deber desde el mes siguiente
        if (alta.isAfter(dueDate(ym, m.diaVencimiento))) ym = ym.plusMonths(1)
        val limite = actual.minusMonths(23)
        if (ym.isBefore(limite)) ym = limite

        val adeudados = mutableListOf<YearMonth>()
        while (!ym.isAfter(actual)) {
            if (ym.toString() !in pagados && hoy.isAfter(dueDate(ym, m.diaVencimiento))) adeudados.add(ym)
            ym = ym.plusMonths(1)
        }

        val pagoActual = actual.toString() in pagados
        val estado = when {
            adeudados.isNotEmpty() -> Estado.VENCIDO
            pagoActual -> Estado.AL_DIA
            else -> Estado.PENDIENTE
        }
        var prox = dueDate(if (pagoActual) actual.plusMonths(1) else actual, m.diaVencimiento)
        if (!pagoActual && alta.isAfter(dueDate(actual, m.diaVencimiento))) {
            prox = dueDate(actual.plusMonths(1), m.diaVencimiento)
        }
        return Info(estado, adeudados, pagoActual, prox, mios.maxOfOrNull { it.fechaPago })
    }
}

// ---------- Formatos ----------

object Fmt {
    private val loc = Locale("es", "AR")
    fun money(d: Double): String = NumberFormat.getCurrencyInstance(loc).format(d)
    fun plain(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
    fun fecha(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd/MM"))
    fun fechaCompleta(s: String): String =
        runCatching { LocalDate.parse(s).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(s)
    fun mes(ym: YearMonth): String =
        ym.month.getDisplayName(TextStyle.FULL, loc).replaceFirstChar { it.uppercase() } + " " + ym.year
}

// ---------- JSON ----------

fun AppData.toJson(): JSONObject = JSONObject().apply {
    put("version", 1)
    put("clubName", clubName)
    put("members", JSONArray().also { arr ->
        members.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("dni", m.dni)
                put("nombre", m.nombre)
                put("apellido", m.apellido)
                put("telefono", m.telefono)
                put("plan", m.plan)
                put("monto", m.monto)
                put("diaVencimiento", m.diaVencimiento)
                put("fechaAlta", m.fechaAlta)
                put("notas", m.notas)
                put("activo", m.activo)
            })
        }
    })
    put("payments", JSONArray().also { arr ->
        payments.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("memberId", p.memberId)
                put("periodo", p.periodo)
                put("monto", p.monto)
                put("fechaPago", p.fechaPago)
                put("metodo", p.metodo)
            })
        }
    })
}

fun parseAppData(text: String): AppData {
    val o = JSONObject(text)
    val ms = o.optJSONArray("members") ?: JSONArray()
    val ps = o.optJSONArray("payments") ?: JSONArray()
    val members = (0 until ms.length()).map { i ->
        val j = ms.getJSONObject(i)
        Member(
            id = j.getString("id"),
            dni = j.optString("dni"),
            nombre = j.optString("nombre"),
            apellido = j.optString("apellido"),
            telefono = j.optString("telefono"),
            plan = j.optString("plan", "Mensual"),
            monto = j.optDouble("monto", 0.0),
            diaVencimiento = j.optInt("diaVencimiento", 10),
            fechaAlta = j.optString("fechaAlta", LocalDate.now().toString()),
            notas = j.optString("notas"),
            activo = j.optBoolean("activo", true),
        )
    }
    val payments = (0 until ps.length()).map { i ->
        val j = ps.getJSONObject(i)
        Payment(
            id = j.getString("id"),
            memberId = j.getString("memberId"),
            periodo = j.getString("periodo"),
            monto = j.optDouble("monto", 0.0),
            fechaPago = j.optString("fechaPago"),
            metodo = j.optString("metodo", "Efectivo"),
        )
    }
    return AppData(o.optString("clubName", "Mi Club"), members, payments)
}

// ---------- Almacenamiento local (archivo JSON) ----------

class Store(private val file: File) {
    private val _state = MutableStateFlow(readFile())
    val state: StateFlow<AppData> = _state.asStateFlow()

    private fun readFile(): AppData {
        if (!file.exists()) return AppData()
        return try {
            parseAppData(file.readText())
        } catch (e: Exception) {
            // no pisar un archivo dañado: se guarda una copia
            runCatching { file.renameTo(File(file.parentFile, file.name + ".corrupto")) }
            AppData()
        }
    }

    private fun persist(d: AppData) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(d.toJson().toString())
        if (!tmp.renameTo(file)) {
            file.writeText(d.toJson().toString())
            tmp.delete()
        }
    }

    private fun update(f: (AppData) -> AppData) {
        val n = f(_state.value)
        _state.value = n
        persist(n)
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun upsertMember(m: Member) = update { d ->
        val existe = d.members.any { it.id == m.id }
        d.copy(members = if (existe) d.members.map { if (it.id == m.id) m else it } else d.members + m)
    }

    fun deleteMember(id: String) = update { d ->
        d.copy(
            members = d.members.filter { it.id != id },
            payments = d.payments.filter { it.memberId != id },
        )
    }

    fun addPayment(memberId: String, ym: YearMonth, monto: Double, metodo: String) = update { d ->
        d.copy(
            payments = d.payments.filterNot { it.memberId == memberId && it.periodo == ym.toString() } +
                Payment(newId(), memberId, ym.toString(), monto, LocalDate.now().toString(), metodo)
        )
    }

    fun removePayment(id: String) = update { d -> d.copy(payments = d.payments.filter { it.id != id }) }

    fun removePaymentFor(memberId: String, ym: YearMonth) = update { d ->
        d.copy(payments = d.payments.filterNot { it.memberId == memberId && it.periodo == ym.toString() })
    }

    fun setClubName(n: String) = update { d -> d.copy(clubName = n) }

    fun backupJson(): String = _state.value.toJson().toString(2)

    fun importJson(text: String): Boolean = try {
        val d = parseAppData(text)
        _state.value = d
        persist(d)
        true
    } catch (e: Exception) {
        false
    }
}
