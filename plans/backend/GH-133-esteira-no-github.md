# GH-133: a esteira no GitHub desde o rascunho

Issue [#133](https://github.com/mateusmacedo/process-platform/issues/133), milestone `Processo e ferramentas`. Decisões: [relatório da #133](./GH-133-relatorio-de-decisoes.md).

## Objetivo

Encurtar a espera por validações sem mudar o que protege a `main`: cada verificação roda uma vez por commit, no GitHub, e a máquina fica com o que mudou e com o que o GitHub não reproduz.

## Medição (22 e 23/12/2026)

| Medida                                                | Valor                                                         |
| ----------------------------------------------------- | ------------------------------------------------------------- |
| Rodadas pela trava em 14 h, nas duas frentes          | 143, com 808 min de execução e 2.604 min de espera            |
| Ocupação da trava                                     | 96% (808 de 840 min)                                          |
| Rodadas que esperaram também por memória              | 12 de 138                                                     |
| Esteira local do PR #132                              | 34 min, dos quais 13 no `pre-push`                            |
| Análise local do Sonar do PR #132                     | 21 min, dos quais 17 na mesma suíte Java, com cobertura       |
| CI do PR #132 (jobs em paralelo)                      | `Análise` 13 min 20 s; `Checks` 10 min 37 s; `E2E` 7 min 52 s |
| Testes refeitos com o mesmo hash já aprovado, em 14 h | 27 de 156 min (issue #134)                                    |

## Passos

1. Workflows: `ci.yml`, `sonar.yml`, `actionlint.yml` e `pr-rules.yml` rodam no rascunho; o `ready_for_review` sai dos gatilhos.
2. `sonar.yml` cobra no PR as metas que só a análise local cobrava (`check-pull-request.sh`).
3. `spotlessCheck` no `ci.yml`.
4. `pre-push` só com `lint` e `typecheck`.
5. Rules `local-ci-first` e `agent-orchestration`, `AGENTS.md`, guias, README e ADRs 0007 e 0015.

## Validação

- `bash tools/lint-actions.sh`, `pnpm format:check`, `check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`.
- O próprio PR prova a mudança: aberto em rascunho, dispara os seis checks obrigatórios; o `gh pr ready` não cria execução nova; o merge só passa com os checks verdes.

## Fora do escopo

O cache do Nx nos projetos Quarkus (issue [#134](https://github.com/mateusmacedo/process-platform/issues/134)).
