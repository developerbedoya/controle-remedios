package app.controleremedios.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import app.controleremedios.R
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var navegacao: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        aplicarInsets(findViewById(R.id.raiz))
        setSupportActionBar(findViewById(R.id.toolbar))

        navegacao = findViewById(R.id.navegacao)
        navegacao.setOnItemSelectedListener { mostrar(it.itemId); true }
        navegacao.setOnItemReselectedListener { }
        // Ao girar a tela o FragmentManager já restaura a aba atual
        if (savedInstanceState == null) mostrar(R.id.nav_horarios)
    }

    private fun mostrar(item: Int) {
        val f: Fragment = when (item) {
            R.id.nav_registrar -> RegistrarFragment()
            R.id.nav_relatorio -> RelatorioFragment()
            R.id.nav_cadastro -> CadastroFragment()
            R.id.nav_backup -> BackupFragment()
            else -> HorariosFragment()
        }
        supportFragmentManager.beginTransaction().replace(R.id.conteudo, f).commit()
    }

    fun irPara(item: Int) {
        navegacao.selectedItemId = item
    }
}
