package app.controleremedios.data

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.LocalTime

/** horario nulo = sem horário definido (tomado quando necessário). */
data class HorarioItem(
    val idHorario: Long,
    val idMedicamento: Long,
    val nome: String,
    val dosagemMiligramas: BigDecimal,
    val horario: LocalTime?,
    val quantidade: Int?,
)

data class MedicamentoItem(val id: Long, val nome: String, val dosagemMiligramas: BigDecimal, val qtdHorarios: Int)

data class HorarioCadastro(val id: Long, val horario: LocalTime?, val quantidade: Int?, val qtdIngestoes: Int)

data class IngestaoItem(
    val id: Long,
    val nome: String,
    val dosagemMiligramas: BigDecimal,
    val horario: LocalTime?,
    val quantidade: Int?,
    val data: LocalDateTime,
)

/** "Losartana 50 mg (x2)" */
fun descricaoMedicamento(nome: String, dosagem: BigDecimal, quantidade: Int?): String =
    "$nome ${Dosagem.formatar(dosagem)} mg" + (quantidade?.let { " (x$it)" } ?: "")
