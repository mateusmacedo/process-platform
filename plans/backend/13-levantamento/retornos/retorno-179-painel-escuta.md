# GH-179: retorno da camada painel e e2e, segunda passada (catálogo, divisões e escuta de sinais)

**Situação: PARCIAL. Tarefas 1, 2, 3 e o ajuste conferidos na leitura; os specs do Vitest estão rodando.**

Siglas: `P/` = `apps/frontend/backoffice/src/app/(painel)/processos/`; `S/` = `apps/frontend/backoffice/src/`; `E/` = `apps/frontend/backoffice-e2e/`. Raiz: a worktree `.claude/worktrees/GH-179` do checkout principal.

## Já estava feito e foi conferido

- Tarefa 1: os tipos de evento de cada bloco vêm do catálogo (`P/block-catalog.ts`, `eventRoleOf` e `eventOf`); o mapa `EVENT_CAPABILITY_BY_KIND` não existe mais; o golden do `process` e a cópia do e2e são iguais (`cmp`).
- Tarefa 2: `block-notation.ts` dividido em `event-notation.ts` e `node-notation.ts`; `simulation-step.tsx` dividido em `simulation-step-answers.tsx` e `simulation-person-answers.tsx`; nenhum caso de teste sumiu nem se repetiu (22 antes, 10 + 9 + 3 depois); sem barrel.
- Tarefa 3: contrato, leitor, seção "Sinal", marcas da execução, falso do `run`, amostra, spec e `AGENTS.md` do e2e coerentes com `contrato-escuta.md`.

## Completado nesta passada

- `P/intervencoes/incident-resolution-activity.spec.tsx:187`: ordem `confirm, retry, fail`. O falso do e2e já tinha a ordem do serviço (`E/src/support/execution/incident-resolution-rules.ts:23` e `:50`).
- `P/properties/block-events.spec.tsx`: presença com `getByRole` (Sonar `typescript:S9027`).
- `P/simulation-step-answers.spec.tsx` e `P/simulation-person-answers.spec.tsx`: `renderStep` com objeto de parâmetros nomeado (rule `typescript`).
- `apps/frontend/backoffice/README.md`: a seção "Sinal" do painel da etapa.

## Specs

Concluídos depois deste retorno, antes de a sessão cair às 17:44: [painel-escuta-res1.txt](./painel-escuta-res1.txt) (24 specs com cobertura, todos OK, 17:09) e [painel-escuta-res2.txt](./painel-escuta-res2.txt) (114 specs que importam módulos alterados, todos OK, 17:42). O retorno final não chegou a ser gravado; a conferência que faltava está na entrada "Retomada (24/12 19:56)" do relatório de decisões.
