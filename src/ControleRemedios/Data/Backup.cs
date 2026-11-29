using System.Text.Encodings.Web;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace ControleRemedios.Data;

public record MedicamentoBackup(int Id, string Nome, decimal DosagemMiligramas);

/// <summary>Horario nulo = sem horário definido (a partir da versão 2 do arquivo).</summary>
public record HorarioBackup(int Id, int IdMedicamento, TimeSpan? Horario, int? Quantidade);

public record IngestaoBackup(int Id, int IdHorarioMedicamento, DateTime Data);

/// <summary>Conteúdo completo da base, com os Ids originais, no formato do arquivo de backup (JSON).</summary>
public record Backup(
    int Versao,
    DateTime ExportadoEm,
    IReadOnlyList<MedicamentoBackup> Medicamentos,
    IReadOnlyList<HorarioBackup> Horarios,
    IReadOnlyList<IngestaoBackup> Ingestoes)
{
    // 2: horário pode ser nulo (sem horário definido). Arquivos da versão 1 continuam sendo aceitos.
    public const int VersaoAtual = 2;

    private static readonly JsonSerializerOptions Opcoes = new(JsonSerializerDefaults.Web)
    {
        WriteIndented = true,
        // Mantém acentos legíveis no arquivo
        Encoder = JavaScriptEncoder.Create(System.Text.Unicode.UnicodeRanges.All),
        DefaultIgnoreCondition = JsonIgnoreCondition.Never,
    };

    public byte[] Serializar() => JsonSerializer.SerializeToUtf8Bytes(this, Opcoes);

    /// <summary>Lê e valida o arquivo. Lança <see cref="FormatException"/> com mensagem para o usuário.</summary>
    public static async Task<Backup> LerAsync(Stream arquivo)
    {
        Backup? b;
        try
        {
            b = await JsonSerializer.DeserializeAsync<Backup>(arquivo, Opcoes);
        }
        catch (JsonException ex)
        {
            throw new FormatException($"Arquivo inválido: não é um backup JSON reconhecido ({ex.Message}).");
        }
        if (b is null || b.Medicamentos is null || b.Horarios is null || b.Ingestoes is null)
            throw new FormatException("Arquivo inválido: faltam as listas de medicamentos, horários ou ingestões.");
        if (b.Versao is < 1 or > VersaoAtual)
            throw new FormatException($"Versão do backup não suportada ({b.Versao}).");
        b.Validar();
        return b;
    }

    private void Validar()
    {
        static void SemDuplicados(IEnumerable<int> ids, string tabela)
        {
            var dup = ids.GroupBy(i => i).FirstOrDefault(g => g.Count() > 1);
            if (dup is not null) throw new FormatException($"{tabela}: Id {dup.Key} repetido.");
        }

        SemDuplicados(Medicamentos.Select(m => m.Id), "Medicamentos");
        SemDuplicados(Horarios.Select(h => h.Id), "Horários");
        SemDuplicados(Ingestoes.Select(i => i.Id), "Ingestões");

        foreach (var m in Medicamentos)
        {
            if (m.Id <= 0) throw new FormatException($"Medicamentos: Id inválido ({m.Id}).");
            if (string.IsNullOrWhiteSpace(m.Nome) || m.Nome.Length > 200)
                throw new FormatException($"Medicamento {m.Id}: nome vazio ou com mais de 200 caracteres.");
            if (m.DosagemMiligramas <= 0 || m.DosagemMiligramas >= 1_000_000)
                throw new FormatException($"Medicamento {m.Id}: dosagem inválida ({m.DosagemMiligramas}).");
        }

        var idsMed = Medicamentos.Select(m => m.Id).ToHashSet();
        foreach (var h in Horarios)
        {
            if (h.Id <= 0) throw new FormatException($"Horários: Id inválido ({h.Id}).");
            if (!idsMed.Contains(h.IdMedicamento))
                throw new FormatException($"Horário {h.Id}: medicamento {h.IdMedicamento} não existe no arquivo.");
            if (h.Horario is { } t && (t < TimeSpan.Zero || t >= TimeSpan.FromDays(1)))
                throw new FormatException($"Horário {h.Id}: horário inválido ({h.Horario}).");
            if (h.Quantidade is <= 0)
                throw new FormatException($"Horário {h.Id}: quantidade inválida ({h.Quantidade}).");
        }

        var idsHor = Horarios.Select(h => h.Id).ToHashSet();
        foreach (var i in Ingestoes)
        {
            if (i.Id <= 0) throw new FormatException($"Ingestões: Id inválido ({i.Id}).");
            if (!idsHor.Contains(i.IdHorarioMedicamento))
                throw new FormatException($"Ingestão {i.Id}: horário {i.IdHorarioMedicamento} não existe no arquivo.");
        }
    }
}
