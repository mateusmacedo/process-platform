# GH-283: cada verificação da esteira executa uma vez só no ciclo

Issue: [#283](https://github.com/mateusmacedo/process-platform/issues/283). Decisões: [GH-283-relatorio-de-decisoes.md](./GH-283-relatorio-de-decisoes.md).

## O problema, medido

Tempos do PR #274 e da `main` em `4dcfaefb8`:

| Trabalho              | Onde rodava                          | Custo da repetição                                 |
| --------------------- | ------------------------------------ | -------------------------------------------------- |
| Testes                | `Checks` e, com cobertura, `Análise` | TypeScript 424 s, Java 647 s (na `main`), Go 113 s |
| Compilação do Java    | `Checks` e `Análise`                 | 87 a 89 s                                          |
| Build do painel       | `Checks`, servidor do e2e e imagem   | duas compilações a mais                            |
| Tudo, depois do merge | PR e, com o mesmo conteúdo, `main`   | `Checks` 570 s, `E2E` 745 s e a `Análise` inteira  |

## O desenho

1. **`Checks`** vira o resumo de três máquinas em paralelo (`java`, `painel` e `demais`). Cada projeto é compilado e testado em uma só, com cobertura, e os relatórios e o bytecode vão para artefatos com o nome da árvore do git.
2. **`Análise`** passa a ser um job do `ci.yml`, depois do `Checks`: baixa o artefato, manda ao Sonar e confere as metas. Não testa nem compila.
3. **`E2E`** constrói a imagem de produção do painel, abre o navegador contra ela e depois prova a imagem. O `Checks` deixa de construir o painel.
4. **`main`**: um job novo, `Conteúdo já verificado`, procura a execução verde do PR com a mesma árvore. Se existe, `Format`, `Checks` e `E2E` são pulados, e a `Análise` junta a cobertura do PR à do commit anterior da `main`. Se não existe, a esteira roda uma vez.

Os nomes dos checks obrigatórios não mudam.

## Observabilidade

O job `Conteúdo já verificado` escreve no resumo da execução o que achou (a execução aproveitada, com link) ou por que a esteira roda inteira.

## Como voltar

Reverter o PR devolve os dois workflows. Os artefatos expiram sozinhos.

## Prova

- PR em rascunho com os seis checks verdes, sem passo de teste nem de compilação na `Análise`.
- Script da decisão rodado contra a API do GitHub nos três casos: conteúdo provado, sem prova e sem cobertura anterior.
- Primeira execução na `main` depois do merge: roda inteira e guarda a cobertura. A seguinte já pula.
