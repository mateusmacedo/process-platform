# Fatia 9.2: tela de tarefas e e2e (#228)

Situação: FINAL

Nada foi compilado, formatado nem testado: o pedido proíbe a validação. Nenhum commit, add nem stash. O Serena não foi usado. Os 8 erros de tipo do código e os dos testes listados no pedido foram tratados um a um, mas só o `tsc` confirma.

## O que foi feito

1. **Reatribuir a um ou vários candidatos.** A janela tem "Para quem" com "Qualquer membro com a permissão" ou "Candidatos escolhidos". No segundo, uma caixa por pessoa, papel, grupo, cargo e unidade do espaço, separadas por tipo. Vale nos três lugares que usam a janela: Minhas tarefas, cartão e visão "Etapas". Ela começa pelos candidatos atuais, conta os escolhidos e barra a lista vazia e a de mais de 20.
2. **Mostrar os candidatos.** A coluna "Responsável" da caixa e a linha "Responde:" do quadro trazem todos pelo nome: "Grupo Fiscal, Você, Unidade Filial Sul".
3. **`eligible` no lugar da regra repetida (D24).** Saíram de `task-handling.ts` as funções `eligibilityOf`, `personEligibility` e `roleEligibility`, os papéis de `TaskViewer` e o `rolesByPerson` do diretório, que só elas usavam. A tela continua conferindo estado, prazo, posse, pausa e `tasks:complete`.
4. **Diretório na tela.** `groups` em `DirectoryDetails` e em `WorkspaceDirectory`.
5. **Histórico.** `task.assigned.v1`: "Responsável definido: 3 candidatos" ou "qualquer membro". `task.inherited.v1`: "..., com prioridade 1, para 3 candidatos". O registro gravado antes, com `assignee`, conta como 1 candidato, ou "qualquer membro" quando a chave é `ANYONE`.
6. **Recusas.** A `assignee_not_member` mostra o nome de cada pessoa de `error.fields` e marca a caixa dela. Os textos de "não é com você" do quadro citam grupo, cargo e unidade.
7. **Paginação da caixa.** O contrato novo permite página vazia com `nextCursor` e tarefa repetida entre páginas. Sem tratar, a caixa diria "Nenhuma tarefa para você" havendo tarefa. `use-my-tasks.ts` passa pelas páginas vazias e junta as tarefas pelo `taskId`.
8. **E2E.** O `task` simulado responde `candidates` e `eligible`, recebe `{"candidates":[...]}`, recusa o corpo antigo, manda `fields` na `assignee_not_member` e grava `task.assigned.v1` com a lista de chaves.

## A camada `shared/api/task-*` que já existia

Li os dez arquivos (o `task-api.spec.ts`, só no que mudou) e comparei com o `openapi.yaml`: `candidates`, `eligible`, o pedido com a lista, `anyone` sem `id`, `fields` e os textos. Estava completa, sem arquivo cortado no meio, e **não editei nenhum**. O que faltava estava fora dela: o texto dos fatos, o nome das pessoas recusadas e a paginação.

Um comportamento dela para o relatório de decisões: a tarefa sem `candidates` ou sem `eligible`, ou com tipo desconhecido, é recusada como resposta inesperada. Antes, o responsável fora do formato virava "qualquer membro". O motivo está no `WHY:` de `toTaskOwnership`.

## Decisões

Todas foram escolha minha.

1. **Onde ficam os candidatos no e2e.**
   - A) `WeakMap` por `ExecutionWorld`, em `support/execution/task-candidates.ts`. Ganha: segue o pedido e o padrão de `task-priorities.ts`. Perde: a tarefa migrada, que tem outro id, não leva os candidatos.
   - B) Campo opcional a mais no registro da tarefa, num tipo que estende o `TaskRecord`. Ganha: toda cópia o leva, inclusive a migração, e nenhuma assinatura muda. Perde: o registro carrega um campo que o tipo dele não declara.
   - **Escolhida**: A. **Por quê**: é o desenho que o pedido descreve. **Fonte**: `support/task-service/task-priorities.ts:18`.
2. **Como a regra do e2e chega aos candidatos.** `requireAccepting(task, by)` é chamada por `task-decisions.ts`, `task-files.ts` e `field-checks.ts`, fora da minha lista, e não recebe o mundo.
   - A) Conferir quem responde antes, em `requireResponsible`, chamada pelos três handlers. Ganha: nenhuma assinatura muda, e a ordem estado, prazo, quem responde, posse e pausa se mantém. Perde: estado e prazo são conferidos duas vezes.
   - B) Pôr o mundo em `TaskCaller`, opcional. Perde: quem esquecer cai na regra antiga sem aviso.
   - **Escolhida**: A.
3. **Agrupamentos de quem pede, no e2e.** A) Ler de `world.board.groupsOf(personId)` na regra. B) Levar em `TaskCaller` por `callerOf`; perde: `runs.claimAs` monta o próprio `TaskCaller`, num arquivo fora da lista. **Escolhida**: A. O `session-test.ts` não mudou.
4. **O `assignee` do `TaskRecord` não muda na reatribuição.** A) Fica o do despacho do `run`; ganha: a etapa reaberta por vencimento volta a quem o `run` despachou. B) Gravar o primeiro candidato; perde: não cabe um grupo. **Escolhida**: A. **Fonte**: busca por `task.assigned` em `apps/backend` e `packages`; só o `task` e a persistência dele a citam, então o `run` não sabe da troca.
5. **Forma da escolha na janela.**
   - A) "Para quem" com duas opções e caixas por tipo. Ganha: tudo à vista, teclado e leitor de tela pelo `CheckField`, e o mesmo desenho da janela do diretório. Perde: lista longa em espaço grande, com rolagem.
   - B) Um seletor por candidato, com "Incluir". Perde: mais passos para vários.
   - **Escolhida**: A. **Fonte**: `administracao/espacos/espaco/group-form-fields.tsx`; `backoffice/AGENTS.md:17`. Não há filtro por nome, como na janela do diretório. **Precisa do mantenedor** se os espaços forem grandes (é a decisão 9 do retorno do diretório).
6. **Candidato que a lista do espaço não traz.** A) Mostrá-lo como "Uma pessoa não encontrada no espaço", marcado, para poder ser tirado. B) Escondê-lo; perde: ele iria em todo pedido, e o `task` recusaria sempre. **Escolhida**: A. O mesmo texto aparece na coluna, porque o `task` não confere se o papel ou o agrupamento ainda existe. Consequência: no histórico, quem agiu e saiu do espaço aparece com esse texto, e não mais "Uma pessoa do espaço". Um agrupamento criado depois de a página abrir também aparece assim até recarregar.
7. **Quem não participa, na recusa.** A) Texto do código mais "Fora do espaço: Bruno." e a caixa marcada. B) Só o texto do código; perde: com 20 candidatos, ninguém sabe qual. **Escolhida**: A.
8. **Histórico diz quantos, e não quem.** A) A quantidade. B) Os nomes pelas chaves; ganha: quem investiga vê o destino; perde: até 20 nomes numa linha, e quem saiu não tem nome. **Escolhida**: A. **Fonte**: desenho, linha 980, "o histórico diz quantos são".
9. **Página vazia da caixa.** A) Ler a seguinte até achar tarefa ou o fim. B) Mostrar a lista vazia com "Carregar mais tarefas"; perde: a pessoa lê "nenhuma tarefa" havendo. **Escolhida**: A. Perde: um pedido a mais por página vazia. **Fonte**: `retorno-9-2-task.md:55`.
10. **Título da coluna.** Continua "Responsável". Trocar por "Candidatos" mudaria o README e o e2e sem o desenho pedir.
11. **`AssigneeFields` fica como está.** A intervenção ainda escolhe um responsável só (contrato do `run`). A janela de reatribuir ganhou campos próprios.
12. **`task-request.ts` no e2e.** A leitura dos corpos saiu de `task-handlers.ts`, que passaria de 360 linhas. **Fonte**: `support/process-service/request.ts`.

## O que a tela registra, e a prova

Do navegador não sai log nem medida (guia, linha 342). O que a tela mostra:

| O quê                                                           | Onde                                         | Prova                                                                                                                     |
| --------------------------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| Texto de `not_eligible`, `not_assignee` e `assignee_not_member` | `task-errors.ts`                             | `task-api.spec.ts`                                                                                                        |
| Quem não participa do espaço                                    | `reassign-dialog.tsx`, `use-reassignment.ts` | `reassign-dialog.spec.tsx`, `use-reassignment.spec.tsx`, `task-inbox-actions.spec.tsx`, `process-task-assignment.spec.ts` |
| Fatos com a lista e os gravados antes                           | `task-activity-text.ts`                      | `task-activity-text.spec.ts`, `process-task-history.spec.ts`                                                              |
| Candidato que não existe mais                                   | `task-candidates-text.ts`                    | `task-candidates-text.spec.ts`, `process-task-assignment.spec.ts`                                                         |
| Falha ao ler o espaço, com nova tentativa                       | `task-candidates-fields.tsx`                 | `reassign-dialog.spec.tsx`                                                                                                |
| Etapa de outra pessoa ou agrupamento                            | `process-steps.tsx`, `wait-situations.ts`    | `process-section-tasks.spec.tsx`, `card-run-situation.spec.ts`                                                            |

## Testes que já existiam e mudaram

Todos porque o contrato, o texto ou a janela mudou:

- `task-handling.spec.ts`: saíram os 3 casos de `eligibilityOf` e o de `assigneeText`, junto com as funções. Entrou um caso que prova que a tela segue `eligible` mesmo contra os candidatos. Os textos por candidato foram para `task-candidates-text.spec.ts`.
- `task-inbox-actions.spec.tsx`: a janela nova, a recusa com nome e `candidates` nas sementes.
- `process-section-tasks.spec.tsx`, `card-run-situation.spec.ts`: os textos com grupo, cargo e unidade, e `candidates`.
- `pending-steps-view.spec.tsx`: o falso passa a saber quem chama (`caller`), porque agora é ele que calcula `eligible`; e a janela nova.
- `step-task-offers.spec.ts`, `pending-steps-table.spec.tsx`, `task-history.spec.tsx`: sem `roles` em quem olha.
- `assignee-field.spec.tsx`: só os dados de exemplo.
- `process-task-assignment.spec.ts`: a janela nova e 5 testes a mais. `process-task-history.spec.ts`: 1 a mais. O `process-tasks.spec.ts` **não mudou**: nada do que ele confere na tela mudou.

## Não testado

Tudo: tipos, Biome, ESLint, Vitest, cobertura, `next build` e e2e. A tela não foi aberta no navegador.

## Não conferido

- As quebras de linha e a ordem dos imports que o Biome escolheria: rode o formatador antes do lint.
- O tamanho da janela com centenas de membros.
- Se o alvo `test` do painel aceita arquivos depois do `--`.

## Mudanças necessárias fora da minha lista

1. **`backoffice-e2e/src/support/run-service/migration-service.ts`, em `migrateRun`, depois do `world.addTask`**: a tarefa migrada não herda os candidatos trocados e volta ao responsável do despacho; no serviço, ela herda todos. Chamar `giveCandidates({ world, task: moved, candidates: candidatesOf({ world, task }) })`, de `../execution/task-candidates`. Isso grava também um `task.assigned.v1` no histórico da nova; o `task.inherited.v1` continua sem simulação.
2. **`backoffice-e2e/src/support/execution/process-runs.ts`, `assign`**: só aceita um responsável. Trocar `assignee` por `candidates` e chamar `assignCandidates`; depois, apagar `assignTask` de `task-claims.ts`. Nenhum spec usa `runs.assign` hoje.
3. **`apps/frontend/backoffice/AGENTS.md:51`**: trocar de "Assumir e decidir aparecem também só para quem responde pela tarefa" até o fim do item por:

   > Assumir e decidir aparecem também só para quem responde pela tarefa, e quem diz isso é o `task`, no campo `eligible` de cada tarefa: a tela não repete a regra dos candidatos. O que o `eligible` não diz (tarefa livre, prazo, pausa e `tasks:complete`) a tela confere em `shared/process/task-handling.ts`.

4. **`apps/frontend/backoffice/README.md`**:
   - linha 107: trocar "de outra pessoa ou de um papel que você não tem" por "de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte";
   - linha 183: trocar `o responsável ("Qualquer membro", "Papel <nome>", o nome da pessoa ou "Você")` por `os candidatos, na coluna "Responsável" ("Qualquer membro", "Papel <nome>", "Grupo <nome>", "Cargo <nome>", "Unidade <nome>", o nome da pessoa ou "Você")`; e, no fim da linha, "Os nomes dos papéis e das pessoas, e os papéis de quem olha, vêm dos membros do workspace" por "Os nomes das pessoas, dos papéis e dos agrupamentos vêm do workspace";
   - linha 190: trocar "a janela escolhe qualquer membro, um papel ou uma pessoa do workspace" por "a janela escolhe qualquer membro ou de 1 a 20 candidatos (pessoas, papéis, grupos, cargos e unidades do workspace)";
   - linha 193, as duas primeiras frases:

     > Responde pela tarefa qualquer um dos candidatos dela: a pessoa indicada, quem tem o papel, quem está no grupo, no cargo ou na unidade ou, na tarefa de qualquer membro, todos. Quem faz essa conta é o `task`, que a devolve em `eligible`; a tela confere só o estado, o prazo, a posse e a permissão (`shared/process/task-handling.ts`). A recusa `assignee_not_member` fica na janela, com o nome de quem não participa mais do espaço.

5. **`apps/frontend/backoffice-e2e/AGENTS.md:28`**, item "Tarefas humanas":
   - trocar "(a pessoa, um papel dela agora ou qualquer membro)" por "(um dos candidatos: a pessoa, um papel ou um agrupamento dela agora ou qualquer membro)";
   - depois de `runs.assign({ taskId, assignee })`, acrescentar:

     > Vários candidatos, ou um grupo, cargo ou unidade: `assignCandidates({ world: runs.world, taskId, candidates })` (`execution/task-claims.ts`), com o agrupamento definido por `board.defineGroup(group)`; para ler, `candidatesOf({ world: runs.world, task })` (`execution/task-candidates.ts`). O `assignee` do registro continua o do despacho do `run`. Exemplo: `src/process-task-assignment.spec.ts`.

   - no histórico, trocar "(a abertura, a tomada e a decisão)" por "(a abertura, cada troca de candidatos, a tomada, a decisão e cada mudança de prioridade)".

## Quando o `records.ts` for liberado

- `TaskRecord` ganha `candidates: readonly CandidateRecord[]`, e o `CandidateRecord` muda para lá.
- `openTask` (`task-opening.ts`) e a tarefa de compensação (`cancellation.ts`) gravam `candidates: [responsável]`.
- `candidatesOf` vira `task.candidates`. O `WeakMap` fica só com a história das trocas, que o `task-activity.ts` lê.
- A migração passa a herdar os candidatos sem código, porque copia o registro; a mudança 1 acima deixa de ser necessária.
- `assignee` continua, por ser o que o `run` usa ao reabrir a etapa.

## Achados fora do escopo (não mexi)

- `shared/api/task-contract-readers.ts:109`: dois comentários de documentação seguidos; o "Lê um subcampo" ficou sobre `withoutCheck`, e não sobre `toSubfield`. Já estava assim no último commit.
- `shared/api/task-errors.ts:30`: o texto de `invalid_input` fala em "decisão" também quando a recusa é de reatribuir ou priorizar. A tela barra os casos conhecidos antes.
- O hook de higiene apontou comentários longos que já existiam em `process-section.tsx:212` e `process-steps.tsx:165`.
- `process-task-assignment.spec.ts` tem cerca de 500 linhas. Dá para levar "tarefas com vários candidatos" para um spec próprio, que não estava na minha lista.

## Validação a rodar, uma por vez

```bash
pnpm format
pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.json
pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.spec.json
pnpm exec tsc --noEmit -p apps/frontend/backoffice-e2e/tsconfig.json
pnpm lint
pnpm nx test backoffice -- src/shared/process src/shared/api/task
pnpm nx test backoffice -- 'src/app/(painel)/processos/tarefas' 'src/app/(painel)/quadro' 'src/app/(painel)/processos/properties/assignee-field.spec.tsx'
pnpm nx e2e backoffice-e2e -- src/process-task-assignment.spec.ts src/process-task-history.spec.ts src/process-tasks.spec.ts
pnpm nx e2e backoffice-e2e -- src/process-incidents.spec.ts src/process-field-checks.spec.ts src/migration.spec.ts src/board-views.spec.ts
```

A última linha cobre os specs que passam pelas regras que mudei no `task` simulado. Os pesados vão pela trava e pelo `heavy-run`. O e2e precisa do painel no Floci ou roda no CI.

## Arquivos

### `backoffice`, criados

- `src/shared/process/`: `task-candidates-text.ts`, `task-candidates-text.spec.ts`, `task-candidates-draft.ts`, `task-candidates-draft.spec.ts`, `task-candidates-fields.tsx`, `reassign-dialog.spec.tsx`, `use-reassignment.spec.tsx`, `use-task-viewer.spec.tsx`, `workspace-directory.spec.ts`
- `src/app/(painel)/processos/tarefas/use-my-tasks.spec.tsx`
- `src/app/(painel)/quadro/details/use-step-tasks.spec.ts`

### `backoffice`, alterados

- `src/shared/process/`: `workspace-directory.tsx`, `task-handling.ts`, `task-handling.spec.ts`, `task-activity-text.ts`, `task-activity-text.spec.ts`, `task-history.tsx`, `task-history.spec.tsx`, `reassign-dialog.tsx`, `use-reassignment.ts`, `use-task-commands.ts`, `use-task-viewer.ts`
- `src/app/(painel)/processos/tarefas/`: `task-table.tsx`, `task-inbox.tsx`, `use-my-tasks.ts`, `task-inbox-test-kit.tsx`, `task-inbox-actions.spec.tsx`
- `src/app/(painel)/processos/properties/assignee-field.spec.tsx`
- `src/app/(painel)/quadro/`: `task-facts.tsx`, `pending-steps-view.tsx`, `pending-steps-view.spec.tsx`, `pending-steps-table.spec.tsx`
- `src/app/(painel)/quadro/details/`: `use-step-tasks.ts`, `process-section.tsx`, `process-steps.tsx`, `wait-situations.ts`, `run-situation-model.ts`, `card-run-situation.spec.ts`, `process-section-tasks.spec.tsx`, `step-task-offers.spec.ts`

### `backoffice-e2e`, criados

- `src/support/execution/task-candidates.ts`
- `src/support/task-service/task-request.ts`

### `backoffice-e2e`, alterados

- `src/process-task-assignment.spec.ts`, `src/process-task-history.spec.ts`
- `src/support/execution/task-rules.ts`, `src/support/execution/task-claims.ts`
- `src/support/task-service/`: `task-handlers.ts`, `task-activity.ts`, `task-priorities.ts`
