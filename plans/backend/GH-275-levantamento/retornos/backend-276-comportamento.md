# Retorno do backend: o comportamento do núcleo da sugestão (#276, passo 1.4.5)

Worktree `GH-276`. **Nada foi compilado, formatado nem testado**: o Gradle é de quem orquestra. Sem commit.

## Antes da rodada

Os testes da `inference` **não compilam** enquanto o qa não ajustar cinco chamadas de `ToolLoop.execute`, que agora devolve
`Uni<LoopOutcome>`. O pedido só me deixava mudar um auxiliar único, e há mais de um:

| Arquivo (`packages/inference/src/test`) | Linha | Ajuste                                         |
| --------------------------------------- | ----- | ---------------------------------------------- |
| `ToolLoopTest.java` (`start`)           | 49    | `.execute(request()).map(LoopOutcome::report)` |
| `ToolLoopRefusalTest.java` (`run`)      | 42    | idem                                           |
| `ToolLoopWaitingTest.java` (`start`)    | 43    | idem                                           |
| `DeterministicTurnInferenceTest.java`   | 184   | idem                                           |
| `DeterministicTurnInferenceTest.java`   | 199   | idem                                           |

A linha 115 do `ToolLoopTest` ignora o valor e não muda.

Rodada sugerida, uma por vez:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply :assistance-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-persistence:compileTestJava'
```

## Arquivos

### `packages/inference`

- Novo: `domain/model/LoopOutcome.java`.
- Alterados: `ToolLoop.java`, `LoopRun.java`, `DeterministicTurnInference.java` (recebeu `MODEL_VERSION`),
  `ScriptedConversation.java` (Javadoc), `README.md`, `InferenceValuesTest.java` (saíram os testes dos tipos removidos).

### `apps/backend/assistance/core`

- Novos em `domain/model`: `SuggestedParts`, `PartValues`, `DesignReading`.
- Novos em `application/service`: `SuggestionGeneration` (laço, conferência, ajuste e parada), `SuggestionOutcome`,
  `MemberCheck`, `Readings`.
- Alterados em `domain/model`: `AnswerLimits` (posse, teto de contexto e de leitura), `ContractFields`, `GateReason`,
  `LoopSummary`, `ModelInput` (esboço), `ModelInstructions` (reescritas), `Proposal`, `ProposalContract`,
  `ProposalReview`, `ProposalWriter`, `ProposedDesign`, `Suggestion`, `SuggestionFailure` (`unknown_source`).
- Alterados em `application/service`: `AnswerSuggestion`, `SuggestionTurnGate`, `DeliverPart`, `ReadStepDetail`,
  `ListDataBefore`, `ReadForm`.
- Movidos de `src/test` para `src/testFixtures`, sem mudança: `InMemoryProgress`, `InMemoryReservations`,
  `FakePermissions`. O `FakeTools` ficou em `src/test`.

## O que saiu (lixeira)

A busca na worktree inteira (Java, Gradle, YAML, JSON, properties) só achou usos dentro da própria `packages/inference`;
em `docs/`, nenhum.

- `Inference`, `InferenceRequest`, `InferenceOutcome`, `InferenceByProvider`, `DeterministicInference`, `ScriptedCase`.
- `DeterministicInferenceTest`, `InferenceByProviderTest`.
- Em `InferenceValuesTest`: os testes de `InferenceOutcome` e o do teto e prazo de `InferenceRequest`. Os três de
  `InferenceUsage` e `InferenceProvider` ficaram, sem mudança.

## Decisões

| #   | Questão                                              | Opções                                                     | Escolhida e porquê                                                                                                                                      |
| --- | ---------------------------------------------------- | ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Forma do histórico                                   | lista plana (entrada 87); `List<PastTurn>`                 | A plana, como a entrada 87 fixa. Para continuar, o núcleo reagrupa tudo num `PastTurn` só; a fronteira entre voltas se perde no ajuste.                 |
| 2   | O que entra no histórico                             | voltas concluídas; também a volta interrompida             | Só as concluídas, como o `history` que o laço já monta. O ajuste só acontece depois de `FINISHED`.                                                      |
| 3   | Onde dividir o caso de uso                           | um arquivo; caso de uso + colaboradores no mesmo pacote    | `AnswerSuggestion` cuida de posse, guardas, desfecho e nova tentativa; `SuggestionGeneration`, de uma tentativa. Sem pasta nova (rule `services-java`). |
| 4   | Conferência por parte                                | conferir só no fim; a cada parte                           | A cada parte, com a mesma conferência do conjunto (`ProposalReview`), sem exigir que ele já diga algo.                                                  |
| 5   | Porta de ramo que ainda vem (entrada 88)             | aceitar qualquer porta; só a da decisão criada na proposta | Só a decisão criada, só na conferência por parte. A conferência do conjunto continua exigindo o ramo.                                                   |
| 6   | Trecho citado                                        | comparação exata; normalizada                              | Exata, contra o texto e as respostas. Nenhuma fonte pede normalizar.                                                                                    |
| 7   | Ajuste sem voltas restantes                          | rodar com 1 volta; não rodar                               | Não roda e falha com `answer_too_long`: `LoopLimits` recusa menos de 1 volta.                                                                           |
| 8   | Mesma porta no ajuste                                | nova; a mesma                                              | A mesma, para a numeração das reservas continuar (3, 4). Tentativa nova cria porta nova.                                                                |
| 9   | Acesso sem resposta na conferência antes de concluir | falhar; repetir                                            | Repete, como no laço; na última tentativa, `access_unavailable`.                                                                                        |
| 10  | Teto do contexto e da leitura, e prazo da posse      | na porta e em cada leitura; em `AnswerLimits`              | Em `AnswerLimits`, dono dos três números.                                                                                                               |
| 11  | Leitura grande demais                                | cortar; recusar                                            | Recusa com `reading_too_long`, só com o código.                                                                                                         |
| 12  | Parte gravada sem posse                              | exceção; recusa                                            | Recusa com `lease_lost`; a porta do laço encerra na volta seguinte.                                                                                     |
| 13  | `partial` na proposta gravada                        | campo sempre; só quando verdadeiro                         | Só quando verdadeiro, para a proposta inteira continuar com a forma de hoje.                                                                            |

## O que o qa deve cobrir a mais

Da entrada 88 e do que escrevi sem teste:

- `insertStep` que cria uma decisão e já liga a porta de um ramo entregue depois: aceito na parte, e recusado no
  conjunto se o ramo não chegar.
- Parar antes da primeira parte: `cancelled`.
- `retryAfter` que não cabe no prazo: não repete e termina com o motivo do fornecedor. O que cabe: a pausa é o maior
  entre `retryPause` e `retryAfter`.
- Trecho que não está no texto nem nas respostas: `unknown_source`.
- O esboço da primeira chamada não leva ramos, formulários, condições nem instruções.
- `partial` ida e volta por `toValues` e `ofValues`.
- Acesso sem resposta na conferência antes de concluir.
- `ToolLoop`: o `LoopOutcome.history` traz a chamada recusada e não traz a volta interrompida.

## Pendências e efeitos fora do núcleo (passo 1.6)

- **Persistência**: as portas `SpendReservations` e `SuggestionProgress` não têm adaptador. A proposta gravada pode
  trazer `partial`, e a falha pode ser `unknown_source`; não conferi se o adaptador do DynamoDB preserva os dois.
- **API, OpenAPI e painel**: fora do núcleo, `out_of_selection` não aparece em `apps` nem em `packages`, e `unknown_data` só num teste da
  persistência e num e2e do painel. Não vi lista de códigos de falha a atualizar; `partial` não foi procurado no contrato.
- **Ferramentas**: o adaptador de `SuggestionTools` (nomes, formas e despacho para `ReadStepDetail`, `ListDataBefore`,
  `ReadForm` e `DeliverPart`) nasce no consumidor. As instruções do modelo não citam nome de ferramenta.
- **Observabilidade**: o núcleo devolve `SuggestionReport` com o `LoopSummary`; o log e a medida são do consumidor.
- **ADR 0065**: não conferi se cita a porta antiga pelo comportamento, sem o nome.
