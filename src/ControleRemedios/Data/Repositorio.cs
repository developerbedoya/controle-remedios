using Dapper;
using MySqlConnector;

namespace ControleRemedios.Data;

/// <summary>Horario nulo = medicamento sem horário definido (tomado quando necessário).</summary>
public record HorarioItem(int IdHorario, int IdMedicamento, string Nome, decimal DosagemMiligramas, TimeSpan? Horario, int? Quantidade);

public record MedicamentoItem(int Id, string Nome, decimal DosagemMiligramas, long QtdHorarios);

public record HorarioCadastro(int Id, TimeSpan? Horario, int? Quantidade, long QtdIngestoes);

public record IngestaoItem(int Id, string Nome, decimal DosagemMiligramas, TimeSpan? Horario, int? Quantidade, DateTime Data);

public class Repositorio(IConfiguration config)
{
    private MySqlConnection Conexao() => new(config.GetConnectionString("Remedios"));

    /// <summary>Ajusta bancos criados antes de existir "sem horário definido" (Horario passou a aceitar NULL).</summary>
    public async Task MigrarAsync()
    {
        await using var con = Conexao();
        var aceitaNulo = await con.ExecuteScalarAsync<string?>("""
            SELECT IS_NULLABLE FROM INFORMATION_SCHEMA.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'HorarioMedicamento' AND COLUMN_NAME = 'Horario'
            """);
        if (aceitaNulo == "NO")
            await con.ExecuteAsync("ALTER TABLE HorarioMedicamento MODIFY Horario time NULL");
    }

    public async Task<IReadOnlyList<HorarioItem>> ListarHorariosAsync()
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<HorarioItem>("""
            SELECT h.Id AS IdHorario, m.Id AS IdMedicamento, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade
            FROM HorarioMedicamento h
            JOIN Medicamento m ON m.Id = h.IdMedicamento
            ORDER BY h.Horario IS NULL, h.Horario, m.Nome
            """);
        return itens.AsList();
    }

    public async Task<bool> HorarioExisteAsync(int idHorario)
    {
        await using var con = Conexao();
        return await con.ExecuteScalarAsync<int>(
            "SELECT COUNT(*) FROM HorarioMedicamento WHERE Id = @idHorario", new { idHorario }) > 0;
    }

    public async Task RegistrarIngestaoAsync(int idHorario, DateTime data)
    {
        await using var con = Conexao();
        await con.ExecuteAsync(
            "INSERT INTO Ingestao (IdHorarioMedicamento, Data) VALUES (@idHorario, @data)",
            new { idHorario, data });
    }

    public async Task<IReadOnlyList<IngestaoItem>> UltimasIngestoesAsync(int limite = 20)
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<IngestaoItem>("""
            SELECT i.Id, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade, i.Data
            FROM Ingestao i
            JOIN HorarioMedicamento h ON h.Id = i.IdHorarioMedicamento
            JOIN Medicamento m ON m.Id = h.IdMedicamento
            ORDER BY i.Data DESC
            LIMIT @limite
            """, new { limite });
        return itens.AsList();
    }

    public async Task<IReadOnlyList<IngestaoItem>> IngestoesNoPeriodoAsync(DateOnly de, DateOnly ate)
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<IngestaoItem>("""
            SELECT i.Id, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade, i.Data
            FROM Ingestao i
            JOIN HorarioMedicamento h ON h.Id = i.IdHorarioMedicamento
            JOIN Medicamento m ON m.Id = h.IdMedicamento
            WHERE i.Data >= @inicio AND i.Data < @fim
            ORDER BY i.Data
            """, new { inicio = de.ToDateTime(TimeOnly.MinValue), fim = ate.AddDays(1).ToDateTime(TimeOnly.MinValue) });
        return itens.AsList();
    }

    // ---------- Cadastro ----------

    public async Task<IReadOnlyList<MedicamentoItem>> ListarMedicamentosAsync()
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<MedicamentoItem>("""
            SELECT m.Id, m.Nome, m.DosagemMiligramas, COUNT(h.Id) AS QtdHorarios
            FROM Medicamento m
            LEFT JOIN HorarioMedicamento h ON h.IdMedicamento = m.Id
            GROUP BY m.Id, m.Nome, m.DosagemMiligramas
            ORDER BY m.Nome
            """);
        return itens.AsList();
    }

    public async Task<MedicamentoItem?> ObterMedicamentoAsync(int id)
    {
        await using var con = Conexao();
        return await con.QuerySingleOrDefaultAsync<MedicamentoItem>("""
            SELECT m.Id, m.Nome, m.DosagemMiligramas,
                   (SELECT COUNT(*) FROM HorarioMedicamento h WHERE h.IdMedicamento = m.Id) AS QtdHorarios
            FROM Medicamento m WHERE m.Id = @id
            """, new { id });
    }

    /// <summary>
    /// Cria o medicamento e, se informado, o primeiro horário (na mesma transação).
    /// <paramref name="semHorario"/> cria a entrada "sem horário definido" no lugar do horário.
    /// </summary>
    public async Task<int> CriarMedicamentoAsync(string nome, decimal dosagem, TimeOnly? horario = null, int? quantidade = null, bool semHorario = false)
    {
        await using var con = Conexao();
        await con.OpenAsync();
        await using var tx = await con.BeginTransactionAsync();
        var id = await con.ExecuteScalarAsync<int>(
            "INSERT INTO Medicamento (Nome, DosagemMiligramas) VALUES (@nome, @dosagem); SELECT LAST_INSERT_ID();",
            new { nome, dosagem }, tx);
        if (horario is not null || semHorario)
            await con.ExecuteAsync(
                "INSERT INTO HorarioMedicamento (IdMedicamento, Horario, Quantidade) VALUES (@id, @horario, @quantidade)",
                new { id, horario = semHorario ? null : horario?.ToTimeSpan(), quantidade }, tx);
        await tx.CommitAsync();
        return id;
    }

    public async Task AtualizarMedicamentoAsync(int id, string nome, decimal dosagem)
    {
        await using var con = Conexao();
        await con.ExecuteAsync(
            "UPDATE Medicamento SET Nome = @nome, DosagemMiligramas = @dosagem WHERE Id = @id",
            new { id, nome, dosagem });
    }

    /// <summary>Exclui só se não houver horários cadastrados.</summary>
    public async Task<bool> ExcluirMedicamentoAsync(int id)
    {
        await using var con = Conexao();
        return await con.ExecuteAsync("""
            DELETE FROM Medicamento
            WHERE Id = @id AND NOT EXISTS (SELECT 1 FROM HorarioMedicamento WHERE IdMedicamento = @id)
            """, new { id }) > 0;
    }

    public async Task<IReadOnlyList<HorarioCadastro>> HorariosDoMedicamentoAsync(int idMedicamento)
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<HorarioCadastro>("""
            SELECT h.Id, h.Horario, h.Quantidade,
                   (SELECT COUNT(*) FROM Ingestao i WHERE i.IdHorarioMedicamento = h.Id) AS QtdIngestoes
            FROM HorarioMedicamento h
            WHERE h.IdMedicamento = @idMedicamento
            ORDER BY h.Horario IS NULL, h.Horario
            """, new { idMedicamento });
        return itens.AsList();
    }

    /// <summary>Já existe outra entrada "sem horário definido" para o medicamento?</summary>
    private static async Task<bool> TemSemHorarioAsync(MySqlConnection con, int idMedicamento, int? exceto = null) =>
        await con.ExecuteScalarAsync<int>(
            "SELECT COUNT(*) FROM HorarioMedicamento WHERE IdMedicamento = @idMedicamento AND Horario IS NULL AND Id <> @exceto",
            new { idMedicamento, exceto = exceto ?? 0 }) > 0;

    /// <summary>Horário nulo = sem horário definido. Retorna false se o medicamento já tiver um "sem horário".</summary>
    public async Task<bool> AdicionarHorarioAsync(int idMedicamento, TimeOnly? horario, int? quantidade)
    {
        await using var con = Conexao();
        if (horario is null && await TemSemHorarioAsync(con, idMedicamento)) return false;
        await con.ExecuteAsync(
            "INSERT INTO HorarioMedicamento (IdMedicamento, Horario, Quantidade) VALUES (@idMedicamento, @horario, @quantidade)",
            new { idMedicamento, horario = horario?.ToTimeSpan(), quantidade });
        return true;
    }

    /// <summary>Horário nulo = sem horário definido. Retorna false se o medicamento já tiver outro "sem horário".</summary>
    public async Task<bool> AtualizarHorarioAsync(int idMedicamento, int idHorario, TimeOnly? horario, int? quantidade)
    {
        await using var con = Conexao();
        if (horario is null && await TemSemHorarioAsync(con, idMedicamento, idHorario)) return false;
        await con.ExecuteAsync(
            "UPDATE HorarioMedicamento SET Horario = @horario, Quantidade = @quantidade WHERE Id = @idHorario AND IdMedicamento = @idMedicamento",
            new { idMedicamento, idHorario, horario = horario?.ToTimeSpan(), quantidade });
        return true;
    }

    /// <summary>Exclui só se não houver ingestões registradas para o horário.</summary>
    public async Task<bool> ExcluirHorarioAsync(int idMedicamento, int idHorario)
    {
        await using var con = Conexao();
        return await con.ExecuteAsync("""
            DELETE FROM HorarioMedicamento
            WHERE Id = @idHorario AND IdMedicamento = @idMedicamento
              AND NOT EXISTS (SELECT 1 FROM Ingestao WHERE IdHorarioMedicamento = @idHorario)
            """, new { idMedicamento, idHorario }) > 0;
    }

    // ---------- Backup ----------

    public async Task<Backup> ExportarAsync()
    {
        await using var con = Conexao();
        await con.OpenAsync();
        // Snapshot consistente das três tabelas
        await using var tx = await con.BeginTransactionAsync(System.Data.IsolationLevel.RepeatableRead);
        var med = await con.QueryAsync<MedicamentoBackup>(
            "SELECT Id, Nome, DosagemMiligramas FROM Medicamento ORDER BY Id", transaction: tx);
        var hor = await con.QueryAsync<HorarioBackup>(
            "SELECT Id, IdMedicamento, Horario, Quantidade FROM HorarioMedicamento ORDER BY Id", transaction: tx);
        var ing = await con.QueryAsync<IngestaoBackup>(
            "SELECT Id, IdHorarioMedicamento, Data FROM Ingestao ORDER BY Id", transaction: tx);
        await tx.CommitAsync();
        return new Backup(Backup.VersaoAtual, DateTime.Now, med.AsList(), hor.AsList(), ing.AsList());
    }

    /// <summary>Substitui todo o conteúdo da base pelo backup, numa única transação (tudo ou nada).</summary>
    public async Task ImportarAsync(Backup b)
    {
        await using var con = Conexao();
        await con.OpenAsync();
        await using var tx = await con.BeginTransactionAsync();
        await con.ExecuteAsync("DELETE FROM Ingestao", transaction: tx);
        await con.ExecuteAsync("DELETE FROM HorarioMedicamento", transaction: tx);
        await con.ExecuteAsync("DELETE FROM Medicamento", transaction: tx);
        await con.ExecuteAsync(
            "INSERT INTO Medicamento (Id, Nome, DosagemMiligramas) VALUES (@Id, @Nome, @DosagemMiligramas)",
            b.Medicamentos, tx);
        await con.ExecuteAsync(
            "INSERT INTO HorarioMedicamento (Id, IdMedicamento, Horario, Quantidade) VALUES (@Id, @IdMedicamento, @Horario, @Quantidade)",
            b.Horarios, tx);
        await con.ExecuteAsync(
            "INSERT INTO Ingestao (Id, IdHorarioMedicamento, Data) VALUES (@Id, @IdHorarioMedicamento, @Data)",
            b.Ingestoes, tx);
        await tx.CommitAsync();
    }
}
