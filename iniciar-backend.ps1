# Arranca el backend de EVENTRIX con Stripe en modo de PRUEBA y correo por Gmail.
# Uso (desde la carpeta EVENTRIX):  .\iniciar-backend.ps1
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "backend\eventrix-api")

# Reglas de negocio acordadas: comision de EVENTRIX 10 % y anticipo 50 % (habilita chat y visitas).
$env:EVENTRIX_COMISION_PCT = "10"
$env:EVENTRIX_ANTICIPO_PCT = "50"

function Pedir($nombre, $prefijo, $obligatoria) {
    $actual = [Environment]::GetEnvironmentVariable($nombre, "Process")
    if (-not $actual) { $actual = [Environment]::GetEnvironmentVariable($nombre, "User") }
    if ($actual -and $actual -like "$prefijo*" -and $actual -notlike "*...") {
        [Environment]::SetEnvironmentVariable($nombre, $actual, "Process")
        return
    }
    $s = Read-Host "Pega tu $nombre ($prefijo...)" -AsSecureString
    $v = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
    $v = ($v + "").Trim()
    if ($obligatoria -and -not $v.StartsWith($prefijo)) { throw "$nombre debe empezar por $prefijo" }
    if ($v) {
        [Environment]::SetEnvironmentVariable($nombre, $v, "Process")
        [Environment]::SetEnvironmentVariable($nombre, $v, "User")
    }
}

# Correo (Gmail): se pide una sola vez y queda guardado para tu usuario de Windows.
function PedirGmail($nombre, $texto, $secreto) {
    $v = [Environment]::GetEnvironmentVariable($nombre, "Process")
    if (-not $v) { $v = [Environment]::GetEnvironmentVariable($nombre, "User") }
    if (-not $v) {
        if ($secreto) {
            $s = Read-Host $texto -AsSecureString
            $v = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
        } else {
            $v = Read-Host $texto
        }
        $v = ($v + "").Trim()
        if ($secreto) { $v = $v -replace "\s", "" }
        if ($v) { [Environment]::SetEnvironmentVariable($nombre, $v, "User") }
    }
    if ($v) { [Environment]::SetEnvironmentVariable($nombre, $v, "Process") }
}


# Datos base del backend: se piden una sola vez y quedan guardados para tu usuario de Windows.
function PedirBase($nombre, $texto, $secreto, $porDefecto) {
    $v = [Environment]::GetEnvironmentVariable($nombre, "Process")
    if (-not $v) { $v = [Environment]::GetEnvironmentVariable($nombre, "User") }
    if (-not $v) {
        if ($secreto) {
            $s = Read-Host $texto -AsSecureString
            $v = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
        } else {
            $v = Read-Host $texto
        }
        $v = ($v + "").Trim()
        if (-not $v) { $v = $porDefecto }
        if ($v) { [Environment]::SetEnvironmentVariable($nombre, $v, "User") }
    }
    if ($v) { [Environment]::SetEnvironmentVariable($nombre, $v, "Process") }
}
PedirBase "DB_PASSWORD" "Contrasena de MySQL (usuario root)" $true ""
PedirBase "JWT_SECRET" "Clave secreta JWT (Enter para generar una automatica)" $true ([Guid]::NewGuid().ToString("N") + [Guid]::NewGuid().ToString("N"))
PedirBase "GOOGLE_CLIENT_ID" "Google Client ID (Enter para omitir)" $false "no-configurado"

Pedir "STRIPE_SECRET_KEY" "sk_test_" $true
Write-Host "El secreto del webhook es opcional para probar (Enter para omitir)." -ForegroundColor Yellow
Pedir "STRIPE_WEBHOOK_SECRET" "whsec_" $false

PedirGmail "GMAIL_USERNAME" "Correo Gmail que envia los mensajes de EVENTRIX (Enter para omitir)" $false
if ([Environment]::GetEnvironmentVariable("GMAIL_USERNAME", "Process")) {
    PedirGmail "GMAIL_APP_PASSWORD" "Contrasena de APLICACION de Gmail (16 letras)" $true
    Write-Host "Correo configurado con $([Environment]::GetEnvironmentVariable('GMAIL_USERNAME','Process'))." -ForegroundColor Green
} else {
    Write-Host "AVISO: sin Gmail configurado NO se enviaran correos (recuperar contrasena, proveedores, facturas)." -ForegroundColor Red
}

Write-Host "Iniciando backend (puede tardar unos minutos la primera vez)..." -ForegroundColor Cyan
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Xmx768m"
