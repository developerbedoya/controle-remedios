// Caixa "Sem horário definido": desativa o campo de horário indicado em data-sem-horario
// (campo desativado não é enviado, então o horário vai vazio).
document.querySelectorAll('input[type=checkbox][data-sem-horario]').forEach(cb => {
    const alvo = document.getElementById(cb.dataset.semHorario);
    if (!alvo) return;
    const aplicar = () => { alvo.disabled = cb.checked; };
    cb.addEventListener('change', aplicar);
    aplicar();
});
