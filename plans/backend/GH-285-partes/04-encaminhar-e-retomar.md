# Agentes operadores, parte 4 (#289): encaminhar ao agente, assumir e pedir ajuda

Issue: [#289](https://github.com/mateusmacedo/process-platform/issues/289) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 13 | Prioridade: P1 | Depende de: partes 2 e 3 | Libera: parte 6 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- As rotas do `task` são assumir (`POST .../claims`), devolver (`DELETE .../claims/current`), reatribuir (`POST .../assignments`) e decidir (`POST .../decisions`), em `apps/backend/task/openapi/openapi.json`. Tirar a tarefa de alguém são dois comandos: reatribuir, que a solta, e assumir.
- A gravação recusada por disputa é repetida até três vezes, relendo a tarefa (`TaskWrites.retrying`, em `apps/backend/task/core`).
- A gravação da tarefa é uma transação só: o item sobre a revisão lida, o recibo da chave de idempotência, o evento da outbox e o registro do histórico (`DynamoTasks.save` e `CommandRecords`, em `packages/task-persistence`).
- As permissões de tarefa são `tasks:read`, `tasks:complete` e `tasks:assign` (`TaskPermission.java`). Quem responde pela tarefa é calculado pelo `task` (`eligible`).
- O `task` consulta o `access` pela porta `Grants`, a cada comando (ADR 0033).

## Passos

- [ ] 4.1 Levantar onde o painel guarda o que a pessoa digitou e ainda não enviou, para o rascunho ficar com o autor. Pronto quando o levantamento está em `GH-285-levantamento/`.
- [ ] 4.2 Núcleo: o comando de encaminhar, que confere a política, a origem e o destino e devolve, numa mudança só, o titular novo, a geração, a concessão e o fato do pedido de trabalho. Pronto quando os testes cobrem quem pode encaminhar e para quem.
- [ ] 4.3 Núcleo: "Assumir agora" e o pedido de ajuda do agente, com a concessão invalidada na mesma mudança e a contribuição guardada em nome do agente. Pronto quando a disputa entre conclusão e retomada tem teste nas duas ordens.
- [ ] 4.4 Retentativa: cada nova tentativa confere de novo a concessão original, os dados e a autoridade. Pronto quando o teste prova que a releitura não promove o resultado para a posse mais recente.
- [ ] 4.5 Persistência, rotas e OpenAPI, com o pedido de trabalho na outbox e o esquema em `packages/contracts`. Pronto quando os testes da aplicação e o `validate` do `contracts` passam.
- [ ] 4.6 Teste de disputa de verdade, contra o DynamoDB do Floci: conclusão e retomada ao mesmo tempo dão uma conclusão só. Pronto quando o teste de integração passa.
- [ ] 4.7 BFF e painel: "Encaminhar ao agente", com o que será compartilhado e quem pode reassumir, "Assumir agora" e os estados. Pronto quando os testes de unidade e o e2e passam.
- [ ] 4.8 Observabilidade, PR em rascunho, esteira verde e merge. Pronto quando a #289 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Uma gravação só**: a troca de titular não pode passar por "livre". O teste de disputa é o que prova.
- **Supervisora**: ela reassume sem responder pela tarefa. A regra de quem pode reassumir lê a supervisora do cadastro, com consulta ao `access`.
- **Rascunho**: se o painel só guarda o rascunho no navegador, nada chega ao servidor, e o risco é só o da tela mostrar o texto de outra pessoa.
