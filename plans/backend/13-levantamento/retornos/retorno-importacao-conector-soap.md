# Retorno da I11: conector SOAP e saída comum (friday, 26/12/2026)

Branch `feat/GH-186-objects-and-lists`, sobre `282902c6d`. Commits, na ordem:

| Commit      | O que é                                                                                                                             | Quando levar       |
| ----------- | ----------------------------------------------------------------------------------------------------------------------------------- | ------------------ |
| `5feca189d` | `internal/outbound`: a saída protegida, comum aos conectores. Não muda comportamento                                                | já                 |
| `4174998c0` | `internal/soapcall` e `core.SOAPBinding`, com testes, sem ligação                                                                   | já                 |
| `3cd497748` | `packages/process-graph`: `Transport.placesOf`, `SoapBinding.detachedParts` e a chamada compilada com as partes por dentro da lista | já                 |
| `820adc7b5` | `ServiceBindingRules` e o teste (só os dois arquivos)                                                                               | já                 |
| `f1908367c` | `soap.call.v1.json`, registro no `engine.go`, medida `soap`, documentação                                                           | **junto com a I3** |

## Para a I3 (`ActivityCall.java`)

O membro `operation` ganha `soap`, na forma do documento (2.3), com `code` no lugar de `errorRef`:

```json
"soap": {
  "version": "1.1",
  "action": "urn:estoque/Reservar",
  "input":  { "element": { "name": "Reservar", "namespace": "urn:estoque" },
              "parts": [ { "path": "itens", "name": "Item", "namespace": "urn:estoque" },
                         { "path": "itens.codigo", "name": "Codigo", "namespace": "urn:estoque" } ] },
  "output": { "element": { "name": "Reservado", "namespace": "urn:estoque" }, "parts": [] },
  "faults": [ { "element": { "name": "SemSaldo", "namespace": "urn:estoque" }, "code": "sem_saldo" } ]
}
```

- `action`, `output` e cada `namespace` **não vão** quando faltam. `faults` e `parts` vão sempre, também vazios.
- `http` e `soap` juntos: os dois conectores recusam com `operation_invalid`.
- Sem `output`, os campos de saída da operação têm de ser vazios.

Testes que listam as atividades e ficam vermelhos com o `f1908367c`:

- `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/ClasspathActivityCatalogTest.java:28` (acrescentar `soap.call.v1`);
- `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/ActivityTypesResourceTest.java:29` (3 passa a 4), `:31` (acrescentar `soap.call`) e a lista de `items.contract`, no teste seguinte (acrescentar `"operation"` no fim, porque `soap.call` vem por último). A lista de `interfaces[0].operations.id` não muda: a atividade guiada pela operação fica fora dela;
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/ActivityCatalogTest.java:29`: hoje espera só `http.request.v1` e `email.send.v1`, e já não bate com o `http.operation.v1`. A I3 decide o que o `run-worker` lista, e o SOAP entra na mesma regra.

## Para a I12 (WSDL)

- Uma `part` para cada nível, na ordem do envelope: `cliente`, `cliente.nome`; `itens`, `itens.codigo`. A de fora vem logo antes das de dentro.
- Lista embrulhada (`<Itens><Item/></Itens>`): objeto com uma lista dentro.
- `binding-field-without-place`: falta a parte de um nível. `binding-unknown-field`: parte de campo que não existe. `binding-structure-misplaced`: parte de dentro longe da de fora.
- O que só a I12 define, e o conector recusa em vez de supor: `xs:dateTime` num campo de data (hoje `response_invalid`), atributo XML, `choice` e `any`.

## Para o README do `process` (pasta do seu agente)

Na linha do vínculo, trocar "no SOAP, o objeto entra pelos campos de dentro (`cliente.nome`)" por "no SOAP, o objeto e a lista têm uma parte para cada nível (`cliente`, `cliente.nome`), com a de fora logo antes das de dentro".

## O que mudou no desenho (01b)

- 2.3: falta o exemplo com objeto e lista, uma `part` por nível.
- 4.1: o destino é chamado como está escrito, sem barra a mais; o `charset` do cabeçalho HTTP vence a declaração do documento (RFC 7303).
- 4.2, linhas a acrescentar: `429` é `http_throttled` mesmo com `Fault`; 3xx sem `Fault` é `response_invalid`; 2xx que não é envelope é `response_invalid`; operação sem resposta aceita corpo vazio.

## Decisões

No relatório, entradas "o conector SOAP (I11) e a parte comum da saída" (6) e "as escolhas do conector SOAP (I11)" (9), com opções, escolhida e porquê.

**Ressalva para o ADR.** O `Fault` não declarado é recusa definitiva, como diz a 4.2. Um `Fault` de servidor (`Server`, `Receiver`) no meio de uma escrita pode vir depois do efeito, e segue pelo caminho do erro, e não pelo incidente incerto. No HTTP, o 5xx é incerto. Mantive o desenho.

## Observabilidade

- `Connector` = `soap` em `ConnectorCallDuration` e `ConnectorFailures`. O painel do Grafana agrupa por `conector` e não muda.
- Log: `operationRef`, `activity` e o código. Provado por marca que entrada, resposta, texto do `Fault` e código declarado não saem em log nem em medida (`cmd/activity-worker/soap_test.go`).
- O serviço não recebe `traceparent` nem `baggage` (teste).

## Segurança

O agente `security` **não rodou** (regra do mantenedor de 25/12, sem agentes de revisão). O leitor da resposta é superfície nova. Provas em teste: `DOCTYPE`, entidade externa e desconhecida, 32 níveis aceitos e 33 recusados, dois documentos, texto em volta, codificação, injeção por nome de elemento, espaço de nomes, ação e valor, destino interno. A pior resposta aceita (1 MiB de elementos vazios) ocupou 26 MiB e levou 0,16 s nesta máquina.

## Validação

- Go: `gofmt`, `go vet ./...`, `go test -race ./...` verdes; `outbound` 100%, `soapcall` 98,9%, `httpcall` 97,3%.
- Java: testes de `process-graph`, `process-core` e `process-document` verdes; `process`, `run`, `run-core`, `run-worker`, `run-persistence` e `run-consumer` compilam com os testes.
- Contratos: 38 testes verdes. Biome e as três checagens de texto, ok.

**Não testado**: contra um serviço SOAP de verdade, no Floci, na tela e com a I3; `nx sync:check` e o `lint` do Nx; os três testes que listam as atividades, vermelhos por natureza até a I3.

O guia de observabilidade tem linhas de código citadas que andaram com estes commits; rode `python3 -I tmp/friday-13/roteiros/citacoes.py --gravar` (GH-234) uma vez, no fim.
