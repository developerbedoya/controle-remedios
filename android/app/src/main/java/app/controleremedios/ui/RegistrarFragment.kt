package app.controleremedios.ui

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.fragment.app.Fragment
import app.controleremedios.R
import app.controleremedios.data.Formatos
import app.controleremedios.data.HorarioItem
import app.controleremedios.data.Repositorio
import app.controleremedios.data.descricaoMedicamento
import java.time.LocalDate
import java.time.LocalTime

class RegistrarFragment : Fragment(R.layout.fragment_registrar) {

    private val repo by lazy { Repositorio.de(requireContext()) }

    private var data: LocalDate = LocalDate.now()
    private var hora: LocalTime = agora()
    private var selecionado: Long = -1
    private var horarios: List<HorarioItem> = emptyList()

    private lateinit var spinner: Spinner
    private lateinit var botaoData: Button
    private lateinit var botaoHora: Button

    private fun agora(): LocalTime = LocalTime.now().withSecond(0).withNano(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            data = LocalDate.parse(it.getString("data"))
            hora = LocalTime.parse(it.getString("hora"))
            selecionado = it.getLong("selecionado", -1)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("data", data.toString())
        outState.putString("hora", hora.toString())
        outState.putLong("selecionado", selecionado)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        spinner = view.findViewById(R.id.horario)
        botaoData = view.findViewById(R.id.data)
        botaoHora = view.findViewById(R.id.hora)

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                selecionado = if (pos > 0) horarios[pos - 1].idHorario else -1
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                selecionado = -1
            }
        }
        botaoData.setOnClickListener { requireContext().escolherData(data) { data = it; atualizarBotoes() } }
        botaoHora.setOnClickListener { requireContext().escolherHora(hora) { hora = it; atualizarBotoes() } }
        view.findViewById<View>(R.id.salvar).setOnClickListener { salvar() }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().title = "Registrar ingestão"
        carregar()
    }

    private fun atualizarBotoes() {
        botaoData.text = data.format(Formatos.data)
        botaoHora.text = hora.format(Formatos.hora)
    }

    private fun carregar() {
        horarios = repo.listarHorarios()
        val opcoes = listOf("Selecione...") + horarios.map {
            "${Formatos.horaOuSem(it.horario)} — ${descricaoMedicamento(it.nome, it.dosagemMiligramas, it.quantidade)}"
        }
        spinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, opcoes).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val pos = horarios.indexOfFirst { it.idHorario == selecionado }
        spinner.setSelection(if (pos >= 0) pos + 1 else 0, false)
        atualizarBotoes()

        val v = requireView()
        val lista = v.findViewById<LinearLayout>(R.id.lista)
        lista.removeAllViews()
        val ultimas = repo.ultimasIngestoes()
        v.findViewById<View>(R.id.vazio).visivel(ultimas.isEmpty())
        for (i in ultimas) {
            val item = layoutInflater.inflate(R.layout.item_linha, lista, false)
            item.findViewById<TextView>(R.id.titulo).text = descricaoMedicamento(i.nome, i.dosagemMiligramas, i.quantidade)
            item.findViewById<TextView>(R.id.detalhe).text =
                (i.horario?.let { "Previsto ${it.format(Formatos.hora)}" } ?: "Sem horário previsto") +
                    " · tomado em ${i.data.format(Formatos.dataHora)}"
            lista.addView(item)
        }
    }

    private fun salvar() {
        val ctx = requireContext()
        val pos = spinner.selectedItemPosition
        if (pos <= 0) return ctx.erro("Selecione o medicamento/horário.")
        val h = horarios[pos - 1]
        if (!repo.horarioExiste(h.idHorario)) return ctx.erro("Horário inválido.")

        repo.registrarIngestao(h.idHorario, data.atTime(hora))
        ctx.aviso("Ingestão registrada com sucesso.")
        // Como na versão web: volta ao formulário em branco, com a data/hora atuais
        selecionado = -1
        data = LocalDate.now()
        hora = agora()
        carregar()
    }
}
