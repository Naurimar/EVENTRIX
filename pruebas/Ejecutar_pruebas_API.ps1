# EVENTRIX - Ejecutor de pruebas de API (Plan de Calidad ADSO-QA-01)
# Uso (desde la carpeta raíz EVENTRIX, con el backend corriendo):
#   powershell -ExecutionPolicy Bypass -File .\pruebas\Ejecutar_pruebas_API.ps1
# Pide el correo y la clave de TRES cuentas que ya existan: administrador, cliente y proveedor.
# No guarda claves ni tokens. Crea eventos de prueba "ZZ-PRUEBA" y los borra al final.
$ErrorActionPreference = 'Continue'
$base = Read-Host 'URL del backend (Enter = http://localhost:8080)'
if ([string]::IsNullOrWhiteSpace($base)) { $base = 'http://localhost:8080' }
$base = $base.Trim().TrimEnd('/')
if ($base -match ':5173|:5174|:3000') { Write-Host 'Esa es la dirección de la PÁGINA. Usa la del backend: http://localhost:8080' -ForegroundColor Yellow; $base = 'http://localhost:8080' }
if ($base -match '#') { $base = ($base -split '#')[0].TrimEnd('/') }
$estado = $null; try { $estado = Invoke-WebRequest -Uri "$base/api/auth/estado" -UseBasicParsing -TimeoutSec 10 } catch {}
if (-not $estado) { Write-Host "No se pudo conectar con el backend en $base. Enciéndelo y vuelve a intentar." -ForegroundColor Red; exit 1 }

function Pedir($rol) {
  $c = Read-Host "Correo del $rol"
  $s = Read-Host "Clave del $rol" -AsSecureString
  $p = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
  return @{ correo = $c; clave = $p }
}
$cuentas = @{ admin = (Pedir 'ADMINISTRADOR'); cliente = (Pedir 'CLIENTE'); proveedor = (Pedir 'PROVEEDOR') }

$resultados = New-Object System.Collections.ArrayList
function Llamar($metodo, $ruta, $token, $cuerpo) {
  $h = @{}; if ($token) { $h['Authorization'] = "Bearer $token" }
  $sw = [Diagnostics.Stopwatch]::StartNew()
  $codigo = 0; $texto = ''
  try {
    $a = @{ Uri = "$base$ruta"; Method = $metodo; Headers = $h; UseBasicParsing = $true; TimeoutSec = 30 }
    if ($null -ne $cuerpo) { $a.Body = ($cuerpo | ConvertTo-Json -Depth 6 -Compress); $a.ContentType = 'application/json; charset=utf-8' }
    $r = Invoke-WebRequest @a
    $codigo = [int]$r.StatusCode; $texto = $r.Content
  } catch {
    if ($_.Exception.Response) {
      $codigo = [int]$_.Exception.Response.StatusCode
      try { $sr = New-Object IO.StreamReader($_.Exception.Response.GetResponseStream()); $texto = $sr.ReadToEnd() } catch {}
    } else { $codigo = -1; $texto = $_.Exception.Message }
  }
  $sw.Stop()
  return [pscustomobject]@{ Codigo = $codigo; Texto = $texto; Ms = [int]$sw.ElapsedMilliseconds }
}
function Registrar($id, $caso, $esperado, $obtenido, $ok, $ms) {
  $est = if ($ok) { 'APROBADA' } else { 'FALLIDA' }
  [void]$resultados.Add([pscustomobject]@{ id = $id; caso = $caso; esperado = "$esperado"; obtenido = "$obtenido"; resultado = $est; ms = $ms })
  $color = if ($ok) { 'Green' } else { 'Red' }
  Write-Host ("[{0}] {1} - {2} (esperado {3}, obtenido {4}, {5} ms)" -f $est, $id, $caso, $esperado, $obtenido, $ms) -ForegroundColor $color
}
function Esperar($id, $caso, $r, [int[]]$validos) { Registrar $id $caso ($validos -join '/') $r.Codigo ($validos -contains $r.Codigo) $r.Ms }

# ---------- Autenticación ----------
$tok = @{}
foreach ($rol in 'admin','cliente','proveedor') {
  $r = Llamar 'POST' '/api/auth/login' $null $cuentas[$rol]
  Esperar 'CP-001' "Inicio de sesión válido ($rol)" $r @(200)
  if ($r.Codigo -eq 200) { $tok[$rol] = ($r.Texto | ConvertFrom-Json).token }
}
$malo = Llamar 'POST' '/api/auth/login' $null @{ correo = $cuentas.cliente.correo; clave = 'ClaveIncorrecta99' }
Esperar 'CP-001' 'Clave incorrecta es rechazada' $malo @(400,401,403)
$vacio = Llamar 'POST' '/api/auth/login' $null @{ correo = ''; clave = '' }
Esperar 'CP-001' 'Credenciales vacías son rechazadas' $vacio @(400,401)
$sqli = Llamar 'POST' '/api/auth/login' $null @{ correo = "' OR '1'='1' -- "; clave = "' OR '1'='1" }
Esperar 'SEC-002' 'Inyección SQL en el inicio de sesión no autentica' $sqli @(400,401,403)
$sinTok = Llamar 'GET' '/api/v1/eventos' $null $null
Esperar 'SEC-001' 'Ruta protegida sin token responde 401/403' $sinTok @(401,403)
$tokFalso = Llamar 'GET' '/api/v1/eventos' 'abc.def.ghi' $null
Esperar 'SEC-001' 'Token falso es rechazado' $tokFalso @(401,403)

# ---------- Roles (CP-002) ----------
if ($tok.cliente) {
  Esperar 'CP-002' 'Cliente NO accede al listado de clientes (solo administrador)' (Llamar 'GET' '/api/v1/clientes' $tok.cliente $null) @(403)
  Esperar 'CP-002' 'Cliente NO accede a reportes (solo administrador)' (Llamar 'GET' '/api/reportes/resumen' $tok.cliente $null) @(403)
}
if ($tok.proveedor) {
  Esperar 'CP-002' 'Proveedor NO accede al listado de clientes (solo administrador)' (Llamar 'GET' '/api/v1/clientes' $tok.proveedor $null) @(403)
  Esperar 'CP-002' 'Proveedor NO accede a reportes (solo administrador)' (Llamar 'GET' '/api/reportes/resumen' $tok.proveedor $null) @(403)
  Esperar 'CP-002' 'Proveedor NO crea eventos' (Llamar 'POST' '/api/v1/eventos' $tok.proveedor @{ nombre='ZZ-PRUEBA rol'; tipo='Boda'; fecha=(Get-Date).AddDays(40).ToString('yyyy-MM-dd') }) @(403)
  Esperar 'CP-002' 'Proveedor accede a sus servicios' (Llamar 'GET' '/api/servicios/mios' $tok.proveedor $null) @(200)
}
if ($tok.admin) {
  Esperar 'CP-002' 'Administrador accede al listado de clientes' (Llamar 'GET' '/api/v1/clientes' $tok.admin $null) @(200)
  Esperar 'CP-002' 'Administrador accede a reportes' (Llamar 'GET' '/api/reportes/resumen' $tok.admin $null) @(200)
  Esperar 'CP-008' 'Administrador accede a tesorería (movimientos)' (Llamar 'GET' '/api/tesoreria/movimientos' $tok.admin $null) @(200)
  Esperar 'CP-008' 'Administrador accede a comisiones' (Llamar 'GET' '/api/tesoreria/comisiones' $tok.admin $null) @(200)
}

# ---------- Eventos (CP-003, CP-004, CP-005) ----------
$creados = @()
if ($tok.cliente) {
  $futura = (Get-Date).AddDays(60).ToString('yyyy-MM-dd')
  foreach ($t in 'Boda','Cumpleaños','Quinceañeros') {
    $r = Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre = "ZZ-PRUEBA $t"; tipo = $t; fecha = $futura; numInvitados = 50; presupuesto = 2000000; ubicacion = 'Calle 72 # 45-30' }
    Esperar 'CP-004' "Crear evento tipo $t" $r @(201)
    if ($r.Codigo -eq 201) { $creados += ($r.Texto | ConvertFrom-Json).idEvento }
  }
  Esperar 'CP-004' 'Tipo "Evento corporativo" es rechazado' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre='ZZ-PRUEBA corp'; tipo='Evento corporativo'; fecha=$futura }) @(400)
  Esperar 'CP-005' 'Fecha pasada es rechazada' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre='ZZ-PRUEBA pasado'; tipo='Boda'; fecha='2020-01-01' }) @(400)
  Esperar 'CP-005' 'Sin fecha es rechazado' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre='ZZ-PRUEBA sinfecha'; tipo='Boda' }) @(400)
  Esperar 'CP-005' 'Nombre vacío es rechazado' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre=' '; tipo='Boda'; fecha=$futura }) @(400)
  Esperar 'CP-005' 'Presupuesto negativo es rechazado' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre='ZZ-PRUEBA neg'; tipo='Boda'; fecha=$futura; presupuesto=-5 }) @(400)
  Esperar 'SEC-003' 'Script (XSS) en el nombre es rechazado' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre='<script>alert(1)</script>'; tipo='Boda'; fecha=$futura }) @(400)
  Esperar 'SEC-002' 'Inyección SQL en el nombre es rechazada' (Llamar 'POST' '/api/v1/eventos' $tok.cliente @{ nombre="x'; DROP TABLE evento;--"; tipo='Boda'; fecha=$futura }) @(400)
  $lista = Llamar 'GET' '/api/v1/eventos' $tok.cliente $null
  Esperar 'CP-003' 'Cliente lista sus eventos' $lista @(200)
  if ($creados.Count -gt 0) {
    Esperar 'CP-003' 'Cliente consulta un evento propio' (Llamar 'GET' "/api/v1/eventos/$($creados[0])" $tok.cliente $null) @(200)
    if ($tok.proveedor) { Esperar 'SEC-004' 'Proveedor NO lee el evento de un cliente' (Llamar 'GET' "/api/v1/eventos/$($creados[0])" $tok.proveedor $null) @(403,404) }
  }
  Esperar 'CP-003' 'Notificaciones del cliente' (Llamar 'GET' '/api/notificaciones' $tok.cliente $null) @(200)
  Esperar 'CP-006' 'Catálogo de servicios visible al cliente' (Llamar 'GET' '/api/servicios/catalogo' $tok.cliente $null) @(200)
  Esperar 'CP-006' 'Solicitudes del cliente (mis eventos)' (Llamar 'GET' '/api/solicitudes-servicio/mis-eventos' $tok.cliente $null) @(200)
  foreach ($id in $creados) { Esperar 'CP-003' "Eliminar evento de prueba $id" (Llamar 'DELETE' "/api/v1/eventos/$id" $tok.cliente $null) @(200,204) }
}
if ($tok.proveedor) { Esperar 'CP-007' 'Proveedor ve solicitudes recibidas' (Llamar 'GET' '/api/solicitudes-servicio/recibidas' $tok.proveedor $null) @(200) }

# ---------- Rendimiento (PERF-001) ----------
if ($tok.cliente) {
  $tiempos = @(); 1..10 | ForEach-Object { $tiempos += (Llamar 'GET' '/api/servicios/catalogo' $tok.cliente $null).Ms }
  $orden = $tiempos | Sort-Object; $p95 = $orden[[math]::Min(9,[math]::Ceiling(0.95*10)-1)]
  Registrar 'PERF-001' 'Catálogo: 10 consultas, percentil 95 menor a 2000 ms' '< 2000 ms' "$p95 ms" ($p95 -lt 2000) $p95
}
$ini = Llamar 'GET' '/api/auth/estado' $null $null
Registrar 'PERF-002' 'Estado del servicio responde en menos de 1000 ms' '< 1000 ms' "$($ini.Ms) ms" ($ini.Ms -lt 1000) $ini.Ms

# ---------- Resumen ----------
$ap = @($resultados | Where-Object { $_.resultado -eq 'APROBADA' }).Count; $fa = @($resultados | Where-Object { $_.resultado -eq 'FALLIDA' }).Count
Write-Host ""; Write-Host "TOTAL: $($resultados.Count) pruebas | APROBADAS: $ap | FALLIDAS: $fa" -ForegroundColor Cyan
$salida = [pscustomobject]@{ fecha = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss'); url = $base; total = $resultados.Count; aprobadas = $ap; fallidas = $fa; pruebas = $resultados }
$archivo = Join-Path (Get-Location) 'resultados_API.json'
$salida | ConvertTo-Json -Depth 5 | Out-File -FilePath $archivo -Encoding utf8
Write-Host "Resultados guardados en: $archivo (no contiene claves ni tokens). Envíamelo para cerrar el documento." -ForegroundColor Cyan
