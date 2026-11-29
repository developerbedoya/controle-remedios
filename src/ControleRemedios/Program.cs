using System.Globalization;
using ControleRemedios.Data;

// Mesmo formato (vírgula decimal, dd/MM/yyyy) no PC e no container
CultureInfo.DefaultThreadCurrentCulture = CultureInfo.DefaultThreadCurrentUICulture = new CultureInfo("pt-BR");

var builder = WebApplication.CreateBuilder(args);

if (string.IsNullOrWhiteSpace(builder.Configuration.GetConnectionString("Remedios")))
    throw new InvalidOperationException(
        "Connection string 'Remedios' não configurada. Use a variável de ambiente " +
        "ConnectionStrings__Remedios (Docker) ou 'dotnet user-secrets set ConnectionStrings:Remedios ...' (desenvolvimento).");

builder.Services.AddRazorPages();
builder.Services.AddSingleton<Repositorio>();

var app = builder.Build();

// Atualiza o schema de bancos antigos (idempotente), para o deploy continuar sendo só "git pull + up --build"
await app.Services.GetRequiredService<Repositorio>().MigrarAsync();

if (!app.Environment.IsDevelopment())
{
    app.UseExceptionHandler("/Error");
}

app.UseRouting();
app.UseAuthorization();

app.MapStaticAssets();
app.MapRazorPages()
   .WithStaticAssets();

app.Run();
