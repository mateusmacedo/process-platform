# Retorno: documentos dos formulários (passo F do pacote 3, #352)

## Arquivos alterados

| Arquivo                                                                | O que mudou                                                                                                                                                                                                                 |
| ---------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md`              | opção que o campo não tem não publica (`choice-option`); regra de subcampo lê `formulario` e `linha`                                                                                                                        |
| `docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md` | o `run` ganha cliente de máquina próprio; rota de lote; "três clientes" no adendo da conferência                                                                                                                            |
| `docs/adr/0053-arquivos-do-formulario-no-s3.md`                        | arquivo entra como subcampo de grupo; o caso saiu do gatilho de revisão                                                                                                                                                     |
| `docs/adr/0054-conferencia-de-campo-por-api-externa.md`                | conferência em célula; lote e `429` permanente; `run` confere no incidente, com exceção, permissão e justificativa; papel `Administrador` antigo; sem volta atrás; marca em célula e no "para cada"; traces, prazo e cadeia |
| `docs/guides/permissoes-por-rota.md`                                   | rota de resolução: erros, `executions:override-check`, papel antigo (mais o realinhamento da tabela pelo Biome)                                                                                                             |
| `docs/guides/ordem-de-implantacao.md`                                  | cliente do `run`, `activity-worker` antes de `task` e `run`, grupo novo, exceção sem volta                                                                                                                                  |
| `docs/guides/observabilidade-de-recurso-novo.md`                       | só âncoras `#Lnn` (e o `:nn` do texto) deslocadas pelo código; um trecho citado virou `return List.of(new EffectView.ChildStarted(...`                                                                                      |
| `apps/backend/run/README.md`                                           | rota, erros, `fields`, parágrafo da conferência na resolução (log, medida, limites), 4 variáveis, `activity-worker` na ordem do `smoke:journey`                                                                             |
| `apps/backend/task/README.md`                                          | grupo, tetos, lote, `429`, arquivo por linha (`groupId`), códigos de erro                                                                                                                                                   |
| `apps/backend/process/README.md`                                       | subcampos, regra por linha, 5 conferências por etapa, `choice-option`, log e medida da recusa                                                                                                                               |
| `packages/process-graph/README.md`                                     | seção nova "Formulário e grupo"                                                                                                                                                                                             |
| `README.md` (raiz)                                                     | `field-check-client` no quadro de `packages/`                                                                                                                                                                               |
| `apps/backend/activity-worker/project.json`                            | alvo `smoke`                                                                                                                                                                                                                |

Sem mudança: ADR 0034, `overview.md`, `observabilidade-local.md`, `docs/README.md` e `packages/field-check-client/README.md` (os três nomes de linha de log batem com a lib).

## Onde conferi no código

- Exceção: `run/core/.../application/service/RequestResolution.java:88-90`; `domain/model/FieldVerdicts.java:33-66`; `ProcessRun.java:1422-1436`; `CheckOverride.java:11-12`.
- Log e medida da exceção: `run/.../config/LoggedCheckReports.java:36-43`; `packages/outbox/.../MetricLines.java:111`.
- Status HTTP e `fields`: `run/.../adapters/in/rest/ErrorMapper.java:33-63`; `task/core/.../TaskError.java:39-42`.
- Variáveis do `run`: `apps/backend/run/serverless.yml:21,74-77`; cliente próprio em `infra/terraform/envs/local/platform/identity.tf:10-12,55`.
- Lote e taxa: `activity-worker/internal/core/check_batch.go:215-275`; prazo de 8 s em `run/core/.../FieldChecks.java:22`.
- Marcas: `run/worker/.../UncheckedMarks.java:19-22`.
- Grupo: `process/core/.../StepFieldRules.java:129-198`; `FieldCheckRules.java:23-48`; `FieldVisibilityRules.java:112-141`; `packages/process-graph/.../GroupRows.java:176-190`; `GroupSize.java:21`; `DistinctChecks.java:16`; `StepField.java:42-57`.
- Opção citada: `process/core/.../ChoiceOptions.java:106-118`; recusa em `process/.../adapters/in/rest/PublicationRefusals.java:33-41`.

## Decisões

| Questão                                        | Opções                                  | Escolhida e porquê                                         |
| ---------------------------------------------- | --------------------------------------- | ---------------------------------------------------------- |
| Âncoras vencidas no guia de observabilidade    | corrigir; só relatar                    | corrigir: o arquivo é meu e o código do pacote as deslocou |
| ADR 0041 vencido                               | editar; relatar                         | relatar: não está na lista exclusiva                       |
| README do `activity-worker` sem o alvo `smoke` | editar; relatar                         | relatar: não está na lista e outro agente o editou         |
| Formatação apontada pelo Biome em 2 arquivos   | `biome format --write` só neles; deixar | formatar: o CI reprova sem isso                            |

## Divergências entre documento e código (para quem orquestra)

1. **`docs/adr/0041-listas-laco-declarado-e-para-cada.md`** (bullet "Subcampos") diz que o subcampo não é lista, texto longo nem arquivo e não tem regra de exibição. O código aceita os quatro (`StepField.java:42`). O bullet "Teto" (100 KB calculados pelos 200 caracteres) também é anterior ao teto de 100 KiB. Precisa de ajuste.
2. **`apps/backend/activity-worker/README.md`** não cita o alvo `smoke` nem `smoke-check-batch.sh`. Falta uma linha, por exemplo: "`pnpm nx smoke activity-worker`: prova no Floci a conferência em lote".

## Não conferido e fora do escopo

- Nada de `nx`, Gradle, build ou testes; o alvo `smoke` não foi executado.
- As telas não foram conferidas (`apps/frontend` é de outro agente).
- A frase "a simulação e a prévia não chamam a API" já existia; só conferi que no `run` a conferência é usada apenas na resolução.
- `permissoes-por-rota.md` não tem linha própria para as rotas `field-checks` do `activity-worker` (já não tinha).

## Validação

- `pnpm biome check` nos 13 arquivos: 2 erros de formato, corrigidos com `biome format --write` e não rechecados depois.
- `check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`: ok.
