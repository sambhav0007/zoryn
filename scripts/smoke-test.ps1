param(
    [int]$Port = 8091
)

$job = Start-Job -ScriptBlock {
    param($InnerPort)
    $env:PORT = [string]$InnerPort
    Set-Location 'C:\projects\zoryn'
    java -cp 'C:\projects\zoryn\out' com.zoryn.finance.App
} -ArgumentList $Port

try {
    Start-Sleep -Seconds 3

    $admin = @{ 'X-User-Id' = 'usr_admin_seed' }
    $analyst = @{ 'X-User-Id' = 'usr_analyst_seed' }
    $viewer = @{ 'X-User-Id' = 'usr_viewer_seed' }

    Write-Host 'Summary as viewer:'
    Invoke-RestMethod -Uri "http://localhost:$Port/dashboard/summary" -Headers $viewer | ConvertTo-Json -Depth 8

    Write-Host ''
    Write-Host 'Expense records as analyst:'
    Invoke-RestMethod -Uri "http://localhost:$Port/records?type=expense" -Headers $analyst | ConvertTo-Json -Depth 8

    Write-Host ''
    Write-Host 'Create record as admin:'
    Invoke-RestMethod -Uri "http://localhost:$Port/records" -Method Post -Headers $admin -ContentType 'application/json' -Body '{"amount":99,"type":"expense","category":"Travel","date":"2026-04-01","description":"Taxi"}' | ConvertTo-Json -Depth 8
} finally {
    Stop-Job $job | Out-Null
    Receive-Job $job -Keep | Out-Null
    Remove-Job $job
}
