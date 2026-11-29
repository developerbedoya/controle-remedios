package app.controleremedios.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class Repositorio private constructor(context: Context) {

    companion object {
        @Volatile
        private var instancia: Repositorio? = null

        fun de(context: Context): Repositorio =
            instancia ?: synchronized(this) {
                instancia ?: Repositorio(context.applicationContext).also { instancia = it }
            }

        // Ordenação por nome com acentos no lugar certo (equivale ao collate *_ai_ci do MariaDB)
        private const val POR_NOME = "m.Nome COLLATE UNICODE"
    }

    private val banco = Banco(context)
    private val db: SQLiteDatabase get() = banco.writableDatabase

    private fun <T> consulta(sql: String, vararg args: Any, linha: (Cursor) -> T): List<T> =
        db.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(linha(c)) }
        }

    private fun <T> transacao(bloco: SQLiteDatabase.() -> T): T {
        val d = db
        d.beginTransaction()
        try {
            val r = d.bloco()
            d.setTransactionSuccessful()
            return r
        } finally {
            d.endTransaction()
        }
    }

    /** UPDATE/DELETE devolvendo o número de linhas afetadas. */
    private fun alterar(sql: String, vararg args: Any?): Int =
        db.compileStatement(sql).use { st ->
            args.forEachIndexed { i, a ->
                when (a) {
                    null -> st.bindNull(i + 1)
                    is Long -> st.bindLong(i + 1, a)
                    is Int -> st.bindLong(i + 1, a.toLong())
                    else -> st.bindString(i + 1, a.toString())
                }
            }
            st.executeUpdateDelete()
        }

    private fun Cursor.intOuNulo(i: Int): Int? = if (isNull(i)) null else getInt(i)
    private fun Cursor.decimal(i: Int): BigDecimal = BigDecimal(getString(i))
    private fun Cursor.hora(i: Int): LocalTime? = if (isNull(i)) null else Formatos.horaDoBanco(getString(i))
    private fun Cursor.dataHora(i: Int): LocalDateTime = Formatos.dataHoraDoBanco(getString(i))

    private fun dec(v: BigDecimal): String = v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()

    // ---------- Horários / ingestões ----------

    fun listarHorarios(): List<HorarioItem> = consulta(
        """
        SELECT h.Id, m.Id, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade
        FROM HorarioMedicamento h
        JOIN Medicamento m ON m.Id = h.IdMedicamento
        ORDER BY h.Horario IS NULL, h.Horario, $POR_NOME
        """
    ) { c -> HorarioItem(c.getLong(0), c.getLong(1), c.getString(2), c.decimal(3), c.hora(4), c.intOuNulo(5)) }

    fun horarioExiste(idHorario: Long): Boolean =
        consulta("SELECT 1 FROM HorarioMedicamento WHERE Id = ?", idHorario) { true }.isNotEmpty()

    fun registrarIngestao(idHorario: Long, data: LocalDateTime) {
        db.insertOrThrow("Ingestao", null, ContentValues().apply {
            put("IdHorarioMedicamento", idHorario)
            put("Data", Formatos.dataHoraParaBanco(data))
        })
    }

    private val selectIngestao = """
        SELECT i.Id, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade, i.Data
        FROM Ingestao i
        JOIN HorarioMedicamento h ON h.Id = i.IdHorarioMedicamento
        JOIN Medicamento m ON m.Id = h.IdMedicamento
    """

    private fun ingestao(c: Cursor) =
        IngestaoItem(c.getLong(0), c.getString(1), c.decimal(2), c.hora(3), c.intOuNulo(4), c.dataHora(5))

    fun ultimasIngestoes(limite: Int = 20): List<IngestaoItem> =
        consulta("$selectIngestao ORDER BY i.Data DESC, i.Id DESC LIMIT ?", limite, linha = ::ingestao)

    fun ingestoesNoPeriodo(de: LocalDate, ate: LocalDate): List<IngestaoItem> = consulta(
        "$selectIngestao WHERE i.Data >= ? AND i.Data < ? ORDER BY i.Data, i.Id",
        Formatos.dataHoraParaBanco(de.atStartOfDay()),
        Formatos.dataHoraParaBanco(ate.plusDays(1).atStartOfDay()),
        linha = ::ingestao,
    )

    // ---------- Cadastro ----------

    fun listarMedicamentos(): List<MedicamentoItem> = consulta(
        """
        SELECT m.Id, m.Nome, m.DosagemMiligramas,
               (SELECT COUNT(*) FROM HorarioMedicamento h WHERE h.IdMedicamento = m.Id)
        FROM Medicamento m
        ORDER BY $POR_NOME
        """
    ) { c -> MedicamentoItem(c.getLong(0), c.getString(1), c.decimal(2), c.getInt(3)) }

    fun obterMedicamento(id: Long): MedicamentoItem? = consulta(
        """
        SELECT m.Id, m.Nome, m.DosagemMiligramas,
               (SELECT COUNT(*) FROM HorarioMedicamento h WHERE h.IdMedicamento = m.Id)
        FROM Medicamento m WHERE m.Id = ?
        """, id
    ) { c -> MedicamentoItem(c.getLong(0), c.getString(1), c.decimal(2), c.getInt(3)) }.firstOrNull()

    /**
     * Cria o medicamento e, se informado, o primeiro horário (na mesma transação).
     * [semHorario] cria a entrada "sem horário definido" no lugar do horário.
     */
    fun criarMedicamento(
        nome: String, dosagem: BigDecimal, horario: LocalTime? = null, quantidade: Int? = null, semHorario: Boolean = false,
    ): Long =
        transacao {
            val id = insertOrThrow("Medicamento", null, ContentValues().apply {
                put("Nome", nome)
                put("DosagemMiligramas", dec(dosagem))
            })
            if (horario != null || semHorario) inserirHorario(this, id, if (semHorario) null else horario, quantidade)
            id
        }

    fun atualizarMedicamento(id: Long, nome: String, dosagem: BigDecimal) {
        alterar("UPDATE Medicamento SET Nome = ?, DosagemMiligramas = ? WHERE Id = ?", nome, dec(dosagem), id)
    }

    /** Exclui só se não houver horários cadastrados. */
    fun excluirMedicamento(id: Long): Boolean = alterar(
        """
        DELETE FROM Medicamento
        WHERE Id = ? AND NOT EXISTS (SELECT 1 FROM HorarioMedicamento WHERE IdMedicamento = ?)
        """, id, id
    ) > 0

    fun horariosDoMedicamento(idMedicamento: Long): List<HorarioCadastro> = consulta(
        """
        SELECT h.Id, h.Horario, h.Quantidade,
               (SELECT COUNT(*) FROM Ingestao i WHERE i.IdHorarioMedicamento = h.Id)
        FROM HorarioMedicamento h
        WHERE h.IdMedicamento = ?
        ORDER BY h.Horario IS NULL, h.Horario
        """, idMedicamento
    ) { c -> HorarioCadastro(c.getLong(0), c.hora(1), c.intOuNulo(2), c.getInt(3)) }

    private fun inserirHorario(d: SQLiteDatabase, idMedicamento: Long, horario: LocalTime?, quantidade: Int?) {
        d.insertOrThrow("HorarioMedicamento", null, ContentValues().apply {
            put("IdMedicamento", idMedicamento)
            if (horario == null) putNull("Horario") else put("Horario", Formatos.horaParaBanco(horario))
            if (quantidade == null) putNull("Quantidade") else put("Quantidade", quantidade)
        })
    }

    /** Já existe outra entrada "sem horário definido" para o medicamento? */
    private fun temSemHorario(idMedicamento: Long, exceto: Long = 0): Boolean = consulta(
        "SELECT 1 FROM HorarioMedicamento WHERE IdMedicamento = ? AND Horario IS NULL AND Id <> ?", idMedicamento, exceto,
    ) { true }.isNotEmpty()

    /** Horário nulo = sem horário definido. Retorna false se o medicamento já tiver um "sem horário". */
    fun adicionarHorario(idMedicamento: Long, horario: LocalTime?, quantidade: Int?): Boolean {
        if (horario == null && temSemHorario(idMedicamento)) return false
        inserirHorario(db, idMedicamento, horario, quantidade)
        return true
    }

    /** Horário nulo = sem horário definido. Retorna false se o medicamento já tiver outro "sem horário". */
    fun atualizarHorario(idMedicamento: Long, idHorario: Long, horario: LocalTime?, quantidade: Int?): Boolean {
        if (horario == null && temSemHorario(idMedicamento, idHorario)) return false
        alterar(
            "UPDATE HorarioMedicamento SET Horario = ?, Quantidade = ? WHERE Id = ? AND IdMedicamento = ?",
            horario?.let { Formatos.horaParaBanco(it) }, quantidade, idHorario, idMedicamento,
        )
        return true
    }

    /** Exclui só se não houver ingestões registradas para o horário. */
    fun excluirHorario(idMedicamento: Long, idHorario: Long): Boolean = alterar(
        """
        DELETE FROM HorarioMedicamento
        WHERE Id = ? AND IdMedicamento = ?
          AND NOT EXISTS (SELECT 1 FROM Ingestao WHERE IdHorarioMedicamento = ?)
        """, idHorario, idMedicamento, idHorario
    ) > 0

    // ---------- Backup ----------

    fun exportar(): Backup = transacao {
        val med = consulta("SELECT Id, Nome, DosagemMiligramas FROM Medicamento ORDER BY Id") { c ->
            MedicamentoBackup(c.getLong(0), c.getString(1), c.decimal(2))
        }
        val hor = consulta("SELECT Id, IdMedicamento, Horario, Quantidade FROM HorarioMedicamento ORDER BY Id") { c ->
            HorarioBackup(c.getLong(0), c.getLong(1), c.hora(2), c.intOuNulo(3))
        }
        val ing = consulta("SELECT Id, IdHorarioMedicamento, Data FROM Ingestao ORDER BY Id") { c ->
            IngestaoBackup(c.getLong(0), c.getLong(1), c.dataHora(2))
        }
        Backup(Backup.VERSAO_ATUAL, LocalDateTime.now(), med, hor, ing)
    }

    /** Substitui todo o conteúdo da base pelo backup, numa única transação (tudo ou nada). */
    fun importar(b: Backup) = transacao {
        execSQL("DELETE FROM Ingestao")
        execSQL("DELETE FROM HorarioMedicamento")
        execSQL("DELETE FROM Medicamento")
        for (m in b.medicamentos) insertOrThrow("Medicamento", null, ContentValues().apply {
            put("Id", m.id)
            put("Nome", m.nome)
            put("DosagemMiligramas", dec(m.dosagemMiligramas))
        })
        for (h in b.horarios) insertOrThrow("HorarioMedicamento", null, ContentValues().apply {
            put("Id", h.id)
            put("IdMedicamento", h.idMedicamento)
            if (h.horario == null) putNull("Horario") else put("Horario", Formatos.horaParaBanco(h.horario))
            if (h.quantidade == null) putNull("Quantidade") else put("Quantidade", h.quantidade)
        })
        for (i in b.ingestoes) insertOrThrow("Ingestao", null, ContentValues().apply {
            put("Id", i.id)
            put("IdHorarioMedicamento", i.idHorarioMedicamento)
            put("Data", Formatos.dataHoraParaBanco(i.data))
        })
    }
}
