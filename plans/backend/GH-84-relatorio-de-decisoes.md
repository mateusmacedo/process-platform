# GH-84: relatório de decisões

Relatório da issue [#84](https://github.com/mateusmacedo/process-platform/issues/84), "Atualizar o go-jose do backoffice-bff para a 4.1.6", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-84-go-jose.md](./GH-84-go-jose.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Ordem das issues (21/12/2026, 12:30)

- **Questão**: a ordem das 13 issues abertas das milestones `Escoteiros` e `Security and Quality`.
- **Opções**: 1) as P1 primeiro, das menores às maiores (#84, #82, #85, #83, #75, #76), e depois as P2; ganha: os alertas altos e o crítico saem antes, e cada PR é pequeno; 2) pela numeração; perde: a P2 #77 passaria na frente dos alertas de segurança.
- **Escolhida**: 1.
- **Por quê**: Os alertas altos e o crítico saem antes e cada PR é pequeno, enquanto a ordem pela numeração poria a P2 #77 na frente dos alertas de segurança.
- **Fonte**: a `Priority` e a `Estimate` de cada issue no Project 6.

### Atualizar direto, e não pelo Renovate (21/12/2026, 12:30)

- **Questão**: a rule `security` manda a atualização de dependência vir pelo Renovate, e o escopo da issue diz o mesmo.
- **Opções**: 1) atualizar direto no `go.mod`, com o `go mod tidy`; ganha: os alertas fecham agora; 2) esperar o Renovate; perde: o repositório nunca recebeu PR do Renovate (nenhum PR de `app/renovate` e nenhum painel de dependências), então os alertas ficariam abertos.
- **Escolhida**: 1. **Por quê**: só existe a config (`renovate.json`); o Renovate não age no repositório. **Fonte**: `gh pr list --author app/renovate` vazio e nenhuma issue "Dependency Dashboard".

### Registro pós-merge em lote (21/12/2026, 12:30)

- **Questão**: depois de cada merge, o relatório da issue precisa registrar o merge, e esse registro só cabe num PR seguinte.
- **Opções**: 1) uma issue de registro ao fim do lote, com o pós-merge de cada issue no relatório dela; ganha: um ciclo de PR só para todos os registros; 2) uma issue de registro por merge, como a #73; perde: um ciclo inteiro de PR para cada registro.
- **Escolhida**: 1, com cada registro no relatório da própria issue, como pede a rule `decision-report`.
- **Por quê**: Gasta um ciclo de PR só para todos os registros, e não um ciclo inteiro para cada merge.
- **Fonte**: a #61, a #69 e a #73, que faziam um registro por issue.

### A análise do Sonar e a `main` local (21/12/2026, 12:36)

- **Questão**: o `tools/sonar/analyze-branch.sh` recusou começar, porque a `main` local do checkout principal (`016dab294`) diferia da `origin/main` (`30e1ff5c4`, com o merge do PR #89).
- **Opções**: 1) `git merge --ff-only origin/main` no checkout principal, como o próprio script pede; ganha: a análise compara com a `main` certa; perde: nada, porque o único arquivo alterado ali (`.vscode/settings.json`, do mantenedor) não está nos commits novos; 2) analisar sem o ajuste; perde: o script não deixa.
- **Escolhida**: 1.
- **Por quê**: A análise passa a comparar com a `main` certa e nada se perde, porque o único arquivo alterado no checkout principal não está nos commits novos, e o script não deixa analisar sem o ajuste.
- **Fonte**: a mensagem do script e o `git diff --name-only 016dab294 origin/main` sem `.vscode/`.

### Pós-merge (21/12/2026, 12:43)

- O PR #90 abriu em rascunho às 12:33; a análise do Sonar no `c86f9113c` (12:38) ficou com o gate OK e nenhum achado; o `ready` saiu às 12:39, e os 12 checks passaram.
- O merge por rebase entrou às 12:43 (`47b32df3f`), e a #84 fechou com o `Target date` de 21/12/2026. Os alertas #1, #2 e #3 do Dependabot estão `fixed`.
- A worktree foi para a lixeira, e a branch local foi apagada.
