# activity-worker

Worker de atividades do Temporal em Go ([ADR 0008](../../../docs/adr/0008-adapters-de-runtime.md), [ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)): executa as atividades automáticas do catálogo (`http.request.v1`, `email.send.v1`) na fila `activity-standard`, com o registro de efeitos e as vagas por conexão. O mesmo módulo tem uma entrada HTTP em Lambda, a conferência de um campo do formulário por API ([ADR 0054](../../../docs/adr/0054-conferencia-de-campo-por-api-externa.md)). O núcleo puro fica em `internal/core` e o entrypoint em `cmd/activity-worker`, que atende HTTP quando existe `AWS_LAMBDA_RUNTIME_API` e roda o worker quando não existe; a imagem do worker segue o [guia de imagens de container](../../../docs/guides/imagens-de-container.md).

O worker atende a fila `activity-standard` do Temporal, sem Worker Versioning: cada versão do catálogo do perfil `standard` é uma atividade com o nome `<name>.v<version>`. A falha sai como `ApplicationError` do tipo `ActivityTransient` (repete), `ActivityFailed` (não repete, detalhe `{code, message}`) ou `UncertainEffect` (não repete, detalhe `{message}`); a causa fica só no log da tentativa.

## Contrato de container

- Porta de `PORT` (padrão `8080`) e health em `GET /health` (`204` sem corpo).
- Health check do orquestrador pelo próprio binário: `/activity-worker health` consulta o `/health` do processo no ar e sai com `0` quando ele responde `2xx`, ou com `1`. A imagem distroless não tem shell nem `curl`.
- Logs JSON no stdout, com o nível de `LOG_LEVEL` (`debug`, `info`, `warn` ou `error`). Toda linha de uma tentativa leva `activity`, `effectKey` (a chave da operação), `attempt`, `workspaceId`, `runId` e `activationId`, que a ligam aos logs do `run` e do `task`; o `RunID` do log do SDK é a execução do workflow no Temporal, e não a da plataforma.
- Métricas em linhas EMF (Embedded Metric Format da CloudWatch) no stdout, fora do log e da redação dele: cada chamada a um conector escreve `ConnectorCallDuration` (ms) e `ConnectorFailures` (0 ou 1), no namespace `ProcessPlatform`, em dois conjuntos de dimensões, `Service` (`activity-worker`) com `Connector` (`http` ou `email`) e os dois com `Application` (`activity-worker`), como nos serviços Java; `activity`, os ids da tentativa e, na falha, `outcome` (`not_sent`, `refused` ou `unanswered`) vão como campos da linha.
- No `SIGTERM`, o worker drena o trabalho em curso e o servidor do health fecha por último, dentro do prazo de parada do orquestrador (30 s); o processo sai com `0`.
- Configuração por variável de ambiente, lida e validada uma vez na partida (`cmd/activity-worker/config.go`); valor inválido encerra o processo com `1` e a lista dos problemas no log.

## Configuração

| Variável                      | Origem (SSM do stage)                    | Uso                                                                                                                                                             |
| ----------------------------- | ---------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `TEMPORAL_ADDRESS`            | `temporal/frontend/address`              | Servidor do Temporal                                                                                                                                            |
| `TEMPORAL_NAMESPACE`          | `temporal/namespace/name`                | Namespace do Temporal                                                                                                                                           |
| `ACTIVITY_TABLE_NAME`         | `activity-worker/table/name`             | Tabela de efeitos e vagas                                                                                                                                       |
| `CONNECTION_SECRET_PREFIX`    | `process/connections-secret-prefix/name` | Prefixo dos segredos das conexões (`<prefixo><workspaceId>/<connectionId>`)                                                                                     |
| `SES_SENDER_ADDRESS`          | `platform/ses/sender-address`            | Remetente fixo da plataforma no `email.send`; o destino da conexão vai no `Reply-To`                                                                            |
| `HTTP_PRIVATE_ALLOWLIST`      | só no local                              | `host:porta` internos que o conector HTTP pode chamar; recusada sem `STAGE=local` e sem `AWS_ENDPOINT_URL` do Floci (loopback, `floci` ou `localhost.floci.io`) |
| `STAGE`                       | só no local (`local`)                    | Libera a `HTTP_PRIVATE_ALLOWLIST`                                                                                                                               |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | `observability/otlp/endpoint` (opcional) | Collector dos traces; sem ele, o worker sobe sem tracing                                                                                                        |
| `AWS_ENDPOINT_URL`            | só no local                              | O Floci; o SDK da AWS a lê sozinho                                                                                                                              |

A atividade continua o trace que veio no cabeçalho do Temporal e nunca começa um. Cada chamada à AWS aparece dentro dela, com o nome da operação, como `DynamoDB.GetItem`. Os spans saem sem id nem mensagem de erro, o conector HTTP não manda contexto de trace ao destino, e o log ganha `traceId` e `spanId` quando o trace é amostrado ([ADR 0056](../../../docs/adr/0056-traces-no-temporal.md)).

## Conferência de campo (Lambda)

`POST /v1/workspaces/{workspaceId}/field-checks`, com o token de máquina do `task` ou do `run` e o escopo `process-platform-services/connections.check`:

```json
{
  "connectionId": "c1",
  "path": "/cnpj/v1/{valor}",
  "value": "12345678000190",
  "personId": "p1",
  "purpose": "typing"
}
```

| Resposta                                                   | Quando                                                                                                                                                                                                                                     |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `200 {"result": "accepted" \| "refused" \| "unavailable"}` | 2xx aceita; 400, 404, 410 e 422 recusam; o resto, o prazo, o destino bloqueado e o segredo ou a conexão ausentes são indisponível. O valor com `..`, caractere de controle ou, num segmento do caminho, barra solta é recusado sem chamada |
| `400 invalid_input`                                        | Pedido incompleto, id fora do formato, valor acima de 200 caracteres ou caminho inválido                                                                                                                                                   |
| `401 unauthenticated`, `403 forbidden`                     | Token inválido; outro client que não o do `task` nem o do `run`, ou sem o escopo                                                                                                                                                           |
| `503 keys_unavailable`                                     | O provedor não entregou as chaves que conferem o token                                                                                                                                                                                     |
| `429 rate_limited`                                         | 20 conferências por minuto da pessoa, ou a taxa ou as vagas da conexão                                                                                                                                                                     |

### Lote

`POST /v1/workspaces/{workspaceId}/field-check-batches`, com os mesmos tokens, confere vários valores de uma vez, como as células de um grupo. A linha `field_check_batch` do log diz quem chamou em `caller` (`task` ou `run`, nunca o id do client):

```json
{
  "personId": "p1",
  "purpose": "deciding",
  "items": [
    {
      "connectionId": "c1",
      "path": "/cnpj/v1/{valor}",
      "value": "12345678000190"
    },
    {
      "connectionId": "c1",
      "path": "/cnpj/v1/{valor}",
      "value": "98765432000110"
    }
  ]
}
```

A resposta traz um resultado por item, na ordem do pedido:

```json
{ "results": [{ "result": "accepted" }, { "result": "unavailable" }] }
```

- De 1 a 500 itens, com até 50 valores distintos (conexão, caminho e valor); o repetido é conferido uma vez. Acima de 50, `400 too_many_checked_values`, com a contagem na mensagem. Um item inválido recusa o lote inteiro, com `400 invalid_input`, sem gastar limite.
- O lote conta 1 no limite da pessoa e 1 por valor chamado na taxa da conexão. As vagas e a taxa são tomadas antes da primeira chamada: se não couber, `429 rate_limited` para o lote inteiro, sem chamada nenhuma. A taxa já contada não é devolvida.
- As chamadas saem em paralelo, uma por vaga ocupada (a capacidade da conexão; ao preencher, a metade). O prazo é o mesmo de 7,5 s: o valor que não voltou é `unavailable`, e ao concluir vale o resultado guardado, quando houver.
- O log é uma linha `field_check_batch` por lote, com itens (`cells`), distintos, contagens por veredito, códigos dos passos que falharam e duração; a medida EMF leva `FieldCheckBatchDuration`, `FieldCheckBatchFailures` e as contagens `FieldCheckBatchAccepted`, `Refused` e `Unavailable`.

O `GET /health` responde 204. A ordem da conferência de um valor é: limite da pessoa, leitura da conexão no `process` (com o client de máquina do `activity-worker`), vaga, taxa e chamada `GET` pelo mesmo cliente protegido das atividades, sem seguir redirecionamento e sem ler o corpo. Ao preencher (`typing`), usa o resultado guardado por 5 minutos e só metade das vagas e da taxa (no mínimo 1); ao concluir (`deciding`), sempre chama a API e usa o guardado só se ela falhar. O prazo é de 3 s na API e 7,5 s na função. O log leva workspace, conexão, pessoa (o id interno), resultado, código do passo que falhou e duração, nunca o valor, o endereço nem o segredo; o pedido recusado antes da conferência deixa a linha `field_check_denied`, com o código.

Variáveis da função (o `serverless.yml` as lê do SSM): `OIDC_ISSUER`, `OIDC_URL`, `OAUTH_BASE_URL`, `TASK_CLIENT_ID`, `RUN_CLIENT_ID`, `WORKER_CLIENT_ID`, `WORKER_CLIENT_SECRET_ARN`, `PROCESS_BASE_URL`, `ACTIVITY_TABLE_NAME`, `CONNECTION_SECRET_PREFIX`, `LOG_LEVEL` e, opcional, `OTEL_EXPORTER_OTLP_ENDPOINT`. A URL base é publicada em `activity-worker/api/base-url`. Na tabela do worker, o cache é `CHECK#<workspaceId>#<connectionId>`, com o HMAC-SHA-256 do destino, do caminho e do valor (a chave sai do segredo do client de máquina), e o limite por pessoa é `RATE#PERSON#<personId>`, os dois com TTL. O deploy é `pnpm nx deploy activity-worker`, depois do `process`.

Com o Collector configurado, a conferência continua o trace de quem chamou e o repassa ao `process`, e nunca à API externa nem ao provedor de identidade ([ADR 0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)).

## Estrutura

```text
cmd/activity-worker/   main, configuração, health, montagem (engine.go), tradução para o
                       Temporal (activities.go: atividades, ApplicationError e Monitor)
                       e métricas EMF da chamada aos conectores (connector_metrics.go)
internal/core/         núcleo puro: pedido, catálogo (porta), Runner, erros e portas
                       (ActivityHandler, EffectStore, SlotPool, RateWindow, Monitor, Clock)
internal/catalog/      adaptador do catálogo: lê entries/ (go:embed) e valida a entrada
                       pelo esquema (jsonschema v6)
internal/dynamo/       registro de efeito, vagas e janela por minuto na tabela do worker
                       (escrita condicional)
internal/secrets/      leitor do segredo da conexão no Secrets Manager (sem cache)
internal/outbound/     saída HTTP dos conectores: cliente com o destino interno e a porta
                       fora de 80 e 443 recusados no Dial, segredo, idempotência,
                       classificação da falha e leitura da resposta da operação
internal/httpcall/     conectores http.request e http.operation, sobre o outbound
internal/soapcall/     conector soap.call, sobre o outbound: envelope SOAP 1.1 e 1.2,
                       leitura da resposta e Fault
internal/email/        conector email.send (SES v2, remetente da plataforma, sem
                       retentativa do SDK)
```

### Catálogo embutido

As entradas vêm de `packages/contracts/activities` (uma por versão, imutáveis). O alvo `contracts:sync-go` as copia para `internal/catalog/entries/`, pasta ignorada pelo git, e o `test`, o `lint` e o `build` deste projeto dependem dele; a imagem copia direto de `packages/contracts`. Para `go test`, `go vet` ou o gopls fora do Nx, rode antes `pnpm nx run contracts:sync-go`.

### Execução de uma atividade

O `core.Runner` valida o pedido e a entrada, lê o efeito da chave (concluído devolve a saída gravada; enviado sem concluído fica incerto, salvo repetição segura da atividade ou cabeçalho de idempotência da conexão), ocupa uma vaga da conexão (sem vaga, falha transitória), conta a chamada na janela de um minuto da conexão (`ratePerMinute`, padrão 60; acima do limite, falha transitória `rate_limited`, com `NextRetryDelay` até o minuto seguinte mais 1 s), grava o enviado, chama o conector com prazo menor que o da atividade, grava o concluído e libera a vaga. A falha sai como `*core.ActivityError`, com `Kind` (`transient`, `failed` ou `uncertain`) e `Code` estável.

Na tabela, a janela é o item `PK = RATE#<workspaceId>#<connectionId>`, `SK` = início do minuto em epoch (segundos), com o contador somado por escrita condicional abaixo do limite e `expiresAt` dois minutos depois do início. O conector HTTP manda no cabeçalho de idempotência da conexão o SHA-256 (hex) da `effectKey`, e não a chave crua. O `email.send` recusa (`recipient_not_allowed`, falha permanente) o destinatário fora dos `allowedRecipientDomains` da conexão, quando a lista existe (domínio inteiro, sem subdomínios, um endereço só).

### Operação de contrato importado

O `http.operation` chama a operação de um contrato importado (OpenAPI ou parecido). A entrada do catálogo diz `"contract": "operation"`, e os campos, os lugares deles na chamada e os erros vêm no membro `operation` do pedido, gravado na versão publicada do processo (`core.Operation`).

- **Entrada**: conferida contra os campos da operação antes da chamada; o que não bate sai como `invalid_input`, com o nome de cada campo. Contrato que o worker não sabe chamar sai como `operation_invalid`.
- **Montagem**: cada campo vai no caminho, na consulta, no cabeçalho ou no corpo (JSON ou formulário), como o contrato manda. O valor do caminho ocupa um segmento só: a barra é escapada, e `.` e `..` são recusados. O contrato não escolhe cabeçalho de autenticação, de rastro nem de transporte, nem o da conexão.
- **Objeto e lista**: o corpo em JSON leva qualquer campo. Na consulta e no formulário entra também a lista de valores simples, com o nome repetido em cada item (`status=nova&status=usada`), a forma padrão do OpenAPI. No caminho, no cabeçalho e em qualquer outro caso, o contrato é recusado como `operation_invalid`. O campo recusado sai com o caminho dele (`itens[0].codigo`), e de cada lista só o primeiro item.
- **Resposta**: só os campos declarados voltam ao processo, também dentro dos objetos e das listas; o que o serviço responde a mais fica de fora sem erro. Resposta que não é JSON, sem campo obrigatório ou com valor de outro tipo sai como `response_invalid`; acima de 1 MiB, ou com mais de 64 KiB de dados, como `response_too_large`. Nos dois casos o serviço pode ter feito o pedido: a operação de leitura (`GET` e `HEAD`) tenta de novo, e as demais abrem incidente incerto. A mensagem diz os campos, e nunca os valores.
- **SOAP**: o `soap.call` faz o mesmo com um serviço SOAP 1.1 ou 1.2, no estilo `document/literal`, no endereço da conexão como ela o escreve. Cada nível de um objeto ou de uma lista tem o seu elemento no contrato, na ordem do envelope. A resposta com `DOCTYPE`, com mais de 32 níveis ou em codificação que não seja UTF-8 ou ISO-8859-1 sai como `response_invalid`. O `Fault` com o detalhe que o contrato declara é recusa definitiva, com o código do erro do processo. O não declarado sai como `soap_fault`, pelo código dele: `Client`, `Sender`, `VersionMismatch`, `MustUnderstand` e `DataEncodingUnknown` recusam a mensagem, e a falha é definitiva; `Server`, `Receiver`, um código do serviço ou nenhum não dizem se o efeito aconteceu, e a falha vira incidente de efeito incerto, como no 5xx. O texto do `Fault` não vai a log, medida nem incidente. Na medida, o conector é `soap`.
- **Erro do contrato**: a resposta 4xx que o contrato declara chega ao processo com o código declarado, que a borda de erro captura. No log, na medida e no registro de efeito o código é sempre `operation_error`, porque o declarado é texto de quem importou o contrato.

## Comandos

```bash
pnpm nx test activity-worker
# integração com o Floci no ar (DynamoDB e SES em localhost:4566), depois do contracts:sync-go
(cd apps/backend/activity-worker && go test -race -tags integration ./...)
pnpm nx lint activity-worker
pnpm nx build activity-worker              # .bin/bootstrap.zip da Lambda da conferência
pnpm nx deploy activity-worker             # a conferência na Lambda do Floci
pnpm nx docker:build activity-worker       # imagem process-platform/activity-worker:<tag>
pnpm nx docker:run activity-worker         # publica a imagem e aplica o infra-local-services (o worker no ECS do Floci)
pnpm nx docker:push-floci activity-worker  # publica no ECR do Floci (process-platform-activity-worker)
pnpm nx smoke activity-worker              # prova no Floci a conferência em lote
```
