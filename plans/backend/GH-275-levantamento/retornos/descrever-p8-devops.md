# Retorno P8 (#278, devops): painel de "Descrever processo"

## Estado

- Gráfico da decisão sobre a sugestão acrescentado ao quadro "Operação assistida", com teste.
- O gráfico do tempo até a primeira parte já existia (id 3) e o teste já o exigia: não mudou.
- `terraform test` do módulo: vermelho antes do gráfico (29 passaram, 1 falhou: os dois asserts novos) e verde depois (30 passaram). `terraform fmt -check -recursive`, `terraform validate`, `biome format` do JSON e unicidade dos `id` dos painéis: sem erro.
- Nada de `apply`, `plan`, Floci, Gradle, `nx`, `git add` ou commit. A consulta do Loki **não foi executada** contra dados reais: fica para a conferência final no ambiente local.

## Arquivos (base `infra/terraform/modules/observability-stack`)

- `config/grafana-dashboard-assistance.json`: painel `id` 14, "O que a pessoa fez com a sugestão" (`y` 63, largura 24), por `intent` e `resolution`.
- `tests/observability_stack.tftest.hcl`: `SuggestionResolutions` na lista de medidas do `ASSISTANCE` e um assert novo, que exige o serviço `assistance`, a medida, `sum by (intencao, decisao)` e a extração de `intent` e `resolution`.

O `terraform init` usou só o cache local (`-plugin-dir`, `-lockfile=readonly`), com `TF_DATA_DIR=<worktree>/tmp/terraform/observability-stack`, pasta ignorada pelo git e que ficou no disco.

## Nomes conferidos no código

Base `apps/backend/assistance`:

| O quê                   | Valor                                                   | Fonte                                                                                                                          |
| ----------------------- | ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| Medida da decisão       | `SuggestionResolutions`                                 | `src/main/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResource.java:58`                                    |
| Emissão                 | `intent` e `resolution`                                 | o mesmo arquivo, `recordResolution` (`metrics.count(RESOLUTIONS, ...)`, linha 321)                                             |
| Quem emite              | a API (`service_name="assistance"`), e não o consumidor | o mesmo arquivo                                                                                                                |
| Valores de `resolution` | `applied`, `partial`, `discarded`, `obsolete`           | `core/src/main/java/dev/processplatform/assistance/core/domain/model/SuggestionResolution.java:8-11`                           |
| Primeira parte          | `SuggestionFirstPartMillis`, sem propriedade            | `consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/tool/ObservedSuggestionTools.java:42` e `:152-153` |

`intent` e `resolution` são **propriedades** na raiz da linha EMF, e não dimensões: as `Dimensions` são só serviço e aplicação (`packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java:200-211`). O desenho (seção 6) e o retorno do P2 usam as duas palavras; no Loki a consulta é a mesma.

## IAM: não muda

- O desfecho é um `UpdateItem` no item da própria sugestão, com condição (`packages/assistance-persistence/.../ResolutionWrites.java:31-56`), e a releitura é `GetItem`, na mesma tabela (`DynamoSuggestions.java:183-200`, no mesmo pacote). O `rg` em `infra/terraform` não achou outra role da API.
- A role da API já permite os dois na tabela: `apps/backend/assistance/serverless.yml:73` (`GetItem`) e `:75` (`UpdateItem`), com o ARN em `:80`.

## Decisões

| Questão                                                                                                              | Opções                                                                                          | Escolhida e porquê                                                                                                                                                                                                                                                                           |
| -------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| O pedido pede o gráfico do tempo até a primeira parte; o desenho (seção 6) diz que as medidas desse tempo ficam fora | a) manter o gráfico 3; b) criar outro; c) pedir medida nova ao backend                          | a: a entrada 99 do relatório de decisões deixa para depois só as medidas do **navegador** e diz que "o tempo do lado do serviço já é medido" (`plans/backend/GH-275-relatorio-de-decisoes.md:706`). O gráfico 3 é esse                                                                       |
| O título do pedido diz "painel e alerta"; a lista "Entregar" e o desenho não pedem alerta                            | a) sem alerta novo; b) alerta por taxa de `discarded`; c) alerta por tempo até a primeira parte | a: descartar é escolha da pessoa, e não falha, e não há limiar definido em fonte nenhuma. A falha de geração já tem o alerta `assistencia-falhas` (`config/grafana-alerts.yaml:231`, no painel 1), que cobre todas as intenções. **Se o mantenedor quiser alerta, precisa dizer a condição** |
| Como mostrar o desfecho, se o painel 1 já se chama "Sugestões por desfecho"                                          | a) juntar no painel 1; b) painel novo                                                           | b: o painel 1 é o resultado da **geração** (consumidor, `outcome`); o novo é a decisão da **pessoa** (API, `resolution`). Título diferente para não confundir                                                                                                                                |
| Onde colocar                                                                                                         | a) no fim, sem renumerar; b) ao lado do painel 1, movendo os demais                             | a: os alertas apontam para `panelId` fixo, e o diff fica menor                                                                                                                                                                                                                               |
| Contagens de validação (`validationErrors` e `validationWarnings`) no quadro                                         | a) gráfico próprio; b) só na linha `suggestion_resolved`                                        | b: não são medida, o pedido e o desenho não as pedem no quadro                                                                                                                                                                                                                               |

## Depende de outro papel

- **P9 (docs):** `docs/guides/observabilidade-de-recurso-novo.md:135` lista `SuggestionCancellations` e não `SuggestionResolutions`; acrescentar a linha (número, propriedades `intent` e `resolution`).
