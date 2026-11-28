#Requires -Version 7.0
[CmdletBinding()]
param(
    [string] $Region = 'us-east-1',
    [string] $Profile = 'default',
    [string] $ApiId,
    [string] $StageName = '$default',
    [guid] $TenantId = '72fd0b5a-8a6a-4cff-89f6-bde961f7e250',
    [guid] $Audience = '393a4087-9e4d-41c4-a0ce-1755b1ba0d2f'
)

$ErrorActionPreference = 'Stop'
$env:AWS_PAGER = ''
$aws = Get-Command aws.exe,aws -ErrorAction SilentlyContinue | Select-Object -First 1
$awsPython = Join-Path $env:APPDATA 'uv/tools/awscli/Scripts/python.exe'

function Invoke-Aws([string[]] $Arguments, [hashtable] $InputObject) {
    $requestFile = $null
    try {
        if ($InputObject) {
            $requestFile = [IO.Path]::GetTempFileName()
            [IO.File]::WriteAllText($requestFile, ($InputObject | ConvertTo-Json -Depth 12 -Compress))
            $Arguments += @('--cli-input-json', "file://$requestFile")
        }
        $Arguments += @('--region', $Region, '--profile', $Profile, '--output', 'json')
        if ($aws -and $aws.Source -like '*.exe') {
            $output = & $aws.Source @Arguments
        } elseif (Test-Path -LiteralPath $awsPython -PathType Leaf) {
            $output = & $awsPython -m awscli @Arguments
        } elseif ($aws) {
            $output = & $aws.Source @Arguments
        } else {
            throw 'AWS CLI no está instalado o no está en PATH.'
        }
        if ($LASTEXITCODE -ne 0) {
            throw "AWS CLI falló en $($Arguments[0]) $($Arguments[1])."
        }
        if ($output) { ($output -join [Environment]::NewLine) | ConvertFrom-Json }
    } finally {
        if ($requestFile) { Remove-Item -LiteralPath $requestFile }
    }
}

function Get-Unique($Items, [string] $Description) {
    $matches = @($Items | Where-Object { $null -ne $_ })
    if ($matches.Count -ne 1) {
        throw "Se esperaba exactamente un recurso para $Description y se encontraron $($matches.Count)."
    }
    $matches[0]
}

function Get-HttpEvidence([string] $Check, [string] $Uri, [string] $Method = 'Get', [hashtable] $Headers) {
    try {
        $response = Invoke-WebRequest -Uri $Uri -Method $Method -Headers $Headers -SkipHttpErrorCheck -TimeoutSec 10
        [pscustomobject]@{
            Check = $Check
            Method = $Method
            Uri = $Uri
            Status = [int]$response.StatusCode
            RequestId = $response.Headers['apigw-requestid'] -join ','
            ContentType = $response.Headers['Content-Type'] -join ','
            AllowedOrigin = $response.Headers['Access-Control-Allow-Origin'] -join ','
        }
    } catch {
        [pscustomobject]@{ Check = $Check; Method = $Method; Uri = $Uri; Error = $_.Exception.Message }
    }
}

if ($ApiId) {
    $api = Invoke-Aws @('apigatewayv2', 'get-api', '--api-id', $ApiId)
} else {
    $apis = Invoke-Aws @('apigatewayv2', 'get-apis')
    $api = Get-Unique ($apis.Items | Where-Object Name -CEQ 'skilllink-api') 'skilllink-api'
    $ApiId = $api.ApiId
}
if ($api.Name -cne 'skilllink-api' -or $api.ProtocolType -cne 'HTTP') {
    throw 'El API indicado debe ser el HTTP API skilllink-api.'
}

$stage = Invoke-Aws @('apigatewayv2', 'get-stage', '--api-id', $ApiId, '--stage-name', $StageName)
$previousDeployment = $stage.DeploymentId
$changed = $false
$routes = (Invoke-Aws @('apigatewayv2', 'get-routes', '--api-id', $ApiId)).Items
$proxy = Get-Unique ($routes | Where-Object RouteKey -CEQ 'ANY /{proxy+}') 'el proxy de Core'
$existingIntegrations = (Invoke-Aws @('apigatewayv2', 'get-integrations', '--api-id', $ApiId)).Items
$core = Get-Unique ($existingIntegrations | Where-Object { "integrations/$($_.IntegrationId)" -ceq $proxy.Target }) 'la integración de Core'
$originMatch = [regex]::Match($core.IntegrationUri, '^(https?://[^/?#]+)/\{proxy\}$')
if ($core.IntegrationType -cne 'HTTP_PROXY' -or $core.ConnectionType -ne 'INTERNET' -or !$originMatch.Success) {
    throw 'La integración actual de Core no tiene el formato HTTP_PROXY documentado para SkillLink.'
}
$origin = $originMatch.Groups[1].Value

$issuer = "https://login.microsoftonline.com/$TenantId/v2.0"
$authorizerName = 'skilllink-entra-jwt'
$authorizerBody = @{
    ApiId = $ApiId
    Name = $authorizerName
    AuthorizerType = 'JWT'
    IdentitySource = @('$request.header.Authorization')
    JwtConfiguration = @{ Issuer = $issuer; Audience = @($Audience.ToString()) }
}
$authorizers = (Invoke-Aws @('apigatewayv2', 'get-authorizers', '--api-id', $ApiId)).Items
$authorizer = $authorizers | Where-Object Name -CEQ $authorizerName
if ($authorizer) {
    $authorizer = Get-Unique $authorizer $authorizerName
    if ($authorizer.AuthorizerType -cne 'JWT') { throw "El autorizador $authorizerName usa un tipo diferente." }
    if ($authorizer.JwtConfiguration.Issuer -cne $issuer -or
        ($authorizer.JwtConfiguration.Audience -join ',') -cne $Audience.ToString() -or
        ($authorizer.IdentitySource -join ',') -cne '$request.header.Authorization') {
        $authorizerBody.AuthorizerId = $authorizer.AuthorizerId
        $authorizer = Invoke-Aws @('apigatewayv2', 'update-authorizer') $authorizerBody
        $changed = $true
    }
} else {
    $authorizer = Invoke-Aws @('apigatewayv2', 'create-authorizer') $authorizerBody
    $changed = $true
}

$description = 'SkillLink Core JWT routes - full request path'
$protectedIntegration = $existingIntegrations | Where-Object Description -CEQ $description
$integrationBody = @{
    ApiId = $ApiId
    Description = $description
    IntegrationType = 'HTTP_PROXY'
    IntegrationMethod = 'ANY'
    IntegrationUri = $origin
    ConnectionType = 'INTERNET'
    PayloadFormatVersion = '1.0'
    RequestParameters = @{ 'overwrite:path' = '$request.path' }
}
if ($protectedIntegration) {
    $protectedIntegration = Get-Unique $protectedIntegration $description
    if ($protectedIntegration.IntegrationUri -cne $origin -or
        $protectedIntegration.RequestParameters.'overwrite:path' -cne '$request.path') {
        $integrationBody.IntegrationId = $protectedIntegration.IntegrationId
        $protectedIntegration = Invoke-Aws @('apigatewayv2', 'update-integration') $integrationBody
        $changed = $true
    }
} else {
    $protectedIntegration = Invoke-Aws @('apigatewayv2', 'create-integration') $integrationBody
    $changed = $true
}

$readOrWrite = @('skilllink.read', 'skilllink.write')
$write = @('skilllink.write')
$protectedRoutes = [ordered]@{
    'GET /api/v1/auth/me'                                 = $readOrWrite
    'GET /api/v1/usuarios/me'                             = $readOrWrite
    'GET /api/v1/catalogo/perfiles/por-trabajador/{id}'     = $readOrWrite
    'GET /api/v1/admin/ping'                              = $readOrWrite
    'GET /api/v1/admin/suscripciones'                     = $readOrWrite
    'POST /api/v1/auth/write-check'                       = $write
    'POST /api/v1/catalogo/publicaciones'                  = $readOrWrite
    'DELETE /api/v1/catalogo/publicaciones/{id}'           = $readOrWrite
}
$target = "integrations/$($protectedIntegration.IntegrationId)"
foreach ($key in $protectedRoutes.Keys) {
    $route = $routes | Where-Object RouteKey -CEQ $key
    $routeBody = @{
        ApiId = $ApiId
        RouteKey = $key
        AuthorizationType = 'JWT'
        AuthorizerId = $authorizer.AuthorizerId
        AuthorizationScopes = $protectedRoutes[$key]
    }
    if ($route) {
        if ($route.AuthorizerId -cne $authorizer.AuthorizerId -or $route.AuthorizationType -cne 'JWT' -or
            ($route.AuthorizationScopes -join ',') -cne ($protectedRoutes[$key] -join ',')) {
            $routeBody.RouteId = $route.RouteId
            $null = Invoke-Aws @('apigatewayv2', 'update-route') $routeBody
            $changed = $true
        }
    } else {
        $routeBody.Target = $target
        $null = Invoke-Aws @('apigatewayv2', 'create-route') $routeBody
        $changed = $true
    }
}

if (!$stage.AutoDeploy -and ($changed -or !$stage.DeploymentId)) {
    $deployment = Invoke-Aws @('apigatewayv2', 'create-deployment') @{
        ApiId = $ApiId
        Description = 'SkillLink - validación JWT de Microsoft Entra ID'
    }
    $stage = Invoke-Aws @('apigatewayv2', 'update-stage') @{
        ApiId = $ApiId
        StageName = $StageName
        DeploymentId = $deployment.DeploymentId
    }
}

for ($attempt = 0; $attempt -lt 12; $attempt++) {
    $stage = Invoke-Aws @('apigatewayv2', 'get-stage', '--api-id', $ApiId, '--stage-name', $StageName)
    if ($stage.DeploymentId -and (!$changed -or $stage.DeploymentId -cne $previousDeployment)) {
        $deployment = Invoke-Aws @('apigatewayv2', 'get-deployment', '--api-id', $ApiId, '--deployment-id', $stage.DeploymentId)
        if ($deployment.DeploymentStatus -ceq 'DEPLOYED') { break }
        if ($deployment.DeploymentStatus -ceq 'FAILED') { throw 'API Gateway indicó que falló el despliegue.' }
    }
    Start-Sleep -Seconds 3
}
if ($attempt -eq 12) { throw 'El despliegue actualizado todavía no figura como activo en API Gateway.' }

$verifiedRoutes = (Invoke-Aws @('apigatewayv2', 'get-routes', '--api-id', $ApiId)).Items
$protected = @($verifiedRoutes | Where-Object { $protectedRoutes.Contains($_.RouteKey) })
if ($protected.Count -ne $protectedRoutes.Count -or
    ($protected | Where-Object {
        $_.AuthorizationType -ne 'JWT' -or $_.AuthorizerId -ne $authorizer.AuthorizerId -or
        ($_.AuthorizationScopes -join ',') -cne ($protectedRoutes[$_.RouteKey] -join ',')
    })) {
    throw 'API Gateway devolvió rutas sin el autorizador esperado.'
}

$endpoint = $api.ApiEndpoint.TrimEnd('/')
if ($StageName -cne '$default') { $endpoint += '/' + [uri]::EscapeDataString($StageName) }
$frontends = @((Invoke-Aws @('apigatewayv2', 'get-apis')).Items | Where-Object Name -CEQ 'skilllink-frontend')
$checks = @(
    Get-HttpEvidence 'API pública' "$endpoint/api/v1/public/health"
    Get-HttpEvidence 'Ruta protegida sin JWT' "$endpoint/api/v1/auth/me"
    Get-HttpEvidence 'Ruta protegida con JWT inválido' "$endpoint/api/v1/auth/me" 'Get' @{ Authorization = 'Bearer invalid' }
    if ($frontends.Count -eq 1) {
        $frontendEndpoint = $frontends[0].ApiEndpoint.TrimEnd('/')
        Get-HttpEvidence 'Frontend publicado' $frontendEndpoint
        Get-HttpEvidence 'Preflight desde el frontend' "$endpoint/api/v1/auth/me" 'Options' @{
            Origin = $frontendEndpoint
            'Access-Control-Request-Method' = 'GET'
            'Access-Control-Request-Headers' = 'authorization'
        }
    }
)

[pscustomobject]@{
    ObservedUtc = [DateTimeOffset]::UtcNow.ToString('o')
    Region = $Region
    Api = $api.Name
    Endpoint = $api.ApiEndpoint
    Stage = $StageName
    AutoDeploy = $stage.AutoDeploy
    DeploymentId = $stage.DeploymentId
    IntegrationType = $core.IntegrationType
    Authorizer = $authorizer | Select-Object Name,AuthorizerId,AuthorizerType,IdentitySource,JwtConfiguration
    Routes = @($protected | Select-Object RouteKey,AuthorizationType,AuthorizerId,AuthorizationScopes,Target)
    HttpProbes = $checks
} | ConvertTo-Json -Depth 8
