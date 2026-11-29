package app.controleremedios.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.LocalTime

/** Afasta o conteúdo das barras do sistema e do teclado (necessário no modo edge-to-edge do Android 15+). */
fun aplicarInsets(raiz: View) {
    ViewCompat.setOnApplyWindowInsetsListener(raiz) { v, insets ->
        val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
        v.setPadding(b.left, b.top, b.right, b.bottom)
        WindowInsetsCompat.CONSUMED
    }
}

fun View.visivel(sim: Boolean) {
    visibility = if (sim) View.VISIBLE else View.GONE
}

val EditText.valor: String get() = text?.toString()?.trim().orEmpty()

fun Context.aviso(mensagem: String) = Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show()

fun Context.erro(mensagem: String) {
    MaterialAlertDialogBuilder(this)
        .setTitle("Atenção")
        .setMessage(mensagem)
        .setPositiveButton("OK", null)
        .show()
}

fun Context.confirmar(mensagem: String, botao: String, aoConfirmar: () -> Unit) {
    MaterialAlertDialogBuilder(this)
        .setMessage(mensagem)
        .setNegativeButton("Cancelar", null)
        .setPositiveButton(botao) { _, _ -> aoConfirmar() }
        .show()
}

fun Context.escolherData(inicial: LocalDate, aoEscolher: (LocalDate) -> Unit) {
    DatePickerDialog(
        this,
        { _, ano, mes, dia -> aoEscolher(LocalDate.of(ano, mes + 1, dia)) },
        inicial.year, inicial.monthValue - 1, inicial.dayOfMonth,
    ).show()
}

fun Context.escolherHora(inicial: LocalTime, aoEscolher: (LocalTime) -> Unit) {
    TimePickerDialog(this, { _, h, m -> aoEscolher(LocalTime.of(h, m)) }, inicial.hour, inicial.minute, true).show()
}

fun plural(n: Int, singular: String, plural: String) = "$n ${if (n == 1) singular else plural}"

/** Quantidade opcional: vazio = null; texto inválido = -1 (para o chamador tratar como erro). */
fun quantidadeDe(texto: String): Int? = if (texto.isEmpty()) null else texto.toIntOrNull() ?: -1
