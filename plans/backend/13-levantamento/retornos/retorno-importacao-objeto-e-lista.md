# Retorno: I14 (serviço de teste) e I10a + I10b (objeto e lista na operação)

Branch `feat/GH-186-objects-and-lists` (worktree GH-234, só local), 4 commits sobre `282902c6d`:

| Commit      | O quê                                                                                                                       |
| ----------- | --------------------------------------------------------------------------------------------------------------------------- |
| `170c03481` | `feat(sample-stock)`: o serviço HTTP de teste em `infra/local/sample-stock`                                                 |
| `4d5d7ea32` | `feat(activity-worker)`: objeto e lista na chamada e na resposta do `http.operation`                                        |
| `82321fa14` | `feat(process-graph)`: a operação com objeto e lista no plano, na entrada, no resultado, na trilha, na tarefa e na migração |
| `a07205dd3` | `feat(process)`: a validação aceita o que a chamada leva e acusa o que não cabe                                             |

Encaixe conferido com `git merge-tree`: sem conflito sobre `c5d07b6f4` (a sua base nova). Para levar: `git cherry-pick 282902c6d..feat/GH-186-objects-and-lists` nela.

O `82321fa14` sozinho não compila o `process-core`; o `a07205dd3` vem junto.

## Conferido

- `activity-worker`: `go vet`, `gofmt` e `go test ./...` (core 99,3%, httpcall 97,6%).
- `process-graph` e `process-core`: suíte inteira. `process`: compilação e os testes de atividade, simulação, contrato e validação. Compilam: `process-document`, `process-cel`, `run`, `run-core`, `run-worker`, `run-persistence`, `run-consumer`, `board-core` e `task-core`.
- `sample-stock`: `lint`, `test` e `pre-deploy`.
- **Não conferido**: Floci (deploy do serviço de teste e chamada de verdade), `nx sync:check` e o painel.

## Para a I3 (`ActivityCall.java`, `run-worker`)

`OperationCall.input()` e `output()` passaram de `List<ActivityField>` para `List<ItemField>`. O membro `operation` do pedido escreve cada campo assim:

- simples, igual ao de hoje: `{"name","type","required","options"?}`;
- objeto: `{"name","type":"object","required","fields":[campo...]}`;
- lista de simples: `{"name","type":"list","required","item":{"type":"text|number|boolean|date|choice","options"?}}`;
- lista de objetos: `{"name","type":"list","required","item":{"type":"object","fields":[campo...]}}`.

O `item` não tem `name`. O worker recusa como `operation_invalid`: tipo desconhecido em qualquer nível, lista sem `item`, lista de listas e mais de 10 níveis (os 5 do desenho, contada a lista e o item dela). Um `switch` sobre `ItemField` (`ActivityField`, `ObjectField`, `ListField`) cobre os três. A entrada (`ActivityInput.values`) já sai com `Map` e `List` ajustados à estrutura; o resultado (`RunEvent.ActivityResult`) aceita `Map` e `List` como vieram do JSON.

## Para a I11 (SOAP)

- `binding-structure-misplaced` recusa a parte que para num objeto ou numa lista; o objeto entra pelos campos de dentro (`cliente.nome`). Quando o conector levar lista como elemento repetido, a regra a mudar é `ServiceBindingRules.whole`.
- No Go, `OperationField.IsSimple`, `IsSimpleList`, `CheckFields` (desce na estrutura) e `DeclaredOnly` (tira o que o contrato não declara) servem ao SOAP.

## Para a I5 (leitor de OpenAPI) e a I10c (painel)

- Lista de valores simples na consulta sai com o nome repetido (`explode: true`, o padrão do OpenAPI). Parâmetro com `explode: false`, `spaceDelimited`, `pipeDelimited` ou `deepObject` não é essa forma: a leitura precisa deixar a operação de fora ou avisar.
- Objeto e lista de objetos só no corpo `application/json`.
- No painel, os códigos `binding-structure-not-carried` e `operation-structure-required` deixam de existir; entra `binding-structure-misplaced` (erro, da operação).
- Uma lista simples de texto, número ou data da resposta já serve de fonte do "para cada" (`etapas.<bloco>.<campo>`), se o catálogo de dados do painel a oferecer.

## Escolhas

Estão no relatório da entrega, na GH-165, nas entradas "Friday" de 08:30, 08:38 (I14) e 08:43 (I10), com opções, escolhida e porquê. Ainda sem commit: vão no PR de fechamento.

## O serviço de teste, para o seu e2e e a conferência

`infra/local/sample-stock/README.md` e `openapi/openapi.json` (3.0.3, para importar). `pnpm nx deploy sample-stock` publica o endereço em `/process-platform/local/us-east-1/sample-stock/api/base-url`. `POST /pedidos` tem objeto, lista de objetos e lista simples; `GET /produtos` devolve a lista na raiz; `X-90` responde 503 e depois 201; `C-30`, 409; produto desconhecido, 404.
