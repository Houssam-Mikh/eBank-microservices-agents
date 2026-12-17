$ErrorActionPreference = 'Stop'

$workspaceKey = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($PSScriptRoot.ToUpperInvariant()))
$eventPrefix = "Local\ebank-$workspaceKey"
$stopRequested = $null
$shutdownComplete = $null
try {
    try {
        $shutdownComplete = [Threading.EventWaitHandle]::OpenExisting("$eventPrefix-stopped")
        $stopRequested = [Threading.EventWaitHandle]::OpenExisting("$eventPrefix-stop")
    } catch [Threading.WaitHandleCannotBeOpenedException] {
        Write-Host 'No services are supervised by the launcher for this checkout.'
        return
    }

    $stopRequested.Set() | Out-Null
    if (-not $shutdownComplete.WaitOne(25000)) {
        throw 'The launcher did not confirm shutdown. Check the launcher terminal.'
    }
    Write-Host 'All launcher services stopped.'
} finally {
    if ($shutdownComplete) {
        $shutdownComplete.Dispose()
    }
    if ($stopRequested) {
        $stopRequested.Dispose()
    }
}
