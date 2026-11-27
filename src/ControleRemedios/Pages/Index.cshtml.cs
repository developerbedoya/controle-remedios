using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages;

public class IndexModel(Repositorio repo) : PageModel
{
    public IReadOnlyList<HorarioItem> Horarios { get; private set; } = [];

    public async Task OnGetAsync() => Horarios = await repo.ListarHorariosAsync();
}
