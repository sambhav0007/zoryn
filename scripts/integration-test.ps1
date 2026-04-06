param(
    [int]$Port = 8097
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Assert-True {
    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        throw "ASSERTION FAILED: $Message"
    }
}

function Invoke-Json {
    param(
        [string]$Method,
        [string]$Uri,
        [hashtable]$Headers = @{},
        [object]$Body = $null
    )

    $params = @{
        Method = $Method
        Uri = $Uri
        Headers = $Headers
    }

    if ($null -ne $Body) {
        $params.ContentType = 'application/json'
        $params.Body = $Body
    }

    return Invoke-RestMethod @params
}

function Invoke-ExpectError {
    param(
        [string]$Method,
        [string]$Uri,
        [int]$StatusCode,
        [hashtable]$Headers = @{},
        [object]$Body = $null
    )

    try {
        Invoke-Json -Method $Method -Uri $Uri -Headers $Headers -Body $Body | Out-Null
        throw "Expected HTTP $StatusCode for $Method $Uri"
    } catch {
        $actual = $_.Exception.Response.StatusCode.value__
        Assert-True ($actual -eq $StatusCode) "Expected HTTP $StatusCode but received $actual for $Method $Uri"
        if ($_.ErrorDetails.Message) {
            return $_.ErrorDetails.Message | ConvertFrom-Json
        }
        return $null
    }
}

$workspace = 'C:\projects\zoryn'
$outDir = Join-Path $workspace 'out'
$testRoot = Join-Path $workspace 'tmp-test'
$dataDir = Join-Path $testRoot 'data'

Remove-Item -Recurse -Force $testRoot -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
New-Item -ItemType Directory -Force -Path $dataDir | Out-Null

$javaFiles = Get-ChildItem -Recurse -Filter *.java (Join-Path $workspace 'src\main\java') | ForEach-Object { $_.FullName }
javac -d $outDir $javaFiles

$job = Start-Job -ScriptBlock {
    param($InnerPort, $InnerWorkspace, $InnerDataDir)
    $env:PORT = [string]$InnerPort
    $env:DATA_DIR = $InnerDataDir
    Set-Location $InnerWorkspace
    java -cp (Join-Path $InnerWorkspace 'out') com.zoryn.finance.App
} -ArgumentList $Port, $workspace, $dataDir

try {
    Start-Sleep -Seconds 3

    $base = "http://localhost:$Port"
    $admin = @{ 'X-User-Id' = 'usr_admin_seed' }
    $analyst = @{ 'X-User-Id' = 'usr_analyst_seed' }
    $viewer = @{ 'X-User-Id' = 'usr_viewer_seed' }

    $root = Invoke-Json -Method 'GET' -Uri "$base/"
    Assert-True ($root.service -eq 'zoryn-ledger-api') 'Root route should return service metadata.'

    $health = Invoke-Json -Method 'GET' -Uri "$base/health"
    Assert-True ($health.status -eq 'ok') 'Health route should be healthy.'

    Invoke-ExpectError -Method 'GET' -Uri "$base/me" -StatusCode 401 | Out-Null

    $me = Invoke-Json -Method 'GET' -Uri "$base/me" -Headers $analyst
    Assert-True ($me.data.role -eq 'ANALYST') 'Analyst identity should be resolved correctly.'

    $summary = Invoke-Json -Method 'GET' -Uri "$base/dashboard/summary" -Headers $viewer
    Assert-True ($summary.data.totalIncome -gt 0) 'Dashboard summary should include seeded income.'
    Assert-True ($summary.data.recordCount -ge 4) 'Dashboard should reflect seeded records.'

    Invoke-ExpectError -Method 'GET' -Uri "$base/records" -StatusCode 403 -Headers $viewer | Out-Null

    $expenseList = Invoke-Json -Method 'GET' -Uri "$base/records?type=expense" -Headers $analyst
    Assert-True ($expenseList.data.Count -ge 2) 'Analyst should be able to query expense records.'

    $newUser = Invoke-Json -Method 'POST' -Uri "$base/users" -Headers $admin -Body '{"name":"Ishita Rao","email":"ishita.rao@example.com","role":"ANALYST","status":"ACTIVE"}'
    Assert-True ($newUser.data.email -eq 'ishita.rao@example.com') 'Admin should be able to create a user.'

    Invoke-ExpectError -Method 'POST' -Uri "$base/users" -StatusCode 409 -Headers $admin -Body '{"name":"Duplicate","email":"ishita.rao@example.com","role":"VIEWER","status":"ACTIVE"}' | Out-Null

    $inactiveUser = Invoke-Json -Method 'PATCH' -Uri "$base/users/$($newUser.data.id)" -Headers $admin -Body '{"status":"INACTIVE"}'
    Assert-True ($inactiveUser.data.status -eq 'INACTIVE') 'Admin should be able to disable a user.'
    Invoke-ExpectError -Method 'GET' -Uri "$base/me" -StatusCode 401 -Headers @{ 'X-User-Id' = $newUser.data.id } | Out-Null

    $createdRecord = Invoke-Json -Method 'POST' -Uri "$base/records" -Headers $admin -Body '{"amount":875.5,"type":"EXPENSE","category":"Travel","date":"2026-04-02","description":"Conference taxi"}'
    Assert-True ($createdRecord.data.category -eq 'Travel') 'Admin should be able to create a record.'

    $travelList = Invoke-Json -Method 'GET' -Uri "$base/records?category=Travel" -Headers $analyst
    Assert-True ($travelList.data.Count -eq 1) 'Category filter should isolate the created travel record.'

    $updatedRecord = Invoke-Json -Method 'PATCH' -Uri "$base/records/$($createdRecord.data.id)" -Headers $admin -Body '{"amount":900,"description":"Conference taxi and parking"}'
    Assert-True ($updatedRecord.data.amount -eq 900) 'Admin should be able to update record amounts.'

    $fetchedRecord = Invoke-Json -Method 'GET' -Uri "$base/records/$($createdRecord.data.id)" -Headers $analyst
    Assert-True ($fetchedRecord.data.description -like '*parking*') 'Analyst should see updated record details.'

    $badRecord = Invoke-ExpectError -Method 'POST' -Uri "$base/records" -StatusCode 400 -Headers $admin -Body '{"amount":-5,"type":"EXPENSE","category":"Travel","date":"2026-04-02"}'
    Assert-True ($badRecord.error -like '*greater than zero*') 'Invalid amount should return a validation error.'

    $deleteResult = Invoke-Json -Method 'DELETE' -Uri "$base/records/$($createdRecord.data.id)" -Headers $admin
    Assert-True ($deleteResult.data.deleted -eq $true) 'Admin should be able to delete a record.'
    Invoke-ExpectError -Method 'GET' -Uri "$base/records/$($createdRecord.data.id)" -StatusCode 404 -Headers $analyst | Out-Null

    $allUsers = Invoke-Json -Method 'GET' -Uri "$base/users" -Headers $admin
    Assert-True ($allUsers.data.Count -ge 4) 'User listing should include the new user.'

    Write-Host 'Integration test run completed successfully.'
    Write-Host "Port: $Port"
    Write-Host "Isolated data directory: $dataDir"
} finally {
    Stop-Job $job -ErrorAction SilentlyContinue | Out-Null
    Receive-Job $job -Keep -ErrorAction SilentlyContinue | Out-Null
    Remove-Job $job -Force -ErrorAction SilentlyContinue
    Remove-Item -Recurse -Force $testRoot -ErrorAction SilentlyContinue
}
