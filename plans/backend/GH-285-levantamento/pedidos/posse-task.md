# Pacote 2, `task`: titular por tipo, geração, concessão e política guardada (#288 e passo 2.5 da #287)

Leia `construcao-comum.md` (as restrições valem iguais), `contrato-politica-e-posse.md`, o ADR 0067, a issue #288, as seções 4 e 11 de `retornos/posse.md` e `retornos/construcao-task-board.md`, porque o seu trabalho vem por cima dele.

**Seus arquivos**: `apps/backend/task/**` (menos `scripts/`), `packages/task-persistence/**`, o painel de tarefas da observabilidade local e a permissão do `task` no Terraform local, se faltar.

1. **Núcleo**: `TaskHolder` selado, `AgentId`, geração em `TaskClaim`, `ExecutionGrant` com as invariantes, `Actor` de três tipos e a política da tarefa. Uma só função decide a troca de titular e aumenta a geração, para nenhum caminho esquecer. Os testes atuais de assumir, devolver, reatribuir e decidir passam sem mudança.
2. **Caminhos que tiram a posse do agente**: reatribuir, cartão filho, pausa, cancelamento e migração. Cada um com teste, inclusive o de que a concessão não chega à sucessora.
3. **Persistência**: como no contrato. Teste do item antigo, do item lido por um binário anterior (o mapa sem os atributos novos continua ocupado) e do recibo que não mistura agente com pessoa.
4. **Consumo do despacho**: ler `agentPolicy` e guardar na abertura. Sem o campo, a tarefa nasce sem agente, inclusive a aberta a qualquer membro. Política malformada não derruba a abertura: a tarefa abre só para pessoas, com linha e medida que digam o motivo.
5. **API**: `holder`, `claimGeneration`, `allowedActions`, `agentPolicy` e `actorType`; `409 task_held_by_agent`; teste de contrato do cliente antigo. As ações permitidas usam as mesmas regras dos comandos, e um teste percorre a tabela comparando as duas.
6. **Observabilidade** e **documentação** (`README.md`, `AGENTS.md`, ADR 0058 no que cita a posse).

Retorno em `retornos/posse-task.md`.
