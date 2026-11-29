package app.controleremedios.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

data class MedicamentoBackup(val id: Long, val nome: String?, val dosagemMiligramas: BigDecimal)

/** horario nulo = sem horário definido (a partir da versão 2 do arquivo). */
data class HorarioBackup(val id: Long, val idMedicamento: Long, val horario: LocalTime?, val quantidade: Int?)

data class IngestaoBackup(val id: Long, val idHorarioMedicamento: Long, val data: LocalDateTime)

/** Erro de leitura/validação do arquivo, com mensagem para o usuário. */
class BackupInvalido(mensagem: String) : Exception(mensagem)

/**
 * Conteúdo completo da base, com os Ids originais. O JSON é o mesmo da versão web
 * (src/ControleRemedios/Data/Backup.cs), então um backup de uma importa na outra.
 */
data class Backup(
    val versao: Int,
    val exportadoEm: LocalDateTime,
    val medicamentos: List<MedicamentoBackup>,
    val horarios: List<HorarioBackup>,
    val ingestoes: List<IngestaoBackup>,
) {
    companion object {
        // 2: horário pode ser nulo (sem horário definido). Arquivos da versão 1 continuam sendo aceitos.
        const val VERSAO_ATUAL = 2

        private val dataHoraJson = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

        // TimeSpan do .NET: [d.]hh:mm[:ss[.fffffff]]
        private val TIMESPAN = Regex("""^(?:(\d+)\.)?(\d{1,2}):(\d{2})(?::(\d{2})(?:\.(\d+))?)?$""")

        // DateTime do .NET: data e hora ISO, com fração e fuso opcionais (o fuso é ignorado: hora local)
        private val DATETIME = Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?)(?:Z|[+-]\d{2}:\d{2})?$""")

        /** Lê e valida o arquivo. Lança [BackupInvalido] com mensagem para o usuário. */
        fun ler(texto: String): Backup {
            val b = try {
                desserializar(texto.removePrefix("\uFEFF"))
            } catch (e: JSONException) {
                throw BackupInvalido("Arquivo inválido: não é um backup JSON reconhecido (${e.message}).")
            }
            if (b.versao !in 1..VERSAO_ATUAL)
                throw BackupInvalido("Versão do backup não suportada (${b.versao}).")
            b.validar()
            return b
        }

        private fun desserializar(texto: String): Backup {
            val raiz = JSONObject(texto)
            val med = raiz.lista("medicamentos")
            val hor = raiz.lista("horarios")
            val ing = raiz.lista("ingestoes")
            if (med == null || hor == null || ing == null)
                throw BackupInvalido("Arquivo inválido: faltam as listas de medicamentos, horários ou ingestões.")
            return Backup(
                versao = raiz.inteiro("versao").toInt(),
                exportadoEm = raiz.campo("exportadoEm")?.let { dataHora(it, "exportadoEm") } ?: LocalDateTime.MIN,
                medicamentos = med.objetos().map {
                    MedicamentoBackup(
                        it.inteiro("id"),
                        it.campo("nome")?.let { n -> n as? String ?: throw JSONException("nome deve ser texto") },
                        it.decimal("dosagemMiligramas"),
                    )
                },
                horarios = hor.objetos().map {
                    HorarioBackup(
                        it.inteiro("id"),
                        it.inteiro("idMedicamento"),
                        it.campo("horario")?.let { h -> timeSpan(h, it.inteiro("id")) },
                        it.campo("quantidade")?.let { _ -> it.inteiro("quantidade").toInt() },
                    )
                },
                ingestoes = ing.objetos().map {
                    IngestaoBackup(
                        it.inteiro("id"),
                        it.inteiro("idHorarioMedicamento"),
                        dataHora(it.campo("data") ?: throw JSONException("ingestão ${it.inteiro("id")} sem data"), "data"),
                    )
                },
            )
        }

        // Nomes de propriedade sem diferenciar maiúsculas, como o JsonSerializerDefaults.Web
        private fun JSONObject.campo(nome: String): Any? {
            val chave = keys().asSequence().firstOrNull { it.equals(nome, ignoreCase = true) } ?: return null
            return get(chave).takeUnless { it == JSONObject.NULL }
        }

        private fun JSONObject.lista(nome: String): JSONArray? = campo(nome) as? JSONArray

        private fun JSONArray.objetos(): List<JSONObject> =
            (0 until length()).map { getJSONObject(it) }

        /** Número inteiro (aceita também número em texto, como o NumberHandling do modo Web). Ausente = 0. */
        private fun JSONObject.inteiro(nome: String): Long {
            val v = campo(nome) ?: return 0
            val d = numero(v, nome)
            try {
                return d.longValueExact()
            } catch (e: ArithmeticException) {
                throw JSONException("$nome deve ser um número inteiro ($v)")
            }
        }

        private fun JSONObject.decimal(nome: String): BigDecimal =
            campo(nome)?.let { numero(it, nome) } ?: BigDecimal.ZERO

        private fun numero(v: Any, nome: String): BigDecimal = when (v) {
            is Number, is String -> v.toString().trim().toBigDecimalOrNull()
            else -> null
        } ?: throw JSONException("$nome deve ser um número ($v)")

        private fun timeSpan(v: Any, idHorario: Long): LocalTime {
            val m = (v as? String)?.let { TIMESPAN.matchEntire(it.trim()) }
                ?: throw JSONException("horário $idHorario em formato desconhecido ($v)")
            val (dias, h, min, s) = m.destructured
            val hh = h.toInt()
            val mm = min.toInt()
            val ss = s.ifEmpty { "0" }.toInt()
            if ((dias.isNotEmpty() && dias.toInt() > 0) || hh > 23 || mm > 59 || ss > 59)
                throw BackupInvalido("Horário $idHorario: horário inválido ($v).")
            return LocalTime.of(hh, mm, ss)
        }

        private fun dataHora(v: Any, nome: String): LocalDateTime {
            val m = (v as? String)?.let { DATETIME.matchEntire(it.trim()) }
                ?: throw JSONException("$nome em formato desconhecido ($v)")
            return try {
                LocalDateTime.parse(m.groupValues[1], DateTimeFormatter.ISO_LOCAL_DATE_TIME).truncatedTo(ChronoUnit.SECONDS)
            } catch (e: DateTimeParseException) {
                throw JSONException("$nome inválida ($v)")
            }
        }
    }

    fun serializar(): String {
        val raiz = JSONObject()
        raiz.put("versao", versao)
        raiz.put("exportadoEm", exportadoEm.format(dataHoraJson))
        raiz.put("medicamentos", JSONArray().apply {
            medicamentos.forEach {
                put(JSONObject().put("id", it.id).put("nome", it.nome).put("dosagemMiligramas", numeroJson(it.dosagemMiligramas)))
            }
        })
        raiz.put("horarios", JSONArray().apply {
            horarios.forEach {
                put(
                    JSONObject().put("id", it.id).put("idMedicamento", it.idMedicamento)
                        .put("horario", it.horario?.let { h -> Formatos.horaParaBanco(h) } ?: JSONObject.NULL)
                        .put("quantidade", it.quantidade ?: JSONObject.NULL)
                )
            }
        })
        raiz.put("ingestoes", JSONArray().apply {
            ingestoes.forEach {
                put(
                    JSONObject().put("id", it.id).put("idHorarioMedicamento", it.idHorarioMedicamento)
                        .put("data", it.data.format(dataHoraJson))
                )
            }
        })
        return raiz.toString(2)
    }

    /** 50.00 -> 50, 0.50 -> 0.5 (sem notação científica). */
    private fun numeroJson(v: BigDecimal): BigDecimal {
        val s = v.stripTrailingZeros()
        return if (s.scale() < 0) s.setScale(0) else s
    }

    private fun validar() {
        fun semDuplicados(ids: List<Long>, tabela: String) {
            val dup = ids.groupingBy { it }.eachCount().entries.firstOrNull { it.value > 1 }
            if (dup != null) throw BackupInvalido("$tabela: Id ${dup.key} repetido.")
        }

        semDuplicados(medicamentos.map { it.id }, "Medicamentos")
        semDuplicados(horarios.map { it.id }, "Horários")
        semDuplicados(ingestoes.map { it.id }, "Ingestões")

        for (m in medicamentos) {
            if (m.id <= 0) throw BackupInvalido("Medicamentos: Id inválido (${m.id}).")
            if (m.nome.isNullOrBlank() || m.nome.length > 200)
                throw BackupInvalido("Medicamento ${m.id}: nome vazio ou com mais de 200 caracteres.")
            if (m.dosagemMiligramas <= BigDecimal.ZERO || m.dosagemMiligramas >= BigDecimal(1_000_000))
                throw BackupInvalido("Medicamento ${m.id}: dosagem inválida (${m.dosagemMiligramas.toPlainString()}).")
        }

        val idsMed = medicamentos.map { it.id }.toHashSet()
        for (h in horarios) {
            if (h.id <= 0) throw BackupInvalido("Horários: Id inválido (${h.id}).")
            if (h.idMedicamento !in idsMed)
                throw BackupInvalido("Horário ${h.id}: medicamento ${h.idMedicamento} não existe no arquivo.")
            if (h.quantidade != null && h.quantidade <= 0)
                throw BackupInvalido("Horário ${h.id}: quantidade inválida (${h.quantidade}).")
        }

        val idsHor = horarios.map { it.id }.toHashSet()
        for (i in ingestoes) {
            if (i.id <= 0) throw BackupInvalido("Ingestões: Id inválido (${i.id}).")
            if (i.idHorarioMedicamento !in idsHor)
                throw BackupInvalido("Ingestão ${i.id}: horário ${i.idHorarioMedicamento} não existe no arquivo.")
        }
    }
}
