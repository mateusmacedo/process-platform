# GH-122: traces HTTP no BFF e no `run`

Issue [#122](https://github.com/mateusmacedo/process-platform/issues/122), do tema observabilidade. Decisões: [relatório da #122](./GH-122-relatorio-de-decisoes.md) e [relatório da #117](./GH-117-relatorio-de-decisoes.md).

## Objetivo

Um pedido do painel vira um trace só, do `backoffice-bff` ao `run` e ao `access` chamado por ele (até onde houver instrumentação), com `traceId` e `spanId` no log, sem mudar resposta nem tempo quando o Collector está fora do ar ou não existe.

## Decisões

- SDK oficial de Go no BFF e extensão `quarkus-opentelemetry` (BOM) no `run`; nada de OpenTelemetry nos núcleos.
- Lib `packages/tracing` com a configuração comum, o desligamento sem endereço e o descarte do `tracestate`.
- Envio em lote; descarga no desligamento do container. A descarga por invocação fica para a AWS real.
- Desligado por padrão: liga quando `observability/otlp/endpoint` está no SSM.
- O BFF não aceita o contexto do navegador; `/health`, `/auth/callback` e o fluxo de tempo real ficam sem trace.
- A lista de atributos permitidos mora no Collector (#121).

## Passos

1. `packages/tracing`, pelo gerador `lib-java`.
2. `run`: dependência, variável no `serverless.yml`, locks, README e `TracingTest`.
3. BFF: `tracing.go`, configuração, montagem, log, `serverless.yml`, README e testes.
4. Env Terraform `backoffice`: endereço opcional no container do BFF.
5. ADR 0052, índice dos ADRs, ajuste do ADR 0009 e documentação.
6. Validação dos arquivos mudados e implantação com prova no Floci (fora desta etapa de escrita).

## Validação

- `./gradlew :tracing:spotlessApply :run:spotlessApply :tracing:test :run:test`.
- `go test -p 2 -cover ./...` em `apps/backend/backoffice-bff`.
- No Floci: trace do BFF ao `run` no Tempo e partida a frio antes, com a extensão desligada e ligada.

## Resultado no Floci (23/12/2026)

- **Um trace só**: um pedido à lista de execuções aparece no Tempo com quatro spans: servidor e cliente no BFF, servidor e cliente no `run` (a chamada ao `access`). Vale com o BFF em Lambda e em container.
- **Atributos guardados**: só `http.request.method`, `http.route`, `http.response.status_code`, `url.scheme` e `error.type`. Nenhum span guarda query, id nem caminho cru.
- **Log**: a linha `request_completed` do BFF e a do `run` levam o mesmo id de trace.
- **Borda**: o trace de um `traceparent` enviado por quem chama o BFF não existe no Tempo. `/auth/callback`, saúde e tempo real não geram trace.
- **Collector fora do ar** (serviço do ECS em zero): o smoke do BFF passa inteiro, a duração dos pedidos não sobe e cada lote perdido deixa um aviso no log.
- **Sem o parâmetro no SSM**: o `serverless print` resolve `OTEL_EXPORTER_OTLP_ENDPOINT` como vazio.

Tempo de resposta, em rodadas intercaladas, com a máquina carregada (carga de 8 a 12 em 8 CPUs). Partida a frio é a mediana de 6 partidas no `run` e de 8 no BFF:

| Função | Medida             | Antes  | Extensão ou SDK desligado | Ligado |
| ------ | ------------------ | ------ | ------------------------- | ------ |
| `run`  | partida a frio     | 9,2 s  | 9,7 s                     | 10,4 s |
| `run`  | pedido quente, p50 | 19 ms  | 15 ms                     | 20 ms  |
| BFF    | partida a frio     | 0,79 s | 0,82 s                    | 0,82 s |
| BFF    | pedido quente, p50 | 10 ms  | 9 ms                      | 9 ms   |

As faixas do `run` se sobrepõem (8,6 a 11,3 s antes; 9,1 a 12,4 s ligado), então a diferença de partida a frio é uma tendência, e não um número exato. O pedido quente medido é recusado com 401 antes de chegar ao `access`.

## Como voltar atrás

Sem o parâmetro no SSM, os dois serviços se comportam como antes; basta novo deploy das funções e `apply` do `backoffice`. Para remover o código, reverter os commits da #122: a lib só é usada pelo `run`.
