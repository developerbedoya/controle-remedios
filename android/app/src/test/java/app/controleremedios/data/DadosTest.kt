package app.controleremedios.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DosagemTest {
    @Test
    fun aceitaVirgulaOuPonto() {
        assertEquals(BigDecimal("50.00"), Dosagem.parse("50"))
        assertEquals(BigDecimal("50.50"), Dosagem.parse(" 50,5 "))
        assertEquals(BigDecimal("0.50"), Dosagem.parse("0.5"))
        assertEquals(BigDecimal("0.56"), Dosagem.parse("0,555"))
    }

    @Test
    fun recusaInvalidos() {
        listOf(null, "", " ", "1.000,5", "1,2,3", "abc", "-5", "0", "1000000", "1e3").forEach {
            assertNull("deveria recusar '$it'", Dosagem.parse(it))
        }
    }

    @Test
    fun formataComoPtBr() {
        assertEquals("50", Dosagem.formatar(BigDecimal("50.00")))
        assertEquals("0,5", Dosagem.formatar(BigDecimal("0.50")))
        assertEquals("12,25", Dosagem.formatar(BigDecimal("12.25")))
    }
}

class BackupTest {
    // Formato exato gerado pelo System.Text.Json na versão web
    private val jsonWeb = """
        {
          "versao": 1,
          "exportadoEm": "2026-11-28T21:15:03.1234567-03:00",
          "medicamentos": [
            { "id": 1, "nome": "Losartana", "dosagemMiligramas": 50.00 },
            { "id": 2, "nome": "Vitamina D", "dosagemMiligramas": 0.5 }
          ],
          "horarios": [
            { "id": 10, "idMedicamento": 1, "horario": "08:00:00", "quantidade": 2 },
            { "id": 11, "idMedicamento": 2, "horario": "21:30:00", "quantidade": null }
          ],
          "ingestoes": [
            { "id": 100, "idHorarioMedicamento": 10, "data": "2026-11-27T08:12:00" },
            { "id": 101, "idHorarioMedicamento": 11, "data": "2026-11-27T22:01:30.5" }
          ]
        }
    """.trimIndent()

    @Test
    fun leBackupDaVersaoWeb() {
        val b = Backup.ler(jsonWeb)
        assertEquals(2, b.medicamentos.size)
        assertEquals(BigDecimal("0.5"), b.medicamentos[1].dosagemMiligramas)
        assertEquals(LocalTime.of(21, 30), b.horarios[1].horario)
        assertNull(b.horarios[1].quantidade)
        assertEquals(2, b.horarios[0].quantidade)
        assertEquals(LocalDateTime.of(2026, 11, 27, 22, 1, 30), b.ingestoes[1].data)
    }

    @Test
    fun idaEVolta() {
        val b = Backup.ler(jsonWeb)
        val json = b.serializar()
        assertTrue(json, json.contains("\"dosagemMiligramas\": 50"))
        assertTrue(json, json.contains("\"horario\": \"08:00:00\""))
        assertTrue(json, json.contains("\"data\": \"2026-11-27T08:12:00\""))
        val de_novo = Backup.ler(json)
        // BigDecimal.equals considera a escala (50.00 != 50); compara o valor
        fun norm(l: List<MedicamentoBackup>) = l.map { it.copy(dosagemMiligramas = it.dosagemMiligramas.stripTrailingZeros()) }
        assertEquals(norm(b.medicamentos), norm(de_novo.medicamentos))
        assertEquals(b.horarios, de_novo.horarios)
        assertEquals(b.ingestoes, de_novo.ingestoes)
    }

    @Test
    fun semHorarioDefinido() {
        // Versão 2: horário nulo = tomado quando necessário
        val v2 = jsonWeb.replace("\"versao\": 1", "\"versao\": 2")
            .replace("\"horario\": \"21:30:00\", \"quantidade\": null", "\"horario\": null, \"quantidade\": 2")
        val b = Backup.ler(v2)
        assertNull(b.horarios[1].horario)
        assertEquals(2, b.horarios[1].quantidade)

        val json = b.serializar()
        assertTrue(json, json.contains("\"versao\": 2"))
        assertTrue(json, Regex("\"horario\": null").containsMatchIn(json))
        assertEquals(b.horarios, Backup.ler(json).horarios)
    }

    @Test
    fun exportaNaVersao2() {
        assertTrue(Backup.ler(jsonWeb).copy(versao = Backup.VERSAO_ATUAL).serializar().contains("\"versao\": 2"))
    }

    @Test
    fun nomesSemDiferenciarMaiusculas() {
        val b = Backup.ler(jsonWeb.replace("\"medicamentos\"", "\"Medicamentos\"").replace("\"nome\"", "\"Nome\""))
        assertEquals("Losartana", b.medicamentos[0].nome)
    }

    private fun erro(json: String): String = try {
        Backup.ler(json)
        fail("deveria recusar")
        ""
    } catch (e: BackupInvalido) {
        e.message!!
    }

    @Test
    fun validacoes() {
        assertTrue(erro("isso não é json").startsWith("Arquivo inválido: não é um backup JSON"))
        assertEquals(
            "Arquivo inválido: faltam as listas de medicamentos, horários ou ingestões.",
            erro("""{"versao":1,"medicamentos":[]}"""),
        )
        assertEquals("Versão do backup não suportada (3).", erro(jsonWeb.replace("\"versao\": 1", "\"versao\": 3")))
        assertEquals("Medicamentos: Id 1 repetido.", erro(jsonWeb.replace("\"id\": 2,", "\"id\": 1,")))
        assertEquals(
            "Horário 10: medicamento 9 não existe no arquivo.",
            erro(jsonWeb.replace("\"idMedicamento\": 1", "\"idMedicamento\": 9")),
        )
        assertEquals(
            "Ingestão 100: horário 99 não existe no arquivo.",
            erro(jsonWeb.replace("\"idHorarioMedicamento\": 10", "\"idHorarioMedicamento\": 99")),
        )
        assertEquals(
            "Medicamento 1: nome vazio ou com mais de 200 caracteres.",
            erro(jsonWeb.replace("\"Losartana\"", "\"  \"")),
        )
        assertEquals("Medicamento 1: dosagem inválida (0).", erro(jsonWeb.replace("50.00", "0")))
        assertEquals("Horário 10: quantidade inválida (0).", erro(jsonWeb.replace("\"quantidade\": 2", "\"quantidade\": 0")))
        assertEquals("Horário 10: horário inválido (1.08:00:00).", erro(jsonWeb.replace("\"08:00:00\"", "\"1.08:00:00\"")))
    }
}

class RelatorioExcelTest {
    @Test
    fun geraXlsxValido() {
        val ingestoes = listOf(
            IngestaoItem(1, "Losartana & <Cia>", BigDecimal("50.00"), LocalTime.of(8, 0), 2, LocalDateTime.of(2026, 11, 27, 9, 30)),
            IngestaoItem(2, "Vitamina D", BigDecimal("0.50"), LocalTime.of(21, 30), null, LocalDateTime.of(2026, 11, 27, 21, 40)),
            IngestaoItem(3, "Dipirona", BigDecimal("500.00"), null, 2, LocalDateTime.of(2026, 11, 27, 23, 5)),
        )
        val horarios = listOf(
            HorarioItem(10, 1, "Losartana & <Cia>", BigDecimal("50.00"), LocalTime.of(8, 0), 2),
            HorarioItem(11, 2, "Dipirona", BigDecimal("500.00"), null, 2),
        )
        val saida = ByteArrayOutputStream()
        RelatorioExcel.gerar(LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 27), ingestoes, horarios, saida)

        val partes = mutableMapOf<String, String>()
        ZipInputStream(saida.toByteArray().inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                partes[e.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        val esperadas = listOf(
            "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml",
            "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/tables/table1.xml", "xl/tables/table2.xml",
        )
        assertTrue(partes.keys.toString(), partes.keys.containsAll(esperadas))

        // Todas as partes precisam ser XML bem formado
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        partes.values.forEach { parser.parse(it.byteInputStream()) }

        val s1 = partes.getValue("xl/worksheets/sheet1.xml")
        assertTrue(s1.contains("Ingestões de 28/10/2026 a 27/11/2026"))
        assertTrue(s1.contains("Losartana &amp; &lt;Cia&gt;"))
        assertTrue("diferença de 90 min em vermelho", s1.contains("<c r=\"G4\" s=\"5\"><v>90</v></c>"))
        assertTrue("diferença de 10 min sem destaque", s1.contains("<c r=\"G5\"><v>10</v></c>"))
        assertTrue("data como serial do Excel", s1.contains("<c r=\"A4\" s=\"2\"><v>46353</v></c>"))
        // Sem horário: texto no previsto e nenhuma diferença
        assertTrue(s1, s1.contains("<c r=\"E6\" t=\"inlineStr\"><is><t xml:space=\"preserve\">Sem horário</t></is></c>"))
        assertTrue(s1, !s1.contains("r=\"G6\""))
        assertTrue(partes.getValue("xl/worksheets/sheet2.xml").contains("Sem horário"))
        assertTrue(partes.getValue("xl/tables/table1.xml").contains("ref=\"A3:G6\""))
        // Sem ingestões a tabela ainda precisa de uma linha
        val vazia = ByteArrayOutputStream()
        RelatorioExcel.gerar(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), emptyList(), emptyList(), vazia)
        assertTrue(vazia.size() > 0)
    }
}
