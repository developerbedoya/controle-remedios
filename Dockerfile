# Build
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src
COPY src/ControleRemedios/ControleRemedios.csproj src/ControleRemedios/
RUN dotnet restore src/ControleRemedios/ControleRemedios.csproj
COPY src/ src/
RUN dotnet publish src/ControleRemedios/ControleRemedios.csproj -c Release -o /app --no-restore

# Runtime
FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=build /app .
ENV ASPNETCORE_URLS=http://+:8080
EXPOSE 8080
USER $APP_UID
ENTRYPOINT ["dotnet", "ControleRemedios.dll"]
