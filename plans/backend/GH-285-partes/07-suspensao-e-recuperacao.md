# Agentes operadores, parte 7 (#292): suspensão do agente e recuperação da tarefa

Issue: [#292](https://github.com/mateusmacedo/process-platform/issues/292) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 8 | Prioridade: P1 | Depende de: parte 6 | Libera: parte 8 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- O `task` já trata o que muda a tarefa por fora: pausa e retomada da execução (`block` e `release`), recusa do motor (`rejectDecision`), etapa fechada sem decisão (`withdraw`), fim da execução (`close`) e migração (`supersededByMigration` e `inherit`), em `HumanTask.java`.
- O `task` guarda um registro do estado da execução e o confere na mesma transação da gravação (`DynamoTasks.unchanged`). É o modelo do bloqueio por espaço e agente.
- As mensagens que chegam ao `task-consumer` são o despacho, a pausa, a retomada, a recusa da decisão, o fim da execução, o pedido de conclusão, a retirada e a migração (`InboxMessages.java`).
- O `access` publica eventos pelo consumidor dele (outbox e varredura), e hoje só o `workspace.deleted.v1` sai para outro serviço (ADR 0046).
- A consulta ao `access` é feita a cada comando, sem cópia local (ADR 0033): entre a consulta e a gravação cabe uma suspensão.

## Passos

- [ ] 7.1 `access`: suspender e reativar, com o fato na outbox e o esquema em `packages/contracts`. Pronto quando quem não pode suspender é recusado, com teste.
- [ ] 7.2 `task`: o bloqueio por espaço e agente, com a geração de revogação, gravado ao receber a suspensão, e a confirmação de volta. Pronto quando nenhuma concessão anterior conclui depois da confirmação, inclusive numa retentativa.
- [ ] 7.3 `task`: invalidar as posses abertas do agente e devolver cada tarefa à equipe de retorno, com o motivo. Pronto quando o prazo, o histórico e as contribuições seguem iguais, com teste.
- [ ] 7.4 As ocorrências da issue, uma por uma: justificativa insuficiente, fornecedor fora do ar, cota, concessão vencida, tarefa vencida, pausa, migração, fim da execução e recusa do motor. Pronto quando cada uma tem teste.
- [ ] 7.5 Painel: suspender e reativar na tela do espaço, com "suspensão em andamento" até a confirmação. Pronto quando os testes de unidade e o e2e passam.
- [ ] 7.6 Os três pedidos da parte 6 repetidos no Floci com mensagem duplicada, recusa do motor, pausa, suspensão, migração e vencimento. Pronto quando o roteiro passa.
- [ ] 7.7 Observabilidade: linha e medida de suspensão, de confirmação e de devolução, e o alerta de suspensão sem confirmação. Pronto quando cada sinal tem teste.
- [ ] 7.8 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #292 fecha com a prova de cada critério.

## Riscos e o que conferir

- **Suspensão que não confirma**: se a mensagem não chega ao `task`, a tela fica em "suspensão em andamento". O alerta cobre esse caso, e o `access` já nega novas leituras.
- **Migração**: a tarefa sucessora nasce sem concessão. A política da versão nova é a que vale para um novo encaminhamento.
- **Retentativa do executor**: só falha transitória repete, dentro do orçamento e da validade da concessão.
