# EVENTRIX - Pruebas del ciclo CIC-02 (Plan de Calidad ADSO-QA-01)
# Cubre: CP-007 doble reserva, CP-009 varios proveedores, CP-011 invitados y mesas, PERF-002 (200 invitados).
# Uso (desde la carpeta raíz EVENTRIX, con el backend corriendo):
#   powershell -ExecutionPolicy Bypass -File .\pruebas\Ejecutar_pruebas_CIC02.ps1
# Pide el correo y la clave de un CLIENTE y de un PROVEEDOR que ya existan. No guarda claves ni tokens.
# Crea eventos "ZZ-PRUEBA" y los borra al final. OJO: CP-007 confirma una reserva de prueba sobre un servicio
# del proveedor y por eso ese servicio pierde 3 fechas habilitadas (la última fecha habilitada y las dos vecinas).
$ErrorActionPreference = 'Continue'
$base = Read-Host 'URL del backend (Enter = http://localhost:8080)'
if ([string]::IsNullOrWhiteSpace($base)) { $base = 'http://localhost:8080' }
$base = $base.Trim().TrimEnd('/')
if ($base -match ':5173|:5174|:3000') { Write-Host 'Esa es la dirección de la PÁGINA. Usa la del backend: http://localhost:8080' -ForegroundColor Yellow; $base = 'http://localhost:8080' }
$estado = $null; try { $estado = Invoke-WebRequest -Uri "$base/api/auth/estado" -UseBasicParsing -TimeoutSec 10 } catch {}
if (-not $estado) { Write-Host "No se pudo conectar con el backend en $base. Enciéndelo y vuelve a intentar." -ForegroundColor Red; exit 1 }

function Pedir($rol) {
  $c = Read-Host "Correo del $rol"
  $s = Read-Host "Clave del $rol" -AsSecureString
  $p = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))
  return @{ correo = $c; clave = $p }
}
$cuentas = @{ cliente = (Pedir 'CLIENTE'); proveedor = (Pedir 'PROVEEDOR') }

$resultados = New-Object System.Collections.ArrayList
function Llamar($metodo, $ruta, $token, $cuerpo) {
  $h = @{}; if ($token) { $h['Authorization'] = "Bearer $token" }
  $sw = [Diagnostics.Stopwatch]::StartNew()
  $codigo = 0; $texto = ''
  try {
    $a = @{ Uri = "$base$ruta"; Method = $metodo; Headers = $h; UseBasicParsing = $true; TimeoutSec = 60 }
    if ($null -ne $cuerpo) { $a.Body = [Text.Encoding]::UTF8.GetBytes(($cuerpo | ConvertTo-Json -Depth 6 -Compress)); $a.ContentType = 'application/json; charset=utf-8' }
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
function Esperar($id, $caso, $r, [int[]]$validos) {
  $bien = ($validos -contains $r.Codigo)
  Registrar $id $caso ($validos -join '/') $r.Codigo $bien $r.Ms
  if (-not $bien -and $r.Texto) { $t = "$($r.Texto)"; if ($t.Length -gt 220) { $t = $t.Substring(0,220) }; Write-Host "      Respuesta del servidor: $t" -ForegroundColor DarkYellow }
  return $r
}
function Letras([int]$n) { $s = ''; do { $s = [string][char][int](65 + ($n % 26)) + $s; $n = [int][math]::Floor($n / 26) } while ($n -gt 0); return $s }
function Json($r) { try { return ($r.Texto | ConvertFrom-Json) } catch { return $null } }
function CrearEvento($tok, $nombre, $fecha, $invitados) {
  $r = Llamar 'POST' '/api/v1/eventos' $tok @{ nombre = $nombre; tipo = 'Boda'; fecha = $fecha; numInvitados = $invitados; presupuesto = 2000000; ubicacion = 'Calle 72 # 45-30' }
  if ($r.Codigo -eq 201) { return [int](Json $r).idEvento }
  return $null
}

$tok = @{}
foreach ($rol in 'cliente','proveedor') {
  $r = Llamar 'POST' '/api/auth/login' $null $cuentas[$rol]
  [void](Esperar 'CP-001' "Inicio de sesión válido ($rol)" $r @(200))
  if ($r.Codigo -eq 200) { $tok[$rol] = (Json $r).token }
}
if (-not $tok.cliente -or -not $tok.proveedor) { Write-Host 'No se pudo iniciar sesión con las dos cuentas. Revisa correos y claves.' -ForegroundColor Red; exit 1 }
$eventosPrueba = New-Object System.Collections.ArrayList

# ---------- CP-011 Invitados y mesas  +  PERF-002 (200 invitados) ----------
$ev = CrearEvento $tok.cliente 'ZZ-PRUEBA invitados' (Get-Date).AddDays(75).ToString('yyyy-MM-dd') 250
if ($ev) {
  [void]$eventosPrueba.Add($ev)
  $r = Esperar 'CP-011' 'Agregar 3 mesas de 10 personas' (Llamar 'POST' "/api/invitados/eventos/$ev/mesas" $tok.cliente @{ cantidad = 3; capacidad = 10 }) @(200)
  $mesas = @(Json $r)
  $mesa = $mesas | Select-Object -Last 1
  $idMesa = if ($mesa.id_mesa) { $mesa.id_mesa } else { $mesa.idMesa }
  $i1 = Esperar 'CP-011' 'Registrar invitado con datos válidos' (Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = 'Invitado Prueba Uno'; correo = 'invitado1@ejemplo.test'; telefono = '3001234567'; restriccionDietetica = 'Vegetariano'; idMesa = $idMesa }) @(201)
  [void](Esperar 'CP-011' 'Invitado sin nombre es rechazado' (Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = ''; correo = 'x@ejemplo.test' }) @(400))
  [void](Esperar 'CP-011' 'Estado RSVP inválido es rechazado' (Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = 'Invitado Prueba Dos'; correo = 'invitado2@ejemplo.test'; telefono = '3001234568'; estadoRsvp = 'Quizas' }) @(400))
  if ($i1.Codigo -eq 201) {
    $idInv = (Json $i1).idInvitado
    [void](Esperar 'CP-011' 'Confirmar asistencia (RSVP)' (Llamar 'PATCH' "/api/invitados/eventos/$ev/invitados/$idInv/rsvp" $tok.cliente @{ estadoRsvp = 'Confirmado' }) @(200))
    $mesa1 = @(Json (Llamar 'GET' "/api/invitados/eventos/$ev/mesas" $tok.cliente $null))[0]
    $idMesa1 = if ($mesa1.id_mesa) { $mesa1.id_mesa } else { $mesa1.idMesa }
    [void](Esperar 'CP-011' 'Cambiar el invitado a otra mesa' (Llamar 'PATCH' "/api/invitados/eventos/$ev/invitados/$idInv/mesa" $tok.cliente @{ idMesa = $idMesa1 }) @(200))
  }
  # Mesa llena: una mesa de capacidad 1 no admite un segundo invitado
  $r = Llamar 'POST' "/api/invitados/eventos/$ev/mesas" $tok.cliente @{ cantidad = 1; capacidad = 1 }
  $chica = @(Json $r) | Select-Object -Last 1
  $idChica = if ($chica.id_mesa) { $chica.id_mesa } else { $chica.idMesa }
  [void](Esperar 'CP-011' 'Primer invitado en mesa de capacidad 1' (Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = 'Invitado Mesa Uno'; correo = 'm1@ejemplo.test'; telefono = '3001234569'; idMesa = $idChica }) @(201))
  [void](Esperar 'CP-011' 'Segundo invitado en mesa llena es rechazado' (Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = 'Invitado Mesa Dos'; correo = 'm2@ejemplo.test'; telefono = '3001234570'; idMesa = $idChica }) @(409,400))
  [void](Esperar 'CP-011' 'Proveedor NO accede a los invitados del evento' (Llamar 'GET' "/api/invitados/eventos/$ev/invitados" $tok.proveedor $null) @(403,404))
  # PERF-002: 200 invitados y listado
  $ok = 0; $primerError = $null
  foreach ($k in 1..200) {
    $q = Llamar 'POST' "/api/invitados/eventos/$ev/invitados" $tok.cliente @{ nombre = ("Invitado Carga " + (Letras $k)); correo = "carga$k@ejemplo.test"; telefono = ('3' + ('{0:D9}' -f (101234567 + $k * 7))) }
    if ($q.Codigo -eq 201) { $ok++ } elseif (-not $primerError) { $primerError = "$($q.Codigo) $($q.Texto)" }
  }
  if ($primerError) { Write-Host "      Primer error al registrar: $primerError" -ForegroundColor DarkYellow }
  Registrar 'PERF-002' 'Registro de 200 invitados sin errores' '200 registrados' "$ok registrados" ($ok -eq 200) 0
  $lst = Llamar 'GET' "/api/invitados/eventos/$ev/invitados" $tok.cliente $null
  $n = @(Json $lst).Count
  Registrar 'PERF-002' 'Listado de invitados con 200 registros responde en menos de 2000 ms' '< 2000 ms y >= 200 filas' "$($lst.Ms) ms, $n filas" (($lst.Codigo -eq 200) -and ($lst.Ms -lt 2000) -and ($n -ge 200)) $lst.Ms
} else { Registrar 'CP-011' 'No se pudo crear el evento de prueba' '201' 'error' $false 0 }

# ---------- CP-009 Servicios de varios proveedores en un mismo evento ----------
$catTodo = @(Json (Llamar 'GET' '/api/servicios/catalogo' $tok.cliente $null))
Write-Host ("Catálogo: {0} servicios en total" -f $catTodo.Count) -ForegroundColor DarkGray
$cat = $catTodo | Where-Object { $_.fechasDisponibles -gt 0 } | Select-Object -First 25
$par = $null
Write-Host ("Catálogo con fechas: {0} servicios de {1} proveedores" -f @($cat).Count, @($cat | Select-Object -ExpandProperty idProveedor -Unique).Count) -ForegroundColor DarkGray
foreach ($a in $cat) {
  foreach ($b in $cat) {
    if ($a.idProveedor -eq $b.idProveedor) { continue }
    $da = @((Json (Llamar 'GET' "/api/servicios/$($a.idServicio)/disponibilidad" $tok.cliente $null)).habilitadas)
    $db = @((Json (Llamar 'GET' "/api/servicios/$($b.idServicio)/disponibilidad" $tok.cliente $null)).habilitadas)
    $comun = @($da | Where-Object { $db -contains $_ -and ([datetime]$_) -gt (Get-Date).AddDays(2) }) | Select-Object -First 1
    if ($comun) { $par = @{ a = $a; b = $b; fecha = $comun }; break }
  }
  if ($par) { break }
}
if ($par) {
  $ev9 = CrearEvento $tok.cliente 'ZZ-PRUEBA multiproveedor' $par.fecha 80
  if ($ev9) {
    [void]$eventosPrueba.Add($ev9)
    $r = Llamar 'POST' '/api/solicitudes-servicio' $tok.cliente @{ idEvento = $ev9; items = @(@{ idServicio = $par.a.idServicio; cantidad = 1 }, @{ idServicio = $par.b.idServicio; cantidad = 1 }) }
    $creadas = @(Json $r)
    Registrar 'CP-009' 'Dos servicios de proveedores distintos generan dos solicitudes' '2 solicitudes PENDIENTE' "$($creadas.Count) solicitudes, código $($r.Codigo)" (($r.Codigo -eq 200) -and ($creadas.Count -eq 2) -and (@($creadas | Where-Object { $_.estado -eq 'PENDIENTE' }).Count -eq 2)) $r.Ms
    Registrar 'CP-009' 'Los dos servicios pertenecen a proveedores distintos' 'proveedores distintos' "$($par.a.idProveedor) y $($par.b.idProveedor)" ($par.a.idProveedor -ne $par.b.idProveedor) 0
    [void](Esperar 'CP-009' 'Repetir el mismo servicio en el evento es rechazado' (Llamar 'POST' '/api/solicitudes-servicio' $tok.cliente @{ idEvento = $ev9; items = @(@{ idServicio = $par.a.idServicio; cantidad = 1 }) }) @(400))
    foreach ($c in $creadas) { [void](Esperar 'CP-009' "Cancelar solicitud de prueba $($c.codigo)" (Llamar 'PATCH' "/api/solicitudes-servicio/$($c.idSolicitud)/cancelar" $tok.cliente @{ motivo = 'Prueba automática CP-009' }) @(200)) }
  } else { Registrar 'CP-009' 'No se pudo crear el evento de prueba' '201' 'error' $false 0 }
} else { Registrar 'CP-009' 'Se encontró un par de servicios de proveedores distintos con una fecha en común' 'par encontrado' 'no hay par' $false 0 }

# ---------- CP-007 Prevención de doble reserva ----------
$miosTodo = @(Json (Llamar 'GET' '/api/servicios/mios' $tok.proveedor $null))
Write-Host ("Servicios del proveedor: {0} en total, {1} activos y disponibles" -f $miosTodo.Count, @($miosTodo | Where-Object { $_.activo -and $_.disponible }).Count) -ForegroundColor DarkGray
$mios = $miosTodo | Where-Object { $_.fechasDisponibles -gt 0 -and $_.activo -and $_.disponible }
$srv = $mios | Select-Object -First 1
Write-Host ("Servicios del proveedor con fechas habilitadas: {0}" -f @($mios).Count) -ForegroundColor DarkGray
if ($srv) {
  $hab = @((Json (Llamar 'GET' "/api/servicios/$($srv.idServicio)/disponibilidad" $tok.proveedor $null)).habilitadas) | Where-Object { ([datetime]$_) -gt (Get-Date).AddDays(3) }
  $dia = $hab | Select-Object -Last 1
  if ($dia) {
    $e1 = CrearEvento $tok.cliente 'ZZ-PRUEBA doble reserva 1' $dia 60
    $e2 = CrearEvento $tok.cliente 'ZZ-PRUEBA doble reserva 2' $dia 60
    $e3 = CrearEvento $tok.cliente 'ZZ-PRUEBA doble reserva 3' $dia 60
    foreach ($e in @($e1,$e2,$e3)) { if ($e) { [void]$eventosPrueba.Add($e) } }
    if ($e1 -and $e2 -and $e3) {
      $s1 = Json (Llamar 'POST' '/api/solicitudes-servicio' $tok.cliente @{ idEvento = $e1; items = @(@{ idServicio = $srv.idServicio; cantidad = 1 }) })
      $s2 = Json (Llamar 'POST' '/api/solicitudes-servicio' $tok.cliente @{ idEvento = $e2; items = @(@{ idServicio = $srv.idServicio; cantidad = 1 }) })
      $id1 = @($s1)[0].idSolicitud; $id2 = @($s2)[0].idSolicitud
      if ($id1 -and $id2) {
        [void](Esperar 'CP-007' 'El proveedor acepta la primera reserva del día' (Llamar 'PATCH' "/api/solicitudes-servicio/$id1/responder" $tok.proveedor @{ estado = 'CONFIRMADA' }) @(200))
        [void](Esperar 'CP-007' 'La segunda reserva del mismo servicio y día es rechazada' (Llamar 'PATCH' "/api/solicitudes-servicio/$id2/responder" $tok.proveedor @{ estado = 'CONFIRMADA' }) @(400,409))
        [void](Esperar 'CP-007' 'Un tercer cliente ya no puede solicitar ese servicio ese día' (Llamar 'POST' '/api/solicitudes-servicio' $tok.cliente @{ idEvento = $e3; items = @(@{ idServicio = $srv.idServicio; cantidad = 1 }) }) @(400,409))
        # Limpieza: la reservada se cancela con solicitud de cancelación; la pendiente se cancela directo
        [void](Esperar 'CP-007' 'Solicitar la cancelación de la reserva aceptada' (Llamar 'POST' "/api/solicitudes-servicio/$id1/cancelacion" $tok.cliente @{ motivo = 'Prueba automática CP-007 de doble reserva' }) @(200))
        [void](Esperar 'CP-007' 'El proveedor aprueba la cancelación' (Llamar 'PATCH' "/api/solicitudes-servicio/$id1/cancelacion" $tok.proveedor @{ accion = 'ACEPTAR' }) @(200))
        [void](Llamar 'PATCH' "/api/solicitudes-servicio/$id2/cancelar" $tok.cliente @{ motivo = 'Prueba automática CP-007' })
      } else { Registrar 'CP-007' 'No se pudieron crear las dos solicitudes pendientes' '2 solicitudes' 'error' $false 0 }
    } else { Registrar 'CP-007' 'No se pudieron crear los eventos de prueba' '3 eventos' 'error' $false 0 }
  } else { Registrar 'CP-007' 'El servicio tiene una fecha habilitada para la prueba' 'fecha' 'sin fechas' $false 0 }
} else { Registrar 'CP-007' 'El proveedor tiene un servicio activo con fechas habilitadas' 'servicio' 'ninguno' $false 0 }

# ---------- Limpieza ----------
foreach ($id in $eventosPrueba) { [void](Esperar 'LIMPIEZA' "Eliminar evento de prueba $id" (Llamar 'DELETE' "/api/v1/eventos/$id" $tok.cliente $null) @(200,204)) }

$ap = @($resultados | Where-Object { $_.resultado -eq 'APROBADA' }).Count; $fa = @($resultados | Where-Object { $_.resultado -eq 'FALLIDA' }).Count
Write-Host ""; Write-Host "TOTAL: $($resultados.Count) pruebas | APROBADAS: $ap | FALLIDAS: $fa" -ForegroundColor Cyan
$salida = [pscustomobject]@{ fecha = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss'); url = $base; total = $resultados.Count; aprobadas = $ap; fallidas = $fa; pruebas = $resultados }
$archivo = Join-Path (Get-Location) 'resultados_CIC02.json'
$salida | ConvertTo-Json -Depth 5 | Out-File -FilePath $archivo -Encoding utf8
Write-Host "Resultados guardados en: $archivo (no contiene claves ni tokens). Envíamelo." -ForegroundColor Cyan
