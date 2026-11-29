package app.controleremedios.data

import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.round

/**
 * Gera o mesmo .xlsx da versão web (abas "Ingestões" e "Medicamentos", como tabelas
 * TableStyleMedium2). Escreve o Open XML direto, pois as bibliotecas de Excel não rodam bem no Android.
 */
object RelatorioExcel {

    // Índices em cellXfs (ver ESTILOS)
    private const val E_TITULO = 1
    private const val E_DATA = 2
    private const val E_DECIMAL = 3
    private const val E_HORA = 4
    private const val E_VERMELHO = 5

    private sealed class Celula {
        data class Texto(val valor: String, val estilo: Int = 0) : Celula()
        data class Numero(val valor: Double, val estilo: Int = 0, val larguraTexto: Int) : Celula()
    }

    private class Planilha(val nome: String, val tabela: String, val linhaCab: Int, val cabecalho: List<String>) {
        val linhas = sortedMapOf<Int, List<Celula?>>()
    }

    fun gerar(de: LocalDate, ate: LocalDate, ingestoes: List<IngestaoItem>, horarios: List<HorarioItem>, saida: OutputStream) {
        val p1 = Planilha(
            "Ingestões", "Ingestoes", 3,
            listOf("Data", "Medicamento", "Dosagem (mg)", "Quantidade", "Horário previsto", "Horário tomado", "Diferença (min)"),
        )
        p1.linhas[1] = listOf(Celula.Texto("Ingestões de ${de.format(Formatos.data)} a ${ate.format(Formatos.data)}", E_TITULO))
        var linha = 4
        for (i in ingestoes) {
            // Sem horário definido: não há previsto, então também não há diferença
            val diff = i.horario?.let {
                val segundos = i.data.toLocalTime().toSecondOfDay() - it.toSecondOfDay()
                round(segundos / 60.0).toInt() // Math.Round do .NET arredonda para o par
            }
            p1.linhas[linha++] = listOf(
                data(i.data.toLocalDate()),
                Celula.Texto(i.nome),
                decimal(i.dosagemMiligramas.toDouble()),
                i.quantidade?.let { inteiro(it) },
                horaOuSem(i.horario),
                hora(i.data.toLocalTime()),
                diff?.let { inteiro(it, if (abs(it) > 60) E_VERMELHO else 0) },
            )
        }

        val p2 = Planilha("Medicamentos", "Medicamentos", 1, listOf("Medicamento", "Dosagem (mg)", "Quantidade", "Horário previsto"))
        linha = 2
        for (h in horarios) {
            p2.linhas[linha++] = listOf(
                Celula.Texto(h.nome),
                decimal(h.dosagemMiligramas.toDouble()),
                h.quantidade?.let { inteiro(it) },
                horaOuSem(h.horario),
            )
        }

        val planilhas = listOf(p1, p2)
        ZipOutputStream(saida).use { zip ->
            fun arquivo(caminho: String, conteudo: String) {
                zip.putNextEntry(ZipEntry(caminho))
                zip.write(conteudo.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            arquivo("[Content_Types].xml", tiposConteudo(planilhas.size))
            arquivo("_rels/.rels", RELS_RAIZ)
            arquivo("xl/workbook.xml", workbook(planilhas))
            arquivo("xl/_rels/workbook.xml.rels", relsWorkbook(planilhas.size))
            arquivo("xl/styles.xml", ESTILOS)
            planilhas.forEachIndexed { idx, p ->
                val n = idx + 1
                arquivo("xl/worksheets/sheet$n.xml", planilha(p))
                arquivo("xl/worksheets/_rels/sheet$n.xml.rels", relsPlanilha(n))
                arquivo("xl/tables/table$n.xml", tabela(p, n))
            }
        }
    }

    private val EPOCA_EXCEL = LocalDate.of(1899, 12, 30)

    private fun data(d: LocalDate) =
        Celula.Numero(ChronoUnit.DAYS.between(EPOCA_EXCEL, d).toDouble(), E_DATA, 10)

    private fun hora(h: LocalTime) = Celula.Numero(h.toSecondOfDay() / 86400.0, E_HORA, 5)

    private fun horaOuSem(h: LocalTime?): Celula = h?.let { hora(it) } ?: Celula.Texto(Formatos.SEM_HORARIO)

    private fun decimal(v: Double) = Celula.Numero(v, E_DECIMAL, Dosagem.formatar(v.toBigDecimal()).length)

    private fun inteiro(v: Int, estilo: Int = 0) = Celula.Numero(v.toDouble(), estilo, v.toString().length)

    /** Para a tabela é preciso ao menos uma linha de dados (vazia, se não houver nenhuma). */
    private fun Planilha.ultimaLinha() = maxOf(linhas.keys.maxOrNull() ?: linhaCab, linhaCab + 1)

    private fun Planilha.ref() = "A$linhaCab:${coluna(cabecalho.size - 1)}${ultimaLinha()}"

    private fun coluna(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.insert(0, 'A' + r)
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun xml(s: String): String = buildString {
        for (c in s) when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c < ' ' && c != '\t' && c != '\n' && c != '\r' -> {} // caractere inválido em XML
            else -> append(c)
        }
    }

    private fun planilha(p: Planilha): String {
        val todas = p.linhas.toSortedMap().also { it[p.linhaCab] = p.cabecalho.map { c -> Celula.Texto(c) } }

        // Largura aproximada pelo conteúdo, como o AdjustToContents (o título não entra na conta)
        val larguras = IntArray(p.cabecalho.size) { 0 }
        for ((n, cels) in todas) {
            if (n < p.linhaCab) continue
            cels.forEachIndexed { c, cel ->
                val len = when (cel) {
                    is Celula.Texto -> cel.valor.length
                    is Celula.Numero -> cel.larguraTexto
                    null -> 0
                }
                // +3 no cabeçalho por causa do botão de filtro
                larguras[c] = maxOf(larguras[c], if (n == p.linhaCab) len + 3 else len)
            }
        }

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("<sheetViews><sheetView workbookViewId=\"0\">")
        sb.append("<pane ySplit=\"${p.linhaCab}\" topLeftCell=\"A${p.linhaCab + 1}\" activePane=\"bottomLeft\" state=\"frozen\"/>")
        sb.append("<selection pane=\"bottomLeft\" activeCell=\"A${p.linhaCab + 1}\" sqref=\"A${p.linhaCab + 1}\"/>")
        sb.append("</sheetView></sheetViews>")
        sb.append("<cols>")
        larguras.forEachIndexed { i, w ->
            val largura = (w + 2).coerceIn(8, 80)
            sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$largura\" customWidth=\"1\"/>")
        }
        sb.append("</cols><sheetData>")
        for ((n, cels) in todas) {
            sb.append("<row r=\"$n\">")
            cels.forEachIndexed { c, cel ->
                val ref = "${coluna(c)}$n"
                when (cel) {
                    is Celula.Texto -> sb.append("<c r=\"$ref\" t=\"inlineStr\"${s(cel.estilo)}><is><t xml:space=\"preserve\">${xml(cel.valor)}</t></is></c>")
                    is Celula.Numero -> sb.append("<c r=\"$ref\"${s(cel.estilo)}><v>${numero(cel.valor)}</v></c>")
                    null -> {}
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        sb.append("""<pageMargins left="0.7" right="0.7" top="0.75" bottom="0.75" header="0.3" footer="0.3"/>""")
        sb.append("""<tableParts count="1"><tablePart r:id="rId1"/></tableParts>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun s(estilo: Int) = if (estilo == 0) "" else " s=\"$estilo\""

    private fun numero(v: Double): String =
        if (v == round(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()

    private fun tabela(p: Planilha, id: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<table xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" id="$id" name="${p.tabela}" displayName="${p.tabela}" ref="${p.ref()}" totalsRowShown="0">""")
        append("""<autoFilter ref="${p.ref()}"/>""")
        append("""<tableColumns count="${p.cabecalho.size}">""")
        p.cabecalho.forEachIndexed { i, c -> append("""<tableColumn id="${i + 1}" name="${xml(c)}"/>""") }
        append("</tableColumns>")
        append("""<tableStyleInfo name="TableStyleMedium2" showFirstColumn="0" showLastColumn="0" showRowStripes="1" showColumnStripes="0"/>""")
        append("</table>")
    }

    private fun workbook(planilhas: List<Planilha>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        planilhas.forEachIndexed { i, p -> append("""<sheet name="${xml(p.nome)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
        append("</sheets></workbook>")
    }

    private fun relsWorkbook(n: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..n) append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        append("""<Relationship Id="rId${n + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun relsPlanilha(n: Int): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/table" Target="../tables/table$n.xml"/>""" +
            "</Relationships>"

    private fun tiposConteudo(n: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..n) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
            append("""<Override PartName="/xl/tables/table$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.table+xml"/>""")
        }
        append("</Types>")
    }

    private const val RELS_RAIZ =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            "</Relationships>"

    private const val ESTILOS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="3">""" +
            """<numFmt numFmtId="164" formatCode="dd/mm/yyyy"/>""" +
            """<numFmt numFmtId="165" formatCode="0.##"/>""" +
            """<numFmt numFmtId="166" formatCode="hh:mm"/>""" +
            "</numFmts>" +
            """<fonts count="3">""" +
            """<font><sz val="11"/><name val="Calibri"/><family val="2"/></font>""" +
            """<font><b/><sz val="14"/><name val="Calibri"/><family val="2"/></font>""" +
            """<font><sz val="11"/><color rgb="FFFF0000"/><name val="Calibri"/><family val="2"/></font>""" +
            "</fonts>" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="6">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="166" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            "</cellXfs>" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
            "</styleSheet>"
}
