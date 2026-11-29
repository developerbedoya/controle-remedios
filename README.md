# controle-remedios

App web (ASP.NET Core .NET 10 + Bootstrap) para controlar medicamentos, horários e ingestões.

- `/` — medicamentos, dosagens e horários previstos (e os "sem horário definido", tomados quando necessário)
- `/Registrar` — registrar quando o remédio foi tomado
- `/Relatorio` — exportar ingestões de um período em Excel
- `/Backup` — exportar todo o conteúdo da base em JSON e importar de volta (substitui os dados atuais)

Há também um app Android com as mesmas funções e dados locais (SQLite) em [`android/`](android/README.md).

## Rodar com Docker Compose

```bash
cp .env.example .env    # ajuste as senhas
docker compose up -d --build
```

Acesse `http://SERVIDOR:8080` (porta configurável via `APP_PORT`).

Na primeira subida o MariaDB cria as tabelas a partir de `db/schema.sql`.
Ao iniciar, o app ajusta sozinho bancos criados por versões anteriores (ex.: `Horario` passou a aceitar NULL).
Os dados ficam no volume `db-data`.

Backup:

```bash
docker compose exec db sh -c 'mariadb-dump -uroot -p"$MARIADB_ROOT_PASSWORD" medicamentos' > backup.sql
```

### Usando um banco já existente

Remova o serviço `db` (e o `depends_on`) do `docker-compose.yml` e aponte
`ConnectionStrings__Remedios` para o seu servidor.

## Rodar localmente

```bash
cd src/ControleRemedios
dotnet user-secrets set "ConnectionStrings:Remedios" "Server=localhost;Database=remedios;User ID=...;Password=...;"
dotnet run
```
