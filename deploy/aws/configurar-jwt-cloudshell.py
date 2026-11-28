#!/usr/bin/env python3
"""Aplica JWT al HTTP API existente del proyecto y registra verificaciones."""

import argparse
import json
import re
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlsplit
from urllib.request import Request, urlopen


AUTHORIZER_NAME = "skilllink-entra-jwt"
INTEGRATION_NAME = "SkillLink Core JWT routes - full request path"
READ_OR_WRITE = ["skilllink.read", "skilllink.write"]
ROUTES = {
    "GET /api/v1/auth/me": READ_OR_WRITE,
    "GET /api/v1/usuarios/me": READ_OR_WRITE,
    "GET /api/v1/catalogo/perfiles/por-trabajador/{id}": READ_OR_WRITE,
    "GET /api/v1/admin/ping": READ_OR_WRITE,
    "GET /api/v1/admin/suscripciones": READ_OR_WRITE,
    "POST /api/v1/auth/write-check": ["skilllink.write"],
    "POST /api/v1/catalogo/publicaciones": READ_OR_WRITE,
    "DELETE /api/v1/catalogo/publicaciones/{id}": READ_OR_WRITE,
}


def aws_cli(region, service, operation, *options, body=None):
    command = [
        "aws", service, operation, "--region", region, "--output", "json", "--no-cli-pager",
        "--cli-connect-timeout", "8", "--cli-read-timeout", "12", *options,
    ]
    if body is not None:
        command.extend(["--cli-input-json", json.dumps(body)])
    result = subprocess.run(command, capture_output=True, text=True, encoding="utf-8", timeout=75)
    if result.returncode:
        message = result.stderr.strip() or f"código {result.returncode}"
        raise RuntimeError(f"AWS CLI {service} {operation}: {message}")
    return json.loads(result.stdout) if result.stdout.strip() else {}


def find_unique(items, field, value, *, required=True):
    matches = [item for item in items if item.get(field) == value]
    if len(matches) > 1 or (required and not matches):
        raise RuntimeError(f"Se esperaba un recurso con {field}={value}. Encontrados: {len(matches)}.")
    return matches[0] if matches else None


def reconcile(api, operation, existing, identifier, desired):
    if existing is None:
        return api(f"create-{operation}", body=desired), True
    if all(existing.get(key) == value for key, value in desired.items() if key != "ApiId"):
        return existing, False
    body = {**desired, identifier: existing[identifier]}
    return api(f"update-{operation}", body=body), True


def wait_for_stage(api, api_id, stage_name, previous_deployment, changed):
    for _ in range(15):
        stage = api("get-stage", "--stage-name", stage_name)
        deployment_id = stage.get("DeploymentId")
        if deployment_id and (not changed or deployment_id != previous_deployment):
            deployment = api("get-deployment", "--deployment-id", deployment_id)
            status = deployment.get("DeploymentStatus")
            if status == "DEPLOYED":
                return stage
            if status == "FAILED":
                raise RuntimeError(f"API Gateway informó un despliegue fallido para {api_id}/{stage_name}.")
        time.sleep(3)
    raise RuntimeError(f"El despliegue actualizado de {api_id}/{stage_name} sigue pendiente.")


def check_http(label, url, expected, *, method="GET", headers=None, verify_api_base=None):
    evidence = {"check": label, "method": method, "url": url, "expected": expected, "passed": False}
    request = Request(url, method=method, headers=headers or {})
    try:
        try:
            response = urlopen(request, timeout=10)
        except HTTPError as error:
            response = error
        with response:
            evidence["status"] = response.code
            evidence["gatewayRequestId"] = response.headers.get("apigw-requestid")
            evidence["contentType"] = response.headers.get("content-type")
            evidence["allowedOrigin"] = response.headers.get("access-control-allow-origin")
            evidence["passed"] = response.code in expected
            if method == "OPTIONS":
                evidence["passed"] &= evidence["allowedOrigin"] == request.get_header("Origin")
            if response.code == 200 and verify_api_base:
                config = json.loads(response.read(65536))
                matches = config.get("apiBaseUrl", "").rstrip("/") == verify_api_base
                evidence["apiBaseMatches"] = matches
                evidence["passed"] &= matches
    except (URLError, OSError, ValueError) as error:
        evidence["passed"] = False
        evidence["error"] = str(error)
    return evidence


def configure(args, *, cli=aws_cli, probe=check_http):
    cli(args.region, "sts", "get-caller-identity")
    apis = cli(args.region, "apigatewayv2", "get-apis").get("Items", [])
    selected = find_unique(apis, "Name", "skilllink-api")
    if selected["ProtocolType"] != "HTTP":
        raise RuntimeError("skilllink-api debe ser un HTTP API.")
    api_id = selected["ApiId"]

    def api(operation, *options, body=None):
        if body is not None:
            return cli(args.region, "apigatewayv2", operation, body={"ApiId": api_id, **body})
        return cli(args.region, "apigatewayv2", operation, "--api-id", api_id, *options)

    stage = api("get-stage", "--stage-name", args.stage)
    previous_deployment = stage.get("DeploymentId")
    existing_routes = api("get-routes").get("Items", [])
    fallback = find_unique(existing_routes, "RouteKey", "ANY /{proxy+}")
    integrations = api("get-integrations").get("Items", [])
    core_id = fallback.get("Target", "").removeprefix("integrations/")
    core = find_unique(integrations, "IntegrationId", core_id)
    origin = re.fullmatch(r"(https?://[^/?#]+)(?:/\{proxy\}|/)?", core.get("IntegrationUri", ""))
    if core.get("IntegrationType") != "HTTP_PROXY" or core.get("ConnectionType") != "INTERNET" or not origin:
        raise RuntimeError("La integración de Core difiere del HTTP_PROXY documentado para SkillLink.")
    if urlsplit(origin[1]).username is not None:
        raise RuntimeError("El origen de Core contiene credenciales en la URL.")

    existing_authorizer = find_unique(
        api("get-authorizers").get("Items", []), "Name", AUTHORIZER_NAME, required=False
    )
    if existing_authorizer and existing_authorizer.get("AuthorizerType") != "JWT":
        raise RuntimeError("El nombre del autorizador está ocupado por un tipo distinto de JWT.")
    authorizer_data = {
        "Name": AUTHORIZER_NAME,
        "AuthorizerType": "JWT",
        "IdentitySource": ["$request.header.Authorization"],
        "JwtConfiguration": {
            "Issuer": f"https://login.microsoftonline.com/{args.tenant_id}/v2.0",
            "Audience": [args.audience],
        },
    }
    existing_integration = find_unique(integrations, "Description", INTEGRATION_NAME, required=False)
    authorizer, authorizer_changed = reconcile(
        api, "authorizer", existing_authorizer, "AuthorizerId", authorizer_data
    )
    integration, integration_changed = reconcile(
        api, "integration", existing_integration, "IntegrationId", {
            "Description": INTEGRATION_NAME,
            "IntegrationType": "HTTP_PROXY",
            "IntegrationMethod": "ANY",
            "IntegrationUri": origin[1],
            "ConnectionType": "INTERNET",
            "PayloadFormatVersion": "1.0",
            "RequestParameters": {"overwrite:path": "$request.path"},
        }
    )

    authorizer_id = authorizer["AuthorizerId"]
    changed = authorizer_changed or integration_changed
    for route_key, scopes in ROUTES.items():
        existing_route = find_unique(existing_routes, "RouteKey", route_key, required=False)
        desired = {
            "RouteKey": route_key,
            "AuthorizationType": "JWT",
            "AuthorizerId": authorizer_id,
            "AuthorizationScopes": scopes,
        }
        if existing_route is None:
            desired["Target"] = f"integrations/{integration['IntegrationId']}"
        _, route_changed = reconcile(api, "route", existing_route, "RouteId", desired)
        changed |= route_changed

    if not stage["AutoDeploy"] and (changed or not previous_deployment):
        deployment = api("create-deployment", body={"Description": "SkillLink JWT de Microsoft Entra ID"})
        api("update-stage", body={"StageName": args.stage, "DeploymentId": deployment["DeploymentId"]})
    stage = wait_for_stage(api, api_id, args.stage, previous_deployment, changed)
    deployed_routes = api("get-routes").get("Items", [])
    verified = []
    for route_key, scopes in ROUTES.items():
        route = find_unique(deployed_routes, "RouteKey", route_key)
        if route["AuthorizationType"] != "JWT" or route.get("AuthorizerId") != authorizer_id or sorted(route.get("AuthorizationScopes", [])) != sorted(scopes):
            raise RuntimeError(f"API Gateway devolvió una autorización inesperada en {route_key}.")
        verified.append({key: route[key] for key in ("RouteKey", "AuthorizationType", "AuthorizationScopes", "AuthorizerId", "Target")})

    endpoint = selected["ApiEndpoint"].rstrip("/")
    if args.stage != "$default":
        endpoint += "/" + quote(args.stage, safe="")
    public = f"{endpoint}/api/v1"
    probes = [
        probe("Salud de Core", f"{public}/public/health", [200]),
        probe("Catálogo público consultado desde AWS", f"{public}/catalogo/publicaciones?limite=1", [200]),
        probe("Ruta privada sin JWT", f"{public}/auth/me", [401]),
        probe("Ruta privada con JWT inválido", f"{public}/auth/me", [401], headers={"Authorization": "Bearer invalid"}),
    ]
    frontend = find_unique(apis, "Name", "skilllink-frontend", required=False)
    if frontend:
        frontend_url = frontend["ApiEndpoint"].rstrip("/")
        probes.extend([
            probe("Frontend publicado", frontend_url, [200]),
            probe("Una misma API en frontend y Gateway", f"{frontend_url}/config.json", [200], verify_api_base=endpoint),
            probe("Preflight de la SPA", f"{public}/auth/me", [200, 204], method="OPTIONS", headers={
                "Origin": frontend_url,
                "Access-Control-Request-Method": "GET",
                "Access-Control-Request-Headers": "authorization",
            }),
        ])
    else:
        probes.append({"check": "Frontend publicado", "passed": False, "error": "No aparece skilllink-frontend en esta región."})
    return {
        "ObservedUtc": datetime.now(timezone.utc).isoformat(),
        "Region": args.region,
        "Api": selected["Name"],
        "ApiId": api_id,
        "Endpoint": endpoint,
        "Stage": args.stage,
        "DeploymentId": stage["DeploymentId"],
        "Changed": changed,
        "Authorizer": {key: authorizer[key] for key in ("Name", "AuthorizerId", "AuthorizerType", "IdentitySource", "JwtConfiguration")},
        "Routes": verified,
        "HttpProbes": probes,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--region", default="us-east-1")
    parser.add_argument("--stage", default="$default")
    parser.add_argument("--tenant-id", default="72fd0b5a-8a6a-4cff-89f6-bde961f7e250")
    parser.add_argument("--audience", default="393a4087-9e4d-41c4-a0ce-1755b1ba0d2f")
    parser.add_argument("--output", type=Path, default=Path("aws-ep6-observado.json"))
    args = parser.parse_args()
    try:
        report = configure(args)
        args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    except (RuntimeError, OSError, subprocess.TimeoutExpired, ValueError) as error:
        print(error, file=sys.stderr)
        return 1
    print(f"JWT confirmado en {len(report['Routes'])} rutas. Evidencias: {args.output.resolve()}")
    for result in report["HttpProbes"]:
        state = "OK" if result["passed"] else "REVISAR"
        print(f"{state}  {result['check']}  {result.get('status', result.get('error', ''))}")
    return 0 if all(result["passed"] for result in report["HttpProbes"]) else 1


if __name__ == "__main__":
    sys.exit(main())
