using ClosedXML.Excel;

namespace ControleRemedios.Data;

public static class RelatorioExcel
{
    public const string SemHorario = "Sem horário";

    public static byte[] Gerar(DateOnly de, DateOnly ate, IReadOnlyList<IngestaoItem> ingestoes, IReadOnlyList<HorarioItem> horarios)
    {
        using var wb = new XLWorkbook();

        var ws = wb.Worksheets.Add("Ingestões");
        ws.Cell(1, 1).Value = $"Ingestões de {de:dd/MM/yyyy} a {ate:dd/MM/yyyy}";
        ws.Cell(1, 1).Style.Font.SetBold().Font.SetFontSize(14);

        string[] cab = ["Data", "Medicamento", "Dosagem (mg)", "Quantidade", "Horário previsto", "Horário tomado", "Diferença (min)"];
        for (var c = 0; c < cab.Length; c++) ws.Cell(3, c + 1).Value = cab[c];

        var linha = 4;
        foreach (var i in ingestoes)
        {
            ws.Cell(linha, 1).Value = i.Data.Date;
            ws.Cell(linha, 2).Value = i.Nome;
            ws.Cell(linha, 3).Value = i.DosagemMiligramas;
            ws.Cell(linha, 4).Value = i.Quantidade;
            ws.Cell(linha, 6).Value = i.Data.TimeOfDay;
            if (i.Horario is { } previsto)
            {
                var diff = (int)Math.Round((i.Data.TimeOfDay - previsto).TotalMinutes);
                ws.Cell(linha, 5).Value = previsto;
                ws.Cell(linha, 7).Value = diff;
                if (Math.Abs(diff) > 60) ws.Cell(linha, 7).Style.Font.SetFontColor(XLColor.Red);
            }
            else
            {
                ws.Cell(linha, 5).Value = SemHorario;
            }
            linha++;
        }

        ws.Column(1).Style.DateFormat.Format = "dd/mm/yyyy";
        ws.Column(3).Style.NumberFormat.Format = "0.##";
        ws.Columns(5, 6).Style.DateFormat.Format = "hh:mm";
        FormatarTabela(ws, 3, linha - 1, cab.Length, "Ingestoes");

        var ws2 = wb.Worksheets.Add("Medicamentos");
        string[] cab2 = ["Medicamento", "Dosagem (mg)", "Quantidade", "Horário previsto"];
        for (var c = 0; c < cab2.Length; c++) ws2.Cell(1, c + 1).Value = cab2[c];
        linha = 2;
        foreach (var h in horarios)
        {
            ws2.Cell(linha, 1).Value = h.Nome;
            ws2.Cell(linha, 2).Value = h.DosagemMiligramas;
            ws2.Cell(linha, 3).Value = h.Quantidade;
            if (h.Horario is { } previsto) ws2.Cell(linha, 4).Value = previsto;
            else ws2.Cell(linha, 4).Value = SemHorario;
            linha++;
        }
        ws2.Column(2).Style.NumberFormat.Format = "0.##";
        ws2.Column(4).Style.DateFormat.Format = "hh:mm";
        FormatarTabela(ws2, 1, linha - 1, cab2.Length, "Medicamentos");

        using var ms = new MemoryStream();
        wb.SaveAs(ms);
        return ms.ToArray();
    }

    private static void FormatarTabela(IXLWorksheet ws, int linhaCab, int ultimaLinha, int colunas, string nome)
    {
        // Tabela precisa de ao menos uma linha de dados
        var ultima = Math.Max(ultimaLinha, linhaCab + 1);
        var tabela = ws.Range(linhaCab, 1, ultima, colunas).CreateTable(nome);
        tabela.Theme = XLTableTheme.TableStyleMedium2;
        ws.SheetView.FreezeRows(linhaCab);
        ws.Columns(1, colunas).AdjustToContents();
    }
}
