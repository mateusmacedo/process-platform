# Retorno: BFF, tela e e2e da fatia 9.1 (issue #224)

Worktree: .. Nada foi compilado, tipado, formatado nem testado. Nenhum comando git que muda estado. Rodei só `gofmt -l` nas pastas `cmd` e `internal` do BFF (leitura, listou nada).

## O que foi feito

- **BFF**: `PUT /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/priority` na lista do repasse. Os campos novos passam sem mudança (o BFF repassa o corpo como veio). Testes: contrato, serviço dono, id com ponto, chave e corpo, métodos recusados (GET, POST e DELETE), erro 400 e 403 como vieram, e o corpo com os três campos na caixa, na lista, na tarefa e na prioridade.
- **Cliente** (`task-api.ts`): `prioritizeTask` e os campos `priority`, `activityState` e `actualOwner` em `TaskData`, lidos em `task-attributes-contract.ts`.
- **Minhas tarefas**: colunas "Prioridade" (selo), "Estado" e "Dono efetivo"; ação "Alterar prioridade" numa janela, só com `tasks:assign` e tarefa que não terminou; filtro pela prioridade sobre as tarefas lidas, sem mudar a ordem.
- **Histórico da tarefa**: "Prioridade alterada para 0 (a mais alta)" para `task.prioritized.v1`.
- **E2E**: o `task` simulado responde à rota nova, aos três campos e ao fato no histórico; `process-tasks.spec.ts` cobre a tarefa aberta, listada e concluída, a alteração pelo teclado, a segunda pessoa sem a ação, a recusa depois do vencimento e o filtro.

## Arquivos por projeto

backoffice-bff (apps/backend/backoffice-bff)

- alterados: README.md, cmd/backoffice-bff/task_routes.go, task_routes_test.go, execution_routes_test.go

backoffice (apps/frontend/backoffice/src)

- alterados: app/(painel)/processos/tarefas/task-inbox.tsx, task-list.tsx, task-table.tsx, use-inbox-actions.ts; shared/api/task-api.ts, task-api.spec.ts, task-api-fake.ts, task-api-fake.spec.ts, task-api-fake-rules.ts, task-contract.ts, task-contract-readers.ts; shared/process/task-activity-text.ts, task-activity-text.spec.ts, task-handling.ts, task-handling.spec.ts
- criados: app/(painel)/processos/tarefas/prioritize-dialog.tsx, use-prioritization.ts, priority-options.tsx, priority-filter.tsx, task-inbox-priority.spec.tsx; shared/api/task-attributes-contract.ts e .spec.ts; shared/process/task-attributes-text.ts e .spec.ts

backoffice-e2e (apps/frontend/backoffice-e2e/src)

- alterados: process-tasks.spec.ts, process-task-assignment.spec.ts, support/task-service/task-handlers.ts, task-activity.ts, fake-task-service.ts
- criado: support/task-service/task-priorities.ts

## Testes existentes que mudaram, e por quê

- `task-api.spec.ts`: o corpo base (`TASK_BODY`) ganhou os três campos, que o contrato novo sempre traz.
- `task-handling.spec.ts`: os cinco `toEqual` das ações e um `toMatchObject` ganharam `prioritize`, porque o objeto comparado tem uma ação a mais.
- `process-tasks.spec.ts`: a lista de colunas mudou ("Com quem" virou "Dono efetivo"; entraram "Prioridade" e "Estado"), e o teste da lista confere os campos novos.
- `task_routes_test.go`: o teste da chave ganhou o caso da prioridade e o nome `...ReatribuirEPriorizar`.
- `process-task-assignment.spec.ts`: uma asserção a mais ("Você" depois de assumir).

## Decisões

1. **Coluna do dono efetivo.** Opções: A trocar "Com quem" por "Dono efetivo", lendo `actualOwner` (uma coluna por dado; muda o nome que a tela tinha); B coluna a mais ao lado de "Com quem" (não muda nada; duas colunas sempre iguais, porque `actualOwner` sai de `claim`, numa tabela de 11 colunas). Escolhida: A. Fonte: retorno-task.md, decisão 5; objetivo da 9.1 ("o dono efetivo com o nome do atributo"). O quadro continua com "Com:" (task-facts.tsx, fora da lista).
2. **Filtro pela prioridade.** Opções: A filtro na tela, sobre as tarefas lidas (cumpre "mostra e filtra, sem mudar a ordem das páginas"; não alcança a página que falta ler); B filtro no serviço (alcança todas; pede contrato novo no task); C sem filtro (o texto da 9.1 não o cita; deixa a D21 sem dono). Escolhida: A; o vazio do filtro diz "tarefas lidas" e mantém "Carregar mais tarefas". Fonte: parte 9, D21 (linha 335). PRECISA DO MANTENEDOR se o filtro tiver de ser do serviço.
3. **Estado na caixa.** A caixa pede `state=open` (use-my-tasks.ts), então a coluna mostra sempre "Ativa"; "Concluída" e "Encerrada" têm texto e teste, mas nenhuma tela lista essas tarefas. Opções: A manter a caixa só com as abertas (comportamento de hoje); B filtro de situação na caixa (daria a ver as concluídas; é escopo que o desenho não traz). Escolhida: A. No e2e, a tarefa concluída é lida pela origem do painel (GET da tarefa). PRECISA DO MANTENEDOR: se a pessoa deve ver as concluídas em Minhas tarefas.
4. **Forma da ação.** Opções: A janela como a de reatribuir, com `CFormSelect` e `ConfirmModal`; B lista direto na linha (menos cliques; grava sem confirmar e sem lugar para a recusa). Escolhida: A. Fonte: reassign-dialog.tsx e use-reassignment.ts. O botão de confirmar fica travado enquanto a prioridade é a atual.
5. **Nome da ação.** "Alterar prioridade", e não "Priorizar", porque a ação também baixa a prioridade.
6. **Texto da prioridade.** O número, com nota só em 0 ("a mais alta"), 5 ("padrão") e 10 ("a mais baixa"). Alternativa: faixas (Alta, Média, Baixa), mais fáceis de ler, mas a D21 não as define. Selo de cor neutra pelo mesmo motivo.
7. **Texto do estado.** Ativa, Concluída, Encerrada, para active, completed, terminated.
8. **Onde fica o pedido.** Opções: A hook próprio em `tarefas/use-prioritization.ts`, com um só consumidor; B um tipo `prioritize` em `shared/process/use-task-commands.ts` (reaproveita o "ocupado", a chave e a mensagem). Escolhida: A, porque o arquivo da B está fora da minha lista. Fonte: rule file-organization (só sobe com dois consumidores).
9. **`prioritize` em `taskActionsOf`**, com a mesma regra de reatribuir (`tasks:assign` e tarefa não final). Fonte: ChangeTaskPriority e HumanTask.prioritize. Usei `shared/process/task-handling.ts` e `task-activity-text.ts`, que casam com `task-*.ts` da lista, embora a tela de decisão não mostre os campos novos: a regra da ação e o texto do histórico moram ali.
10. **Leitura dos campos.** `activityState` fora do contrato recusa a tarefa, como `state`; prioridade ausente ou fora da escala lê 5, como o `task` lê a tarefa antiga; `actualOwner` fora do formato lê `null`. Alternativa: recusar também pela prioridade (mais estrito; um campo só de exibição derrubaria a caixa). Fonte: toAssignee e toTask em task-contract-readers.ts.
11. **Contrato dos atributos em arquivo próprio** (`task-attributes-contract.ts`), como `task-file-contract.ts`; o leitor já tem 381 linhas.
12. **Prioridade no e2e fora do `TaskRecord`**, num `WeakMap` pelo mundo do teste. Fonte: run-service/migration-service.ts, linha 72. Motivo: `support/execution/` está fora da minha lista. Consequência na seção seguinte.
13. **Tela de decisão sem os campos novos.** A 9.8 muda essa janela, e a 9.1 só cita Minhas tarefas.

## Mudanças necessárias fora da minha lista

1. `apps/frontend/backoffice/README.md`, "Minhas tarefas" (linhas 183 a 192):
   - no parágrafo, incluir a prioridade ("5 (padrão)", "0 (a mais alta)") e o estado, trocar "com quem a tarefa está" por "o dono efetivo" e citar o filtro pela prioridade sobre as tarefas lidas;
   - na tabela, a linha: `| Alterar prioridade | tasks:assign | Tarefa que não terminou; a janela escolhe de 0, a mais alta, a 10, a mais baixa, e não mexe no responsável nem em quem a assumiu. |`
2. `apps/frontend/backoffice/AGENTS.md`: linha 24, "reatribuir, alterar a prioridade e decidir"; linha 51, "reatribuí-la e alterar a prioridade dela (`tasks:assign`)".
3. `apps/frontend/backoffice-e2e/AGENTS.md`, linha 28: acrescentar "alterar a prioridade" às ações simuladas e "cada mudança de prioridade" ao que o histórico guarda.
4. Opcional, `apps/frontend/backoffice-e2e/src/support/execution/records.ts` e `task-opening.ts`: `priority` no `TaskRecord`. Hoje a tarefa que o e2e reemite numa migração volta a 5, enquanto o serviço herda a prioridade; `migration-service.ts` (linha 397) copia o registro, então o campo ali resolveria. Nenhum teste atual depende disso.

## Não testado

- Tudo: compilação e testes Go, tipos, lint, formatação, unitários e e2e.
- A janela e a tabela de 13 colunas não foram vistas no navegador.

## Não conferido

- Formatação do Biome: segui os vizinhos e medi a largura das linhas, sem rodar a ferramenta.
- Cobertura do código novo. Sei de um ramo sem teste: o retorno antecipado de `usePrioritization` sem tarefa, igual ao de `useReassignment`.
- O texto do erro `invalid_input` nas ações de tarefa fala em decisão ("A etapa não aceitou a decisão"). A janela só envia de 0 a 10, então ele não deve aparecer ao alterar a prioridade.

## Comandos de validação (um por vez, pela trava)

```bash
cd .
pnpm format:check
~/.claude/bin/heavy-run 'cd apps/backend/backoffice-bff && go vet ./... && go test -p 2 ./...'
GRADLE_OPTS=-Dorg.gradle.daemon=false ~/.claude/bin/heavy-run 'pnpm nx typecheck backoffice'
GRADLE_OPTS=-Dorg.gradle.daemon=false ~/.claude/bin/heavy-run 'pnpm nx typecheck backoffice-e2e'
GRADLE_OPTS=-Dorg.gradle.daemon=false ~/.claude/bin/heavy-run 'pnpm nx test backoffice'
GRADLE_OPTS=-Dorg.gradle.daemon=false ~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e -- src/process-tasks.spec.ts src/process-task-assignment.spec.ts src/process-task-history.spec.ts src/process-compensation.spec.ts src/process-run-access.spec.ts'
```

O e2e local abre o painel do Floci e pede `pnpm nx dev backoffice` com esta versão; no CI ele roda sem Floci. Para rodar só os unitários tocados: `task-api`, `task-api-fake`, `task-attributes-contract`, `task-attributes-text`, `task-activity-text`, `task-handling`, `task-inbox`, `task-inbox-actions` e `task-inbox-priority`.
