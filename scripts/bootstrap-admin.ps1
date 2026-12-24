param(
    [Parameter(Mandatory=$true)][string]$Email
)

# Run only from a trusted operator workstation with psql installed and DB access.
# This does not create an account or expose admin provisioning through the public API.
$emailNormalized = $Email.Trim().ToLowerInvariant().Replace("'", "''")
$sql = "UPDATE app_users SET role = 'ADMIN', updated_at = CURRENT_TIMESTAMP WHERE email = '$emailNormalized';"
psql -v ON_ERROR_STOP=1 -c $sql
if ($LASTEXITCODE -ne 0) { throw "Admin role bootstrap failed." }
Write-Host "Admin role updated for $emailNormalized. Verify the account through a controlled login." -ForegroundColor Green
