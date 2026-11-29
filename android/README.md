# Controle de Remédios — Android

App Android (Kotlin, minSdk 25 / Android 7.1) com as mesmas funções da versão web,
mas com os dados guardados no próprio aparelho (SQLite).

| Aba        | Equivale a (web)       |
|------------|------------------------|
| Horários   | `/`                    |
| Registrar  | `/Registrar`           |
| Relatório  | `/Relatorio` — salva o `.xlsx` onde você escolher |
| Cadastro   | `/Medicamentos` e `/Medicamentos/Editar` |
| Backup     | `/Backup` — exporta/importa `.json` |

O arquivo de backup tem o **mesmo formato** da versão web: dá para exportar de um e
importar no outro (por exemplo, para levar os dados do servidor para o celular).
A versão 2 do arquivo permite horário nulo ("sem horário definido"); arquivos da versão 1 continuam sendo aceitos.

## Compilar

Precisa do Android SDK (plataforma 37) e de um JDK 17+ (o do Android Studio serve).

```bash
cd android
export JAVA_HOME=~/.local/share/JetBrains/Toolbox/apps/android-studio/jbr   # ou outro JDK
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Ou abra a pasta `android/` no Android Studio.

## Notas

- Banco: `remedios.db` (tabelas iguais às do `db/schema.sql`). O Android inclui o banco
  no backup automático da conta Google; mesmo assim, exporte o `.json` de vez em quando.
- Desinstalar o app apaga os dados.
- `java.time` em API 25 vem do *core library desugaring*.
