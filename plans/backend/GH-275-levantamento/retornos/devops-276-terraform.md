# Retorno do devops: Terraform da operação assistida (#276, passo 1.5)

Worktree `GH-276`. Sem commit, sem `apply`, sem `nx`, Gradle ou container.

## Arquivos

- `infra/terraform/envs/local/data/main.tf`: tabela, duas filas com DLQ, evento `workspace.deleted.v1`, dois segredos vazios e 12 parâmetros SSM.
- `infra/terraform/envs/local/data/tests/assistance.tftest.hcl` (novo) e `envs/local/data/project.json` (o alvo `test` roda também o teste do env).
- `infra/terraform/envs/local/platform/identity.tf` e `main.tf`: escopo `permissions.read`, cliente de máquina `assistance`, segredo e SSM.
- `infra/terraform/envs/local/access/main.tf`: o `access` passa a aceitar o cliente `assistance`.
- `infra/terraform/modules/observability-stack/variables.tf` e o teste dele: alerta das duas DLQs.
- `infra/terraform/README.md` (uma frase sobre o teste do env) e `docs/guides/ordem-de-implantacao.md` (tabela de L2 do `assistance`).

## O que cada teste prova

`envs/local/data/tests/assistance.tftest.hcl` (provedor simulado; 4 de 4 passam; antes da mudança falhava por `local` inexistente):

| Teste                                                     | Prova                                                                                                                                                             |
| --------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `suggestion_index_copies_only_what_the_change_feed_reads` | `gsi1` é `gsi1pk`/`gsi1sk`, `INCLUDE` com exatamente `personId`, `intent` e `revision`; `text`, `answers`, `design`, `proposal`, `question` e `answer` ficam fora |
| `suggestion_queue_waits_six_times_the_consumer_timeout`   | visibilidade 900 s e retenção 1 dia                                                                                                                               |
| `assistance_receives_only_the_workspace_deletion`         | a fila de entrada recebe só `workspace.deleted.v1`, e a policy libera uma regra                                                                                   |
| `contract_publishes_what_the_assistance_reads`            | as 12 chaves do contrato existem                                                                                                                                  |

Limite da prova: os três primeiros conferem os `local` que o env passa aos módulos, e não o recurso planejado (o `terraform test` não alcança recurso de módulo filho). Que o módulo aplica o que recebe está nos testes de `dynamodb-table` (`included_projection`) e `sqs-queue`.

`observability-stack`: 28 de 28; as duas DLQs do `assistance` têm alerta (falhou antes da mudança).

## Conferências

- Comando `test` do env `data` rodado inteiro (mesmo texto do `project.json`): 10, 2, 13, 9, 9, 6 e 4 testes, todos passam.
- `terraform validate` em `platform`, `access` e `data`, `terraform fmt -check -recursive`, `check-legacy-name` e `check-floci-only`: ok.
- `check-workspace-deletion`: **falha, esperada**: `apps/backend/assistance` tem a fila de entrada e ainda não trata `workspace.deleted.v1` no código de produção. Fecha no passo 1.6. Não mexi em `EXCEPTIONS`.
- **Não rodado**: `biome ci` sobre o `project.json`. O gancho `heavy-guard` recusou o comando que o continha, e não tentei de novo. Rodar: `pnpm format:check`.
- **Não rodado**: `tflint` (não conferi se está instalado; alvo `lint` do Nx), `nx`, `apply` e qualquer coisa no Floci. O efeito no Floci não está provado.

## Ordem de implantação

A ordem das camadas não muda: `platform` (L1), `data` (L2), `temporal`, `access` (L4), `services`, deploys.

```bash
pnpm nx apply infra-local-platform
pnpm nx apply infra-local-data
pnpm nx apply infra-local-access
```

O `infra-local-access` passa a exigir `assistance/cognito-client/id` e falha no `plan` sem o `platform` aplicado. Depois, uma vez: `pnpm nx run-many -t test -p infra-local-data,infra-local-observability` e `pnpm format:check`.

As chaves dos fornecedores são gravadas pelo mantenedor nos segredos `process-platform/local/assistance/openai-api-key` e `.../anthropic-api-key` (antes da parte 2 do plano).

## Como voltar atrás

Reverter os arquivos e aplicar `access`, depois `data`, depois `platform` (ordem inversa, para o `access` largar o cliente antes de ele sumir). Tabela e filas são novas, sem migração. **Perde dados**: o `destroy` ou a reversão apagam a tabela e, sem janela de recuperação, as chaves gravadas à mão, que teriam de ser gravadas de novo.

## O que depende dos outros papéis

### Passo 1.6 (`serverless.yml`, fora dos meus arquivos)

Base dos parâmetros: `/process-platform/<stage>/<região>/`.

| Função     | Ações                                                                                  | Recurso (SSM)                                                                                                                   |
| ---------- | -------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| API        | `dynamodb:GetItem`, `PutItem`, `UpdateItem`, `Query`                                   | `assistance/table/arn` e `<arn>/index/gsi1`                                                                                     |
| API        | `sqs:SendMessage`                                                                      | `assistance/suggestions-queue/arn`                                                                                              |
| API        | nenhum segredo                                                                         |                                                                                                                                 |
| Consumidor | `dynamodb:GetItem`, `PutItem`, `UpdateItem`, `Query`                                   | `assistance/table/arn`                                                                                                          |
| Consumidor | `sqs:ReceiveMessage`, `DeleteMessage`, `GetQueueAttributes`, `ChangeMessageVisibility` | `assistance/suggestions-queue/arn` e `assistance/inbox-queue/arn`                                                               |
| Consumidor | `secretsmanager:GetSecretValue`                                                        | `assistance/cognito-client/secret-arn` (e, na #277, `assistance/openai-key/secret-arn` e `assistance/anthropic-key/secret-arn`) |

- As transações da persistência de hoje usam só `Put` e `Update` (conferido por grep nas chamadas, com o código ainda em edição). Se entrar `ConditionCheck`, falta `dynamodb:ConditionCheckItem`.
- O consumidor atual ainda lê `assistance/table/stream-arn`, que **não existe** (a tabela não tem stream, pelo desenho): o deploy dele falha até o 1.6 trocar o gatilho de stream pelos dois SQS.
- Gatilhos: sugestões com `timeout` 150 s, `batchSize` 1, `maximumConcurrency` 5 e `ReportBatchItemFailures`. A fila de entrada tem visibilidade de 360 s: a função dela precisa de `timeout` de no máximo 60 s.
- `assistance/api/base-url` e `api/id` nascem no `serverless.yml`, como nos outros serviços. O endereço do `access` e o do `process` são `access/api/base-url` e `process/api/base-url`.
- Token de máquina: `assistance/cognito-client/id`, `.../secret-arn` e `platform/cognito-user-pool/oauth-base-url`.

### `access` (backend D)

- O escopo novo é `process-platform-services/permissions.read`. O `application.properties` do `access` ainda não tem configuração para ele (só `directory.read` e `workspaces.status`): a rota de permissões para máquina precisa exigi-lo.

### BFF (passo 1.7)

- Juntar o `assistance` à lista de `<serviço>/api/base-url` de `envs/local/backoffice/main.tf`. Não fiz agora: o parâmetro ainda não existe, e o `apply` do `backoffice` falharia.

### Painel e alertas (passo 1.9)

Faltam: nomes e namespace finais das medidas do desenho, seção 6 (`SuggestionStageMillis`, `SuggestionFirstPartMillis`, `ToolCalls`, `PartsRejected`, `SuggestionCancellations`, `SpendHeldAtMaximum`, `SpendRefusals`), o limiar da taxa de falha e o de "gasto perto do teto", e o painel no `observability-stack`. O alerta de DLQ já está; os logs das funções já entram pelo prefixo `/aws/lambda/`.

### Documentação fora dos meus arquivos

- `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`: acrescentar `process-platform-local-assistance-inbox-dlq` e `...-assistance-suggestions-dlq`. O alerta novo manda seguir esse runbook. Na DLQ de sugestões, o pedido vale 1 hora: reprocessar depois disso não gera nada (não conferido no código do consumidor).

## Decisões

1. **Onde provar a projeção.** a) teste do env `data`, com o alvo `test` estendido: confere a configuração real; é padrão novo (até aqui só módulos têm teste). b) caso no teste do módulo `dynamodb-table`: segue o padrão, mas testa uma cópia dos valores. c) módulo próprio da tabela: estrutura a mais. **Escolhida: a**. Diverge do padrão: a confirmar. Fonte: `envs/local/data/project.json` (alvo `test`), `infra/terraform/README.md:54`.
2. **RDS no teste simulado.** O mock não aceita o recurso efêmero da senha. a) `override_module` e `random` real; b) mudar o módulo. **Escolhida: a**; não toca em produção.
3. **"Alarme de DLQ".** a) incluir as DLQs na lista `failure_queues` (alerta do Grafana por nome de fila, não depende de medida do serviço); b) deixar para o 1.9. **Escolhida: a**, pelo item 2 do pedido; o item 5 vale para painel e alertas por medida. O repositório não tem alarme do CloudWatch.
4. **Segredo do fornecedor.** a) um por fornecedor (OpenAI e Anthropic, ADR 0065:16); b) um só com os dois. **Escolhida: a**: o mantenedor grava cada chave sem editar JSON, e a permissão é por chave. Sem `secret_version`.
5. **Camada do segredo.** a) `data` (L2): é do serviço, sobrevive ao código e o teste alcança; b) `platform`, como os segredos dos clientes. **Escolhida: a**.
6. **Parâmetros além do desenho.** O desenho lista `dlq/url`; publiquei também `dlq/arn`, como o `integration`. `api/base-url` ficou fora (é do `serverless.yml`, ADR 0004).
7. **Visibilidade e retenção.** Sugestões: 900 s (6 × 150 s, `apps/backend/AGENTS.md`, Performance) e retenção de 1 dia (desenho, 4.2). Entrada: 360 s e 4 dias, como as vizinhas. `max_receive_count` 5 e DLQ de 14 dias pelo padrão do módulo. O consumidor encurta a visibilidade para 60 s por mensagem (desenho, 4.5 e 4.2): divergência que o desenho já manda registrar no relatório.
8. **Proteção e PITR.** Desligados, como as vizinhas no Floci. Criptografia ligada pelo módulo.
9. **Sem stream na tabela** (desenho: sem outbox, pedido direto à fila).
10. **`serverless.yml`.** O desenho o põe no papel do devops (passo 6 da tabela), mas o pedido não o lista nos meus arquivos e o numera como 1.6. **Escolhida: não editar** e entregar a lista de permissões.
11. **Guia de ordem.** A ordem não muda, mas o guia lista os recursos de L2 por serviço: acrescentei a tabela.

`GetItem`, `PutItem`, `UpdateItem` e `Query` e os nomes `gsi1pk`, `gsi1sk`, `personId`, `intent` e `revision` conferem com `DynamoChangedSuggestions.java` e `AssistanceTable.java` no estado em que li (outro agente ainda editava).
