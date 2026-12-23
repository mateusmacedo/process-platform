# GH-118. Um id só do BFF ao último consumidor

Estado: em andamento | Issue: [#118](https://github.com/mateusmacedo/process-platform/issues/118) (transversal, milestone `Observabilidade`) | Depende de: nada | Relatório: [GH-118-relatorio-de-decisoes.md](./GH-118-relatorio-de-decisoes.md)

## Objetivo

Uma busca por um id acha tudo o que um pedido causou: a linha do BFF, a de cada API e a de cada consumidor.

## Estado atual (medido no Floci em 22/12/2026)

O smoke da jornada rodou com um `X-Request-Id` conhecido em cada chamada.

| Salto                            | O id chega? | Evidência                                                          |
| -------------------------------- | ----------- | ------------------------------------------------------------------ |
| BFF para a API                   | Sim         | O id volta no corpo de erro das cinco APIs medidas                 |
| API para o consumidor do `board` | Sim         | As 24 linhas `Inbox message handled` trouxeram ids enviados        |
| A linha do pedido na API         | Não existe  | Nenhum `access-log` ligado; só o erro inesperado vai para o log    |
| API para outra API               | Não         | Os clientes REST levam só o `Authorization`                        |
| Consumidor do `integration`      | Não         | 44 linhas `Inbox message fanned out` sem nenhuma chave             |
| Automações do `board`            | Não         | 22 linhas `Automations ran` e 2 `Capacity waits admitted` sem o id |

O ramo `AWSRequestId` de `ErrorReplies.requestId` nunca vale num pedido HTTP: o Quarkus põe esse valor no MDC de outra thread.

## O que muda

- **`packages/rest-errors`**: um filtro do Vert.x, antes da autenticação, fixa o id do pedido no cabeçalho e no MDC (`requestId`); um filtro de resposta guarda o modelo da rota; a configuração da lib liga o log de acesso do Quarkus com uma linha `request_completed`. O ramo da Lambda sai do `ErrorReplies`.
- **Clientes REST** (`board`, `integration`, `process`, `run` e `task`): `@RegisterClientHeaders`, com o repasse do `X-Request-Id` declarado na configuração da lib.
- **`integration`**: a entrada externa usa o id do filtro, e o consumidor abre o `LogContext` por mensagem.
- **`board-consumer`**: as duas linhas de resultado do stream, que saem na continuação do cliente assíncrono, reabrem o `LogContext`.
- **`backoffice-bff` e o gerador Go**: o cabeçalho passa pelo mesmo formato, para os dois lados aceitarem e recusarem os mesmos ids.
- **Documentação**: `apps/backend/AGENTS.md`, guia de serviço serverless, `skill-error-handling`, ADR 0034, README da lib e os comentários dos `application.properties`.

## Limites

- A leitura que o `run-worker` faz no `process` não nasce de um pedido HTTP; o id dela entra com a parte do Temporal.
- A fila de entregas do `integration` não leva a correlação; a linha da entrega traz só o `deliveryId`, que se acha pela listagem de entregas com o `eventId` do fan-out.
- O resumo de lote dos consumidores segue sem o id, porque junta várias operações.

## Validação

- Testes unitários da lib: formato do id, id gerado e modelo da rota.
- `RequestCorrelationTest`, no `task`, com o serviço no ar e o cliente REST de verdade: id recebido, gerado e recusado; 401; rota inexistente; `/health`; query, token e valores do caminho fora da linha; o mesmo id nas duas chamadas ao `access`.
- No Floci: a mesma jornada com ids conhecidos, e a busca por um deles em todos os grupos de log.
- A esteira da rule `local-ci-first`, um alvo por vez.

## Resultado no Floci

Medido em 22/12/2026, com as seis APIs e os dois consumidores implantados a partir desta branch. A jornada do `run`, o smoke do BFF e o do `integration` rodaram com ids conhecidos no `X-Request-Id`, e os três passaram.

| Linhas                                      | Antes       | Depois              |
| ------------------------------------------- | ----------- | ------------------- |
| `Inbox message fanned out` com o id         | 0 de 44     | 44 de 44            |
| `Automations ran` com o id                  | 0 de 22     | 22 de 22            |
| `Capacity waits admitted` com o id          | 0 de 2      | 2 de 2              |
| `Inbox message handled` do `board` com o id | 24 de 24    | 24 de 24            |
| `request_completed` das APIs Java           | não existia | 1.028, todas com id |

- **Um id só, a operação inteira**: um cartão criado pelo BFF aparece no BFF, no `board`, no `access`, no stream do `board` e na entrada do `integration`. Um evento externo aparece do `integration` até o `board` e de volta.
- **Nada sensível na linha**: as 1.028 linhas trazem só método, modelo da rota (47 rotas), status e duração.
- **Custo**: o `process` da `main` e o desta branch, em funções provisórias com sete partidas a frio intercaladas, ficaram em 4,9 s cada; o pedido quente não mudou.
- **O que não foi provado**: o executável nativo, que nenhum ambiente usa ainda, e o `runtime.go` novo do BFF, porque o env `backoffice` estava em uso por outra entrega. O BFF no ar era o da `main`, que aceita os mesmos ids; o formato novo está nos testes.
- **Falhas vistas logo depois do deploy**: entre 22:07 e 22:13, e às 22:35, pedidos do painel estouraram o limite de 10 s do BFF. A inferência é a partida a frio de todas as funções com a máquina carregada: a `main` e a branch partem no mesmo tempo, e o smoke do BFF passou inteiro com as funções quentes. A contagem de 5xx por minuto que provaria a causa se perdeu, porque o Floci só guarda os últimos eventos de log.

## Riscos

- Uma mudança na lib atinge as seis APIs de uma vez. O retorno é reverter o PR.
- Uma linha a mais por pedido aumenta o volume de log. O `/health` fica de fora.
