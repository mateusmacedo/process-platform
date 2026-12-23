# GH-125. Traces no Temporal

Estado: em andamento | Issue: [#125](https://github.com/mateusmacedo/process-platform/issues/125) (milestone `Observabilidade`) | Relatório: [GH-125-relatorio-de-decisoes.md](./GH-125-relatorio-de-decisoes.md)

## Objetivo

Uma execução com atividade automática aparece num trace só: a mensagem que a iniciou, o `run-worker`, a atividade Java e a atividade Go. Sem span repetido no replay, sem quebra de determinismo e sem contexto de trace no destino do conector HTTP.

## Desenho

- Workflow sem span próprio: ele só repassa o contexto do `StartWorkflow`.
- Java: interceptors oficiais do `temporal-opentracing`, com provedor de span e amostrador do repositório.
- Go: interceptor do contrib `opentelemetry`, só no worker, com os spans sem atributo, evento nem descrição de status.
- Sem endereço do Collector, nenhum interceptor é registrado.

## Passos

1. `activity-worker`: tracing, `traceId` no log, descarga no desligamento, teste do conteúdo do cabeçalho e do conector HTTP.
2. `run-worker`: dependências, opções de tracing, amostrador e os três testes de replay.
3. `run-worker`: span de consumo na leitura da fila e `StartWorkflow` filho dele (depende da #124).
4. `run-worker`: teste do cliente REST com OIDC e a correção, se precisar.
5. `run-worker`: descarga no desligamento.
6. Terraform: endereço opcional para os dois workers.
7. ADR 0056 e documentação.

## Só o Floci prova

O trace inteiro no Tempo numa execução com atividade automática; o reinício do `run-worker` com execução aberta, sem span repetido; o `SIGTERM` nos dois containers com spans pendentes; o token real; o `promote` do `run-worker`.
