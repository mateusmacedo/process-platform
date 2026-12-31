# B1a (#281, backend): assinaturas de "Explicar caminho"

**Nada foi compilado nem testado** (Gradle é de quem orquestra). Conferido só por leitura. Sem commit.

## Arquivos

Raiz do núcleo: `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core`.

- Alterado: `domain/model/AssistancePermission.java` (`READ_BOARDS`, `READ_EXECUTIONS`, `READ_TASKS`).
- Novos em `domain/model`: `PathExplanation` (resultado e `of`), `PathExplanationCard`, `PathExplanationRun`, `PathExplanationFact`, `PathExplanationTask`, `PathExplanationPage`, `PathExplanationSources`.
- Novos em `domain/port/out`: `ExplainedCards`, `ExplainedRuns`, `ExplainedTasks`, `ExplainedVersions`.
- Novo: `application/service/ExplainPath.java`.
- Novo: `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResponse.java` (sem recurso).

Com `UnsupportedOperationException("GH-281")`: `PathExplanation.of`, `ExplainPath.execute` e `PathExplanationResponse.of`.

## A rodar

`spotlessApply` e `testClasses` de `assistance-core` e `assistance`. Os `.java` foram formatados à mão. O `openapi` não muda enquanto não houver recurso.

## Semântica das portas (todas com o token da pessoa)

Falhas: `AssistanceError.notFound()`, `AssistanceError.forbidden()`; qualquer outra falha é "fonte sem responder".

| Método                                           | Devolve                                                          | Observação                                                |
| ------------------------------------------------ | ---------------------------------------------------------------- | --------------------------------------------------------- |
| `ExplainedCards.read(ws, cardId)`                | o cartão (quadro, coluna, tipo)                                  | obrigatória: `not_found` vira 404; outra falha, 503       |
| `ExplainedRuns.latestOf(ws, cardId)`             | id da execução mais recente; vazio se não há                     | só usada sem `runId`                                      |
| `ExplainedRuns.view(ws, runId)`                  | a execução como está agora                                       | `cardId` diferente do pedido vira 404                     |
| `ExplainedRuns.timeline(ws, runId, cursor)`      | página do fato mais novo ao mais antigo; `next` vazio é a última | o caso de uso pagina                                      |
| `ExplainedVersions.read(ws, processId, version)` | `Graph` da versão publicada                                      | condições e nomes das saídas saem dele                    |
| `ExplainedTasks.read(ws, taskId)`                | uma tarefa                                                       | tarefa não visível é `not_found`                          |
| `ExplainedTasks.openOf(ws, boardId, cursor)`     | página das abertas do quadro                                     | o filtro por `cardId` é do caso de uso; só sem a execução |

## Semântica do caso de uso e do núcleo

`ExplainPath.execute(Command(workspace, cardId, Optional runId))`, conforme o desenho (2.1 a 2.4):

1. `grants.in(workspace)` e chave ligada (`requireEnabled`, `assistance_disabled`); sem `boards:read`, `forbidden`.
2. Cartão, depois execução (com `executions:read`), linha do tempo até `TIMELINE_PAGES` (10) e o prazo `timeline` (4 s), versão (`processes:read`) e tarefas (`tasks:read`): até `WAITING_TASKS` (10) ativações em espera; sem a execução, `TASK_PAGES` (5) das abertas do quadro, filtradas pelo cartão. Prazo total 8 s. Os 3 s por chamada são do adaptador.
3. Sem a permissão, ou com `forbidden` do dono: entra em `unreadable` (`execution`/`definition`/`tasks` com a permissão) e a porta não é chamada. Falha de fonte opcional: `unavailable`, que vira `source_unavailable`.

`PathExplanation.of(sources, expressions, generatedAt)`: puro; usa a `ExpressionEngine` só para saber que dados a condição lê (D5). Resultado:

- `statements` (`card`, `start`, `decision`, `step_completed`, `waiting`, `closing`): valor registrado em `data` (`lastRecord` na repetição), condição em `rule.exits`, saída em `takenExits`, `references` (card, run, version, event, activation, task). O construtor recusa afirmação sem referência.
- `limitations` (lista fechada de 2.3): `code`, `text` em PT-BR, `step` e a referência citada (incidente, execução).
- `linkedRuns` (`parent`, `migratedFrom`, `child`), `unreadable`, `actions` (`openTask`, `proposeAdjustment`, `explainRun`).

## Decisões

| #   | Questão                            | Opções                                                                               | Escolhida e porquê                                                                                                                                      |
| --- | ---------------------------------- | ------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Texto da limitação                 | a) só `code`, frase no painel (desenho D2); b) `code` e `text` fixo do servidor      | **b**: o pedido diz "com o texto da limitação". O `code` segue para o painel escrever a própria frase. **Diverge de D2**, para quem orquestra confirmar |
| 2   | Execuções ligadas                  | a) só na limitação e na ação; b) também `linkedRuns`                                 | **b**: o pedido pede a separação. Campo que o JSON do desenho 2.2 não tem                                                                               |
| 3   | Onde fica a paginação              | a) no caso de uso (porta devolve página); b) no adaptador                            | **a**: o corte e o prazo ficam testáveis no núcleo                                                                                                      |
| 4   | Prazos                             | a) constantes; b) `ExplainPath.Deadlines` injetado, com `DEFAULT`                    | **b**: o teste da linha do tempo truncada não espera 4 s                                                                                                |
| 5   | Dados de outros serviços           | a) tipos próprios do recorte lido; b) depender dos `-core` deles                     | **a**: serviço não importa outro (`apps/backend/AGENTS.md`). Da versão, o `Graph` da lib `process-graph`, como o rascunho                               |
| 6   | Nomes das portas                   | a) `Explained*`, plural como `ProcessDrafts`; b) `PathExplanation*Port`              | **a**                                                                                                                                                   |
| 7   | Expressões                         | a) porta `ExpressionEngine` no construtor; b) referências já resolvidas em `Sources` | **a**: desenho D5. O `config` liga o `process-cel`, já dependência da aplicação                                                                         |
| 8   | Nome do tipo e da coluna do cartão | a) ids (`columnId`, `typeId`); b) ler o quadro para os nomes                         | **a**: o painel já tem o quadro; o desenho não prevê essa leitura                                                                                       |

## Para o teste e para o B1

- `FakeGrants` (testFixtures) já aceita as permissões novas. Fakes das quatro portas são do qa.
- O cenário de R$ 1.000,00 pede `ExpressionEngine` real no teste; conferir se o `assistance-core` pode usar o `process-cel` em `testImplementation` (o `build.gradle` hoje não o tem; é manifesto, fora do meu pedido). A alternativa é um fake da porta.
- `closing` leva só a causa na afirmação (`closingCause`); motivo e desfecho não foram pedidos pelo desenho.
- A frase `unsupported` da linha `path_explained` (6.4) não define quais códigos "impedem afirmar": não modelei.
- Não conferido: o formato do corpo dos fatos na resposta do `run` (o adaptador o lê para `PathExplanationFact`) e o nome do cursor das páginas.
