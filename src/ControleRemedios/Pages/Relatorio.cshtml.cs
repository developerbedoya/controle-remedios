using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages;

public class RelatorioModel(Repositorio repo) : PageModel
{
    [BindProperty(SupportsGet = true)]
    public DateOnly? De { get; set; }

    [BindProperty(SupportsGet = true)]
    public DateOnly? Ate { get; set; }

    public void OnGet()
    {
        var hoje = DateOnly.FromDateTime(DateTime.Now);
        Ate ??= hoje;
        De ??= hoje.AddDays(-30);
    }

    public async Task<IActionResult> OnGetExcelAsync()
    {
        var hoje = DateOnly.FromDateTime(DateTime.Now);
        var ate = Ate ?? hoje;
        var de = De ?? ate.AddDays(-30);
        if (de > ate) (de, ate) = (ate, de);

        var bytes = RelatorioExcel.Gerar(de, ate,
            await repo.IngestoesNoPeriodoAsync(de, ate),
            await repo.ListarHorariosAsync());

        return File(bytes,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            $"ingestoes_{de:yyyy-MM-dd}_a_{ate:yyyy-MM-dd}.xlsx");
    }
}
