package app.controleremedios.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import app.controleremedios.R
import app.controleremedios.data.Dosagem
import app.controleremedios.data.Formatos
import app.controleremedios.data.Repositorio

/** Equivale à página inicial (/) da versão web: medicamentos, dosagens e horários previstos. */
class HorariosFragment : Fragment(R.layout.fragment_horarios) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<View>(R.id.irCadastro).setOnClickListener {
            (requireActivity() as MainActivity).irPara(R.id.nav_cadastro)
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().title = "Medicamentos e horários"
        carregar()
    }

    private fun carregar() {
        val v = requireView()
        val lista = v.findViewById<LinearLayout>(R.id.lista)
        val listaSem = v.findViewById<LinearLayout>(R.id.listaSemHorario)
        lista.removeAllViews()
        listaSem.removeAllViews()
        val horarios = Repositorio.de(requireContext()).listarHorarios()
        v.findViewById<View>(R.id.vazio).visivel(horarios.isEmpty())
        v.findViewById<View>(R.id.secaoSemHorario).visivel(horarios.any { it.horario == null })
        for (h in horarios) {
            val destino = if (h.horario == null) listaSem else lista
            val item = layoutInflater.inflate(R.layout.item_horario, destino, false)
            item.findViewById<TextView>(R.id.hora).apply {
                text = h.horario?.format(Formatos.hora)
                visivel(h.horario != null)
            }
            item.findViewById<TextView>(R.id.nome).text = h.nome
            item.findViewById<TextView>(R.id.detalhe).text =
                "${Dosagem.formatar(h.dosagemMiligramas)} mg" + (h.quantidade?.let { " · quantidade $it" } ?: "")
            destino.addView(item)
        }
    }
}
