# Exporta TU base de datos real (estructura + datos) a un solo archivo para desplegar en otro servidor.
# Es la fuente de verdad: refleja exactamente las tablas que usa el backend (hibernate ddl-auto=validate).
# Uso:  .\base-de-datos\exportar-base-de-datos.ps1
param(
  [string]$Usuario = "root",
  [string]$Base = "eventrix",
  [string]$Bin = "C:\Program Files\MySQL\MySQL Server 9.7\bin"
)
$ErrorActionPreference = "Stop"
$clave = Read-Host "Contraseña de MySQL ($Usuario)" -AsSecureString
$env:MYSQL_PWD = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($clave))
$salida = Join-Path $PSScriptRoot "eventrix_completo.sql"
# Ignora las tablas obsoletas del sistema de pagos anterior.
$ignorar = & "$Bin\mysql.exe" -u $Usuario -N -e "SELECT CONCAT('--ignore-table=$Base.', table_name) FROM information_schema.tables WHERE table_schema='$Base' AND table_name LIKE 'zz\_obsoleta\_%';"
& "$Bin\mysqldump.exe" -u $Usuario --routines --triggers --single-transaction --default-character-set=utf8mb4 --result-file="$salida" @ignorar $Base
if ($LASTEXITCODE -ne 0) { throw "mysqldump falló" }
Remove-Item Env:MYSQL_PWD
Write-Host "Listo: $salida" -ForegroundColor Green
Write-Host "Importa ese archivo en el servidor:  mysql -u root -p eventrix < eventrix_completo.sql"
