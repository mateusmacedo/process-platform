# Retorno backend R2 (#281): aviso `recheck_blocked` no BFF

## Feito

Em `apps/backend/backoffice-bff`:

- `cmd/backoffice-bff/client_event_report.go`: tipo `recheck_blocked` (nas medidas), campo `stage`, listas fechadas de etapa e de motivo, `case` próprio em `describesMeasure` e ramo próprio em `logAttributes`. `stage` é recusado em todos os outros tipos.
- `cmd/backoffice-bff/client_event_routes.go`: métrica `ClientRecheckBlocked` (contagem, dimensões `Stage` e `Reason`, `route` como propriedade) e linha `client_recheck_blocked` em `INFO`; a mensagem da linha por tipo de medida fica em `clientMeasureLogMessages`.
- `cmd/backoffice-bff/runtime.go`: `stage` em `safeKeys`.
- `openapi/openapi.yaml`: `ClientRecheckBlockedEvent`, entrada no `oneOf` e a descrição da rota.
- `README.md`: itens "Log" e "Avisos de medida".

Em `infra/terraform/modules/observability-stack` (na lista do pedido, embora as regras comuns deem `infra/**` ao devops):

- `config/grafana-dashboard-realtime.json`: painel 13, "Releituras barradas", por etapa e motivo.
- `config/grafana-dashboard-assistance.json`: painéis 24 e 25, fontes e dados omitidos do contexto de preenchimento, por intenção.
- `tests/observability_stack.tftest.hcl`: as três medidas na lista por painel e duas asserções das consultas.

## Validação

- Vermelho do Terraform visto antes dos painéis: `Failure! 30 passed, 1 failed`, com três asserções reprovando: a lista de medidas por painel (ampliada) e as duas novas, do painel do BFF e do painel da assistência.
- Verde: `terraform fmt -check` sem saída, `terraform validate` `Success`, `terraform test` `31 passed, 0 failed`.
- Go (03:22, carga 4,29, 7,0 GB disponíveis): `gofmt -l cmd internal` sem saída, `go vet ./cmd/backoffice-bff/` sem saída, `go test ./cmd/backoffice-bff/` `ok` (6,9 s), pacote inteiro. O vermelho dos testes Go foi o da R1 (`qa-281r1.md`), não repetido aqui.

## Decisões (opções, escolhida, porquê)

1. **Cota do aviso e da linha**: (a) a das medidas (120 por pessoa em 10 min); (b) a dos erros (40). **a**: é o molde de `simulation_verified`, e não cala os erros.
2. **Nível e mensagem**: (a) `INFO`, `client_recheck_blocked`; (b) `WARN` `client_event`. **a**: contrato do pedido R1 (`pedidos/281-r1-qa.md:10`).
3. **Campos da linha**: (a) `kind`, `route`, `appVersion`, `workspaceId`, `stage`, `reason`; (b) só `stage`, `reason` e `route`. **a**: igual aos vizinhos, sem valor de campo.
4. **`route` na linha EMF**: (a) propriedade; (b) dimensão. **a**: o contrato fixa só `Stage` e `Reason` como dimensões (`retornos/qa-281r1.md:36`).
5. **`reason` compartilhado**: (a) o mesmo campo JSON e a mesma dimensão `Reason`, com lista própria por tipo; (b) juntar as listas do abandono e da releitura. **a**: motivo de um tipo continua recusado no outro.
6. **Combinação etapa x motivo**: (a) aceitar as 2 x 5; (b) recusar as que o painel não emite. **a**: o contrato da R1 não confere a combinação (`retornos/qa-281r1.md:37`).
7. **Mensagem da linha por tipo**: (a) mapa `clientMeasureLogMessages`; (b) dois `if` em `observe`. **a**: um lugar diz quais medidas escrevem linha.
8. **Forma dos painéis novos**: (a) um de releituras (largura toda) e dois de contexto (meia largura), em barras, somando por intenção; (b) fontes e omitidos no mesmo painel. **a**: cada asserção e cada painel olham `targets[0]`, como os vizinhos. Limite: `recordFillContext` só mede `FILL_FIELD` (`apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResource.java:323`), então "por intenção" dá uma série só, e o painel mostra a soma por intervalo, não a média por pedido.

## Não testado ou não conferido

- As três consultas não foram vistas num Grafana com dados.
- A dimensão `intent` do EMF de `FillContext*` foi lida no código Java (`SuggestionsResource.recordFillContext`); o campo não foi conferido numa linha real.
- Estouro da cota com o aviso novo e recusa de `stage` em `script_error`, `request_failed`, `web_vital` e `simulation_verified`: sem teste próprio (o corte em `valid()` é um só).
- OpenAPI: nenhum teste compara o esquema do relato com o código Go.

## Depende de outro papel

- **Quem orquestra**: `pnpm format:check` (Biome no JSON, YAML e Markdown) e `pnpm nx lint backoffice-bff`; conferir os painéis no Floci no fim da entrega.
- **Frontend**: emitir `recheck_blocked` (`client-event-types.ts`, `useTaskRecheck`); o BFF precisa entrar antes do painel.
- **Guias** (edições de outro agente, fora da minha lista): `docs/guides/backoffice-api.md:76` já cita `recheck_blocked` e `docs/guides/observabilidade-local.md:196` já cita `ClientRecheckBlocked`; esse segundo guia não cita `FillContextSources` nem `FillContextOmittedData`: acrescentar na seção da operação assistida as duas medidas (contagens por `intent`) e os painéis "Fontes do contexto de preenchimento" e "Dados omitidos do contexto de preenchimento".
