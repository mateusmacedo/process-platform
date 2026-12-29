# Módulo `edge-distribution`

A borda do painel (L5): uma distribuição do CloudFront com duas origens, o balanceador e o bucket dos arquivos estáticos. Só os caminhos de `static_paths` têm cache; todo o resto vai ao balanceador sem cache, com os cookies, os cabeçalhos e os métodos do navegador.

```hcl
module "distribution" {
  source = "../../../modules/edge-distribution"

  name                      = "process-platform-local-panel"
  domain_name               = "backoffice.localhost"
  certificate_arn           = local.contract["platform/alb/certificate-arn"]
  origin                    = { domain_name = "origem.example.com", port = 443 }
  origin_verify_header      = { name = "X-Origin-Verify", value = random_password.origin_verify.result }
  static_bucket_domain_name = local.contract["backoffice/static-bucket/domain-name"]
  static_paths              = ["/_next/static/*", "/favicon.ico"]
}
```

- **Cache**: tela e resposta de API dependem de quem pede, e por isso usam a política gerenciada `CachingDisabled`. Os estáticos usam a `CachingOptimized`, que segue o `Cache-Control` do objeto.
- **Origem**: HTTPS por padrão. O `origin_verify_header` é o que o balanceador exige para atender; o valor tem pelo menos 32 caracteres e é sensível.
- **Tempo real**: `origin_read_timeout_seconds` (60 por padrão) é o silêncio que a distribuição tolera, e não a duração do canal. O batimento é a cada 15 s ([ADR 0045](../../../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)), e o módulo recusa um prazo que não o cubra.
- **Bucket**: a distribuição lê por origin access control. Quem libera a leitura é a política do bucket (`cloudfront_account_id` do módulo [`s3-bucket`](../s3-bucket/README.md)).
- **Cabeçalhos de segurança**: o S3 não manda os que o painel põe em toda resposta, e uma response headers policy os repõe. Mudou um cabeçalho em `next.config.js`, mude aqui também.
- **Certificado**: na AWS, o do CloudFront mora em `us-east-1`.
- **Registro de acesso**: em JSON, pela entrega v2 (CloudWatch), num bucket próprio (`<name>-edge-logs`) que expira em `access_logs_retention_days` (90 por padrão). Leva o caminho pedido, e nunca a consulta, o `Referer` nem os cookies. Quem lê esse bucket fica registrado noutro (`<name>-s3-access-logs`). O CloudFront só aceita essa entrega em `us-east-1`.
- Saídas: `id`, `arn`, `domain_name` e `access_logs_bucket_name`.
