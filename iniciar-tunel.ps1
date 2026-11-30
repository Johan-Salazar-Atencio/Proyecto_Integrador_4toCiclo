# PlantIA publica desde esta PC con un tunel gratis de Cloudflare (sin cuenta, sin pagar).
#   powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1          -> arranca todo y muestra la direccion
#   powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1 -Detener -> apaga lo que arranco este script
# La PC debe seguir encendida (y sin suspenderse) mientras alguien use la direccion.
# La direccion https://xxxx.trycloudflare.com cambia cada vez que se reinicia el tunel.
param([switch]$Detener)

$ErrorActionPreference = 'Stop'
$raiz = $PSScriptRoot
$logs = Join-Path $env:TEMP 'plantia-tunel'
$pids = Join-Path $logs 'pids.txt'
New-Item -ItemType Directory -Force $logs | Out-Null

if ($Detener) {
    if (Test-Path $pids) {
        foreach ($id in Get-Content $pids) {
            # taskkill /T apaga tambien los hijos (java de Maven, node de npx...)
            taskkill /PID $id /T /F 2>$null | Out-Null
        }
        Remove-Item $pids
        Write-Host 'PlantIA y el tunel apagados.'
    } else {
        Write-Host 'No hay nada arrancado por este script.'
    }
    return
}

function Test-Url($url) {
    try { (Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 3).StatusCode -eq 200 } catch { $false }
}

function Start-Oculto($nombre, $exe, $argumentos, $carpeta) {
    $p = Start-Process -FilePath $exe -ArgumentList $argumentos -WorkingDirectory $carpeta -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logs "$nombre.log") -RedirectStandardError (Join-Path $logs "$nombre.err.log") -PassThru
    Add-Content $pids $p.Id
    Write-Host "  $nombre arrancando (PID $($p.Id))"
}

Write-Host '== PostgreSQL (5432) =='
if (-not (Test-NetConnection 127.0.0.1 -Port 5432 -InformationLevel Quiet -WarningAction SilentlyContinue)) {
    throw 'PostgreSQL no responde en 5432. Inicia el servicio de PostgreSQL de Windows y vuelve a ejecutar.'
}
Write-Host '  OK'

Write-Host '== Django (8000) =='
if (Test-Url 'http://127.0.0.1:8000/api/health') { Write-Host '  ya estaba encendido' } else {
    $env:DB_PORT = '5432'; $env:DB_HOST = '127.0.0.1'; $env:PYTHONIOENCODING = 'utf-8'
    $dj = Join-Path $raiz 'backend-django'
    Start-Oculto 'django' (Join-Path $dj '.venv\Scripts\python.exe') 'manage.py runserver 127.0.0.1:8000 --noreload' $dj
}

Write-Host '== Spring Boot (8080) =='
if (Test-Url 'http://127.0.0.1:8080/api/health') { Write-Host '  ya estaba encendido' } else {
    # Maven Wrapper del proyecto (descarga Maven solo la primera vez); si no, el de ~/.m2 o el del PATH
    $mvn = Join-Path $raiz 'backend-spring-boot\mvnw.cmd'
    if (-not (Test-Path $mvn)) { $mvn = Get-ChildItem "$env:USERPROFILE\.m2\wrapper\dists" -Recurse -Filter mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1 | ForEach-Object FullName }
    if (-not $mvn) { $mvn = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source }
    if (-not $mvn) { throw 'Falta Maven: usa backend-spring-boot\mvnw.cmd (viene en el repositorio)' }
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/plantia?stringtype=unspecified'
    $env:IA_BASE_URL = 'http://127.0.0.1:8000'
    Start-Oculto 'spring' $mvn '-q spring-boot:run "-Dspring-boot.run.jvmArguments=--enable-native-access=ALL-UNNAMED"' (Join-Path $raiz 'backend-spring-boot')
}

Write-Host '== Web (5173) =='
if (Test-Url 'http://127.0.0.1:5173/') { Write-Host '  ya estaba encendida' } else {
    $web = Join-Path $raiz 'frontend-react'
    if (-not (Test-Path (Join-Path $web 'node_modules'))) { & npm.cmd install --prefix $web }
    Start-Oculto 'web' 'npx.cmd' 'vite --host 127.0.0.1 --port 5173' $web
}

Write-Host '== Esperando a que respondan (Spring tarda 30-60 s) =='
$servicios = @('http://127.0.0.1:8000/api/health', 'http://127.0.0.1:8080/api/health', 'http://127.0.0.1:5173/')
for ($i = 0; $i -lt 60; $i++) {
    $caidos = @($servicios | Where-Object { -not (Test-Url $_) })
    if ($caidos.Count -eq 0) { break }
    Start-Sleep -Seconds 3
}
if ($caidos.Count -gt 0) { throw "No responden: $($caidos -join ', '). Mira los logs en $logs" }
Write-Host '  Los 3 servicios responden'

Write-Host '== Tunel de Cloudflare =='
$cf = (Get-Command cloudflared -ErrorAction SilentlyContinue).Source
if (-not $cf) { $cf = "${env:ProgramFiles(x86)}\cloudflared\cloudflared.exe" }
if (-not (Test-Path $cf)) { throw 'Falta cloudflared:  winget install --id Cloudflare.cloudflared' }
$logTunel = Join-Path $logs 'tunel.err.log'
if (Test-Path $logTunel) { Remove-Item $logTunel }
# La web (Vite) ya reenvia /api, /files y /django a Spring y Django: basta con publicar el 5173
# HTTP/2 (TCP 443) en vez de QUIC (UDP 7844): muchas redes de casa e institutos bloquean el UDP
Start-Oculto 'tunel' $cf 'tunnel --no-autoupdate --protocol http2 --url http://127.0.0.1:5173' $raiz

$url = $null
for ($i = 0; $i -lt 40 -and -not $url; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Path $logTunel) {
        $m = Select-String -Path $logTunel -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' | Select-Object -First 1
        if ($m) { $url = $m.Matches[0].Value }
    }
}
if (-not $url) { throw "El tunel no dio direccion. Mira $logTunel" }

Write-Host '  Comprobando la direccion publica...'
$ok = $false
for ($i = 0; $i -lt 20 -and -not $ok; $i++) { Start-Sleep -Seconds 3; $ok = Test-Url "$url/api/health" }

Set-Content (Join-Path $raiz 'tunel-url.txt') $url
try { Set-Clipboard $url } catch { }
Write-Host ''
Write-Host '============================================================'
Write-Host "  PlantIA publica en:  $url"
Write-Host '  (copiada al portapapeles y guardada en tunel-url.txt)'
if (-not $ok) { Write-Host '  Aviso: aun no responde desde fuera; espera 1 minuto y prueba en el navegador.' }
Write-Host "  App movil:  compilar con  -PapiBaseUrl=$url/"
Write-Host '  Para apagar:  powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1 -Detener'
Write-Host '============================================================'
