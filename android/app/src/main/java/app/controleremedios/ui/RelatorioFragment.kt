package app.controleremedios.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import app.controleremedios.R
import app.controleremedios.data.Formatos
import app.controleremedios.data.RelatorioExcel
import app.controleremedios.data.Repositorio
import com.google.android.material.snackbar.Snackbar
import java.time.LocalDate

class RelatorioFragment : Fragment(R.layout.fragment_relatorio) {

    companion object {
        const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }

    private var de: LocalDate = LocalDate.now().minusDays(30)
    private var ate: LocalDate = LocalDate.now()

    private lateinit var botaoDe: Button
    private lateinit var botaoAte: Button

    private val criarArquivo = registerForActivityResult(ActivityResultContracts.CreateDocument(MIME_XLSX)) { uri ->
        if (uri != null) gravar(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            de = LocalDate.parse(it.getString("de"))
            ate = LocalDate.parse(it.getString("ate"))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("de", de.toString())
        outState.putString("ate", ate.toString())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        botaoDe = view.findViewById(R.id.de)
        botaoAte = view.findViewById(R.id.ate)
        botaoDe.setOnClickListener { requireContext().escolherData(de) { de = it; atualizarBotoes() } }
        botaoAte.setOnClickListener { requireContext().escolherData(ate) { ate = it; atualizarBotoes() } }
        view.findViewById<View>(R.id.gerar).setOnClickListener {
            val (d, a) = periodo()
            criarArquivo.launch("ingestoes_${d}_a_${a}.xlsx")
        }
        atualizarBotoes()
    }

    override fun onResume() {
        super.onResume()
        requireActivity().title = "Relatório em Excel"
    }

    private fun atualizarBotoes() {
        botaoDe.text = de.format(Formatos.data)
        botaoAte.text = ate.format(Formatos.data)
    }

    private fun periodo(): Pair<LocalDate, LocalDate> = if (de > ate) ate to de else de to ate

    private fun gravar(uri: Uri) {
        val ctx = requireContext()
        val repo = Repositorio.de(ctx)
        val (d, a) = periodo()
        try {
            val saida = ctx.contentResolver.openOutputStream(uri) ?: return ctx.erro("Não foi possível criar o arquivo.")
            saida.use { RelatorioExcel.gerar(d, a, repo.ingestoesNoPeriodo(d, a), repo.listarHorarios(), it) }
        } catch (e: Exception) {
            return ctx.erro("Falha ao salvar o relatório: ${e.message}")
        }
        Snackbar.make(requireView(), "Relatório salvo.", Snackbar.LENGTH_LONG)
            .setAction("Abrir") { abrir(uri) }
            .show()
    }

    private fun abrir(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, MIME_XLSX)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            requireContext().aviso("Nenhum app instalado abre planilhas.")
        }
    }
}
