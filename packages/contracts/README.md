# contracts

Os esquemas das mensagens entre os serviços (comandos, eventos e atividades), em JSON Schema 2020-12, com os exemplos válidos e inválidos de cada um ([ADR 0031](../../docs/adr/0031-contratos-entre-linguagens.md)). O contrato HTTP de cada serviço não mora aqui: é o OpenAPI gerado e versionado na pasta do serviço (`apps/backend/<serviço>/openapi/openapi.yaml`).

Mora aqui também o catálogo das atividades automáticas ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)), uma entrada imutável por versão de atividade, que o `process` serve e o worker Go embute.

Moram aqui também os casos de conformidade do dialeto de expressões CEL ([ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)), que o JUnit do `process-cel` roda contra o avaliador do backend, e os da regra de exibição de um campo (`form-visibility-cases.json`), que o backend e o painel rodam. O painel só avalia essa regra.

Projeto Nx `contracts` (tags `type:lib` e `scope:shared`), criado pelo gerador `@nx/js:library`. O que ele entrega são os arquivos JSON; o `build` (`tsc`) só compila a conferência em `dist/`, que o `validate` roda.

## Mensagens

| Esquema                                                                                     | Produtor      | Consumidor previsto                    | O que é                                                                                                                                                                                                                                                                                                                                                           |
| ------------------------------------------------------------------------------------------- | ------------- | -------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [`card.created.v1`](./schemas/card.created.v1.json)                                         | `board`       | nenhum fora do `board` por enquanto    | Cartão criado numa coluna, por uma pessoa ou por uma política do quadro                                                                                                                                                                                                                                                                                           |
| [`card.moved.v1`](./schemas/card.moved.v1.json)                                             | `board`       | nenhum fora do `board` por enquanto    | Cartão que mudou de lugar, para outra coluna ou dentro da mesma                                                                                                                                                                                                                                                                                                   |
| [`run.start-requested.v1`](./schemas/run.start-requested.v1.json)                           | `board`       | `run`                                  | Pedido de início da execução de um processo para um cartão, com o vínculo, a versão publicada, os marcos ligados a uma coluna e o responsável do cartão                                                                                                                                                                                                           |
| [`task.dispatched.v1`](./schemas/task.dispatched.v1.json)                                   | `run`         | `task`                                 | Tarefa de uma etapa que pede uma pessoa, com as saídas, as exceções, os campos (com a regra de exibição, quando há), os valores iniciais calculados, o responsável (pessoa ou papel), o prazo e, na tarefa de um item de um para cada, o item; ou a tarefa que desfaz uma etapa concluída da execução cancelada (`compensation`), com a descrição do que desfazer |
| [`task.decided.v1`](./schemas/task.decided.v1.json)                                         | `task`        | `run` e `board`                        | Decisão da pessoa sobre a tarefa: concluir, escolher as saídas ou acionar uma exceção                                                                                                                                                                                                                                                                             |
| [`task.completion-requested.v1`](./schemas/task.completion-requested.v1.json)               | `board`       | `task`                                 | Pedido de conclusão da tarefa que o cartão filho executa, quando uma pessoa o leva para a coluna de conclusão                                                                                                                                                                                                                                                     |
| [`run.decision-rejected.v1`](./schemas/run.decision-rejected.v1.json)                       | `run`         | `task`                                 | Decisão que o workflow recusou: execução pausada ou encerrada, etapa já resolvida ou decisão que não cabe na etapa (`invalid_decision`, com a mensagem)                                                                                                                                                                                                           |
| [`task.withdrawn.v1`](./schemas/task.withdrawn.v1.json)                                     | `run`         | `task`                                 | Etapa que fechou sem a decisão da pessoa (exceção interruptiva, fim do caminho ou prazo): a tarefa fica superada ou, no prazo, vencida                                                                                                                                                                                                                            |
| [`card.milestone-requested.v1`](./schemas/card.milestone-requested.v1.json)                 | `run`         | `board`                                | Pedido para mover o cartão para a coluna do marco que a execução alcançou                                                                                                                                                                                                                                                                                         |
| [`card.create-requested.v1`](./schemas/card.create-requested.v1.json)                       | `integration` | `board`                                | Pedido de um sistema de fora, pela entrada externa, para criar um cartão numa coluna do quadro; a chave é `integrationId:senderKey`                                                                                                                                                                                                                               |
| [`run.external-signal-requested.v1`](./schemas/run.external-signal-requested.v1.json)       | `integration` | `run`                                  | Sinal de fora para a espera por evento de uma execução: o worker entrega à ativação única que espera o evento, com a chave `integrationId:senderKey`                                                                                                                                                                                                              |
| [`run.signal-publication-requested.v1`](./schemas/run.signal-publication-requested.v1.json) | `integration` | `run`                                  | Sinal publicado de fora no workspace: o worker difunde a todas as execuções que o escutam, uma vez por chave `integrationId:senderKey`                                                                                                                                                                                                                            |
| [`run.signal-thrown.v1`](./schemas/run.signal-thrown.v1.json)                               | `run`         | `run`                                  | Sinal lançado por uma etapa: o worker difunde às outras execuções do workspace que o escutam                                                                                                                                                                                                                                                                      |
| [`card.milestone-applied.v1`](./schemas/card.milestone-applied.v1.json)                     | `board`       | `run`                                  | Resultado do pedido de marco: aplicado, ou recusado com o motivo                                                                                                                                                                                                                                                                                                  |
| [`card.capacity-wait-expired.v1`](./schemas/card.capacity-wait-expired.v1.json)             | `board`       | `run`                                  | Espera por vaga na coluna do marco vencida: o `run` abre um incidente no marco que esperava a vaga                                                                                                                                                                                                                                                                |
| [`card.run-swap-requested.v1`](./schemas/card.run-swap-requested.v1.json)                   | `run`         | `board`                                | Pedido para trocar a reserva do cartão da execução antiga pela execução migrada, com os marcos que a versão de destino exige                                                                                                                                                                                                                                      |
| [`card.run-swapped.v1`](./schemas/card.run-swapped.v1.json)                                 | `board`       | `run`                                  | Resposta do pedido de troca da reserva: trocada, ou recusada com o motivo                                                                                                                                                                                                                                                                                         |
| [`run.paused.v1`](./schemas/run.paused.v1.json)                                             | `run`         | `task`                                 | Execução pausada: bloqueia a decisão das tarefas abertas dela                                                                                                                                                                                                                                                                                                     |
| [`run.resumed.v1`](./schemas/run.resumed.v1.json)                                           | `run`         | `task`                                 | Execução retomada: libera a decisão das tarefas abertas dela                                                                                                                                                                                                                                                                                                      |
| [`run.closed.v1`](./schemas/run.closed.v1.json)                                             | `run`         | `board` e `task`                       | Execução encerrada, com a causa e o desfecho nomeado: libera a reserva do cartão e fecha as tarefas abertas                                                                                                                                                                                                                                                       |
| [`run.migrated.v1`](./schemas/run.migrated.v1.json)                                         | `run`         | `task`                                 | Execução antiga fechada por migração de versão: a execução nova toma o lugar dela no cartão, e o `task` supera as tarefas abertas da antiga                                                                                                                                                                                                                       |
| [`workspace.deleted.v1`](./schemas/workspace.deleted.v1.json)                               | `access`      | `run`                                  | Workspace excluído (exclusão lógica), com quem excluiu: o `run` cancela as execuções abertas do workspace ([ADR 0046](../../docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md))                                                                                                                                                                           |
| [`integration.webhook-event.v1`](./schemas/integration.webhook-event.v1.json)               | `integration` | sistemas de fora que assinam o webhook | Envelope público de um webhook de saída: o tipo do evento vai em `event`, e a assinatura vai nos cabeçalhos da Standard Webhooks (ADR 0048)                                                                                                                                                                                                                       |

Só o fato com consumidor fora do serviço vira mensagem com esquema; os demais fatos do `board` ficam na outbox dele, sem esquema ([ADR 0037](../../docs/adr/0037-modelo-de-dominio-do-board.md)). O `card.created.v1` e o `card.moved.v1` têm esquema, mas nenhum consumidor fora do `board` por enquanto: o início da execução é o `run.start-requested.v1`, gravado na transação do movimento ([ADR 0040](../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). Os comandos internos do `run`, que vão da API do `run` ao worker (`run.cancel-requested.v1`, `run.pause-requested.v1`, `run.resume-requested.v1`, `run.signal-requested.v1` e `run.incident-resolution-requested.v1`), não saem do serviço e ficam sem esquema aqui.

O `integration.webhook-event.v1` não é mensagem do barramento: é o corpo que o serviço `integration` envia a um destino assinado. O consumidor confere o corpo contra este esquema antes de cada envio, e o teste de integração do `integration-consumer` confere o corpo entregue ao receptor local.

As mensagens são publicadas pela lib `outbox` (`packages/outbox`): as funções `publisher` e `sweep` das aplicações de gatilhos não HTTP de cada serviço validam o corpo contra o esquema e o põem no barramento de domínio, que entrega cada tipo na fila de entrada do consumidor ([ADR 0040](../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)).

## Estrutura

```text
packages/contracts/
  schemas/<nome>.v<n>.json                 um arquivo por mensagem e versão
  examples/<nome>.v<n>/valid/<caso>.json   exemplos que o esquema aceita
  examples/<nome>.v<n>/invalid/<caso>.json exemplos que o esquema recusa
  activities/activity-type.schema.json     o meta-esquema de cada entrada do catálogo de atividades
  activities/<nome>.v<n>.json              uma entrada por atividade e versão, imutável
  conformance/expression-cases.json        os casos de conformidade do dialeto de expressões
  conformance/file-types.json              o catálogo dos arquivos que um campo do formulário aceita
  conformance/field-check-cases.json       os casos da conferência de um campo por API: caminho, valor e status
  conformance/message-flow-table.json      a Table 7.4 do BPMN: de onde para onde um fluxo de mensagem pode ir
  src/check-contracts.ts                   a conferência do target validate: o relatório e a entrada
  src/contract-sources.ts                  a leitura dos esquemas, dos exemplos e do catálogo
  src/schema-check.ts                      o nome, a identidade e a compilação de cada esquema
  src/example-check.ts                     os exemplos válidos e inválidos de cada esquema
  src/activity-check.ts                    o meta-esquema e cada entrada do catálogo de atividades
```

Cada esquema:

- declara `$schema` `https://json-schema.org/draft/2020-12/schema` e `$id` `urn:process-platform:contracts:<nome>.v<n>`;
- traz o envelope do [ADR 0032](../../docs/adr/0032-outbox-eventos-e-idempotencia.md) inteiro, com `type` fixo no nome do arquivo (`const`), `origin` fixo no serviço que publica (`const`) e o corpo do fato em `body`, um objeto. O envelope se repete em cada arquivo, sem `$ref` entre arquivos, para cada linguagem ler um esquema sozinho; um teste confere que ele é o mesmo em todos os esquemas, salvo o `origin` e as descrições;
- tem o `aggregateId` e o `aggregateVersion` do agregado que o serviço produtor grava: o cartão no `board`, a execução no `run` e a tarefa no `task`; a descrição de cada esquema diz qual é;
- traz, no envelope, os campos opcionais da proteção contra laço das automações ([ADR 0047](../../docs/adr/0047-automacoes-configuraveis-no-quadro.md)): `chainDepth`, inteiro maior ou igual a 0 (ausente vale 0; uma pessoa causa 0 e um efeito de automação grava a origem mais 1), e `automationId`, texto não vazio, só quando uma automação causou o fato. Nenhum deles entra em `required`, e o limite máximo de profundidade é política do `board`, fora do contrato;
- traz o campo opcional `traceparent` ([ADR 0055](../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)): o contexto W3C do trace que gravou o fato, texto sem `pattern`, para um valor ruim nunca recusar um fato de negócio. O `integration.webhook-event.v1`, que vai para terceiros, não o tem;
- usa `format` só como anotação (`date-time` no `occurredAt`) e confere o formato pelo `pattern`, que o Ajv e o validador do Java aplicam do mesmo jeito;
- liga campos do `body` por `if`/`then`/`else` dentro dele (a ação `choose` exige `exits`, o resultado `refused` exige `reason`);
- não fecha o objeto (`additionalProperties`): acrescentar um campo opcional na mesma versão é compatível, e o consumidor ignora o campo que não conhece. O `values` do `task.decided.v1` é um mapa, e o `additionalProperties` dele só tipa os valores: simples, lista de valores ou, no grupo de campos ([ADR 0041](../../docs/adr/0041-listas-laco-declarado-e-para-cada.md)), as linhas, cada uma um objeto com o valor de cada subcampo pelo id.

A outbox do `board` grava os mesmos campos do envelope, com o `body` como o texto JSON do fato; na mensagem, o `body` é o objeto.

## Catálogo de atividades

Cada versão de uma atividade automática é um arquivo de `activities/`, com o nome `<nome>.v<n>.json` ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)). A entrada é imutável: mudar o contrato de uma atividade é criar o arquivo da versão seguinte, e as duas convivem enquanto houver versão publicada de processo que use a anterior. No Temporal, a atividade se chama `<nome>.v<n>` (como `http.request.v1`).

| Entrada                                                | Categoria | Conexão | O que faz                                                                                                      |
| ------------------------------------------------------ | --------- | ------- | -------------------------------------------------------------------------------------------------------------- |
| [`http.request.v1`](./activities/http.request.v1.json) | `request` | `http`  | Chama `method` em `path`, juntado ao destino da conexão, com `body` e `contentType`; devolve `status` e `body` |
| [`email.send.v1`](./activities/email.send.v1.json)     | `message` | `email` | Envia `subject` e `body` para `to`, pelo remetente da conexão; devolve `messageId`                             |

O meta-esquema [`activity-type.schema.json`](./activities/activity-type.schema.json) fixa os campos de cada entrada: `name`, `version`, `title`, `description`, `category` (`request` ou `message`; o envio de mensagem só aceita `message`), `connectionType` (`http` ou `email`), `profile` (o perfil de carga, que vira a fila de tarefas; hoje só `standard`), `safeToRepeat`, `timeoutSeconds`, `heartbeatSeconds`, `retry` (a política de tentativa do Temporal) e os esquemas `input` e `output`, no recorte do [ADR 0035](../../docs/adr/0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md): objeto fechado, até 30 campos, cada um texto, número, sim ou não, data (`format: date`) ou lista de opções (`enum`), sempre com `title`.

O `validate` confere o meta-esquema e, em cada entrada, o nome do arquivo igual a `<name>.v<version>`, o meta-esquema, o `heartbeatSeconds` menor que o `timeoutSeconds` e os esquemas de entrada e de saída compilando no Ajv estrito.

## Casos de conformidade das expressões

[`conformance/expression-cases.json`](./conformance/expression-cases.json) é a fonte única dos casos que dizem o que uma expressão CEL calcula e quais dados ela lê. Cada caso traz o `name`, a `expression` e o `result` esperado, sobre o `scope` do arquivo (os dados das etapas e as entradas):

- `evaluate`: `result.ok` diz se a expressão foi calculada; `value` é o resultado (todo número é decimal, inclusive o tamanho e cada número de uma lista, e a data é texto); os dados do `scope` podem ser listas de números ou de textos, como o campo de lista, ou linhas, como o grupo de campos ([ADR 0041](../../docs/adr/0041-listas-laco-declarado-e-para-cada.md)); `message`, quando existe, é o texto em PT-BR que o `CelExpressionEngine` produz. Sem `message`, só o `ok` vale: o texto de uma operação com tipo errado e a posição de um erro de escrita dependem da biblioteca;
- `check`: `result.ok` diz se a escrita confere; `references` são os caminhos dos dados lidos, sem repetição e na ordem em que aparecem.

Quem roda os casos:

| Implementação            | Teste                                                                                                                                       |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------- |
| Backend Java (`dev.cel`) | `CelExpressionEngineConformanceTest`, na lib `packages/process-cel`, pelo JUnit; o `build.gradle` copia o arquivo para o classpath de teste |

Só o backend avalia essas expressões (o `process` na simulação e o `run` na execução, pela mesma lib `process-cel`). Caso novo entra no arquivo e roda pelo teste do `process-cel`.

### A regra de exibição de um campo

[`conformance/form-visibility-cases.json`](./conformance/form-visibility-cases.json) é a fonte única dos casos da regra que mostra ou oculta um campo do formulário (`visibleWhen`, [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)). Essa regra tem duas implementações, e as duas precisam chegar ao mesmo resultado em todos os casos: no backend, a `FormVisibility` da lib `process-graph`, com o CEL da `process-cel`, conferida pelo `FormVisibilityConformanceTest` da `process-cel`; no painel, o avaliador que mostra e oculta os campos enquanto a pessoa preenche, conferido pelo Vitest. Cada caso traz os `fields`, na ordem do formulário, os `values` preenchidos, pelo id do campo, e o `result`: os ids dos campos visíveis (`visible`), os valores mantidos (`values`, pela chave), e os rótulos dos cobrados (`missing`) e dos recusados (`invalid`). No grupo, a linha usa o id do subcampo nos `values` preenchidos e a chave dele nos mantidos, e o rótulo diz a linha (`Sócios, linha 2: Documento`).

O `task.dispatched.v1` só leva a `key` e a `visibleWhen` dos campos quando o formulário tem alguma regra. Sem regra, o evento é o mesmo de antes delas. O campo do tipo `group` leva os subcampos em `fields`, só nele.

### Os arquivos que um campo aceita

[`conformance/file-types.json`](./conformance/file-types.json) é a fonte única do catálogo de arquivos do campo de arquivo ([ADR 0053](../../docs/adr/0053-arquivos-do-formulario-no-s3.md)): os tipos, as extensões de cada um, o tipo do conteúdo que cada extensão dá e o tamanho máximo. O catálogo tem duas implementações, o `FileType` da lib `process-graph` e o do painel, e um teste de cada lado confere a sua contra o arquivo.

### De onde para onde um fluxo de mensagem pode ir

[`conformance/message-flow-table.json`](./conformance/message-flow-table.json) é a fonte única da Table 7.4 do BPMN 2.0 ([ADR 0059](../../docs/adr/0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md)): `cells` tem as 36 células (`from`, `to` e `allowed`; `pool` é o participante, `throw-event` é o evento intermediário na origem e `wait-event`, no destino), e `kinds` diz de que lado cada tipo de nó do catálogo, e a raia, pode ficar (`kind`, `source` e `target`). O serviço `process` confere o catálogo de nós contra ela (`MessageFlowTableTest`; o `build.gradle` copia o arquivo para o classpath de teste), e o painel, a regra que oferece as pontas de um fluxo (`message-flow-rules.spec.ts`).

## Evolução

Acrescentar campo opcional é compatível e fica na mesma versão. Tirar ou renomear campo, mudar tipo ou tornar obrigatório pede a versão nova (`<nome>.v<n+1>.json`), e as duas convivem enquanto houver produtor ou consumidor da antiga (ADR 0031).

Para uma mensagem nova: crie o esquema em `schemas/`, pelo menos um exemplo em `valid/` e um em `invalid/`, e rode a validação. O exemplo inválido mostra um erro que o produtor pode cometer (campo ausente, tipo errado, o `body` como texto).

## Como cada linguagem lê

- **Java**: lê os esquemas como recurso e valida com o `com.networknt:json-schema-validator` (ADR 0031), no publicador que entra com o barramento. O `process` copia as entradas do catálogo de atividades para o classpath no build (`contracts/activities/`, com o índice `index.txt`) e as serve em `GET /v1/workspaces/{workspaceId}/activity-types`.
- **Go**: o target `sync-go` copia as entradas do catálogo (`activities/<nome>.v<n>.json`, sem o meta-esquema) para `apps/backend/activity-worker/internal/catalog/entries/`, pasta ignorada pelo git, de onde o `go:embed` do worker as lê. Os esquemas de mensagem não vão para o Go enquanto nenhum serviço Go publicar ou consumir mensagem.
- **Painel**: não lê os esquemas de mensagem; fala com os serviços só por HTTP, pelo BFF.

## Comandos

```bash
pnpm nx run contracts:validate   # cada esquema no Ajv (modo estrito), os exemplos de cada um e o catálogo de atividades
pnpm nx run contracts:sync-go    # copia as entradas do catálogo para o worker Go
pnpm nx test contracts           # os testes da conferência, com os esquemas do projeto
pnpm nx lint contracts
pnpm nx typecheck contracts
```

O `validate` roda no CI pelo `nx affected -t validate`, depois do `build`, com o compilado (`node dist/check-contracts.js`): o Node não troca o `.js` dos imports pelo `.ts` do fonte. Ele confere o nome de cada arquivo, o `$schema`, o `$id` e o `type`, compila o esquema no Ajv 8 (`Ajv2020`, modo estrito) e exige que cada exemplo válido passe e cada inválido falhe; no catálogo de atividades, faz a conferência da seção "Catálogo de atividades".
