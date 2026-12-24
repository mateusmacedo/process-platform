# GH-154: trava contra escopo não confirmado e milestone duplicada

Worktree `.claude/worktrees/GH-154`, branch `chore/GH-154-scope-and-milestone-guard`. Sem commit, push, PR nem issue.

## Entregue

- Rule nova `.agents/rules/scope-confirmation.md` (38 linhas, sem `paths:`) e a linha dela em `.agents/README.md`.
- `issue-create.mjs` recusa, sem criar nada e também no `--dry-run`:
  - a sub-issue cuja `--milestone` difere da milestone da mãe (ou cuja mãe não tem milestone);
  - a issue numa milestone de entrega (`NN Nome`) enquanto outra entrega aberta tem issue aberta.
- `gh.mjs`: a consulta `creation` traz `issues(states:[OPEN]){totalCount}` por milestone.
- Testes em `issue-create.spec.mjs` e um em `gh.spec.mjs`.
- Uma frase na tabela de `docs/guides/github.md` (o Biome realinhou a tabela).

## Arquivos alterados (relativos à worktree)

- `.agents/rules/scope-confirmation.md` (novo)
- `.agents/README.md`
- `tools/ai/github/issue-create.mjs`
- `tools/ai/github/issue-create.spec.mjs`
- `tools/ai/github/gh.mjs`
- `tools/ai/github/gh.spec.mjs`
- `docs/guides/github.md`

## Validação

- `heavy-run 'pnpm exec vitest run --config tools/ai/vitest.config.mts github/issue-create.spec.mjs'`: 21 testes passaram.
- O mesmo para `github/gh.spec.mjs`: 14 testes passaram.
- `check-instructions.mjs`: ok (15 escopos, 23 rules, 20 skills, 3 agentes). `check-floci-only.mjs` e `check-legacy-name.mjs`: ok.
- `biome check` nos 4 `.mjs` e no guia: sem erro depois do `--write` só em `docs/guides/github.md`.
- `issue-create.mjs --dry-run` contra o GitHub real, sem criar nada: aceita `13 Catálogo de nós BPMN`; aceita `Escoteiros`; recusa `Escoteiros` com `--parent 151`; aceita a 13 com `--parent 151`.

## Não testado

- A recusa de "outra entrega aberta" contra o GitHub real: hoje só a 13 tem issue aberta (25), e provar pediria criar milestone e issue. Coberta só por teste com `gh` falso.
- `nx lint` (fronteiras via ESLint), `typecheck`, suíte inteira de `tools/ai`, cobertura, CI e Sonar.
- Não rodei os testes novos contra o código antigo para vê-los falhar.

## O que a trava não cobre

- A criação da milestone em si (é feita fora do script).
- Parte posta em milestone sem número e sem `--parent`.
- Troca de milestone depois da criação, e issue criada pela interface (o `check-issue.mjs` não confere isso).
- Milestone de entrega fechada com issue aberta não entra na conta (hoje nenhuma tem).

## Para o mantenedor decidir

1. **Contradição com a `github-tracking`**: ela manda ligar as entregas por "bloqueada por" (`--blocked-by`), o que supõe issues de entregas futuras abertas ao mesmo tempo (as milestones 00 a 11 foram criadas todas em 07/12). Com a recusa nova, a issue de uma entrega futura não nasce enquanto a atual tem issue aberta. Hoje nada quebra. Opções: a) manter como está e criar cada issue de entrega só quando a anterior terminar (recomendada, é o que a definição "uma entrega por vez" diz; falta ajustar o texto da `github-tracking`); b) liberar a issue futura quando ela nasce com `--blocked-by` de uma issue da entrega aberta.
2. **`decision-report` e escopo**: a `decision-report` permite escolher pelo caminho recomendado. A rule nova exige confirmação elemento a elemento, mas não diz com todas as letras que uma meta geral ("adote as recomendações") não confirma o escopo, que foi o que aconteceu em 24/12 às 03:15. Não acrescentei a frase por não estar no pedido. Recomendação: acrescentar.

## Fora do escopo (Escoteiro)

- `.agents/README.md`, linha 41: as linhas da tabela de `agent-orchestration` e `github-tracking` estão coladas por `||`, e a da `github-tracking` não aparece na tabela. Já estava assim no `HEAD`.

## Decisões

| #   | Questão                                  | Opções                                                                                                                             | Escolhida                   | Por quê                                                                                                                                   | Fonte                                  |
| --- | ---------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- | --------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------- |
| 1   | Onde mora a regra                        | `tracking.mjs` (compartilhado); `issue-create.mjs`                                                                                 | `issue-create.mjs`          | Um consumidor só                                                                                                                          | rule `file-organization`               |
| 2   | Como saber se a entrega tem issue aberta | Campo na consulta `creation` do `gh.mjs`; consulta própria no `issue-create.mjs` via `github.graphql` (como o `metrics-issue.mjs`) | Campo na consulta existente | Uma requisição só, sem consulta repetida; campo conferido na API antes                                                                    | `gh.mjs`; consulta GraphQL de leitura  |
| 3   | Quais milestones contam na recusa b      | Só as abertas; também as fechadas                                                                                                  | Só as abertas               | A consulta já traz só abertas; as fechadas têm 0 issue aberta hoje                                                                        | `gh.mjs`; lista de milestones de 24/12 |
| 4   | Como ler a mãe                           | `readIssue` existente; consulta nova; `issueNodeId` mais outra consulta                                                            | `readIssue`                 | Já traz `id` e `milestone`; traz labels e comentários a mais                                                                              | `gh.mjs`                               |
| 5   | Mãe sem milestone                        | Recusar; aceitar                                                                                                                   | Recusar                     | A milestone da sub-issue difere da da mãe, e toda issue deve ter milestone                                                                | rule `github-tracking`                 |
| 6   | Quando as duas recusas valem juntas      | Mostrar as duas; parar na primeira                                                                                                 | Mostrar as duas             | O caso real (parte em entrega própria) tem as duas causas. Efeito: com outro problema e mãe inexistente, sai "#n não existe" com código 1 | `issue-create.mjs`                     |
| 7   | O que a mensagem da recusa b sugere      | Milestone de tema; a entrega aberta com `--parent`, ou concluí-la                                                                  | A entrega aberta            | O trabalho transversal entra na entrega em andamento                                                                                      | rule `github-tracking`                 |
| 8   | Texto do `--help`                        | Manter; citar as duas recusas                                                                                                      | Citar                       | A ajuda listava só a falta de campo                                                                                                       | `USAGE`                                |
| 9   | Teste da consulta no `gh.spec.mjs`       | Não mexer; um teste do campo novo                                                                                                  | Um teste                    | Os testes do script usam `gh` falso e não veriam o campo sumir                                                                            | `gh.spec.mjs`                          |
| 10  | Quais specs rodar                        | Só o do script; o do script e o do `gh.mjs`, um de cada vez                                                                        | Os dois                     | O `gh.mjs` mudou                                                                                                                          | rule `resource-safety`                 |
| 11  | Conferir contra a API                    | Só testes falsos; também `--dry-run` real                                                                                          | Também o `--dry-run`        | Prova a consulta nova sem criar nada                                                                                                      | saída dos 4 comandos                   |
| 12  | Tabela do guia fora do formato           | Alinhar à mão; `biome check --write` no arquivo                                                                                    | `--write` só nele           | É o formatador do repositório                                                                                                             | `AGENTS.md`                            |
| 13  | Detalhe dos casos no MOTIVO              | Citar números de milestones e linkar relatórios; só datas e fatos                                                                  | Datas e fatos               | O registro de 24/12 está na branch `docs/GH-152-reopen-delivery-13`, fora desta worktree                                                  | relatórios das entregas 12 e 13        |
| 14  | Milestone de tema na rule                | Repetir a definição; linkar a `github-tracking`                                                                                    | Linkar                      | Cada instrução num lugar só                                                                                                               | `AGENTS.md`, ADR 0012                  |
| 15  | Meta geral não confirma escopo           | Escrever na rule; deixar ao mantenedor                                                                                             | Deixar ao mantenedor        | Não está no conteúdo pedido                                                                                                               | pedido da frente                       |
| 16  | Linhas coladas no README                 | Corrigir; só reportar                                                                                                              | Só reportar                 | Fora do pedido                                                                                                                            | rule `comportamento`                   |

## Fatos conferidos para o MOTIVO

- 22/12: cinco milestones (17 a 21), uma por fatia, corrigidas para uma (relatório de decisões da entrega 12, seção "Correção da divisão em entregas").
- 24/12: milestones 24 a 31 criadas e removidas (relatório de decisões da entrega 13 na branch `docs/GH-152-reopen-delivery-13`, "Retomada (24/12 09:52)" e linha de 09:48).
- 24/12: pedido "recursos inspirados em BPMN", notação visual adotada pela meta geral das 03:15, propósito corrigido às 09:32 (mesmo relatório).
