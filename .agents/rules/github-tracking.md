# Trabalho rastreado nas Issues e no Project do GitHub

Definição do mantenedor (01/12/2026): o repositório usa as Issues e o Project do GitHub para registrar o trabalho, e esse registro é uma fonte do estado do projeto ao longo do tempo e entre sessões.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: todo trabalho que vira branch nasce de uma issue em `mateusmacedo/process-platform`, com responsável, ao menos uma label de tipo (`Feature`, `Bug`, `Improvement`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Chore` ou `Spike`) e descrição com contexto, escopo e critérios de aceite.
- **OBRIGATÓRIO**: a issue entra no Project do repositório com `Priority`, `Estimate` e `Status` preenchidos. O `Status` acompanha o trabalho: `In Progress` ao começar e `Done` quando o PR entra na `main`.
- **OBRIGATÓRIO**: a chave da issue é `GH-<n>`. A branch é `tipo/GH-<n>-descricao-curta`; o título do PR é `tipo(scope): [GH-<n>] descrição`; o corpo do PR traz `Closes #<n>`, porque o GitHub não liga `GH-<n>` à issue.
- **MOTIVO**: sem um registro fora da conversa, o estado do trabalho se perde entre sessões e só sobra o que o git mostra.

## Como aplicar

1. **Início de sessão**: antes de propor trabalho, consulte as issues abertas e o `Status` no Project (`gh issue list -R mateusmacedo/process-platform`, `gh project item-list 6 --owner mateusmacedo`) e confira com o `git status` e os planos.
2. **Trabalho novo**: abra a issue antes da branch.
3. **Fim do trabalho**: relate na issue o que foi entregue e a validação que passou, quando o PR não disser.

## Configuração

Lida pela skill de sincronização com o GitHub do plugin global:

## GitHub

| Parâmetro               | Valor                                                                        |
| ----------------------- | ---------------------------------------------------------------------------- |
| `github.owner`          | `mateusmacedo`                                                               |
| `github.owner_type`     | `user`                                                                       |
| `github.repo`           | `process-platform`                                                           |
| `github.project`        | `6` (Process Platform, escala Fibonacci estendida)                           |
| `github.status_field`   | `Status`                                                                     |
| `github.status_value`   | `In Progress`                                                                |
| `github.estimate_field` | `Estimate`                                                                   |
| `github.priority_field` | `Priority` (`P0`, `P1`, `P2`)                                                |
| `github.type_labels`    | `Feature`, `Bug`, `Improvement`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Chore`, `Spike` |
