# devops: achados M6 e B9 do revisor (#322)

M6 e B9 estão corrigidos. Nada foi commitado, e nenhum container foi subido ou aplicado.

## Arquivos alterados

- `tools/ai/check-workspace-deletion.mjs` (B9)
- `tools/ai/check-workspace-deletion.spec.mjs` (B9)
- `infra/terraform/modules/observability-stack/config/grafana-dashboard-board.json` (painéis 6 e 7)
- `infra/terraform/modules/observability-stack/config/grafana-dashboard-integrations.json` (painéis 7 e 8)
- `infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json` (painéis 26 e 27)
- `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl` (um `assert` novo)
- `docs/guides/observabilidade-local.md` e `docs/guides/observabilidade-de-recurso-novo.md`

## Fonte de cada nome de medida

| O quê        | Valor                                           | Fonte                                     |
| ------------ | ----------------------------------------------- | ----------------------------------------- |
| Recusa       | `DeletedWorkspaceRefusals`                      | `packages/outbox/.../MetricLines.java:61` |
| Sem resposta | `WorkspaceStatusUnavailable`                    | `MetricLines.java:63`                     |
| Namespace    | `ProcessPlatform`                               | `MetricLines.java:36`                     |
| Dimensões    | só `Service` e `Application`                    | `MetricLines.java:192-194`                |
| `effect`     | propriedade na raiz do JSON, **não** é dimensão | `MetricLines.java:198-202`                |

Quem emite (cada `service_name` é o `quarkus.application.name` do `application.properties`):

| Aplicação              | Recusa                                                                                                     | Sem resposta                                                  |
| ---------------------- | ---------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| `board`                | `adapters/in/rest/RefusedWrites.java:37`                                                                   | não emite                                                     |
| `board-consumer`       | `adapters/in/WorkspaceRefusals.java:37` (`card`, `automation`, `capacity`)                                 | `WorkspaceRefusals.java:30`                                   |
| `integration`          | `InboundEventsResource.java:145` (`inbound`), `RefusedWrites.java:37` (`webhook`, `inbound_integration`)   | `adapters/out/rest/AccessWorkspaceStatus.java:51` (`inbound`) |
| `integration-consumer` | `DeliveriesHandler.java:109` (`webhook`)                                                                   | `AccessWorkspaceStatus.java:50` (`webhook`)                   |
| `run-worker`           | `DeletedWorkspaceMessages.java:48`, `EngineActivities.java:204`, `MigrationReconcileCheck.java:56` (`run`) | `AccessWorkspaceStatus.java:41` (`run`)                       |

## Decisões

1. **Painel `runs`.** Opções: só `integrations` e `board`, como na seção 5 do desenho; ou incluir o `runs`. Escolhida: incluir. Porquê: o `run-worker` emite as duas medidas, o painel já existe e o pedido manda incluir nesse caso.
2. **Um gráfico por medida.** Opções: as duas medidas num gráfico; ou um gráfico para cada. Escolhida: um para cada, por `effect`, no formato dos vizinhos (barras, Loki). Porquê: recusa é esperada e falta de resposta é falha.
3. **Seletor.** Opções: um `service_name` único, como a maioria dos vizinhos; ou a expressão com as aplicações que emitem. Escolhida: a segunda (`board|board-consumer` e `integration|integration-consumer`). Porquê: com um nome só, metade das recusas sumiria.
4. **Teste dos painéis.** Opções: só o nome da medida no `assert` existente; ou um `assert` novo com medida, seletor e `sum by (effect)`. Escolhida: o novo, que também cobre o `runs`.
5. **B9, o que é "tratado".** Opções: a constante ter qualquer outra referência; ou o literal ou a constante aparecer numa forma de tratamento. Escolhida: a segunda (`case`, `equals`, `==` e `!=`, `return`, chave de mapa do Go). Porquê: uma constante só escrita no log não é consumo. As três formas reais passam: `InboxCommands.java` (`case`), `InboxHandler.java` (`equals`) e `WorkspaceDeletedRoute.java:48` (`return`).
6. **B9, homônimos.** `Outcome.X`, `Handling.X` e `Code.X` repetem o nome da constante. Só vale o nome no arquivo que o declara, o qualificado pela classe dona ou o do mesmo pacote Go.
7. **B9, onde procurar.** Opções: só pastas `consumer/`; ou todo o código de produção do serviço. Escolhida: todo o código de produção. Porquê: o `run` trata o evento em `run/worker`, e a exigência da forma de tratamento já barra a constante solta.
8. **Fixtures antigos do teste.** `route` (Java) e o `const deleted` (Go) declaravam a constante sem uso, que é exatamente o caso B9. Eles passaram a tratar o tipo, e a versão sem uso virou caso de reprovação.
9. **Guias.** Opções: alargar as linhas da tabela de dashboards; ou um parágrafo depois dela. Escolhida: o parágrafo, sem realinhar a tabela.

## Limite da checagem B9

A leitura é por texto, sem parser, e o cabeçalho do script diz isso. Uma forma de despacho fora da lista (por exemplo, `Map.of(TYPE, handler)` em Java, ou a constante trazida por `import static`) reprova, e a forma nova tem de entrar no script.

## Testes, com a saída real

B9, antes da mudança no `.mjs` (`vitest run --config tools/ai/vitest.config.mts check-workspace-deletion`):

```text
× reprova a constante Go sem uso
× reprova a constante Java sem uso
× reprova a constante só escrita no log
× reprova o homônimo de outra classe
Tests  4 failed | 16 passed (20)
```

B9, depois:

```text
Test Files  1 passed (1)
     Tests  20 passed (20)
check-workspace-deletion: ok (1762 arquivos conferidos)
```

Cobertura do script, medida antes da formatação: 99,02% das linhas e 92,98% dos ramos.

M6, `terraform test` do módulo:

```text
antes dos painéis: Failure! 27 passed, 1 failed.  (o assert novo)
depois:            Success! 28 passed, 0 failed.  (inclui o limite de 64 KiB do Grafana)
```

Também passaram: `terraform fmt -check` no módulo, `biome check` nos arquivos de configuração, nos dois guias e nos dois `.mjs` (21 arquivos), `check-floci-only` e `check-instructions`.

## Fora do meu escopo

- `node tools/ai/check-legacy-name.mjs` reprova 3 arquivos, nenhum meu: `plans/backend/GH-313-levantamento/pedidos/backend-1-3c.md:3`, `qa-365-2.md:3` e `revisor-pacote-1.md:5` usam o nome do template de origem. Precisa de correção antes do push, porque o `pnpm lint` roda essa checagem.
- `docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md:29` diz que a checagem reprova o serviço que "não consome o evento". Continua verdadeiro, e não editei.

## Não conferido

- As consultas novas no Loki e os painéis no Grafana: os containers ficam parados. Ver na conferência final do Floci.
- `infra/terraform/envs/local/observability/scripts/validate-config.sh`: usa `docker run`, e não rodei.
- `pnpm nx affected -t fmt validate lint test` do Terraform: é de quem orquestra.
