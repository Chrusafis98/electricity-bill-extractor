$ErrorActionPreference = 'Stop'

$previousApiKey = [Environment]::GetEnvironmentVariable('OPENAI_API_KEY', 'Process')
$previousServerPort = [Environment]::GetEnvironmentVariable('SERVER_PORT', 'Process')
$previousProvider = [Environment]::GetEnvironmentVariable('AI_PROVIDER', 'Process')
$secureApiKey = $null
$apiKeyPointer = [IntPtr]::Zero
$exitCode = 1

try {
    $provider = $previousProvider
    if ([string]::IsNullOrWhiteSpace($provider)) {
        $provider = Read-Host 'AI provider: Ollama (free/local), OpenAI, or Manual [Ollama]'
    }
    if ([string]::IsNullOrWhiteSpace($provider)) {
        $provider = 'ollama'
    }
    $provider = $provider.Trim().ToLowerInvariant()
    if ($provider -notin @('ollama', 'openai', 'manual')) {
        throw 'Choose Ollama, OpenAI, or Manual.'
    }

    $apiKey = $previousApiKey
    if ($provider -eq 'openai' -and [string]::IsNullOrWhiteSpace($apiKey)) {
        $secureApiKey = Read-Host 'OpenAI API key (input is hidden; press Enter for manual-entry mode)' -AsSecureString
        if ($secureApiKey.Length -gt 0) {
            $apiKeyPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureApiKey)
            $apiKey = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($apiKeyPointer)
        }
    }

    $occupiedPorts = @(
        Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty LocalPort -Unique
    )
    $serverPort = 8080..8090 |
        Where-Object { $_ -notin $occupiedPorts } |
        Select-Object -First 1

    if ($null -eq $serverPort) {
        throw 'Ports 8080 through 8090 are all in use. Stop another service and try again.'
    }

    if ($provider -eq 'ollama') {
        $ollamaBaseUrl = [Environment]::GetEnvironmentVariable('OLLAMA_BASE_URL', 'Process')
        if ([string]::IsNullOrWhiteSpace($ollamaBaseUrl)) {
            $ollamaBaseUrl = 'http://127.0.0.1:11434'
        }
        $ollamaModel = [Environment]::GetEnvironmentVariable('OLLAMA_MODEL', 'Process')
        if ([string]::IsNullOrWhiteSpace($ollamaModel)) {
            $ollamaModel = 'gemma3:4b'
        }
        try {
            $ollamaModels = Invoke-RestMethod -Uri "$ollamaBaseUrl/api/tags" -TimeoutSec 3
        }
        catch {
            throw "Ollama is not reachable at $ollamaBaseUrl. Install and start Ollama, then run 'ollama pull $ollamaModel'."
        }
        if (-not ($ollamaModels.models | Where-Object { $_.name -eq $ollamaModel })) {
            throw "Ollama is running, but model '$ollamaModel' is not installed. Run 'ollama pull $ollamaModel' and restart this script."
        }
        [Environment]::SetEnvironmentVariable('AI_PROVIDER', 'ollama', 'Process')
        [Environment]::SetEnvironmentVariable('OPENAI_API_KEY', $null, 'Process')
        Write-Host "Using local Ollama model '$ollamaModel'. No OpenAI key or API payment is needed." -ForegroundColor Green
    }
    elseif ($provider -eq 'openai' -and -not [string]::IsNullOrWhiteSpace($apiKey)) {
        [Environment]::SetEnvironmentVariable('AI_PROVIDER', 'openai', 'Process')
        [Environment]::SetEnvironmentVariable('OPENAI_API_KEY', $apiKey, 'Process')
    }
    else {
        [Environment]::SetEnvironmentVariable('AI_PROVIDER', 'manual', 'Process')
        [Environment]::SetEnvironmentVariable('OPENAI_API_KEY', $null, 'Process')
        Write-Host 'Starting in manual-entry mode. AI extraction is disabled until an API key is configured.' -ForegroundColor Yellow
    }
    [Environment]::SetEnvironmentVariable('SERVER_PORT', [string]$serverPort, 'Process')

    Write-Host "Starting the bill extractor at http://localhost:$serverPort/"
    if ($provider -eq 'openai' -and -not [string]::IsNullOrWhiteSpace($apiKey)) {
        Write-Host 'The API key is supplied only to this process and is not written to a file.'
    }

    & (Join-Path $PSScriptRoot 'mvnw.cmd') spring-boot:run
    $exitCode = $LASTEXITCODE
}
catch {
    Write-Host "Unable to start: $($_.Exception.Message)" -ForegroundColor Red
    $exitCode = 1
}
finally {
    [Environment]::SetEnvironmentVariable('OPENAI_API_KEY', $previousApiKey, 'Process')
    [Environment]::SetEnvironmentVariable('SERVER_PORT', $previousServerPort, 'Process')
    [Environment]::SetEnvironmentVariable('AI_PROVIDER', $previousProvider, 'Process')

    if ($apiKeyPointer -ne [IntPtr]::Zero) {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($apiKeyPointer)
    }
    if ($null -ne $secureApiKey) {
        $secureApiKey.Dispose()
    }

    $apiKey = $null
    $secureApiKey = $null
}

exit $exitCode
