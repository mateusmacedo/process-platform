# Retorno backend T2 (#280): aviso `simulation_verified` no BFF

## Feito

Em `apps/backend/backoffice-bff`:

- `cmd/backoffice-bff/client_event_report.go`: tipo `simulation_verified` (nas medidas), campos `boundary` (`matched` ou `diverged`) e `origin` (`assisted` ou `manual`) de listas fechadas, ação `verify_rule`. `boundary` e `origin` são recusados em todos os outros tipos, inclusive nos de erro e em `request_failed`.
- `cmd/backoffice-bff/client_event_routes.go`: métrica `ClientSimulationVerified` (ms, dimensões `Boundary` e `Origin`, `route` como propriedade) e linha `client_simulation_verified` em `INFO`.
- `cmd/backoffice-bff/runtime.go`: `boundary` e `origin` em `safeKeys`.
- `openapi/openapi.yaml`: `ClientSimulationVerifiedEvent`, entrada no `oneOf`, `verify_rule` e a descrição da rota.
- `README.md`: itens "Log" e "Avisos de medida".

## Validação (01:59, carga 6,35, 6,2 GB livres)

`gofmt -l cmd internal` sem saída; `go vet ./cmd/backoffice-bff/` sem saída; `go test ./cmd/backoffice-bff/` `ok` (7,0 s), pacote inteiro.

## Decisões (opções, escolhida, porquê)

1. **Cota da linha de log**: (a) a das medidas (120 por pessoa em 10 min); (b) a dos erros (40). **a**: a seção 3.7 não diz; com (b), as verificações calariam os erros. Custo: um cliente forjado escreve até 120 linhas por janela.
2. **Nível e mensagem da linha**: (a) `INFO`, `client_simulation_verified`; (b) `WARN` `client_event`. **a**: é evento de negócio, não erro (7 princípios de log); o desenho deixa a mensagem livre. O nível padrão do ambiente não foi conferido: se for acima de `INFO`, a linha não sai.
3. **Campos da linha**: (a) os do `client_event` (`kind`, `route`, `appVersion`, `workspaceId`) mais `boundary`, `origin`, `durationMs`; (b) só `boundary` e `origin`. **a**: localiza o relato sem valor de campo.
4. **`route` na linha EMF**: (a) propriedade; (b) dimensão; (c) omitir. **a**: o teste exige só `Boundary` e `Origin` como dimensões, e o vizinho `action_abandoned` faz assim.
5. **Recusa de `boundary` e `origin` fora do tipo**: (a) um corte único em `valid()`; (b) um teste em cada ramo. **a**: cobre tipo novo sem esquecer. Como nos demais campos, `""` explícito passa.

## Não testado ou não conferido

- Recusa de `boundary`/`origin` em `screen_error`, `script_error`, `request_failed` e `web_vital`: sem teste próprio (só `screen_ready` e `action_abandoned`).
- Estouro da cota com o aviso novo: coberto pelo caminho comum, sem teste próprio.
- OpenAPI: nenhum teste compara o esquema do relato com o código Go.
- `pnpm nx lint backoffice-bff`, `format:check` (Biome no YAML e no Markdown): de quem orquestra.

## Depende de outro papel

- **devops**: painel do Grafana para `ClientSimulationVerified` (seção 3.7 do desenho); não conferi o arquivo do painel.
- **frontend (T3)**: `api/client-event-types.ts` e `client-events.ts`; o BFF precisa entrar antes do painel.
