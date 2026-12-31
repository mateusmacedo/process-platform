# Agentes operadores, parte 3 (#288): posse da tarefa por pessoa ou agente

Issue: [#288](https://github.com/mateusmacedo/process-platform/issues/288) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 8 | Prioridade: P1 | Depende de: parte 1 | Libera: partes 4 e 5 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

Os caminhos do núcleo partem de `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/`.

- A posse é `TaskClaim(PersonId person, Instant at)`, e o autor é `Actor(Optional<PersonId> person)`: uma pessoa ou `system`.
- Decidir assume a tarefa em nome de quem decide, e o sistema não assume nada (`HumanTask.claimOf`).
- A herança da migração copia os candidatos, a posse, o prazo e a prioridade da tarefa anterior (`HumanTask.inherit`).
- A gravação guarda `CLAIMED_BY` e `CLAIMED_AT` e lê a posse como pessoa (`packages/task-persistence/src/main/java/dev/processplatform/task/persistence/TaskItem.java`).
- A API devolve `Claim(personId, claimedAt)` (`TaskResponse.java`, no adaptador REST do `task`).
- No painel, a tarefa está livre quando `claim` é nulo, e é da pessoa quando `claim.personId` é o dela (`apps/frontend/backoffice/src/shared/process/task-handling.ts`). Usam essa regra a caixa de tarefas, as etapas pendentes e os fatos da tarefa no cartão.
- O histórico mostra o autor como pessoa ou sistema (`task-history.tsx` e `task-activity-text.ts`, em `src/shared/process`).

## Passos

- [ ] 3.1 Núcleo: titular por tipo, geração da posse, concessão com validade e autor de três tipos. Pronto quando os testes atuais de assumir, devolver, reatribuir e decidir passam sem mudança.
- [ ] 3.2 Persistência: campos novos, com a posse antiga lida como de pessoa. Pronto quando um item gravado antes é lido igual, com teste.
- [ ] 3.3 Migração e herança: a concessão do agente não passa para a nova ativação nem para a sucessora. Pronto quando o teste da migração prova.
- [ ] 3.4 API: o titular por tipo e as ações permitidas a quem pede, mantendo o campo de hoje para quem ainda lê. Pronto quando o cliente antigo vê a tarefa de agente como ocupada, com teste de contrato.
- [ ] 3.5 Painel: "Em análise por <agente> · IA" na caixa, no cartão e nas etapas pendentes, e o agente no histórico. Pronto quando os estados têm teste de unidade e o e2e passa.
- [ ] 3.6 Observabilidade: tipo do titular nos fatos e a medida por tipo no painel de tarefas. Pronto quando cada sinal tem teste.
- [ ] 3.7 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #288 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Cliente que ainda lê o campo antigo**: se a posse do agente ficar fora do campo de hoje, o cliente antigo a vê como livre. A resposta precisa mostrar a tarefa como ocupada para ele.
- **Três registros `Actor` iguais**: `task`, `run` e `board` têm o mesmo registro. Aqui muda só o do `task`; os outros dois são da parte 5.
- **Índice da caixa**: a posse não entra nas chaves do índice dos candidatos. Conferir que a tarefa de agente continua na caixa da equipe de retorno.
