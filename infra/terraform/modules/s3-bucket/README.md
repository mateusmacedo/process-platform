# Módulo `s3-bucket`

Bucket S3 da camada de dados (L2), com acesso público bloqueado, ACLs desligadas (`BucketOwnerEnforced`), cifragem em repouso (SSE-S3), versionamento, política que só aceita HTTPS e registro de acesso num segundo bucket, com o sufixo `-logs`.

```hcl
module "board_attachments" {
  source = "../../../modules/s3-bucket"

  name          = "process-platform-local-board-attachments"
  force_destroy = true
}
```

- O dado sobrevive ao código: quem é dono do bucket é o Terraform, e o serviço só o consome pelo SSM, com a permissão na role dele ([ADR 0004](../../../../docs/adr/0004-serverless-e-terraform.md), [ADR 0009](../../../../docs/adr/0009-camadas-e-ordem-de-implantacao.md)).
- `name` tem de 3 a 58 caracteres (minúsculas, dígitos e hífen), para o bucket do registro caber nos 63 do S3.
- `force_destroy` fica desligado por padrão: o S3 recusa apagar um bucket com objetos, e essa é a proteção contra exclusão, porque o `prevent_destroy` do Terraform não pode ser desligado por variável. O ambiente local liga, para o `destroy` levar os objetos junto.
- O objeto atual não expira, a não ser o que leva a etiqueta de `expiring_tag` (`{ key, value, days }`, desligada por padrão): serve ao arquivo enviado e nunca usado, como o do formulário ([ADR 0053](../../../../docs/adr/0053-arquivos-do-formulario-no-s3.md)). A versão que o marcador de exclusão esconde sai um dia depois.
- A versão substituída ou apagada continua recuperável por `noncurrent_version_retention_days` (30 por padrão).
- O registro de acesso, com o nome do bucket como prefixo, expira em `access_logs_retention_days` (90 por padrão). As proteções são as dos buckets de log do módulo `alb` ([ADR 0014](../../../../docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md)).
- `cloudfront_account_id` (nulo por padrão) deixa as distribuições do CloudFront daquela conta lerem os objetos, e mais ninguém. É a única permissão que mora na política do bucket, porque quem lê é o serviço da AWS, sem role ([ADR 0009](../../../../docs/adr/0009-camadas-e-ordem-de-implantacao.md)).
- Saídas: `name`, `arn`, `regional_domain_name` e `logs_bucket_name`.
