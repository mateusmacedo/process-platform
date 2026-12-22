# GH-57. Análise local do Sonar só sobre o delta da entrega

Estado: concluído, PR [#60](https://github.com/mateusmacedo/process-platform/pull/60) mesclado em 20/12/2026 (`9dcdf5590`); registro pós-merge pela [#61](https://github.com/mateusmacedo/process-platform/issues/61) | Issue: [#57](https://github.com/mateusmacedo/process-platform/issues/57) (transversal, milestone `Transversal`) | Depende de: nenhuma | Relatório: [GH-57-relatorio-de-decisoes.md](./GH-57-relatorio-de-decisoes.md)

## Objetivo

Cumprir a definição do mantenedor de 20/12/2026, 19:53: "análise do sonar deve rodar apenas sobre o delta da entrega nunca sobre tudo quando local". O `tools/sonar/analyze-branch.sh` passa a testar só os projetos afetados e a analisar só os arquivos alterados contra a `origin/main`; a análise completa fica no CI (a cada push na `main`) e no release.

## Estado atual (com evidência)

- O `analyze-branch.sh` compila todo o Java (`./gradlew classes testClasses`), roda os testes com cobertura de todos os projetos com o target `test` (Java, Go e TypeScript) e analisa `apps`, `infra`, `packages` e `tools` inteiros (`sonar-project.properties`, linhas 12 a 14). No PR #54, a análise local levou 1476 s ([relatório da GH-39](./GH-39-relatorio-de-decisoes.md)).
- O `sonar.yml`, no PR, já testa só os projetos afetados (`nx show projects --affected`, com os SHAs do `nrwl/nx-set-shas`) e analisa tudo; a cada push na `main`, testa e analisa tudo e confere as metas do projeto inteiro (`check-quality-gate.sh`).
- `sonar.sources` e `sonar.tests` aceitam lista de arquivos (documentação do SonarQube Cloud, "Setting the initial scope"). As duas pastas se sobrepõem (`apps`, `packages` e `tools`): o `sonar.exclusions` tira os testes das fontes, e o `sonar.test.inclusions` deixa só os padrões de teste nos testes.
- Todo projeto Java e Go tem o target `test`. Mudança só em `tools/sonar/` afeta só o projeto `process-platform` (a raiz do Gradle), que não tem `test`.
- A análise de PR normal reaproveita os tokens de duplicação dos arquivos não alterados, guardados na análise da `main` (documentação do SonarQube Cloud, "Incremental analysis mechanisms").

## Escopo

- `tools/sonar/analyze-branch.sh`, com o delta como único modo:
  - o delta é `git diff --name-only --diff-filter=d <merge-base com a origin/main> HEAD`, limitado às pastas de `sonar.sources` e de `sonar.tests` lidas do `sonar-project.properties`;
  - sem arquivo do delta que a análise leia (fonte fora do `sonar.exclusions` ou teste do `sonar.test.inclusions`, pelos padrões do `sonar-project.properties` em pathspec do git), o script diz por quê e sai com 0, antes do token, dos testes e do número do PR; links simbólicos ficam fora do delta, e as listas vão ao scanner num arquivo de configuração (`-Dproject.settings`), sem o limite de tamanho da linha de comando;
  - testes com cobertura só dos projetos afetados (`nx show projects --affected --base --head`), e nada do Gradle sem projeto Java afetado;
  - `-Dsonar.sources` e `-Dsonar.tests` com os arquivos do delta; o `sonar.exclusions` e o `sonar.test.inclusions` do arquivo seguem separando fonte de teste;
  - o ajuste de caminho do lcov só nos relatórios gravados na execução.
- Rule `local-ci-first`: a definição de 20/12/2026, com o motivo; a linha `Análise` do quadro; o PR sem escopo de análise; o limite do delta na duplicação; o passo de esperar as execuções do push antes do `gh pr ready` (relatório da GH-39, PR #56).
- `docs/guides/github.md`: a frase sobre a análise local antes do `ready_for_review`.

## Fora de escopo

- `sonar.yml`, `release.yml` e `sonar-project.properties`: o CI e o release seguem com a análise completa.
- `check-pull-request.sh` e `check-quality-gate.sh`: a conferência das metas não muda; no PR, o código novo é o do delta.

## Passos

1. Plano, relatório e linha no índice do programa.
2. Modo de delta no script.
3. Rule e guia.
4. Validação (abaixo).
5. Esteira local, PR em rascunho, análise local com o número dele, `gh pr ready` depois das execuções do push, CI e merge.

## Validação

- `shellcheck` e `bash -n` no script.
- PR só de documentação: worktree de rascunho a partir da `origin/main`, com um commit só em `docs/`, rodando o script novo pelo caminho absoluto; sai com 0 e o motivo, sem pedir o token.
- Sonda de código, local e não enviada: uma fonte e um teste TypeScript e uma classe Java, analisados com o número do PR; só os projetos afetados testam, e o scanner indexa só os arquivos do delta.
- Sonda só de `infra/`: o `sonar.tests` vazio não indexa teste.
- O HEAD real, analisado por último, com o `check-pull-request.sh` sem problema.

## Critérios de aceite

- A análise local de um PR só analisa e testa o que o PR muda; um PR só de documentação fora do `sonar.sources` não roda análise local.
- O CI e o release seguem com a análise completa.
- A rule descreve a definição, com a data e o motivo.

## Riscos e como voltar atrás

- Duplicação do código novo com um arquivo fora do delta: a análise local não a vê, e ela só aparece no CI. A análise completa do CI segue como garantia, e o limite fica escrito na rule.
- Voltar atrás: reverter os commits do script e da rule; o CI não muda, então nada fora da máquina depende deles.

## Registro

Decisões no [relatório](./GH-57-relatorio-de-decisoes.md).
