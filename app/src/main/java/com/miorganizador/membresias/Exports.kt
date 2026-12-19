package com.miorganizador.membresias

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate

object Exports {
    private fun esc(s: String): String =
        if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun row(vararg c: String): String = c.joinToString(";") { esc(it) }

    // CSV con ';' y BOM UTF-8: Excel en español lo abre directo con columnas y tildes bien.
    fun sociosCsv(d: AppData): String {
        val hoy = LocalDate.now()
        val sb = StringBuilder("\uFEFF")
        sb.append(
            row(
                "DNI", "Apellido", "Nombre", "Telefono", "Plan", "Monto", "Dia vencimiento",
                "Alta", "Activo", "Estado", "Meses adeudados", "Ultimo pago", "Notas",
            )
        ).append("\r\n")
        d.members.sortedBy { it.apellido.lowercase() }.forEach { m ->
            val i = Logic.info(m, d.payments, hoy)
            sb.append(
                row(
                    m.dni, m.apellido, m.nombre, m.telefono, m.plan, Fmt.plain(m.monto),
                    m.diaVencimiento.toString(), m.fechaAlta, if (m.activo) "Si" else "No",
                    if (m.activo) i.estado.label else "Inactivo",
                    i.adeudados.size.toString(), i.ultimoPago ?: "", m.notas,
                )
            ).append("\r\n")
        }
        return sb.toString()
    }

    fun pagosCsv(d: AppData): String {
        val sb = StringBuilder("\uFEFF")
        sb.append(row("DNI", "Apellido", "Nombre", "Periodo", "Monto", "Fecha de pago", "Metodo")).append("\r\n")
        d.payments.sortedByDescending { it.fechaPago }.forEach { p ->
            val m = d.members.find { it.id == p.memberId } ?: return@forEach
            sb.append(
                row(m.dni, m.apellido, m.nombre, p.periodo, Fmt.plain(p.monto), p.fechaPago, p.metodo)
            ).append("\r\n")
        }
        return sb.toString()
    }

    fun share(ctx: Context, fileName: String, mime: String, content: String) {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, fileName)
        f.writeText(content)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Compartir / guardar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
