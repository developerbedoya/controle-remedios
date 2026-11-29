package app.controleremedios.ui

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import app.controleremedios.R
import app.controleremedios.data.Dosagem
import app.controleremedios.data.Formatos
import app.controleremedios.data.Repositorio
import com.google.android.material.textfield.TextInputLayout
import java.time.LocalTime

/** Equivale a /Medicamentos da versão web. */
class CadastroFragment : Fragment(R.layout.fragment_cadastro) {

    private val repo by lazy { Repositorio.de(requireContext()) }

    private var horario: LocalTime? = null

    private lateinit var nome: EditText
    private lateinit var dosagem: EditText
    private lateinit var quantidade: EditText
    private lateinit var nomeLayout: TextInputLayout
    private lateinit var dosagemLayout: TextInputLayout
    private lateinit var quantidadeLayout: TextInputLayout
    private lateinit var botaoHorario: Button
    private lateinit var limparHorario: View
    private lateinit var horarioErro: TextView
    private lateinit var semHorario: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString("horario")?.let { horario = LocalTime.parse(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("horario", horario?.toString())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        nome = view.findViewById(R.id.nome)
        dosagem = view.findViewById(R.id.dosagem)
        quantidade = view.findViewById(R.id.quantidade)
        nomeLayout = view.findViewById(R.id.nomeLayout)
        dosagemLayout = view.findViewById(R.id.dosagemLayout)
        quantidadeLayout = view.findViewById(R.id.quantidadeLayout)
        botaoHorario = view.findViewById(R.id.horario)
        limparHorario = view.findViewById(R.id.limparHorario)
        horarioErro = view.findViewById(R.id.horarioErro)
        semHorario = view.findViewById(R.id.semHorario)

        botaoHorario.setOnClickListener {
            requireContext().escolherHora(horario ?: LocalTime.of(8, 0)) { horario = it; atualizarHorario() }
        }
        limparHorario.setOnClickListener { horario = null; atualizarHorario() }
        semHorario.setOnCheckedChangeListener { _, marcado ->
            if (marcado) horario = null
            atualizarHorario()
        }
        view.findViewById<View>(R.id.adicionar).setOnClickListener { criar() }
        atualizarHorario()
    }

    override fun onResume() {
        super.onResume()
        requireActivity().title = "Cadastro de medicamentos"
        carregar()
    }

    private fun atualizarHorario() {
        botaoHorario.text = horario?.let { "Horário previsto: ${it.format(Formatos.hora)}" } ?: "Horário previsto (opcional)"
        limparHorario.visivel(horario != null)
        botaoHorario.isEnabled = !semHorario.isChecked
        if (horario != null || semHorario.isChecked) horarioErro.visivel(false)
    }

    private fun criar() {
        nomeLayout.error = null
        dosagemLayout.error = null
        quantidadeLayout.error = null
        horarioErro.visivel(false)
        var ok = true

        val n = nome.valor
        if (n.isEmpty()) { nomeLayout.error = "Informe o nome."; ok = false }

        val d = Dosagem.parse(dosagem.valor)
        if (dosagem.valor.isEmpty()) { dosagemLayout.error = "Informe a dosagem."; ok = false }
        else if (d == null) { dosagemLayout.error = "Dosagem inválida. Use, por exemplo, 50 ou 0,5."; ok = false }

        val q = quantidadeDe(quantidade.valor)
        if (q != null && q !in 1..1000) { quantidadeLayout.error = "Quantidade inválida."; ok = false }
        val sem = semHorario.isChecked
        if (q != null && horario == null && !sem) {
            horarioErro.text = "Informe o horário previsto (ou marque \"Sem horário definido\") para essa quantidade."
            horarioErro.visivel(true)
            ok = false
        }
        if (!ok) return

        val h = if (sem) null else horario
        val id = repo.criarMedicamento(n, d!!, h, q, sem)
        requireContext().aviso(
            when {
                sem -> "Medicamento criado sem horário definido. Ele já aparece em Registrar."
                h == null -> "Medicamento criado. Agora cadastre os horários previstos."
                else -> "Medicamento criado com o horário ${h.format(Formatos.hora)}. Adicione outros horários, se houver."
            }
        )
        nome.text = null
        dosagem.text = null
        quantidade.text = null
        horario = null
        semHorario.isChecked = false
        atualizarHorario()
        startActivity(EditarMedicamentoActivity.intent(requireContext(), id))
    }

    private fun carregar() {
        val v = requireView()
        val lista = v.findViewById<LinearLayout>(R.id.lista)
        lista.removeAllViews()
        val medicamentos = repo.listarMedicamentos()
        v.findViewById<View>(R.id.vazio).visivel(medicamentos.isEmpty())
        for (m in medicamentos) {
            val item = layoutInflater.inflate(R.layout.item_medicamento, lista, false)
            item.findViewById<TextView>(R.id.nome).text = m.nome
            item.findViewById<TextView>(R.id.detalhe).text =
                "${Dosagem.formatar(m.dosagemMiligramas)} mg · ${plural(m.qtdHorarios, "horário", "horários")}"
            item.findViewById<View>(R.id.editar).setOnClickListener {
                startActivity(EditarMedicamentoActivity.intent(requireContext(), m.id))
            }
            item.findViewById<View>(R.id.excluir).apply {
                visivel(m.qtdHorarios == 0)
                setOnClickListener {
                    requireContext().confirmar("Excluir ${m.nome}?", "Excluir") {
                        if (repo.excluirMedicamento(m.id)) requireContext().aviso("Medicamento excluído.")
                        else requireContext().erro("Não é possível excluir: o medicamento ainda tem horários cadastrados.")
                        carregar()
                    }
                }
            }
            lista.addView(item)
        }
    }
}
