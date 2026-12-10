<#
.SYNOPSIS
  一键开启「小饿外卖」四端公网 HTTPS 演示隧道（0 成本、免服务器、自带 HTTPS，支持手机真实 GPS 定位）。
.DESCRIPTION
  1. 自动校验四端前端 dist 包（如缺失或传 -Rebuild 自动执行 npm run build:nginx）；
  2. 启动内置零依赖 Node.js 聚合网关（127.0.0.1:8088），统一托管四端静态包并转发 /api、/ws、/uploads、/swagger-ui 到本机 8081；
  3. 默认 auto 模式：优先使用 Cloudflare Quick Tunnel；若遇共享代理节点 429 限流，自动秒切 localhost.run SSH 免费 HTTPS 隧道；
  4. 也可手动指定 -Provider cloudflare 或 -Provider ssh；按 Ctrl+C 退出时自动释放网关端口。
#>
param(
    [int]$LocalPort = 8088,
    [ValidateSet("auto", "cloudflare", "ssh")]
    [string]$Provider = "auto",
    [switch]$Rebuild
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path

function Find-Cloudflared {
    $cmd = Get-Command cloudflared -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        "$env:LOCALAPPDATA\cloudflared\cloudflared.exe",
        "C:\Program Files (x86)\cloudflared\cloudflared.exe",
        "C:\Program Files\cloudflared\cloudflared.exe",
        "$env:LOCALAPPDATA\Microsoft\WinGet\Links\cloudflared.exe"
    )
    foreach ($p in $candidates) {
        if (Test-Path $p) { return $p }
    }
    return $null
}

function Show-Banner([string]$Url, [string]$Channel) {
    Write-Host ""
    Write-Host "=================================================================" -ForegroundColor Green
    Write-Host "  小饿外卖 · 公网 HTTPS 演示地址已就绪（通道：$Channel）" -ForegroundColor Green
    Write-Host "=================================================================" -ForegroundColor Green
    Write-Host "  用户端 H5   : $Url/" -ForegroundColor White
    Write-Host "  骑手端 H5   : $Url/rider/" -ForegroundColor White
    Write-Host "  商户端 Web  : $Url/merchant/" -ForegroundColor White
    Write-Host "  管理端 Web  : $Url/admin/" -ForegroundColor White
    Write-Host "  Swagger 文档: $Url/swagger-ui/index.html" -ForegroundColor Cyan
    Write-Host "=================================================================" -ForegroundColor Green
    Write-Host "  支持手机扫码支付与 HTTPS 真实 GPS 定位；按 Ctrl+C 结束演示并清理。" -ForegroundColor Gray
    Write-Host ""
}

# 1. 检查后端 8081 端口
$backendUp = $false
try {
    $tcp = Test-NetConnection -ComputerName 127.0.0.1 -Port 8081 -WarningAction SilentlyContinue
    $backendUp = $tcp.TcpTestSucceeded
} catch {}
if (-not $backendUp) {
    Write-Host "[提示] 尚未检测到本机 8081 后端服务。请先在 IDEA 或终端启动 WaimaiApplication，否则登录后接口会提示 502。" -ForegroundColor Yellow
} else {
    Write-Host "[OK] 检测到本机后端 127.0.0.1:8081 正在运行" -ForegroundColor Green
}

# 2. 检查四端 dist 静态包
$distFiles = @(
    "$Root\waimai-web\apps\user-h5\dist\index.html",
    "$Root\waimai-web\apps\rider-h5\dist\index.html",
    "$Root\waimai-web\apps\merchant-web\dist\index.html",
    "$Root\waimai-web\apps\admin-web\dist\index.html"
)
$needBuild = $Rebuild.IsPresent -or ($distFiles | Where-Object { -not (Test-Path $_) }).Count -gt 0
if ($needBuild) {
    Write-Host "[构建] 正在执行 npm run build:nginx 生成四端聚合静态包..." -ForegroundColor Cyan
    Push-Location "$Root\waimai-web"
    try {
        npm run build:nginx
        if ($LASTEXITCODE -ne 0) { throw "前端构建失败" }
    } finally {
        Pop-Location
    }
}

# 3. 启动轻量聚合网关 (Node.js)
Write-Host "[启动] 启动本地四端聚合网关 (http://127.0.0.1:$LocalPort)..." -ForegroundColor Cyan
$env:DEMO_PORT = "$LocalPort"
$gwProc = Start-Process -FilePath "node" -ArgumentList "`"$Root\tools\demo_gateway.mjs`"" -PassThru -NoNewWindow
Start-Sleep -Milliseconds 600
if ($gwProc.HasExited) {
    Write-Host "[错误] 本地聚合网关启动失败（端口 $LocalPort 可能已被占用）。" -ForegroundColor Red
    exit 1
}

$prevErrPref = $ErrorActionPreference
$ErrorActionPreference = "Continue"
try {
    $needSshFallback = ($Provider -eq "ssh")

    if ($Provider -in @("auto", "cloudflare")) {
        $cfExe = Find-Cloudflared
        if (-not $cfExe) {
            if ($Provider -eq "cloudflare") {
                Write-Host "[错误] 未找到 cloudflared.exe" -ForegroundColor Red
                exit 1
            }
            Write-Host "[提示] 未检测到 cloudflared，自动切换备用 SSH HTTPS 隧道..." -ForegroundColor Yellow
            $needSshFallback = $true
        } else {
            Write-Host "[启动] 正在尝试 Cloudflare 免费 HTTPS 隧道..." -ForegroundColor Cyan
            $printed = $false
            $hit429 = $false
            & $cfExe tunnel --no-autoupdate --protocol http2 --url "http://127.0.0.1:$LocalPort" 2>&1 | ForEach-Object {
                $line = "$_"
                if ($line -match '429|provisioning failed|failed to request quick Tunnel') {
                    $hit429 = $true
                    Write-Host "[提示] Cloudflare 匿名隧道当前出口 IP 限流或申请失败，准备切换备用通道..." -ForegroundColor Yellow
                } elseif (-not $printed -and $line -notmatch 'ERR|failed|Post\s+"' -and $line -match '(https://(?!api\.)[a-zA-Z0-9-]+\.trycloudflare\.com)') {
                    $printed = $true
                    Show-Banner -Url $Matches[1] -Channel "Cloudflare Tunnel"
                } elseif ($line -match 'ERR|failed|unable') {
                    Write-Host $line -ForegroundColor Yellow
                }
            }
            if (-not $printed -and $Provider -eq "auto") {
                if ($hit429) {
                    Write-Host "[切换] 自动切换至备用免费 HTTPS 隧道 (localhost.run)..." -ForegroundColor Cyan
                } else {
                    Write-Host "[切换] Cloudflare 未能建立连接，自动切换备用 HTTPS 隧道 (localhost.run)..." -ForegroundColor Cyan
                }
                $needSshFallback = $true
            }
        }
    }

    if ($needSshFallback) {
        Write-Host "[启动] 正在建立 localhost.run 免费 HTTPS 公网隧道（按 Ctrl+C 结束演示）..." -ForegroundColor Cyan
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = "ssh"
        $psi.Arguments = "-o StrictHostKeyChecking=no -o ConnectTimeout=12 -o ServerAliveInterval=15 -o ServerAliveCountMax=3 -R 80:127.0.0.1:$LocalPort nokey@localhost.run"
        $psi.RedirectStandardInput = $true
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $psi.UseShellExecute = $false
        $sshProc = [System.Diagnostics.Process]::Start($psi)
        try {
            $printedSsh = $false
            while (-not $sshProc.HasExited) {
                $line = $sshProc.StandardOutput.ReadLine()
                if ($null -eq $line) { break }
                if (-not $printedSsh -and $line -match '(https://[a-zA-Z0-9.-]+\.lhr\.life)') {
                    $printedSsh = $true
                    Show-Banner -Url $Matches[1] -Channel "localhost.run HTTPS"
                } elseif ($line -match 'error|denied|failed|refused') {
                    Write-Host $line -ForegroundColor Yellow
                }
            }
            if (-not $printedSsh) {
                $errTxt = $sshProc.StandardError.ReadToEnd()
                if ($errTxt) { Write-Host $errTxt -ForegroundColor Yellow }
            }
        } finally {
            if ($sshProc -and -not $sshProc.HasExited) {
                Stop-Process -Id $sshProc.Id -Force -ErrorAction SilentlyContinue
            }
        }
    }
} finally {
    $ErrorActionPreference = $prevErrPref
    Write-Host "`n[清理] 正在停止本地聚合网关 (PID $($gwProc.Id))..." -ForegroundColor Yellow
    Stop-Process -Id $gwProc.Id -Force -ErrorAction SilentlyContinue
    Write-Host "[完成] 演示隧道已安全关闭。" -ForegroundColor Green
}
