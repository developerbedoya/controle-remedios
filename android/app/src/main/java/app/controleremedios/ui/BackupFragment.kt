package app.controleremedios.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import app.controleremedios.R
import app.controleremedios.data.Backup
import app.controleremedios.data.BackupInvalido
import app.controleremedios.data.Repositorio
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class BackupFragment : Fragment(R.layout.fragment_backup) {

    companion object {
        private const val TAMANHO_MAXIMO = 20 * 1024 * 1024
        private val nomeArquivo = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")
    }

    private val repo by lazy { Repositorio.de(requireContext()) }
    private lateinit var confirmar: CheckBox

    private val criarArquivo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) exportar(uri)
    }

    // .json nem sempre tem o tipo application/json no Android 7 (aparece como octet-stream)
    private val abrirArquivo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importar(uri)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        confirmar = view.findViewById(R.id.confirmar)
        view.findViewById<View>(R.id.exportar).setOnClickListener {
            criarArquivo.launch("controle-remedios_${LocalDateTime.now().format(nomeArquivo)}.json")
        }
        view.findViewById<View>(R.id.importar).setOnClickListener {
            if (!confirmar.isChecked) requireContext().erro("Marque a confirmação: a importação apaga todos os dados atuais.")
            else abrirArquivo.launch(arrayOf("application/json", "application/octet-stream", "text/*"))
        }
    }

    override fun onResume() {
        super.onResume()
        requireActivity().title = "Exportar / importar dados"
    }

    private fun resumo(b: Backup) =
        "${plural(b.medicamentos.size, "medicamento", "medicamentos")}, " +
            "${plural(b.horarios.size, "horário", "horários")} e " +
            plural(b.ingestoes.size, "ingestão", "ingestões")

    private fun exportar(uri: Uri) {
        val ctx = requireContext()
        try {
            val b = repo.exportar()
            val saida = ctx.contentResolver.openOutputStream(uri) ?: return ctx.erro("Não foi possível criar o arquivo.")
            saida.use { it.write(b.serializar().toByteArray(Charsets.UTF_8)) }
            ctx.aviso("Backup salvo: ${resumo(b)}.")
        } catch (e: Exception) {
            ctx.erro("Falha ao salvar o backup: ${e.message}")
        }
    }

    private fun importar(uri: Uri) {
        val ctx = requireContext()
        val backup = try {
            val bytes = ler(uri)
            if (bytes.isEmpty()) return ctx.erro("Selecione o arquivo de backup (.json).")
            Backup.ler(String(bytes, Charsets.UTF_8))
        } catch (e: BackupInvalido) {
            return ctx.erro(e.message.orEmpty())
        } catch (e: Exception) {
            return ctx.erro("Não foi possível ler o arquivo: ${e.message}")
        }

        ctx.confirmar(
            "Apagar todos os dados atuais e substituir pelos do arquivo?\n\nO arquivo tem ${resumo(backup)}.",
            "Importar",
        ) {
            try {
                repo.importar(backup)
            } catch (e: Exception) {
                return@confirmar ctx.erro("Falha ao gravar no banco; nada foi alterado. Detalhe: ${e.message}")
            }
            confirmar.isChecked = false
            ctx.aviso("Backup importado: ${resumo(backup)}.")
        }
    }

    private fun ler(uri: Uri): ByteArray {
        val entrada = requireContext().contentResolver.openInputStream(uri)
            ?: throw BackupInvalido("Não foi possível abrir o arquivo.")
        return entrada.use { input ->
            val saida = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (saida.size() + n > TAMANHO_MAXIMO) throw BackupInvalido("Arquivo grande demais (máximo 20 MB).")
                saida.write(buffer, 0, n)
            }
            saida.toByteArray()
        }
    }
}
