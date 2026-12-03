# 04. Tarefas humanas

Estado: não iniciada | Depende de: 03 | Itens do levantamento: 10, 1 (permissões `tasks:*`)

## Objetivo

A caixa de tarefas passa a ser da pessoa logada: `GET /v1/me/tasks` lista as tarefas elegíveis no workspace ativo, a pessoa assume (`claims`) e decide uma vez, a tarefa é atribuída por pessoa, por papel do workspace (que faz o papel de grupo, P15) ou pelo responsável do cartão, e tem prazo e política de expiração definidos no editor. Permissões `tasks:read`, `tasks:assign` e `tasks:complete` conferidas no backend.

## Estado atual (com evidência: caminho de arquivo)

- Tela `/processos/tarefas` (`apps/frontend/backoffice/src/app/(painel)/processos/tarefas`: `task-inbox.tsx`, `task-filters.tsx`, `task-table.tsx`, `use-task-filter.ts` com filtro manual guardado no `localStorage`).
- Tarefas derivadas das execuções no navegador (`shared/process/board-tasks.ts`); depois da 03, lidas de `GET /v1/workspaces/{ws}/tasks`, sem relação com a pessoa.
- Responsável é nome livre do quadro (`quadro/model/people.ts`, retirado na 01 em favor do ID interno; `quadro/pending-steps-roles.ts` para papéis de etapa).
- Não existem `GET /me/tasks`, filtro pela pessoa logada, atribuição de tarefa, ligação com papéis do `access` nem grupos (item 10).
- O `access` tem papéis por workspace e busca de pessoas (`GET /people`, `apps/backend/access/README.md`); o painel já os usa pelo BFF (`/access/*`).

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contexto `task`.

- Modelo: `Assignment` (pessoa, papel do workspace, responsável do cartão), elegibilidade, `Claim`, `Deadline`, `ExpirationPolicy` (seguir um caminho, reatribuir, abrir intervenção a partir da 06), formulário com valores iniciais calculados (CEL, ADR 0019) no despacho. `HumanTask.decide(...)` confere responsável, prazo e estado aberto (proposta, seção 7).
- Portas: `Tasks` (com índices por pessoa e por papel), `People` e `Grants` (projeção da 01), `Clock`.
- Rotas:

| Rota                                                                 | Permissão                      | Retorno e erros                                               |
| -------------------------------------------------------------------- | ------------------------------ | ------------------------------------------------------------- |
| `GET /v1/me/tasks?workspaceId=&state=&cursor=`                       | `tasks:read`                   | tarefas elegíveis para quem chama                             |
| `POST /v1/tasks/{id}/claims`, `DELETE /v1/tasks/{id}/claims/current` | `tasks:read` e elegível        | `409 task_already_claimed`, `403 not_eligible`                |
| `POST /v1/tasks/{id}/assignments`                                    | `tasks:assign`                 | `422 assignee_not_member`                                     |
| `POST /v1/tasks/{id}/decisions` (já existe)                          | `tasks:complete` e responsável | `409 task_expired`, `409 task_superseded`, `403 not_assignee` |

- O compilador (02) passa a emitir `TimeoutSeconds` no estado de callback e o `Catch` de `States.Timeout` para o caminho de expiração; o catálogo de nós (`GET /v1/node-types`) ganha os campos de responsável, prazo e expiração (versão nova do esquema do tipo).

### BFF (rotas, allowlist, o que repassa)

- Allowlist de `/panel-api/v1/me/tasks` e das rotas de `claims` e `assignments`.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- `/processos/tarefas` vira "Minhas tarefas", do workspace ativo, com assumir, devolver, decidir e reatribuir (esta só com `tasks:assign`). Item de menu com `permission: 'tasks:read'`.
- Estados: carregando, vazio ("Nenhuma tarefa para você neste espaço"), erro com a mensagem do `code`, tarefa assumida por outra pessoa, tarefa vencida.
- Editor: painel de propriedades da tarefa humana e da aprovação com responsável (pessoa pela busca do `access`, papel do workspace ou responsável do cartão), prazo e política de expiração.
- Cartão: a tarefa mostra responsável, quem assumiu e prazo.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- Tabela do `workflow`: índice novo para tarefas por pessoa e por papel (alteração do GSI em `infra-local-data`, L2). Sem SSM novo.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai: `shared/process/board-tasks.ts` (se ainda houver resto depois da 03), `processos/tarefas/use-task-filter.ts` e o filtro manual em `localStorage`, `quadro/pending-steps-roles.ts` (papéis de etapa viram papéis do workspace).

## Fora de escopo

- Notificação em tempo real de tarefa nova (08).
- Intervenção aberta por expiração (06): até lá, as políticas disponíveis são seguir caminho e reatribuir.
- Grupos no provedor de identidade (P15 recomenda não criar).

## Passos

- [ ] 04.1 Resolver com o mantenedor a P15 e a política de expiração padrão. Pronto quando registradas.
- [ ] 04.2 Inventário do que sai e dos testes que cobrem a tela de tarefas hoje (`task-inbox.spec.tsx`, `pending-steps-*.spec.*`). Pronto quando a seção "Retirada" virou tabela.
- [ ] 04.3 Núcleo: atribuição, elegibilidade, assumir, prazo, expiração e as conferências de `decide`. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 04.4 Catálogo de nós e compilador: campos de responsável, prazo e expiração; `TimeoutSeconds` e `Catch` na ASL; versão nova do esquema do tipo. Pronto quando os testes de arquivo esperado da ASL cobrem prazo e expiração e a validação recusa prazo sem caminho de expiração.
- [ ] 04.5 Despacho: no `task.dispatched`, calcular valores iniciais do formulário (CEL) e o conjunto elegível. Pronto quando o teste cobre os três tipos de atribuição.
- [ ] 04.6 Índice por pessoa e por papel na tabela (L2). Pronto quando `plan` e `apply` de `infra-local-data` passam.
- [ ] 04.7 `GET /v1/me/tasks` com elegibilidade por pessoa e pelos papéis atuais da projeção (uma mudança de papel vale na leitura seguinte). Pronto quando os testes cobrem papel ganho e perdido.
- [ ] 04.8 Assumir e devolver, com condição. Pronto quando o teste de duas pessoas assumindo ao mesmo tempo dá uma vitória.
- [ ] 04.9 Reatribuir com `tasks:assign` e recusa de quem não é membro. Pronto quando os testes passam.
- [ ] 04.10 Expiração: o `States.Timeout` fecha a tarefa como vencida e segue a política; decisão tardia recebe `task_expired`. Pronto quando o teste de integração com o Floci vence uma tarefa de prazo curto.
- [ ] 04.11 Contrato, implantação e smoke (pessoa A assume e decide; pessoa B não vê tarefa de papel que não tem). Pronto quando `pnpm nx smoke workflow` passa.
- [ ] 04.12 BFF: allowlist. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 04.13 Painel: "Minhas tarefas" com os estados e ações. Pronto quando os testes da tela cobrem cada estado.
- [ ] 04.14 Painel: propriedades de responsável, prazo e expiração no editor; tarefa no cartão. Pronto quando os testes de unidade passam.
- [ ] 04.15 Painel: `permission` no item "Tarefas" e ações conforme `tasks:*`. Pronto quando os testes cobrem quem tem e quem não tem.
- [ ] 04.16 Retirada (D2) e e2e (P05): fluxo de duas pessoas, uma com o papel e outra sem. Pronto quando `rg` não acha o filtro manual e `pnpm nx e2e backoffice-e2e` passa.
- [ ] 04.17 Conferência pela tela, no navegador, com o Floci e duas pessoas de teste (criadas pela administração do Cognito, ADR 0021): atribuir por papel, assumir, decidir, vencer o prazo. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
pnpm nx run infra-local:local:provision
pnpm nx deploy workflow
pnpm nx smoke workflow
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- A tarefa aparece no cartão e na caixa de trabalho da pessoa ou do papel responsável, com dados de entrada, prazo e ações permitidas (proposta, seção 1, "Para quem revisa").
- Duas pessoas decidem ao mesmo tempo: uma decisão vale; a decisão tardia aparece como vencida ou superada (proposta, seção 7).
- Acesso por papel validado: quem não tem o papel não vê a tarefa (parte da entrega 4 da seção 9).

## Riscos e como voltar atrás

- **Elegibilidade por papel com projeção eventual** (só se P03 = B): a revogação de papel vale com atraso de segundos; a decisão confere de novo na escrita.
- **Índice por papel** pode concentrar escrita em papéis grandes: medir na 08.
- Voltar atrás: `git revert`; o índice novo pode ficar sem uso.

## Decisões pendentes (com recomendação)

- **P15** grupo: (recomendado) o papel do workspace (do `access`) é o grupo; nenhuma entidade nova. Alternativa: grupos do provedor (Cognito), que hoje só guarda `platform-admins` (ADR 0021, decisão 1) e exigiria a porta de administração da 09.
- Política de expiração padrão: (recomendado) seguir o caminho de vencimento desenhado, obrigatório quando há prazo.
- **P53** formulário da tarefa: (recomendado, pela pesquisa de 01/12/2026, `pesquisa-open-source.md`) o formulário de decisão é um JSON Schema 2020-12 (contrato único, validado no backend pelo validador da P10), renderizado no painel por RJSF 6.11.1 (Apache-2.0, `@rjsf/validator-ajv8` sobre o `ajv` 8.20.0 do catálogo), com valores iniciais e condições em CEL como palavras-chave `x-`, avaliadas no backend pela biblioteca da P08 e no painel pelo `@bufbuild/cel`; alternativa JSON Forms 3.8.0 (MIT). Antes de adotar: paridade entre `ajv` e `networknt` com a suíte oficial do JSON Schema, mensagens em PT-BR, acessibilidade e widgets com CoreUI. A mesma escolha serve aos campos por tipo de cartão (P13, 01) e ao formulário gerado do esquema de entrada da atividade (07). Versões levantadas por pesquisa, não reconferidas.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: P53 (formulário por JSON Schema, RJSF ou JSON Forms) anotada como candidata da pesquisa; nenhum passo mudou.
