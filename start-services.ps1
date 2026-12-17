param(
    [ValidateRange(1, 65535)]
    [int] $AccountPort,

    [ValidateRange(1, 65535)]
    [int] $CustomerPort,

    [ValidateRange(1, 65535)]
    [int] $ConfigPort = 8888
)

$ErrorActionPreference = 'Stop'

function Assert-PortAvailable([int] $Port) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $Port)
    $listener.ExclusiveAddressUse = $true
    try {
        $listener.Start()
    } catch [Net.Sockets.SocketException] {
        throw "Cannot listen on 127.0.0.1:${Port}. Stop the existing listener or choose a different port."
    } finally {
        $listener.Stop()
    }
}

function Wait-ForService($Process, [string] $Name, [string] $Url) {
    $deadline = [DateTime]::UtcNow.AddSeconds(90)
    while ([DateTime]::UtcNow -lt $deadline -and -not $Process.HasExited) {
        try {
            $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 2
            if ($response.StatusCode -eq 200 -and -not $Process.HasExited) {
                return $response
            }
        } catch {
            # The service may still be starting.
        }
        if ($stopRequested.WaitOne(500)) {
            throw [OperationCanceledException]::new('Service startup was stopped.')
        }
    }
    throw "$Name did not become ready. Check its logs in $logDirectory."
}

$configDirectory = Join-Path $PSScriptRoot 'config-server'
$accountDirectory = Join-Path $PSScriptRoot 'account-service'
$customerDirectory = Join-Path $PSScriptRoot 'customer-service'
$configUrl = "http://127.0.0.1:$ConfigPort"
$maven = (Get-Command 'mvn.cmd' -ErrorAction Stop).Source
$java = (Get-Command 'java.exe' -ErrorAction Stop).Source

Assert-PortAvailable $ConfigPort

Write-Host 'Building the services...'
& $maven -B -ntp -f (Join-Path $PSScriptRoot 'pom.xml') package '-DskipTests'
if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed (exit code $LASTEXITCODE)."
}

$accountPom = [xml] (Get-Content -LiteralPath (Join-Path $accountDirectory 'pom.xml') -Raw)
$accountJarName = '{0}-{1}.jar' -f $accountPom.project.artifactId, $accountPom.project.version
$accountJar = Join-Path $accountDirectory "target/$accountJarName"
$configPom = [xml] (Get-Content -LiteralPath (Join-Path $configDirectory 'pom.xml') -Raw)
$configJarName = '{0}-{1}.jar' -f $configPom.project.artifactId, $configPom.project.parent.version
$configJar = Join-Path $configDirectory "target/$configJarName"
$node = Join-Path $customerDirectory 'target/node/node.exe'
$logDirectory = Join-Path $PSScriptRoot ("target/service-logs/" + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
Write-Host "Service logs - $logDirectory"

$config = $null
$account = $null
$customer = $null
$workspaceKey = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($PSScriptRoot.ToUpperInvariant()))
$eventPrefix = "Local\ebank-$workspaceKey"
$created = $false
$stopRequested = [Threading.EventWaitHandle]::new($false, 'ManualReset', "$eventPrefix-stop", [ref] $created)
if (-not $created) {
    $stopRequested.Dispose()
    throw 'The service launcher is already running for this checkout.'
}

$shutdownComplete = $null
try {
    $shutdownComplete = [Threading.EventWaitHandle]::new($false, 'ManualReset', "$eventPrefix-stopped")
    Write-Host 'Starting config-server...'
    $config = Start-Process -FilePath $java -WorkingDirectory $configDirectory -WindowStyle Hidden -PassThru `
        -ArgumentList @('-jar', ('"{0}"' -f $configJar), "--server.port=$ConfigPort") `
        -RedirectStandardOutput (Join-Path $logDirectory 'config-server.log') `
        -RedirectStandardError (Join-Path $logDirectory 'config-server.error.log')

    $accountConfig = Wait-ForService $config 'config-server' "$configUrl/account-service/postgres"
    $customerConfig = Wait-ForService $config 'config-server' "$configUrl/customer-service/default"
    if (-not $PSBoundParameters.ContainsKey('AccountPort')) {
        $AccountPort = [int] (($accountConfig.Content | ConvertFrom-Json).propertySources.source.'server.port' |
            Where-Object { $null -ne $_ } | Select-Object -First 1)
    }
    if (-not $PSBoundParameters.ContainsKey('CustomerPort')) {
        $CustomerPort = [int] (($customerConfig.Content | ConvertFrom-Json).propertySources.source.'server.port' |
            Where-Object { $null -ne $_ } | Select-Object -First 1)
    }
    if ($AccountPort -lt 1 -or $AccountPort -gt 65535 -or $CustomerPort -lt 1 -or $CustomerPort -gt 65535) {
        throw 'Config Server must provide valid account and customer service ports.'
    }
    if ($AccountPort -eq $CustomerPort -or $AccountPort -eq $ConfigPort -or $CustomerPort -eq $ConfigPort) {
        throw 'The services need different ports.'
    }
    Assert-PortAvailable $AccountPort
    Assert-PortAvailable $CustomerPort
    $accountUrl = "http://127.0.0.1:$AccountPort"
    $customerUrl = "http://127.0.0.1:$CustomerPort"

    Write-Host 'Starting account-service...'
    $accountArguments = @(
        '-jar', ('"{0}"' -f $accountJar)
        '--spring.application.name=account-service'
        '--spring.profiles.active=postgres'
        "--spring.config.import=configserver:$configUrl,optional:file:./.env[.properties],optional:file:../.env[.properties]"
    )
    if ($PSBoundParameters.ContainsKey('AccountPort')) {
        $accountArguments += "--server.port=$AccountPort"
    }
    $account = Start-Process -FilePath $java -WorkingDirectory $accountDirectory -WindowStyle Hidden -PassThru `
        -ArgumentList $accountArguments `
        -RedirectStandardOutput (Join-Path $logDirectory 'account-service.log') `
        -RedirectStandardError (Join-Path $logDirectory 'account-service.error.log')

    Wait-ForService $account 'account-service' "$accountUrl/accounts?customerId=2147483647" | Out-Null
    Write-Host 'account-service is ready. Starting customer-service...'

    $customerEnvironment = @{ CONFIG_SERVER_URL = $configUrl }
    if ($PSBoundParameters.ContainsKey('CustomerPort')) {
        $customerEnvironment['PORT'] = "$CustomerPort"
    }
    if ($PSBoundParameters.ContainsKey('AccountPort')) {
        $customerEnvironment['ACCOUNT_SERVICE_URL'] = $accountUrl
    }
    $previousEnvironment = @{}
    try {
        foreach ($key in $customerEnvironment.Keys) {
            $previousEnvironment[$key] = [Environment]::GetEnvironmentVariable($key)
            [Environment]::SetEnvironmentVariable($key, $customerEnvironment[$key])
        }
        $customer = Start-Process -FilePath $node -WorkingDirectory $customerDirectory -WindowStyle Hidden -PassThru `
            -ArgumentList @('--env-file-if-exists=.env', 'dist/server.js') `
            -RedirectStandardOutput (Join-Path $logDirectory 'customer-service.log') `
            -RedirectStandardError (Join-Path $logDirectory 'customer-service.error.log')
    } finally {
        foreach ($key in $previousEnvironment.Keys) {
            if ($null -eq $previousEnvironment[$key]) {
                Remove-Item -LiteralPath "Env:$key" -ErrorAction SilentlyContinue
            } else {
                [Environment]::SetEnvironmentVariable($key, $previousEnvironment[$key])
            }
        }
    }

    Wait-ForService $customer 'customer-service' "$customerUrl/openapi.yaml" | Out-Null
    Write-Host "Configuration server - $configUrl"
    Write-Host "Accounts - $accountUrl/accounts"
    Write-Host "Customers - $customerUrl/customers"
    Write-Host "Customer API docs - $customerUrl/swaggeer"
    Write-Host 'Press Ctrl+C or run .\stop-services.ps1 in a second terminal to stop all services.'

    while (-not $config.HasExited -and -not $account.HasExited -and -not $customer.HasExited) {
        if ($stopRequested.WaitOne(500)) {
            return
        }
    }
    $exitedService = if ($config.HasExited) { 'config-server' } elseif ($account.HasExited) { 'account-service' } else { 'customer-service' }
    throw "$exitedService exited. Check its logs in $logDirectory."
} catch [OperationCanceledException] {
    if (-not $stopRequested.WaitOne(0)) {
        throw
    }
} finally {
    $allStopped = $true
    foreach ($process in @($customer, $account, $config)) {
        if ($process -and -not $process.HasExited) {
            try {
                $process.Kill()
                if (-not $process.WaitForExit(5000)) {
                    throw 'The process did not exit within five seconds.'
                }
            } catch {
                if (-not $process.HasExited) {
                    $allStopped = $false
                    Write-Warning "Could not stop process $($process.Id). $_"
                }
            }
        }
    }
    if ($shutdownComplete) {
        if ($allStopped) {
            $shutdownComplete.Set() | Out-Null
        }
        $shutdownComplete.Dispose()
    }
    $stopRequested.Dispose()
}
