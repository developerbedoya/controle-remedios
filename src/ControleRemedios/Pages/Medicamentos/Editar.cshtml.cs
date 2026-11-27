using System.ComponentModel.DataAnnotations;
using ControleRemedios.Data;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.Mvc.RazorPages;

namespace ControleRemedios.Pages.Medicamentos;

public class EditarModel(Repositorio repo) : PageModel
{
    [BindProperty(SupportsGet = true)] public int Id { get; set; }

    public IReadOnlyList<HorarioCadastro> Horarios { get; private set; } = [];

    [BindProperty, Required(ErrorMessage = "Informe o nome."), StringLength(200)]
    public string? Nome { get; set; }

    [BindProperty, Required(ErrorMessage = "Informe a dosagem.")]
    public string? Dosagem { get; set; }

    [TempData] public string? Mensagem { get; set; }
    [TempData] public string? Erro { get; set; }

    public async Task<IActionResult> OnGetAsync()
    {
        var m = await repo.ObterMedicamentoAsync(Id);
        if (m is null) return NotFound();
        Nome = m.Nome;
        Dosagem = Data.Dosagem.Formatar(m.DosagemMiligramas);
        Horarios = await repo.HorariosDoMedicamentoAsync(Id);
        return Page();
    }

    public async Task<IActionResult> OnPostSalvarAsync()
    {
        if (await repo.ObterMedicamentoAsync(Id) is null) return NotFound();
        if (!Data.Dosagem.TryParse(Dosagem, out var dosagem) && Dosagem is not null)
            ModelState.AddModelError(nameof(Dosagem), "Dosagem inválida. Use, por exemplo, 50 ou 0,5.");
        if (!ModelState.IsValid)
        {
            Horarios = await repo.HorariosDoMedicamentoAsync(Id);
            return Page();
        }
        await repo.AtualizarMedicamentoAsync(Id, Nome!.Trim(), dosagem);
        Mensagem = "Medicamento atualizado.";
        return RedirectToPage(new { Id });
    }

    // Os handlers de horário não validam Nome/Dosagem (vêm de outro formulário)
    public async Task<IActionResult> OnPostAdicionarHorarioAsync(TimeOnly? horario, int? quantidade)
    {
        if (await repo.ObterMedicamentoAsync(Id) is null) return NotFound();
        if (horario is null) Erro = "Informe o horário.";
        else if (quantidade is <= 0) Erro = "Quantidade inválida.";
        else
        {
            await repo.AdicionarHorarioAsync(Id, horario.Value, quantidade);
            Mensagem = $"Horário {horario:HH\\:mm} adicionado.";
        }
        return RedirectToPage(new { Id });
    }

    public async Task<IActionResult> OnPostAtualizarHorarioAsync(int idHorario, TimeOnly? horario, int? quantidade)
    {
        if (horario is null) Erro = "Informe o horário.";
        else if (quantidade is <= 0) Erro = "Quantidade inválida.";
        else
        {
            await repo.AtualizarHorarioAsync(Id, idHorario, horario.Value, quantidade);
            Mensagem = "Horário atualizado.";
        }
        return RedirectToPage(new { Id });
    }

    public async Task<IActionResult> OnPostExcluirHorarioAsync(int idHorario)
    {
        if (await repo.ExcluirHorarioAsync(Id, idHorario)) Mensagem = "Horário excluído.";
        else Erro = "Não é possível excluir: já existem ingestões registradas para esse horário.";
        return RedirectToPage(new { Id });
    }
}
