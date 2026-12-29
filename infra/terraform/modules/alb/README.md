# Módulo `alb`

ALB compartilhado da plataforma (L1). O listener HTTPS tem ação padrão `404` em JSON, e os serviços (L4) penduram as regras nele com o [`service-route`](../service-route/README.md), sem alterar a plataforma. A porta HTTP só redireciona para o HTTPS com 301. Os access logs vão para um bucket S3 do próprio módulo ([ADR 0014](../../../../docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md)).

```hcl
module "alb" {
  source = "../../../modules/alb"

  name               = "process-platform-local"
  subnet_ids         = module.network.public_subnet_ids
  security_group_ids = [module.network.alb_security_group_id]
  certificate_arn    = aws_acm_certificate.alb.arn
}
```

- **TLS**: porta `https_port` (443) com a política `ssl_policy` (`ELBSecurityPolicy-TLS13-1-2-2021-06`). O certificado vem de fora do módulo: no ambiente local, autoassinado e importado no ACM do Floci pelo env `platform`.
- **Buckets de log**: `<nome>-alb-access-logs` recebe os access logs do ALB e registra os próprios acessos (S3 server access logging) em `<nome>-s3-access-logs`, separado para o registro não gerar registro de si mesmo. Os dois têm acesso público bloqueado, SSE-S3 (o único aceito pelo ALB), versionamento, expiração em `access_logs_retention_days` (90) e política que só aceita o serviço que entrega os logs, e só por HTTPS. `access_logs_force_destroy` (falso por padrão) deixa o destroy levar os logs, o que só faz sentido em ambiente descartável.
- WAF e deletion protection entram com usuários externos e conta AWS ([ADR 0011](../../../../docs/adr/0011-estrutura-profissional-do-terraform.md)).
- **Listeners a mais**: cada porta de `additional_https_ports` vira um listener HTTPS com o mesmo certificado, a mesma política e o `404` padrão, para o serviço que precisa de origem própria; a saída `additional_https_listener_arns` dá o ARN pela porta. No ambiente local, a 3000 é a origem do painel ([ADR 0050](../../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).
- No Floci os listeners abrem as portas **dentro do container do emulador**; o `infra/local` publica a 443 em `127.0.0.1:8443`, a 80 em `127.0.0.1:8088` e a 3000 em `127.0.0.1:3000`.
- **Interno** (`internal = true`): sem endereço público, sem certificado e sem listener da plataforma. Cada serviço (L4) cria o próprio listener, porque o Floci troca o `Host` do pedido que chega pelo API Gateway e uma regra por host não casaria. Os access logs continuam ligados.
