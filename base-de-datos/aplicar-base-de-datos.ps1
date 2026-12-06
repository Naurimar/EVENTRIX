# Aplica el esquema base (solo si la base está vacía) y todas las migraciones en orden.
# Registra en la tabla schema_migraciones las migraciones ya aplicadas y solo ejecuta las nuevas.
# Uso:  .\base-de-datos\aplicar-base-de-datos.ps1 [-Usuario root] [-Base eventrix] [-Mysql "ruta\mysql.exe"]
param(
  [string]$Usuario = "root",
  [string]$Base = "eventrix",
  [string]$Mysql = "C:\Program Files\MySQL\MySQL Server 9.7\bin\mysql.exe"
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path $Mysql)) { throw "No encuentro mysql.exe en $Mysql. Pasa la ruta con -Mysql." }
$clave = Read-Host "Contraseña de MySQL ($Usuario)" -AsSecureString
$pw = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($clave))
$env:MYSQL_PWD = $pw

function Ejecutar($archivo) {
  Write-Host ">> $([IO.Path]::GetFileName($archivo))" -ForegroundColor Cyan
  Get-Content -Raw -Encoding UTF8 $archivo | & $Mysql -u $Usuario $Base
  if ($LASTEXITCODE -ne 0) { throw "Falló $archivo" }
}

& $Mysql -u $Usuario -e "CREATE DATABASE IF NOT EXISTS ``$Base`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
$hayTablas = & $Mysql -u $Usuario -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$Base' AND table_name='usuario';"
if ($hayTablas -eq "0") { Ejecutar (Join-Path $PSScriptRoot "00_esquema_base.sql") } else { Write-Host "La base ya existe: se omite el esquema base." -ForegroundColor Yellow }

& $Mysql -u $Usuario $Base -e "CREATE TABLE IF NOT EXISTS schema_migraciones (archivo VARCHAR(120) NOT NULL PRIMARY KEY, aplicada_en DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP);"
$registradas = & $Mysql -u $Usuario $Base -N -e "SELECT COUNT(*) FROM schema_migraciones;"
$ordenadas = Get-ChildItem (Join-Path $PSScriptRoot "migraciones") -Filter "V*.sql" |
  Sort-Object { [int]($_.Name -replace '^V(\d+)__.*','$1') }

# Base creada antes de este control: V10 a V19 ya estaban aplicadas, se registran sin ejecutarlas.
$existeFinanzas = & $Mysql -u $Usuario -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$Base' AND table_name='cuenta_receptora';"
if ($registradas -eq "0" -and $existeFinanzas -ne "0") {
  foreach ($m in $ordenadas) {
    $n = [int]($m.Name -replace '^V(\d+)__.*','$1')
    if ($n -le 19) {
      & $Mysql -u $Usuario $Base -e "INSERT IGNORE INTO schema_migraciones (archivo) VALUES ('$($m.Name)');"
      Write-Host "Ya aplicada: $($m.Name)" -ForegroundColor DarkGray
    }
  }
}

foreach ($m in $ordenadas) {
  $ya = & $Mysql -u $Usuario $Base -N -e "SELECT COUNT(*) FROM schema_migraciones WHERE archivo='$($m.Name)';"
  if ($ya -ne "0") { continue }
  Ejecutar $m.FullName
  & $Mysql -u $Usuario $Base -e "INSERT INTO schema_migraciones (archivo) VALUES ('$($m.Name)');"
}

Remove-Item Env:MYSQL_PWD
Write-Host "Base de datos lista." -ForegroundColor Green
