using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages;

public class BackupModel(Repositorio repo, ILogger<BackupModel> log) : PageModel
{
    private const long TamanhoMaximo = 20 * 1024 * 1024;

    [BindProperty] public IFormFile? Arquivo { get; set; }
    [BindProperty] public bool Confirmar { get; set; }

    [TempData] public string? Mensagem { get; set; }
    [TempData] public string? Erro { get; set; }

    public void OnGet() { }

    public async Task<IActionResult> OnGetExportarAsync()
    {
        var backup = await repo.ExportarAsync();
        return File(backup.Serializar(), "application/json",
            $"controle-remedios_{backup.ExportadoEm:yyyy-MM-dd_HHmm}.json");
    }

    public async Task<IActionResult> OnPostImportarAsync()
    {
        if (Arquivo is null || Arquivo.Length == 0)
            Erro = "Selecione o arquivo de backup (.json).";
        else if (Arquivo.Length > TamanhoMaximo)
            Erro = "Arquivo grande demais (máximo 20 MB).";
        else if (!Confirmar)
            Erro = "Marque a confirmação: a importação apaga todos os dados atuais.";
        if (Erro is not null) return RedirectToPage();

        Backup backup;
        try
        {
            await using var stream = Arquivo!.OpenReadStream();
            backup = await Backup.LerAsync(stream);
        }
        catch (FormatException ex)
        {
            Erro = ex.Message;
            return RedirectToPage();
        }

        try
        {
            await repo.ImportarAsync(backup);
        }
        catch (Exception ex)
        {
            log.LogError(ex, "Falha ao importar backup");
            Erro = "Falha ao gravar no banco; nada foi alterado. Detalhe: " + ex.Message;
            return RedirectToPage();
        }

        Mensagem = $"Backup importado: {backup.Medicamentos.Count} medicamento(s), " +
                   $"{backup.Horarios.Count} horário(s) e {backup.Ingestoes.Count} ingestão(ões).";
        return RedirectToPage();
    }
}
