package app.controleremedios.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import app.controleremedios.R
import app.controleremedios.data.Dosagem
import app.controleremedios.data.Formatos
import app.controleremedios.data.Repositorio
import com.google.android.material.textfield.TextInputLayout
import java.time.LocalTime

/** Equivale a /Medicamentos/Editar/{id} da versão web. */
class EditarMedicamentoActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_ID = "id"

        fun intent(context: Context, id: Long) =
            Intent(context, EditarMedicamentoActivity::class.java).putExtra(EXTRA_ID, id)
    }

    private val repo by lazy { Repositorio.de(this) }
    private var id = 0L
    private var novoHorario: LocalTime? = null

    private lateinit var nome: EditText
    private lateinit var dosagem: EditText
    private lateinit var nomeLayout: TextInputLayout
    private lateinit var dosagemLayout: TextInputLayout
    private lateinit var botaoNovoHorario: Button
    private lateinit var novaQuantidade: EditText
    private lateinit var novaQuantidadeLayout: TextInputLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editar)
        aplicarInsets(findViewById(R.id.raiz))
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Editar medicamento"

        id = intent.getLongExtra(EXTRA_ID, 0)
        val m = repo.obterMedicamento(id)
        if (m == null) {
            aviso("Medicamento não encontrado.")
            finish()
            return
        }

        nome = findViewById(R.id.nome)
        dosagem = findViewById(R.id.dosagem)
        nomeLayout = findViewById(R.id.nomeLayout)
        dosagemLayout = findViewById(R.id.dosagemLayout)
        botaoNovoHorario = findViewById(R.id.novoHorario)
        novaQuantidade = findViewById(R.id.novaQuantidade)
        novaQuantidadeLayout = findViewById(R.id.novaQuantidadeLayout)

        if (savedInstanceState == null) {
            nome.setText(m.nome)
            dosagem.setText(Dosagem.formatar(m.dosagemMiligramas))
        } else {
            savedInstanceState.getString("novoHorario")?.let { novoHorario = LocalTime.parse(it) }
        }

        findViewById<View>(R.id.salvar).setOnClickListener { salvar() }
        botaoNovoHorario.setOnClickListener {
            escolherHora(novoHorario ?: LocalTime.of(8, 0)) { novoHorario = it; atualizarNovoHorario() }
        }
        findViewById<View>(R.id.adicionarHorario).setOnClickListener { adicionarHorario() }
        atualizarNovoHorario()
        carregarHorarios()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("novoHorario", novoHorario?.toString())
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun atualizarNovoHorario() {
        botaoNovoHorario.text = novoHorario?.format(Formatos.hora) ?: "Horário"
    }

    private fun salvar() {
        nomeLayout.error = null
        dosagemLayout.error = null
        val n = nome.valor
        val d = Dosagem.parse(dosagem.valor)
        var ok = true
        if (n.isEmpty()) { nomeLayout.error = "Informe o nome."; ok = false }
        if (dosagem.valor.isEmpty()) { dosagemLayout.error = "Informe a dosagem."; ok = false }
        else if (d == null) { dosagemLayout.error = "Dosagem inválida. Use, por exemplo, 50 ou 0,5."; ok = false }
        if (!ok) return

        repo.atualizarMedicamento(id, n, d!!)
        dosagem.setText(Dosagem.formatar(d))
        aviso("Medicamento atualizado.")
    }

    private fun adicionarHorario() {
        novaQuantidadeLayout.error = null
        val h = novoHorario ?: return erro("Informe o horário.")
        val q = quantidadeDe(novaQuantidade.valor)
        if (q != null && q <= 0) { novaQuantidadeLayout.error = "Quantidade inválida."; return }

        repo.adicionarHorario(id, h, q)
        aviso("Horário ${h.format(Formatos.hora)} adicionado.")
        novoHorario = null
        novaQuantidade.text = null
        atualizarNovoHorario()
        carregarHorarios()
    }

    private fun carregarHorarios() {
        val lista = findViewById<LinearLayout>(R.id.listaHorarios)
        lista.removeAllViews()
        val horarios = repo.horariosDoMedicamento(id)
        findViewById<View>(R.id.semHorarios).visivel(horarios.isEmpty())

        for (h in horarios) {
            val item = layoutInflater.inflate(R.layout.item_horario_edicao, lista, false)
            var hora = h.horario
            val botaoHora = item.findViewById<Button>(R.id.hora)
            val quantidade = item.findViewById<EditText>(R.id.quantidade)
            val quantidadeLayout = item.findViewById<TextInputLayout>(R.id.quantidadeLayout)

            // As linhas repetem os mesmos ids; sem isso o Android restauraria um único valor em todas
            quantidade.isSaveEnabled = false

            botaoHora.text = hora.format(Formatos.hora)
            botaoHora.setOnClickListener {
                escolherHora(hora) { hora = it; botaoHora.text = it.format(Formatos.hora) }
            }
            quantidade.setText(h.quantidade?.toString().orEmpty())
            item.findViewById<TextView>(R.id.ingestoes).text = plural(h.qtdIngestoes, "ingestão", "ingestões")

            item.findViewById<View>(R.id.salvar).setOnClickListener {
                quantidadeLayout.error = null
                val q = quantidadeDe(quantidade.valor)
                if (q != null && q <= 0) {
                    quantidadeLayout.error = "Quantidade inválida."
                    return@setOnClickListener
                }
                repo.atualizarHorario(id, h.id, hora, q)
                aviso("Horário atualizado.")
                carregarHorarios()
            }

            item.findViewById<View>(R.id.excluir).apply {
                visivel(h.qtdIngestoes == 0)
                setOnClickListener {
                    confirmar("Excluir o horário ${h.horario.format(Formatos.hora)}?", "Excluir") {
                        if (repo.excluirHorario(this@EditarMedicamentoActivity.id, h.id)) aviso("Horário excluído.")
                        else erro("Não é possível excluir: já existem ingestões registradas para esse horário.")
                        carregarHorarios()
                    }
                }
            }
            lista.addView(item)
        }
    }
}
