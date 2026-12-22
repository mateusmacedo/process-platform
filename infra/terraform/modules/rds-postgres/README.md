# Módulo `rds-postgres`

Instância Postgres da camada de dados (L2), com o DB subnet group, um security group que só aceita a porta do banco a partir dos security groups liberados e a senha do usuário mestre gerada aqui e guardada no Secrets Manager.

```hcl
module "temporal_database" {
  source = "../../../modules/rds-postgres"

  name                       = "process-platform-local-temporal"
  vpc_id                     = local.platform.vpc_id
  subnet_ids                 = local.platform.subnet_ids
  allowed_security_group_ids = [local.platform.services_security_group_id]
  username                   = "temporal"
  deletion_protection        = false
}
```

- O banco é do Terraform, porque guarda dado que sobrevive ao código ([ADR 0004](../../../../docs/adr/0004-serverless-e-terraform.md)); o serviço só o alcança pelo SSM.
- Nasce cifrado, privado (`publicly_accessible = false`), com a versão fixada (`engine_version`, sem atualização automática de minor) e com backup automático (`backup_retention_days`, padrão 7).
- `deletion_protection` (padrão `true`) liga a proteção da API, pede o snapshot final (`<nome>-final`) no destroy e deixa o segredo apagado recuperável por 30 dias. O ambiente local desliga, para o `destroy` levar tudo; é o mesmo critério das tabelas e dos buckets, em vez do `prevent_destroy`, que não desliga por variável.
- A senha (32 caracteres, sem especiais, para entrar em DSN e em variável de ambiente sem escape) é efêmera (`ephemeral "random_password"`) e chega ao banco e ao segredo `<nome>/master-password` só pelos atributos só de escrita (`password_wo` e `secret_string_wo`): não fica no state. O segredo guarda o texto puro, para a tarefa ECS recebê-la pelo `secrets` com `valueFrom` no ARN. Subir `password_version` gera e grava uma senha nova nos dois; quem a lê precisa de tarefa nova. Pede Terraform 1.11 ou mais novo.
- Saídas: `address`, `port`, `arn`, `username`, `secret_arn` e `security_group_id`.
