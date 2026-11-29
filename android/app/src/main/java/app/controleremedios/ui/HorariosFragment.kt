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
        lista.removeAllViews()
        val horarios = Repositorio.de(requireContext()).listarHorarios()
        v.findViewById<View>(R.id.vazio).visivel(horarios.isEmpty())
        for (h in horarios) {
            val item = layoutInflater.inflate(R.layout.item_horario, lista, false)
            item.findViewById<TextView>(R.id.hora).text = h.horario.format(Formatos.hora)
            item.findViewById<TextView>(R.id.nome).text = h.nome
            item.findViewById<TextView>(R.id.detalhe).text =
                "${Dosagem.formatar(h.dosagemMiligramas)} mg" + (h.quantidade?.let { " · quantidade $it" } ?: "")
            lista.addView(item)
        }
    }
}
