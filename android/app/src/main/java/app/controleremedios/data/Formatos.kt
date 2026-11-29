package app.controleremedios.data

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatos {
    val ptBr: Locale = Locale.forLanguageTag("pt-BR")

    // Exibição
    val hora: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    val data: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val dataHora: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    // Gravação no SQLite: texto de tamanho fixo, que ordena e compara corretamente como string
    private val horaBanco = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val dataHoraBanco = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    const val SEM_HORARIO = "Sem horário"

    /** "08:00", ou "Sem horário" quando o medicamento não tem horário definido. */
    fun horaOuSem(h: LocalTime?): String = h?.format(hora) ?: SEM_HORARIO

    fun horaParaBanco(h: LocalTime): String = h.format(horaBanco)
    fun horaDoBanco(s: String): LocalTime = LocalTime.parse(s, horaBanco)
    fun dataHoraParaBanco(d: LocalDateTime): String = d.format(dataHoraBanco)
    fun dataHoraDoBanco(s: String): LocalDateTime = LocalDateTime.parse(s, dataHoraBanco)
}
