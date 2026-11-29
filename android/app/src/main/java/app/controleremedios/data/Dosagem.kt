package app.controleremedios.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

object Dosagem {
    private val LIMITE = BigDecimal(1_000_000)
    private val NUMERO = Regex("""^(\d+\.?\d*|\.\d+)$""")

    /**
     * Aceita "50", "50,5" ou "50.5". Recusa separador de milhar ("1.000,5") para não haver ambiguidade.
     * Arredonda para 2 casas, como a coluna decimal(8,2) da versão web.
     */
    fun parse(texto: String?): BigDecimal? {
        if (texto.isNullOrBlank()) return null
        val t = texto.trim()
        if (t.contains(',') && t.contains('.')) return null
        if (t.count { it == ',' || it == '.' } > 1) return null
        val n = t.replace(',', '.')
        if (!NUMERO.matches(n)) return null
        val v = BigDecimal(n).setScale(2, RoundingMode.HALF_UP)
        return if (v > BigDecimal.ZERO && v < LIMITE) v else null
    }

    fun formatar(valor: BigDecimal): String =
        DecimalFormat("0.##", DecimalFormatSymbols(Formatos.ptBr)).format(valor)
}
