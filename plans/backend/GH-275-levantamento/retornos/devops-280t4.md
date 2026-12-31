# Retorno devops T4 (#280): gráfico da verificação da regra

## Feito

Em `infra/terraform/modules/observability-stack`:

- `config/grafana-dashboard-realtime.json`: dois gráficos no painel "Tempo real e BFF", onde já ficam os avisos do cliente (linha `y=54`):
  - "Regras verificadas": contagem de `ClientSimulationVerified` por `Boundary` e `Origin`;
  - "Tempo até verificar a regra (p75)": duração da mesma medida, por `Boundary` e `Origin`.
- `tests/observability_stack.tftest.hcl`: `ClientSimulationVerified` na lista de medidas do painel `realtime` e uma asserção nova com as duas consultas.

As dimensões foram conferidas em `apps/backend/backoffice-bff/cmd/backoffice-bff/client_event_routes.go:130-137,191-195`.

## Validação

- **Vermelho**: antes dos gráficos, `terraform test` falhou em `grafana_provisions_a_dashboard_per_domain`, nas duas asserções ("Falta uma medida no painel do domínio dela." e a nova).
- **Verde**: `terraform fmt -check -recursive` sem saída, `terraform validate` válido e `terraform test` com 31 passed, 0 failed.

## Decisões (opções, escolhida, porquê)

1. **Painel**: (a) "Tempo real e BFF"; (b) "Operação assistida". **a**: os vizinhos ("Tela pronta" e "Ações abandonadas") e o teste das medidas do cliente estão lá, e a linha sai do `backoffice-bff`; `origin=manual` também não é operação assistida.
2. **Formato**: (a) um gráfico de contagem e um de duração; (b) um só. **a**: são unidades diferentes, e a contagem e o p75 não dividem o mesmo eixo.
3. **Percentil**: (a) p75; (b) p95. **a**: é o dos gráficos de tela vizinhos.
4. **Alerta**: (a) sem alerta; (b) com alerta. **a**: a seção 3.7 do desenho pede só o painel.
5. **README do módulo**: (a) não alterar; (b) descrever os gráficos. **a**: o `README.md` do módulo não cita nenhum gráfico de aviso do cliente (`grep` de `Client`, "abandonad", "Tela pronta" e "navegador" sem resultado).

## Não testado ou não conferido

- As consultas não foram executadas num Grafana ou Loki: a conferência no Floci, no fim da entrega, deve mostrar os dois gráficos com dado.
- O ambiente no Floci só recebe o painel depois do `apply` do `infra-local-observability` (não rodado).

## Depende de outro papel

- **Quem orquestra**: `pnpm format:check` (o Biome formata o JSON do painel; não conferido); `apply` do `infra-local-observability` e a conferência dos dois gráficos com dado no Floci, no fim da entrega.
- **Documentação**: `docs/guides/observabilidade-local.md:196`, `docs/guides/backoffice-api.md:73-74` e `docs/guides/observabilidade-de-recurso-novo.md:607,624` citam os avisos vizinhos (`ClientScreenReady`, `ClientActionAbandoned`); conferir se levam também `ClientSimulationVerified`. Não editei.
