# EVENTRIX - CONF-002: copia de seguridad y restauración de la base de datos.
# Hace una copia (mysqldump) de TU base eventrix, la restaura en una base TEMPORAL llamada eventrix_restauracion,
# compara tablas, claves foráneas y filas, y borra la temporal. NO modifica tu base eventrix (solo la lee).
# Uso (desde la carpeta raíz EVENTRIX):  powershell -ExecutionPolicy Bypass -File .\pruebas\Probar_restauracion_BD.ps1
param(
  [string]$Usuario = "root",
  [string]$Base = "eventrix",
  [string]$Bin = "C:\Program Files\MySQL\MySQL Server 9.7\bin"
)
$ErrorActionPreference = "Stop"
$Mysql = Join-Path $Bin "mysql.exe"; $Dump = Join-Path $Bin "mysqldump.exe"
if (-not (Test-Path $Mysql) -or -not (Test-Path $Dump)) { throw "No encuentro mysql.exe / mysqldump.exe en $Bin. Pasa la carpeta con -Bin." }
$clave = Read-Host "Contraseña de MySQL ($Usuario)" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($clave)
$claveTexto = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
if ([string]::IsNullOrEmpty($claveTexto)) {
  Write-Host "La consola no recibió la contraseña oculta. Escríbela otra vez (se verá en pantalla; es solo en tu computador)." -ForegroundColor Yellow
  $claveTexto = Read-Host "Contraseña de MySQL ($Usuario)"
}
if ([string]::IsNullOrEmpty($claveTexto)) { throw "No se escribió ninguna contraseña." }
# La clave se pasa con un archivo de opciones temporal que se borra al final.
$cfg = Join-Path $env:TEMP ("eventrix_mysql_" + [guid]::NewGuid().ToString("N") + ".cnf")
$claveCnf = $claveTexto.Replace('\', '\\').Replace('"', '\"')
[IO.File]::WriteAllText($cfg, "[client]`r`nuser=$Usuario`r`npassword=`"$claveCnf`"`r`n", (New-Object Text.UTF8Encoding($false)))
$claveTexto = $null
$temporal = "eventrix_restauracion"
$copia = Join-Path $env:TEMP "eventrix_copia_restauracion.sql"
function Sql($texto) { & $Mysql "--defaults-extra-file=$cfg" -N -e $texto }
function Num($texto) { [int](Sql $texto) }
try {
  [void](Sql "SELECT 1;")
  if ($LASTEXITCODE -ne 0) { throw "No se pudo iniciar sesión en MySQL con el usuario $Usuario. Revisa la contraseña." }
  $err = 0
  Sql "DROP DATABASE IF EXISTS ``$temporal``; CREATE DATABASE ``$temporal`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
  # Tablas obsoletas (zz_obsoleta_*) no forman parte de la copia
  $ignorar = @(Sql "SELECT CONCAT('--ignore-table=$Base.', table_name) FROM information_schema.tables WHERE table_schema='$Base' AND table_name LIKE 'zz\_obsoleta\_%';")
  $reloj = [Diagnostics.Stopwatch]::StartNew()
  Write-Host ">> Copia de seguridad de $Base" -ForegroundColor Cyan
  & $Dump "--defaults-extra-file=$cfg" --routines --triggers --single-transaction --set-gtid-purged=OFF --default-character-set=utf8mb4 "--result-file=$copia" @ignorar $Base
  if ($LASTEXITCODE -ne 0) { $err++; Write-Host "   la copia falló" -ForegroundColor Red }
  $mb = [math]::Round((Get-Item $copia).Length / 1MB, 2)
  Write-Host ">> Restauración en $temporal ($mb MB)" -ForegroundColor Cyan
  Get-Content -Raw -Encoding UTF8 $copia | & $Mysql "--defaults-extra-file=$cfg" $temporal
  if ($LASTEXITCODE -ne 0) { $err++; Write-Host "   la restauración falló" -ForegroundColor Red }
  $reloj.Stop()
  $q = { param($bd) "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$bd' AND table_type='BASE TABLE' AND table_name NOT LIKE 'zz\_obsoleta\_%';" }
  $f = { param($bd) "SELECT COUNT(*) FROM information_schema.table_constraints WHERE table_schema='$bd' AND constraint_type='FOREIGN KEY' AND table_name NOT LIKE 'zz\_obsoleta\_%';" }
  $tReal = Num (& $q $Base); $tRest = Num (& $q $temporal)
  $fReal = Num (& $f $Base); $fRest = Num (& $f $temporal)
  # Filas de tablas clave (se comparan una a una)
  $claves = @('usuario','evento','servicio','solicitud_servicio','pago_servicio','invitado','mesa')
  $difFilas = @(); $detalle = @()
  foreach ($t in $claves) {
    $existe = Num "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$Base' AND table_name='$t';"
    if ($existe -eq 0) { continue }
    $a = Num "SELECT COUNT(*) FROM ``$Base``.``$t``;"; $b = Num "SELECT COUNT(*) FROM ``$temporal``.``$t``;"
    $detalle += "$t=$a/$b"; if ($a -ne $b) { $difFilas += $t }
  }
  $seg = [math]::Round($reloj.Elapsed.TotalSeconds, 1)
  $ok = ($err -eq 0) -and ($seg -lt 300) -and ($tRest -gt 0) -and ($tReal -eq $tRest) -and ($fReal -eq $fRest) -and ($difFilas.Count -eq 0)
  Write-Host ""
  Write-Host ("Tablas: real {0} / restaurada {1} | Claves foráneas: real {2} / restaurada {3}" -f $tReal, $tRest, $fReal, $fRest)
  Write-Host ("Filas (real/restaurada): {0}" -f ($detalle -join '  '))
  Write-Host ("CONF-002: {0}  | tiempo {1} s (meta < 300 s) | tamaño de la copia {2} MB | errores {3}" -f ($(if ($ok) {'APROBADA'} else {'FALLIDA'})), $seg, $mb, $err) -ForegroundColor ($(if ($ok) {'Green'} else {'Red'}))
  [pscustomobject]@{ fecha = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss'); id = 'CONF-002'; resultado = $(if ($ok) {'APROBADA'} else {'FALLIDA'}); segundos = $seg; copiaMB = $mb; errores = $err; tablasReal = $tReal; tablasRestauradas = $tRest; fkReal = $fReal; fkRestauradas = $fRest; filas = ($detalle -join '; ') } |
    ConvertTo-Json | Out-File (Join-Path (Get-Location) 'resultados_CONF002.json') -Encoding utf8
} finally {
  try { Sql "DROP DATABASE IF EXISTS ``$temporal``;" } catch {}
  Remove-Item $cfg -Force -ErrorAction SilentlyContinue
  Remove-Item $copia -Force -ErrorAction SilentlyContinue
}
Write-Host "Listo. La base temporal y la copia se borraron. Envíame el resultado de arriba." -ForegroundColor Cyan
