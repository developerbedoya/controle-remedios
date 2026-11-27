using System.ComponentModel.DataAnnotations;
using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages;

public class RegistrarModel(Repositorio repo) : PageModel
{
    public IReadOnlyList<HorarioItem> Horarios { get; private set; } = [];
    public IReadOnlyList<IngestaoItem> Ultimas { get; private set; } = [];

    [BindProperty, Required(ErrorMessage = "Selecione o medicamento/horário.")]
    public int? IdHorario { get; set; }

    [BindProperty, Required(ErrorMessage = "Informe a data.")]
    public DateOnly? Data { get; set; }

    [BindProperty, Required(ErrorMessage = "Informe a hora.")]
    public TimeOnly? Hora { get; set; }

    [TempData]
    public string? Mensagem { get; set; }

    public async Task OnGetAsync()
    {
        var agora = DateTime.Now;
        Data = DateOnly.FromDateTime(agora);
        Hora = new TimeOnly(agora.Hour, agora.Minute);
        await CarregarAsync();
    }

    public async Task<IActionResult> OnPostAsync()
    {
        if (IdHorario is int id && !await repo.HorarioExisteAsync(id))
            ModelState.AddModelError(nameof(IdHorario), "Horário inválido.");

        if (!ModelState.IsValid)
        {
            await CarregarAsync();
            return Page();
        }

        await repo.RegistrarIngestaoAsync(IdHorario!.Value, Data!.Value.ToDateTime(Hora!.Value));
        Mensagem = "Ingestão registrada com sucesso.";
        return RedirectToPage();
    }

    private async Task CarregarAsync()
    {
        Horarios = await repo.ListarHorariosAsync();
        Ultimas = await repo.UltimasIngestoesAsync();
    }
}
