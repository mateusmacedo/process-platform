# B2a (#281, backend): assinaturas de "Ajudar a preencher"

**Não compilado nem testado** (Gradle é de quem orquestra). Edição feita depois da linha `java ` no `t3.log` da GH-326.

## Atenção antes de rodar

1. **O teste do core não compila até o Q2 mexer nele**: `core/src/test/.../domain/model/SharedDesignTest.java:130` tem um `switch (intent)` exaustivo, e falta o braço `FILL_FIELD`.
2. **Um arquivo fora da lista**: `consumer/.../adapters/in/tool/ObservedSuggestionTools.java`, uma linha (`case EDIT_DEADLINE, FILL_FIELD -> List.of();`). Sem ela o consumidor não compila. `List.of()` é o comportamento do desenho (3.6: sem ferramenta de leitura).
3. **Testes existentes que percorrem todas as intenções vão ficar vermelhos até o B2**:
   - `core/src/test/.../ModelInputTest.java:108` e `:119` (`ModelInstructions.of` lança `GH-281`);
   - `consumer/src/test/.../TestConversationsTest.java:21` e `:32` (falta o roteiro de `fillField` em `TestConversations`);
   - `SharedDesignTest.java:128` (depois do braço novo, `SharedDesign.of` lança `GH-281`).
4. **OpenAPI**: `fillField` passa a ser um código aceito. Regravar se o contrato listar as intenções (não conferido).
5. `ExplainedRunsAdapter.java` já estava modificado na worktree e não é deste passo.

## Alterados

`assistance-core`, `src/main`:

- `domain/model`: `AssistancePermission`, `SuggestionIntent`, `Suggestion`, `SuggestionChange`, `SuggestionRequest`, `SuggestionMaterial`, `OpenLevel`, `SharedDesign`, `ModelInstructions`;
- novos em `domain/model`: `FillTarget`, `FillSource`, `LabelledValue`, `FillTask`, `FillCard`;
- novos em `domain/port/out`: `FillTasks`, `FillCards`;
- `application/service/RequestSuggestion`.

`assistance-consumer`: `ObservedSuggestionTools`.

## Semântica

| Item                                                              | O que faz hoje                                                                                                                                                           | O que o B2 deve fazer                                                                                                                    |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------- |
| `AssistancePermission.COMPLETE_TASKS`                             | `tasks:complete`. `boards:read`, `executions:read` e `tasks:read` já existiam                                                                                            |                                                                                                                                          |
| `SuggestionIntent.FILL_FIELD`                                     | `fillField`, permissão `COMPLETE_TASKS`, sem operação de edição                                                                                                          |                                                                                                                                          |
| `SuggestionIntent.permissions()`                                  | `fillField`: `tasks:complete` e `tasks:read`. As outras: `processes:read` e a própria. **Ninguém chama ainda**                                                           | usar em `RequestSuggestion` (linha do `require`), `MemberCheck.denial` e `Suggestion` (leitura)                                          |
| `SuggestionIntent.isReadableByAuthorOnly()`                       | verdadeiro só em `fillField`. **Implementado**                                                                                                                           |                                                                                                                                          |
| `Suggestion.requireReadableBy` e `isReadableBy`                   | `fillField`: só o autor; outra pessoa recebe `not_found`, mesmo com `suggestions:read`. **Implementado**                                                                 | somar `tasks:read` para o autor                                                                                                          |
| `SuggestionChange.isVisibleTo`                                    | a lista de mudanças segue a mesma regra. **Implementado**                                                                                                                |                                                                                                                                          |
| `Suggestion.requireCancellableBy`                                 | sem mudança: `suggestions:manage` (com `suggestions:read` e `tasks:complete`) cancela                                                                                    |                                                                                                                                          |
| `SuggestionRequest.target`                                        | `Optional<FillTarget>`; o construtor de 5 argumentos continua. No `fillField`, texto nulo vira `""`, e texto em branco e base sem processo são aceitos. **Implementado** | exigir o `target` no `fillField`, recusá-lo nas outras e ler do `SuggestionBody`                                                         |
| `SuggestionMaterial.sources` e `target`                           | `List<FillSource>` e `Optional<FillTarget>`; o construtor de 3 argumentos continua                                                                                       | persistir e apagar no desfecho (`SuggestionItems`), pôr no `ModelInput`                                                                  |
| `Suggestion.requestedFill(origin, request, sources, limits, now)` | lança `GH-281`                                                                                                                                                           | montar a sugestão com as fontes em ordem (tarefa, processo, cartão) até `contextLength`; a que não cabe vira limitação                   |
| `FillTasks.read(workspace, taskId)`                               | porta                                                                                                                                                                    | recusar tarefa não visível, não `open`, não `eligible`, campo ausente ou que não seja `text` nem `long-text` (a recusa é do caso de uso) |
| `FillCards.read(workspace, cardId)`                               | porta                                                                                                                                                                    | só com `boards:read`                                                                                                                     |
| `RequestSuggestion.Ports.tasks` e `cards`                         | o construtor de 6 argumentos continua, com leitores que falham com `GH-281`                                                                                              | ligar os adaptadores em `UseCases` e remover o construtor, se quiser                                                                     |
| `SharedDesign.of` e `ModelInstructions.of` com `FILL_FIELD`       | lançam `GH-281`                                                                                                                                                          | recorte e instrução do preenchimento                                                                                                     |
| `OpenLevel.requireReadableRule`                                   | `FILL_FIELD` passa (não há regra a ler)                                                                                                                                  |                                                                                                                                          |

Estado intermediário: um `POST` com `fillField` hoje passa pelas permissões antigas (`processes:read` e `tasks:complete`) e termina em `GH-281` (500), antes de tomar vaga ou gravar. Não publicar sem o B2.

## `if` sobre a intenção que o compilador não acusa (B2)

Com `FILL_FIELD`, caem no ramo de outra intenção:

- `ProposalReview.java:96, 139, 204, 374, 379, 397` (inclui `fieldSuggestion`, que segue recusado);
- `ModelInput.java:34` e `DesignReading.java:32`;
- `SuggestionSelection.java:34-44` (nada a exigir no `fillField`);
- `RequestSuggestion` (`READ_PROCESSES` fixo e `designOf`) e `MemberCheck` (`READ_PROCESSES` fixo).

## Decisões

| Questão                                        | Opções                                                                            | Escolhida e porquê                                                                                                   |
| ---------------------------------------------- | --------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| Braço no `switch` do consumidor, fora da lista | editar; deixar sem compilar                                                       | editar: o pedido exige todo `switch` completo                                                                        |
| Leitura só do autor                            | implementar; lançar `GH-281`                                                      | implementar: o pedido diz "passa a ser só do autor". O teste "não autor não lê" do Q2 nasce verde                    |
| Onde guardar o alvo                            | componente opcional com construtor de compatibilidade; reusar `selection.fieldId` | componente: `selection` exige `nodeId`, e o desenho 3.1 tem `target` próprio. Não quebra quem já constrói os records |
| Pedido `fillField` construível                 | manter as recusas de texto e processo; isentar; lançar no construtor              | isentar (desenho 3.1): sem isso o Q2 não monta a fixture                                                             |
| Portas de tarefa e cartão                      | reusar `ExplainedTasks` e `ExplainedCards`; novas                                 | novas: `PathExplanationTask` e `PathExplanationCard` não têm instruções, campos, `processData`, título nem descrição |
| `permissions()`                                | tabela pronta; lançar `GH-281`                                                    | pronta: é dado (desenho 3.1), sem chamador                                                                           |
| Nome do leitor de tarefa                       | `FillTasks`; `FilledTasks`                                                        | `FillTasks`, pelo nome da intenção                                                                                   |

## Não conferido

- Se os campos de `FillTask` e `FillCard` bastam para os adaptadores: conferidos os nomes em `apps/backend/task/openapi/openapi.yaml:498-627` e `CardResponse` do `board`, não os subtipos `Claim` e `ProcessDataResponse`.
- Persistência: enquanto o B2 não a fizer, `sources` e `target` se perdem na gravação.

## Rodar (quem orquestra)

`testClasses` de `assistance-core`, `assistance-consumer`, `assistance` e `assistance-persistence`; `spotlessApply` nos dois projetos alterados; regravar o OpenAPI, se couber.
