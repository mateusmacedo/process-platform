# Retorno: conferência em lote no worker (passo C2), #352

## Estado

- `internal/core`: implementado, vermelho e depois verde, com `go test -race` e sabotagem por linha.
- `cmd/activity-worker`: **escrito, mas não compilado nem testado**. Faltam os arquivos gerados `internal/catalog/entries/` e `packages/go-tracing/span-attributes.json` (só `gofmt` passou). O vermelho dos testes da rota também **não foi visto**.

## Arquivos (todos em `apps/backend/activity-worker`)

- Novos: `internal/core/check_batch.go`, `internal/core/check_batch_test.go`, `cmd/activity-worker/check_batch_routes.go`, `cmd/activity-worker/check_batch_routes_test.go`.
- Alterados: `internal/core/check.go` (extrai `takeSlot`, `takeRate`, `callAPI`, `settle` e `cacheKeyFor`, sem mudar a rota de um valor; os testes antigos do núcleo passam), `cmd/activity-worker/{check_routes,check_function,runtime}.go`, `README.md`.

## Contrato (o cliente Java do `task` e do `run` nasce daqui)

`POST /v1/workspaces/{workspaceId}/field-check-batches`, com o mesmo token de máquina da rota de um valor.

```json
{
  "personId": "p1",
  "purpose": "deciding",
  "items": [
    {
      "connectionId": "c1",
      "path": "/cnpj/{valor}",
      "value": "12345678000190"
    },
    { "connectionId": "c1", "path": "/cnpj/{valor}", "value": "98765432000110" }
  ]
}
```

```json
{ "results": [{ "result": "accepted" }, { "result": "unavailable" }] }
```

| Status        | `code`                    | Quando                                                                                    |
| ------------- | ------------------------- | ----------------------------------------------------------------------------------------- |
| 200           |                           | um `result` por item, na ordem do pedido                                                  |
| 400           | `invalid_input`           | lote vazio, mais de 500 itens, corpo acima de 2 MiB ou um item inválido; não gasta limite |
| 400           | `too_many_checked_values` | mais de 50 distintos; a mensagem diz quantos                                              |
| 401, 403, 503 | os da rota atual          |                                                                                           |
| 429           | `rate_limited`            | pessoa, vaga ou taxa; nenhuma chamada é feita                                             |

O corpo de erro é `{"error":{"code","message","requestId"}}`. O endereço de célula não vai ao worker: o cliente casa o resultado pelo índice.

## Decisões

| Questão                   | Opções                                                                                   | Escolhida                                                                                                                                                            | Por quê                                                                                                                                                                                                                                                                                                 | Fonte                                                    |
| ------------------------- | ---------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------- |
| Forma do lote             | uma conexão e caminho por lote; itens `(connectionId, path, value)`                      | itens                                                                                                                                                                | uma decisão tem campos conferidos diferentes, e o teto é por decisão                                                                                                                                                                                                                                    | entrada 38, questão 1                                    |
| Alinhamento da resposta   | índice; id ou endereço ecoado                                                            | índice                                                                                                                                                               | sem campo nem validação a mais; a ordem do array JSON é garantida                                                                                                                                                                                                                                       | molde da rota atual                                      |
| Limite "conta valores"    | debitar a pessoa por valor; pessoa 1 por lote e conexão por valor                        | a segunda                                                                                                                                                            | **divergência**: o pedido (item 3) diz que o limite conta valores; o desenho (seções 5 e 7) diz 1 por lote na pessoa. Com 20 por minuto na pessoa, um lote de 50 nunca passaria                                                                                                                         | pedido, desenho, `check.go` (`personChecksPerMinute`)    |
| Limite no meio do lote    | `unavailable` nos que sobraram; 429 do lote                                              | 429                                                                                                                                                                  | limite estourado nunca é indisponível                                                                                                                                                                                                                                                                   | `TestCheckerLimiteEstouradoNuncaEIndisponivel`, ADR 0054 |
| Ordem da taxa             | contar antes de cada chamada; contar tudo antes da primeira                              | tudo antes                                                                                                                                                           | o 429 sai sem chamada; a taxa já contada não volta (aperta, nunca afrouxa)                                                                                                                                                                                                                              | `rates.go`                                               |
| Vagas ocupadas por outros | 429; esperar; seguir com as que conseguir                                                | seguir com as que houver, 429 só sem nenhuma                                                                                                                         | não recusa o lote por uma atividade do processo segurando uma vaga, sem laço de espera                                                                                                                                                                                                                  | `slots.go`                                               |
| "Mesma chave"             | chave de idempotência nova, com recibo gravado; a chave do resultado guardado, como hoje | como hoje                                                                                                                                                            | a rota atual não tem chave de idempotência: a chave é o HMAC de destino, caminho e valor. Repetido no lote é uma chamada; ao preencher, a repetição devolve o guardado; **ao concluir, a repetição chama a API e conta a taxa de novo** (ADR 0054; a entrada 38 recusou concluir com veredito guardado) | `checks.go`, ADR 0054                                    |
| Prazo                     | orçamento próprio; os 7,5 s do handler                                                   | 7,5 s; o que não saiu é `unavailable` (`deadline_exceeded`), com o guardado valendo ao concluir; uma folga única de 1 s depois do prazo para guardar e liberar vagas | cabe nos 10 s da Lambda e não soma um prazo por valor                                                                                                                                                                                                                                                   | `check_routes.go`, `serverless.yml`                      |
| Log                       | uma linha por valor (desenho, seção 6); uma por lote (pedido, item 5)                    | uma por lote, com contagens e códigos                                                                                                                                | o pedido é posterior e explícito (**divergência** com o desenho)                                                                                                                                                                                                                                        | pedido                                                   |
| Medida                    | dimensão por veredito; contagens na mesma linha                                          | `FieldCheckBatchDuration`, `FieldCheckBatchFailures`, `FieldCheckBatchAccepted`, `Refused`, `Unavailable`, sem dimensão nova                                         | a rota de um valor não tem medida EMF; o molde é o dos conectores. `invalid_input` não é medido, porque o id não foi validado                                                                                                                                                                           | `connector_metrics.go`, `metrics.go`                     |

## Sabotagem (cada linha trocada derruba o teste; arquivo restaurado)

| Proteção                  | Linha trocada em `check_batch.go`            | Teste que falha                                      |
| ------------------------- | -------------------------------------------- | ---------------------------------------------------- |
| limite da pessoa          | `if !allowed` desligado                      | `TestLoteLimiteEstouradoNuncaEIndisponivelENaoChama` |
| sem vaga                  | `return ErrCheckLimited` de `takeSlots`      | idem                                                 |
| taxa                      | `if !taken` desligado                        | idem                                                 |
| valor repetido            | `if !repeated` sempre verdadeiro             | `TestLoteConfereUmaVezOValorRepetido`                |
| teto de 50                | `maxBatchValues` trocado por `maxBatchItems` | `TestLoteTetoDeValoresDistintos`                     |
| liberar vaga              | `Release` removido                           | `TestLoteContaAsVagasQueNaoConseguiuLiberar`         |
| prazo antes de chamar     | `ctx.Err() == nil` sempre verdadeiro         | `TestLotePrazoEstouradoNoMeio...`                    |
| folga depois do prazo     | `cleanupContext` usando o `ctx`              | idem                                                 |
| guardado só ao preencher  | `Purpose != PurposeTyping`                   | `TestLoteAoPreencherUsaOGuardadoSemGastarTaxa`       |
| paralelismo               | trabalhador por valor, e não por vaga        | `TestLoteLimitaOParalelismoACapacidade`              |
| validação antes do limite | `validateCheck` ignorado                     | `TestLoteRecusaPedidoInvalidoSemGastarLimite`        |

A proteção de saída (SSRF) e o segredo não mudaram: o lote chama o mesmo `CheckCaller` (`httpcall.Connector.Check`), sobre o `outbound.Client`.

## Depende de outro papel

- **Orquestrador**: `pnpm nx run contracts:sync-go`; depois `gofmt -l`, `go vet ./...` e `go test ./...` em `apps/backend/activity-worker` (pelo `heavy-run`), mais `golangci-lint`, se houver.
- **devops**: evento `httpApi` `POST /v1/workspaces/{workspaceId}/field-check-batches` no `serverless.yml`. Sem ele a rota não existe na Lambda.
- **backend Java (`task`)**: cliente do lote. **D2**: segundo cliente (`run`) e o "chamador" no log.
- **arquiteto**: ADR 0054 (lote; o gatilho de revisão do próprio ADR).

## Não provado

- Tudo do `cmd/`: compilação, testes da rota, redação das chaves novas no log e a linha EMF.
- Lote real no Floci, partida a frio e latência com 50 valores.
- Conexão com taxa por minuto menor que os distintos do lote: responde sempre 429 (com taxa 30, um lote de 40 nunca passa). O editor ou o `task` deveria saber disso.
- O prazo pequeno nas 50 contagens de taxa feitas em sequência: sem medida.
