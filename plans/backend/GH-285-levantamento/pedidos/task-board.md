# Agente `task` e `board` (#323, #324 e #327, casos a, b e d)

Leia `construcao-comum.md` e `contrato-revisao.md` desta pasta, e as seções 5.4, 6 e 7 de `../retornos/posse.md`.

**Seus arquivos**: `apps/backend/task/**` e `apps/backend/board/**` (menos os `scripts/`), `packages/task-persistence/**`, `packages/board-persistence/**`, a permissão de tabela dos dois no `serverless.yml` deles, os esquemas de `packages/contracts/schemas` só se um evento mudar, e os ADRs que descrevem os limites que deixam de existir.

1. **#323**: as três rotas do `task` (prioridade, devolver e reatribuir) e o comentário do `board`. A retentativa do `TaskWrites` relê a tarefa: com `If-Match`, a revisão conferida é sempre a que a pessoa leu, e nunca a relida.
2. **#324**: o `ListChanges` do `task` devolve só as tarefas que a pessoa pode ler, pela regra única `HumanTask.isVisibleTo` que a lista e a leitura já usam. O cursor avança pelo registro inteiro, mesmo com a página filtrada vazia, para o tempo real não ter lacuna. Tarefa que não existe mais não vaza nada. No `board` e no `run` não há visibilidade por registro: confirme e escreva a prova no retorno, sem mudar código. Medida e linha das mudanças ocultadas, sem id de pessoa.
3. **#327 (a)**: ciclo na hierarquia por duas escritas simultâneas, em `SetCardParent` e `AddCardBlocker`. **(b)**: vínculo ativado durante a remoção da coluna, em `DynamoBindings.written`. **(d)**: `run.closed.v1` antes de `task.decided.v1` deixa o cartão filho sem conclusão. As causas vieram de relatórios antigos: confirme cada uma no código antes de corrigir. Feche com condição na gravação, e não com checagem anterior. Respeite o teto de 100 itens da transação.
4. Um teste concorrente por item. A recusa por disputa aparece na medida que já existe.

O caso (e) da #327 (repetição depois de 1.000 mensagens, no `run`) tem desenho próprio e não é seu.
