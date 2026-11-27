using System.Globalization;

namespace ControleRemedios.Data;

public static class Dosagem
{
    /// <summary>
    /// Aceita "50", "50,5" ou "50.5". Recusa separador de milhar ("1.000,5") para não haver ambiguidade.
    /// </summary>
    public static bool TryParse(string? texto, out decimal valor)
    {
        valor = 0;
        if (string.IsNullOrWhiteSpace(texto)) return false;
        var t = texto.Trim();
        if (t.Contains(',') && t.Contains('.')) return false;
        if (t.Count(c => c is ',' or '.') > 1) return false;
        return decimal.TryParse(t.Replace(',', '.'), NumberStyles.AllowDecimalPoint, CultureInfo.InvariantCulture, out valor)
               && valor > 0 && valor < 1_000_000;
    }

    public static string Formatar(decimal valor) => valor.ToString("0.##", CultureInfo.CurrentCulture);
}
