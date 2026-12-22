# Módulo `dynamodb-table`

Tabela DynamoDB da camada de dados (L2), com chave `pk` e `sk`, cobrança sob demanda, cifragem em repouso, recuperação a um ponto no tempo e proteção contra exclusão.

```hcl
module "access_table" {
  source = "../../../modules/dynamodb-table"

  name                = "process-platform-local-access"
  deletion_protection = false
}
```

- O dado sobrevive ao código: quem é dono da tabela é o Terraform, e o serviço só a consome pelo SSM ([ADR 0004](../../../../docs/adr/0004-serverless-e-terraform.md)).
- `global_secondary_indexes` é opcional: cada índice tem `name`, `hash_key` e `range_key` (string) e é declarado pelo `key_schema`, que substitui o `hash_key` e o `range_key` do índice, marcados como obsoletos no provider AWS 6. Projeta todos os atributos por padrão; `projection_type = "INCLUDE"` com `non_key_attributes` projeta só as chaves e os atributos listados, e `KEYS_ONLY`, só as chaves. Outra projeção, ou `non_key_attributes` fora do `INCLUDE`, é recusada no `plan`.
- `stream_view_type` é opcional: com `KEYS_ONLY`, `NEW_IMAGE`, `OLD_IMAGE` ou `NEW_AND_OLD_IMAGES`, liga o DynamoDB Streams; sem ele, a tabela não tem stream. Outro valor é recusado no `plan`.
- `ttl_attribute` é opcional: liga o TTL no atributo dado, um número com o instante da expiração em segundos desde 1970. O DynamoDB apaga o item vencido sem hora exata, então quem lê não pode contar com a remoção.
- `deletion_protection` e `point_in_time_recovery` ficam ligados por padrão. O ambiente local desliga a proteção, para o `destroy` levar a tabela junto.
- Saídas: `name`, `arn` e `stream_arn` (vazia sem stream).
