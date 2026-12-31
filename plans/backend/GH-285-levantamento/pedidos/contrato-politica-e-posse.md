# Contrato do pacote 2: política na etapa (#287) e posse da tarefa (#288)

Vale para `process-graph`, `process-document`, `process`, `run`, `task` e o painel. Parte do pacote 1 (revisão obrigatória, cadastro do agente e catálogo de perfis). As decisões estão no [ADR 0067](../../../../docs/adr/0067-agentes-operadores.md) e no relatório.

Ordem de entrega: `task`, `run` e `run-worker`, `process`, painel. Quem lê aprende antes de alguém produzir.

## A política no desenho

Campo novo `agentPolicy` nos dados da **tarefa humana**. Aprovação não tem o campo. Sem o campo, a etapa é só de pessoas.

```json
{
  "agents": [
    { "agentId": "a1", "profile": { "name": "purpose-triage", "version": 1 } }
  ],
  "mode": "supervised",
  "reads": [{ "data": "justification", "step": "request", "field": "reason" }],
  "writes": [
    { "data": "purpose", "field": "finalidade" },
    { "data": "evidence", "field": "evidencia" }
  ],
  "actions": ["contribute", "request_review"],
  "returnTeam": { "kind": "group", "id": "g1" }
}
```

- `mode`: `supervised` ou `delimited`.
- `reads.step` é o identificador do bloco de onde o dado vem, e `field`, a chave do campo nele. `writes.field` é um campo da própria etapa.
- A leitura do documento guarda a forma como veio, como a dos candidatos: quem aponta o que não serve é a validação.

### O que a validação do desenho recusa

1. Política sem agente, sem leitura, sem escrita, sem ação ou sem equipe de retorno; item repetido em qualquer lista.
2. Etapa com escolha de saída (a decisão escolhe o caminho) ou de tipo diferente de tarefa humana.
3. Modo ou ação desconhecidos; `complete` no modo `supervised`; modo `delimited` sem `complete`.
4. Leitura de bloco que não existe, que nem sempre roda antes da etapa, ou de campo que ele não tem.
5. Escrita em campo que a etapa não tem.
6. Campo lido ou escrito fora de texto, número, data, escolha e marcação; campo dentro de grupo repetido; campo escrito com conferência por API.
7. Modo `delimited` com campo obrigatório da etapa fora das escritas.
8. Dado que o perfil não declara, dado declarado com tipo que não serve ao campo, e escrita com `quotedFrom` sem a fonte nas leituras.
9. Equipe de retorno que não é um dos candidatos da etapa, com o mesmo tipo e o mesmo identificador fixo. Candidato por expressão, ou o responsável do cartão, não serve de equipe de retorno.

As de 1 a 7 e a 9 são do desenho; a 8 usa a lib `agent-profiles`.

### O que só a publicação recusa

10. Chave `agent-operators` desligada no espaço.
11. Agente que não existe no espaço, suspenso, ou com perfil ou versão diferentes dos escritos na política.
12. Leitura, escrita ou ação fora do recorte do cadastro do agente.

O `access` fora do ar recusa a publicação com `503 access_unavailable`, sem gravar nada. O que a publicação conferiu fica fixado na versão: mudança posterior do cadastro só restringe, nunca amplia.

A validação e a simulação do rascunho aceitam a política e apontam de 1 a 9; de 10 a 12, a validação só avisa quando consegue ler o `access`. A comparação de revisões mostra a política pelo caminho dos outros campos.

### Semântica

Sétima semântica (`Semantics.CURRENT` = 7), com o predicado `stepAcceptsAgent()`. Versão publicada antes não leva política, mesmo que o campo exista.

## A política no despacho

`task.dispatched.v1` ganha no corpo o campo opcional `agentPolicy`, com o mesmo formato, já fixado na versão. Tarefa sem política (compensação, atividade avulsa, versão antiga) sai sem o campo. A retomada e a migração relêem a política da versão em que a tarefa está. O `run` não a interpreta.

O `task` guarda a política com a tarefa, na abertura, e nunca a muda.

## A posse no `task`

- **Titular**: `TaskHolder`, tipo selado: pessoa (`PersonId`) ou agente (`AgentId`). `TaskClaim` passa a ter titular, horário e geração.
- **Geração**: número da tarefa que começa em 0 e sobe 1 a cada troca de titular: assumir, soltar, reatribuir quem tem posse, encaminhar, retomar e encerrar a posse do agente. Assumir de novo o que já é seu não muda nada.
- **Concessão** (`ExecutionGrant`): identificador, agente, perfil e versão, geração, ativação, emissão, validade e o supervisor no momento da emissão. No máximo uma ativa por tarefa. Nesta parte nascem o tipo, a gravação, a leitura e as invariantes; quem a emite é a parte 4.
- **Autor**: `Actor` com três tipos: pessoa, agente e sistema. O valor do agente é `agent:<id>`.

### Regras com o agente como titular

| Ação                                         | Resultado                                                                                 |
| -------------------------------------------- | ----------------------------------------------------------------------------------------- |
| Pessoa assume, solta, muda valores ou decide | `409 task_held_by_agent`                                                                  |
| Quem tem `tasks:assign` reatribui            | passa, a posse do agente acaba na mesma gravação e a concessão fica inválida (entrada 34) |
| O cartão filho é concluído                   | conclui em nome de quem o moveu e invalida a concessão (entrada 35)                       |
| A execução pausa, é cancelada ou migra       | a posse do agente acaba, e a tarefa volta livre (entrada 30)                              |
| A posse é de pessoa                          | tudo como hoje                                                                            |

### Persistência

- `claimedBy` recebe `agent:<id>` quando o titular é agente, além dos atributos novos (`holderType`, `claimGeneration`, `grant`). Um binário anterior continua a ver a tarefa ocupada, e regravar não a deixa livre.
- Item sem os atributos novos é lido como de pessoa, na geração 0.
- `AgentId` não aceita dois-pontos, e `PersonId` que começa com `agent:` é recusado na borda.

### API

`Task` ganha:

- `holder`: `{ "type": "person" | "agent", "id": "...", "since": "..." }`, ou ausente quando livre;
- `claimGeneration`: número;
- `allowedActions`: lista do que quem pede pode fazer agora (`claim`, `release`, `decide`, `assign`, `change_priority`). A parte 4 acrescenta `forward` e `take_back`. O servidor continua a conferir cada comando;
- `agentPolicy`, quando houver, com os agentes, o modo e a equipe de retorno.

`claim` continua como hoje e fica preenchido na tarefa de agente, com `personId` igual a `agent:<id>`: o cliente antigo a vê como ocupada. Na atividade, `actor` segue texto, e entra `actorType` (`person`, `agent` ou `system`).

O nome do agente não vem do `task`: a tela o lê em `GET /workspaces/{workspaceId}/agents`, do `access`.

## Painel

- "Em análise por <nome do agente> · IA" na caixa de tarefas, nas etapas pendentes e nos fatos da tarefa no cartão. Sem achar o nome: "Em análise por agente de IA".
- As ações vêm de `allowedActions`, e não mais do que a tela deduz do `claim`.
- No histórico, o agente aparece pelo nome, com "· IA".
- Seção "Agente" nas propriedades da tarefa humana, com a chave do espaço ligada. Com a chave desligada e política no desenho, a seção aparece, avisa que está desligada e deixa tirar a política.

## Observabilidade

- A linha da publicação diz se a versão tem política e quantos agentes; a recusa conta em medida, pelo código da regra.
- Os fatos de posse levam o tipo do titular; a medida das tarefas ganha a dimensão `holderType`, no painel de tarefas.
- A recusa `task_held_by_agent` sai pelas recusas do serviço, sem código próprio.
