@{
    headers = @{
        'X-API-Key' = 'crm-example-key'
        'X-CRM-Tenant' = 'crm-demo'
    }
    expiresAt = [DateTime]::UtcNow.AddMinutes(5).ToString('o')
} | ConvertTo-Json -Compress
