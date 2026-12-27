param([ValidateSet('lab-pc','lab-pc-ts')] [string]$LabHost = 'lab-pc')
$ErrorActionPreference = 'Stop'
$ports = [ordered]@{'13306'=23306; '16380'=16380; '18848'=18848; '19848'=19848;
                   '19876'=19876; '10909'=10909; '10911'=10911}
$ssh = (Get-Command ssh.exe).Source
$options = @('-o','BatchMode=yes','-o','StrictHostKeyChecking=yes','-o','ConnectTimeout=6')
$containers = @('labdev-mysql','labdev-redis-onecoupon','labdev-nacos',
                'labdev-rocketmq-namesrv','labdev-rocketmq-broker')
$running = & $ssh @options $LabHost 'docker ps --format "{{.Names}}"'
if ($LASTEXITCODE -ne 0) { throw 'SSH or Docker unavailable.' }
foreach ($name in $containers) {
    if ($running -notcontains $name) {
        & $ssh @options $LabHost "docker start $name"
        if ($LASTEXITCODE -ne 0) { throw "Could not start $name" }
    }
}
$bindings = @()
foreach ($p in $ports.Keys) { $bindings += @('-L', "127.0.0.1:${p}:127.0.0.1:$($ports[$p])") }
function Get-LabListeners {
    Get-NetTCPConnection -State Listen -LocalAddress 127.0.0.1 -ErrorAction SilentlyContinue |
        Where-Object { $ports.Contains([string]$_.LocalPort) }
}
$existing = @(Get-LabListeners)
if ($existing.Count) {
    $owners = @($existing.OwningProcess | Sort-Object -Unique)
    if ($existing.Count -ne $ports.Count -or $owners.Count -ne 1) { throw 'Port conflict. No process was replaced.' }
    $proc = Get-CimInstance Win32_Process -Filter "ProcessId=$($owners[0])"
    if ($proc.Name -ne 'ssh.exe' -or !$proc.CommandLine.Contains($LabHost)) { throw 'Another process owns the ports.' }
    foreach ($b in $bindings) { if (!$proc.CommandLine.Contains($b)) { throw 'Existing SSH tunnel has different forwards.' } }
    Write-Host "Reusing lab tunnel PID $($proc.ProcessId)"
} else {
    $arguments = $options + @('-NT','-o','ExitOnForwardFailure=yes','-o','ServerAliveInterval=25',
                             '-o','ServerAliveCountMax=3') + $bindings + @($LabHost)
    $proc = Start-Process -FilePath $ssh -ArgumentList $arguments -WindowStyle Hidden -PassThru
    for ($i=0; $i -lt 12; $i++) {
        if ($proc.HasExited) { throw 'Tunnel failed. Check SSH and the local ports.' }
        if (@(Get-LabListeners | Where-Object OwningProcess -eq $proc.Id).Count -eq $ports.Count) { break }
        Start-Sleep -Milliseconds 500
    }
    if ($i -eq 12) { throw 'SSH tunnel was not ready in time.' }
    Write-Host "Opened oneCoupon lab tunnel PID $($proc.Id)"
}
& $ssh @options $LabHost 'docker ps --format "{{.Names}} {{.Status}}"' |
    Where-Object { $containers -contains ($_ -split ' ')[0] }
if ($LASTEXITCODE -ne 0) { throw 'Failed to check remote status.' }
