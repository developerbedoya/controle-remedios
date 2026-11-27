using System.ComponentModel.DataAnnotations;
using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages.Medicamentos;

public class IndexModel(Repositorio repo) : PageModel
{
    public IReadOnlyList<MedicamentoItem> Medicamentos { get; private set; } = [];

    [BindProperty, Required(ErrorMessage = "Informe o nome."), StringLength(200)]
    public string? Nome { get; set; }

    [BindProperty, Required(ErrorMessage = "Informe a dosagem.")]
    public string? Dosagem { get; set; }

    [TempData] public string? Mensagem { get; set; }
    [TempData] public string? Erro { get; set; }

    public async Task OnGetAsync() => Medicamentos = await repo.ListarMedicamentosAsync();

    public async Task<IActionResult> OnPostCriarAsync()
    {
        if (!Data.Dosagem.TryParse(Dosagem, out var dosagem) && Dosagem is not null)
            ModelState.AddModelError(nameof(Dosagem), "Dosagem inválida. Use, por exemplo, 50 ou 0,5.");
        if (!ModelState.IsValid)
        {
            Medicamentos = await repo.ListarMedicamentosAsync();
            return Page();
        }
        var id = await repo.CriarMedicamentoAsync(Nome!.Trim(), dosagem);
        Mensagem = "Medicamento criado. Agora cadastre os horários.";
        return RedirectToPage("Editar", new { id });
    }

    public async Task<IActionResult> OnPostExcluirAsync(int id)
    {
        if (await repo.ExcluirMedicamentoAsync(id)) Mensagem = "Medicamento excluído.";
        else Erro = "Não é possível excluir: o medicamento ainda tem horários cadastrados.";
        return RedirectToPage();
    }
}
