# Guia: análise local do Sonar

A análise que vale para o merge é a do CI, que roda desde o PR em rascunho (rule [`local-ci-first`](../../.agents/rules/local-ci-first.md)). A local serve para investigar um achado antes de um novo push: o script `tools/sonar/analyze-branch.sh` testa o que a entrega mudou, envia só esse delta para análise e confere as metas do [ADR 0015](../adr/0015-metas-de-qualidade-e-gate-obrigatorio.md) no commit analisado.

## Antes de rodar

- **Token**: o script lê o arquivo `~/.config/sonar/token` (permissão `600`, fora do repositório) ou a variável `SONAR_TOKEN`. O token nunca entra em arquivo versionado, em log nem na linha de comando. Sem ele a análise não roda.
- **PR em rascunho aberto**: o SonarQube Cloud só analisa PR que já existe no GitHub, e o plano gratuito só deixa ler a análise da `main` e a de PR; a de outra branch é recusada. Por isso a branch precisa de PR aberto, em rascunho (`node tools/ai/github/pr-create.mjs ... --draft`, [guia do GitHub](./github.md)). O script acha o PR da branch pelo `gh`; se não achar, informe a chave com `--pull-request`.
- **Árvore commitada**: a análise vale para o commit, então o script recusa alteração sem commit (a pasta `.vscode/` fica de fora).
- **`main` em dia**: o scanner compara a branch com a `main` local para achar o código novo. O script busca a `origin/main` e atualiza a `main` local; se ela está aberta em outra worktree, só confere que já é igual à `origin/main`.

## O comando

Pelo `heavy-run`, com 6 GB, a única análise que passa do padrão de 4 GB, porque o scanner roda a JVM e o Node juntos:

```bash
HEAVY_RUN_MEM=6G heavy-run 'bash tools/sonar/analyze-branch.sh [--analysis-only] [--pull-request <chave>]'
```

- `--pull-request <chave>`: o número do PR no GitHub, quando o `gh` não o acha sozinho.
- `--analysis-only`: pula os testes e reaproveita os relatórios de cobertura já gravados. Vale só quando o código testado não mudou depois deles.

## O que a análise cobre

O delta são os arquivos alterados desde que a branch saiu da `origin/main` (o merge-base), dentro das pastas do `sonar.sources` do `sonar-project.properties`. Só os projetos afetados rodam os testes com cobertura, e a análise vai como PR no SonarQube Cloud, com o escopo do delta. No fim, o script chama o `check-pull-request.sh` para o commit analisado.

- **Sem arquivo do delta que a análise leia** (fonte nas pastas do `sonar.sources` fora do `sonar.exclusions`, ou teste do `sonar.test.inclusions`; um PR só de documentação, por exemplo): o script diz por quê e sai com sucesso, sem pedir o token.
- **O que fica para o CI**: a análise de cada push do PR e a completa, a cada push na `main` (job `Análise` do `.github/workflows/ci.yml`). A análise de PR do CI reaproveita os tokens de duplicação dos arquivos que o PR não muda e a local não os indexa; por isso a duplicação entre o código novo e um arquivo fora do delta só aparece no CI.

## As metas

Valem no PR que vai para o merge, na `main` e no release (ADR 0015 e rule `local-ci-first`):

- quality gate `OK`;
- as quatro notas em A (segurança, confiabilidade, manutenibilidade e revisão de hotspots), no código novo e no projeto inteiro;
- cobertura de linhas e de ramos acima de 90% e duplicação de no máximo 3%, no código novo e no projeto inteiro;
- nenhum achado aberto e nenhum hotspot a revisar.

Achado se corrige na causa: não se marca nem se suprime ([`ci-quality`](../../.agents/rules/ci-quality.md)).

## Como conferir

Os dois scripts leem só a variável `SONAR_TOKEN`; o arquivo `~/.config/sonar/token` é lido apenas pelo `analyze-branch.sh`. Com só o arquivo, exporte a variável na sessão antes, sem pôr o valor na linha de comando:

```bash
export SONAR_TOKEN="$(<"${HOME}/.config/sonar/token")"
bash tools/sonar/check-pull-request.sh <chave do PR> <commit analisado>
bash tools/sonar/check-quality-gate.sh main
```

- `check-pull-request.sh`: confere a análise de um PR contra as metas, no commit informado. A análise local e o job `Análise` do CI já o chamam no fim.
- `check-quality-gate.sh <branch> [revisão]`: confere as metas de uma branch (a `main`, no início de cada sessão) e, com a revisão, exige que a última análise seja daquele commit.

Com todos os checks do CI verdes no último commit, `gh pr ready <n>` libera o merge, sem repetir a esteira.
