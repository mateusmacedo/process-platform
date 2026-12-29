# GH-295: caches de dependências do CI

Issue: [#295](https://github.com/mateusmacedo/process-platform/issues/295), continuação da [#283](https://github.com/mateusmacedo/process-platform/issues/283). Decisões: [`GH-295-relatorio-de-decisoes.md`](./GH-295-relatorio-de-decisoes.md).

## Problema

Medido em 29/12/2026:

- O cache do Go tem 7 KB: foi gravado pelo job `Format`, que não compila Go. O lint e os testes do Go ocuparam quase os 5 minutos do grupo `demais` na execução 52536319427.
- Os caches do CodeQL somam 10,6 GB, cerca de 94% do total do repositório, acima do limite de 10 GB.
- Desde a #283, a `main` pula os jobs que gravavam os caches do Go e do Gradle, e o cache gravado num PR só serve ao próprio PR.

## O que muda

1. **Leitura**: a action `setup` restaura as dependências do Go e do Gradle com a chave de `tools/ci/dependency-cache.sh`, e nenhum job do PR grava cache delas.
2. **Gravação**: o grupo que baixou dependência nova a guarda num artefato, e o job `Guardar as dependências` da `main` a põe no cache, sem baixar nem compilar nada.
3. **CodeQL**: `.github/workflows/codeql.yml`, com as linguagens e as regras da configuração padrão, que é desligada. O PR e o merge só leem o cache; a execução semanal da `main` grava. O PR analisa as linhas alteradas, e a `main`, o projeto inteiro.
4. **Grafo do Nx**: um passo da `setup`, com limite de 3 minutos, nova tentativa e as threads do Gradle no log quando trava.
5. **Regra**: a seção "Esteira verde basta" da rule `local-ci-first`.

## Observabilidade

O resumo da `main` diz o que foi gravado ou que nada mudou, e o log de cada grupo diz se restaurou e se guardou dependência nova.

## Como voltar atrás

- Caches: reverter o commit; o `setup-go` e o `setup-java` voltam a gravar os seus.
- CodeQL: apagar o `codeql.yml` e religar a configuração padrão com `gh api -X PATCH repos/mateusmacedo/process-platform/code-scanning/default-setup -f state=configured`.
