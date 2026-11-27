using Dapper;
using MySqlConnector;

namespace ControleRemedios.Data;

public record HorarioItem(int IdHorario, int IdMedicamento, string Nome, decimal DosagemMiligramas, TimeSpan Horario, int? Quantidade);

public record IngestaoItem(int Id, string Nome, decimal DosagemMiligramas, TimeSpan Horario, int? Quantidade, DateTime Data);

public class Repositorio(IConfiguration config)
{
    private MySqlConnection Conexao() => new(config.GetConnectionString("Remedios"));

    public async Task<IReadOnlyList<HorarioItem>> ListarHorariosAsync()
    {
        await using var con = Conexao();
        var itens = await con.QueryAsync<HorarioItem>("""
            SELECT h.Id AS IdHorario, m.Id AS IdMedicamento, m.Nome, m.DosagemMiligramas, h.Horario, h.Quantidade
            FROM HorarioMedicamento h
            JOIN Medicamento m ON m.Id = h.IdMedicamento
            ORDER BY h.Horario, m.Nome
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
}
