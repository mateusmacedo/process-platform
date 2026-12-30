# Retorno do backend: contrato do `assistance-core` sobre o laço (#276, passo 1.4.5, segunda parte)

**Não compilado nem testado, e sem Spotless.** O Gradle é de quem orquestra. Só mudou
`apps/backend/assistance/core/src/main`. Nada foi commitado.

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:compileJava'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-persistence:compileJava'
```

Esperado: os três passam. `:assistance-core:testClasses` **falha** até o qa ajustar os testes (seção
"Testes que deixam de compilar").

## Arquivos

Base: `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/`.

| Situação                        | Arquivos                                                                                                                      |
| ------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| Novos, `domain/model`           | `PartKind`, `SuggestionPart`, `SuggestionControl`, `MemberAccess`, `GateReason`, `LoopSummary`                                |
| Novas portas, `domain/port/out` | `SuggestionProgress`, `SpendReservations`, `MemberPermissions`, `SuggestionTools`                                             |
| Novos, `application/service`    | `ReadStepDetail`, `ListDataBefore`, `ReadForm`, `DeliverPart`, `SuggestionTurnGate`                                           |
| Alterados                       | `AnswerSuggestion`, `Suggestion`, `AnswerLimits`, `SuggestionReport`, `SuggestionFailure`, `Proposal`, `AssistancePermission` |

## O que quebra de assinatura, e por quê

| Assinatura                  | Mudança                                                                                                                           | Motivo                                |
| --------------------------- | --------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------- |
| `new AnswerSuggestion(...)` | `settings, suggestions, suggestionProgress, spending, reservations, permissions, inference (TurnInference), tools, limits, clock` | o caso de uso monta o laço            |
| `Suggestion.modelRequest`   | vira `turnRequest(provider, limits, now)`, devolve `TurnRequest`                                                                  | tabela do passo das ferramentas       |
| `new AnswerLimits(...)`     | mais `loop, readingLength, contextLength, controlInterval`                                                                        | entrada 81, decisão 10, e desenho 4.6 |
| `new SuggestionReport(...)` | mais `loop` (`LoopSummary`) no fim                                                                                                | contadores para log e medida          |
| `new Proposal(...)` público | mais `partial` no fim (nenhum uso fora do núcleo)                                                                                 | parar no meio                         |

`Spending` e `Suggestions` **não mudaram**, de propósito (decisão 1): `DynamoSpending`,
`DynamoSuggestions` e `SuggestionItems` seguem compilando. `Spending.add` ficou sem uso no núcleo e sai
quando a persistência implementar `SpendReservations`.

## Corpos mínimos

| Método                                         | Devolve hoje                                                                             | Passa por acaso                                                                                 |
| ---------------------------------------------- | ---------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| `AnswerSuggestion`, depois do `claim`          | relatório `not_implemented`, `LoopSummary.NONE`; nada é chamado nem gravado              | asserção de que nada foi gasto, gravado ou concluído; de zero chamadas ao modelo                |
| `ReadStepDetail`, `ListDataBefore`, `ReadForm` | `ToolResult.of(Map.of())`                                                                | todo teste de **campo proibido** (o mapa vazio não vaza nada): afirmar também um campo presente |
| `DeliverPart.execute`                          | `ToolResult.of(Map.of())`, sem gravar                                                    | "aceita"; afirmar a parte gravada                                                               |
| `SuggestionTurnGate`                           | `admitTurn` e `admitCall` admitem; `turnEnded` não faz nada; `interrupted` nunca termina | admissão; afirmar também a reserva                                                              |
| `Suggestion.reviewParts`                       | recusa `OUT_OF_CONTRACT`                                                                 | recusa com `out_of_contract`                                                                    |
| `Proposal.asPartial`                           | a própria proposta (`partial` falso)                                                     | nada                                                                                            |

Já funcionam: as guardas antes do `claim` (já concluída, em andamento, prazo, tentativas, chave
desligada, teto esgotado), `Suggestion.turnRequest` (a mesma montagem de antes, ainda com o desenho
inteiro, para o teste do campo proibido não passar vazio), `SuggestionPart.numbered` e os valores.
`ProposalWriter` e `ProposalContract.readStored` ainda **não** guardam `partial`.

## Contrato

### Montagem (uma tentativa)

1. Guardas de hoje, `claim`.
2. `SuggestionTurnGate` da tentativa; `ToolLoop(inference, tools.of(attempted), gate, limits.loop())`.
3. Pedido: `turnRequest(...)`, com o **esboço** do desenho em `input` (desenho 2.2). Com partes já
   gravadas, `input.parts` as leva como dado; no ajuste, `input.refusal` leva o motivo. As instruções
   continuam fixas e precisam ser reescritas para ferramentas (hoje pedem "o objeto").
4. `execute` do laço.
5. Fim `FINISHED`: `reviewParts(progress.parts(...))`. Aceito: confere a permissão e grava `ready`.
   Recusado: **uma** nova execução do laço, com o histórico, `input.refusal` e os limites que sobraram
   (entrada 82); recusado de novo: falha com o motivo.

### A porta do laço (`SuggestionTurnGate`)

| Momento       | Faz, nesta ordem                                                                                      | Negação (`GateReason`)                                                                                                                                                                             |
| ------------- | ----------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `admitTurn`   | controle; chave (`covers`); prazo; permissão; contexto; `renew`; `reserve(attempted, n, teto, agora)` | `ended_elsewhere`, `stop_requested`, `assistance_disabled`, `timed_out`, `permission_revoked`, `workspace_deleted`, `access_unavailable`, `context_too_large`, `lease_lost`, `spend_limit_reached` |
| `admitCall`   | controle; permissão                                                                                   | as mesmas, menos gasto, contexto e posse                                                                                                                                                           |
| `turnEnded`   | `settle(attempted, n, custo, agora)`                                                                  | não nega                                                                                                                                                                                           |
| `interrupted` | a cada `controlInterval`, `control`; no `deadline`, `timed_out`                                       | `stop_requested`, `ended_elsewhere`, `timed_out`                                                                                                                                                   |

- Permissão: `Granted` sem `processes:read` ou sem a permissão da intenção é `permission_revoked`.
- `n` é contado pela porta, de 1 em diante, por tentativa, e **não** é o `turn` da lib (decisão 4).
- `settle` com `NONE` é zero: a lib só emite `TurnEnded` com `NONE` quando nada foi gerado (decisão 14
  do passo anterior).
- Posse: `agora + callTimeout + 10 s`, renovada a cada volta e a cada parte.

### Partes (`DeliverPart`)

- Confere forma, tipo permitido pela intenção, seleção, referências (contra o retrato mais as partes já
  aceitas), dado existente e `sourceExcerpt` contido no texto ou nas respostas. Recusa volta ao modelo
  com o código de `SuggestionFailure`, sem gravar.
- Aceita: `seq` = última + 1, `append(attempted, parte, posse)`, resultado `{seq}`. `append` falso: a
  tentativa perdeu a sugestão; o resultado é recusa e a próxima admissão encerra o laço.
- `revision` exige `replaces` de uma parte existente e `reason` preenchido.

### Desfecho por fim do laço

| Fim                 | O que o serviço faz                                                                                                                                                                                                                                                            |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `FINISHED`          | confere o conjunto (acima)                                                                                                                                                                                                                                                     |
| `PROVIDER`          | `REFUSED` → `model_refused`; `TRUNCATED` → `answer_too_long`; `MISCONFIGURED` → `provider_error` (sem repetir); `LIMITED`, `UNAVAILABLE`, `OUT_OF_SHAPE` → nova tentativa na mesma execução, com a pausa (`retryAfter` se maior e couber no prazo), e por fim o motivo de hoje |
| `PART_LIMIT`        | `answer_too_long`                                                                                                                                                                                                                                                              |
| `TURN_LIMIT`        | `answer_too_long`                                                                                                                                                                                                                                                              |
| `REPEATED_REFUSALS` | `out_of_contract`                                                                                                                                                                                                                                                              |
| `GATE`              | ver `GateReason.failure()`; os três sem motivo estão abaixo                                                                                                                                                                                                                    |

### Casos pedidos

| Caso                                       | Contrato                                                                                                                                                                                                                                                                         |
| ------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Teto do espaço no meio                     | `reserve` falso: `spend_limit_reached`. A volta não é chamada. As partes ficam visíveis com o motivo e **nada é aplicável**.                                                                                                                                                     |
| Queda entre a parte gravada e a liquidação | A reserva fica contada. A entrega seguinte é a tentativa 2: lê `parts`, manda em `input.parts`, continua o `seq`, reserva com `(2, 1)`. Sem refazer parte.                                                                                                                       |
| Entrega repetida com partes já gravadas    | Posse válida: `in_progress`, sem chamar. Posse vencida: como a queda. Sugestão encerrada: `already_concluded`. `append` condicionado impede duas escritas no mesmo `seq`.                                                                                                        |
| Permissão retirada                         | `permission_revoked` na próxima admissão: chamada não roda, partes param, a leitura da API deixa de entregá-las.                                                                                                                                                                 |
| Sem resposta do `access`                   | Nada é consultado nem enviado. Nova tentativa na mesma execução, com a pausa; na última, `access_unavailable`.                                                                                                                                                                   |
| Parar                                      | `interrupted` → `stop_requested`; a volta é cancelada sem liquidar. O serviço confere o conjunto recebido: aceito e com operação, `ready` com `asPartial()`; aceito sem operação, `cancelled`; recusado, falha com o motivo, sem nova execução (não há geração depois de parar). |
| Cancelar                                   | A API já grava `cancelled`; o consumidor vê `ENDED` → `ended_elsewhere`, não grava nada e devolve `already_concluded`.                                                                                                                                                           |
| Espaço excluído                            | `workspace_deleted` pela permissão; pelo evento, o consumidor vê `ENDED`.                                                                                                                                                                                                        |
| `lease_lost`                               | Outra execução é a dona: `in_progress`, sem gravar desfecho.                                                                                                                                                                                                                     |
| Instrução escondida no conteúdo            | Só existe em resultado de ferramenta e em `input`; lista fechada, `admitCall`, conferência por parte e do conjunto valem para o modelo obediente.                                                                                                                                |

## Log e medida

O núcleo não loga: devolve o `SuggestionReport`, e o consumidor escreve **uma linha por sugestão**, sem
texto de ninguém: os campos de hoje mais `end`, `status`, `gateReason`, `turns`, `reads`, `parts`,
`partial`.

| Desfecho                                                                   | Nível                  | Medida (consumidor)                                      |
| -------------------------------------------------------------------------- | ---------------------- | -------------------------------------------------------- |
| `ready`                                                                    | INFO                   | desfecho, duração, custo; `ToolCalls{Tool,Outcome}`      |
| `ready` parcial                                                            | INFO, `partial=true`   | `SuggestionCancellations{Stage,action=stop}` fica na API |
| `model_refused`, `answer_too_long`, `out_of_contract`, recusas do conjunto | WARN                   | `PartsRejected{Reason}` pelos códigos de `loop.calls`    |
| `provider_limited`, `provider_unavailable`                                 | WARN, com `retryAfter` | por `status`                                             |
| `provider_error`                                                           | ERROR                  | por `status`                                             |
| `permission_revoked`, `workspace_deleted`                                  | INFO                   | recusa de permissão e de espaço no meio                  |
| `access_unavailable`                                                       | WARN                   | contador próprio                                         |
| `spend_limit_reached`                                                      | INFO                   | `SpendRefusals`                                          |
| `timed_out`                                                                | WARN                   | desfecho                                                 |
| `in_progress`, `already_concluded`                                         | INFO                   | desfecho                                                 |

`SpendHeldAtMaximum` e a estimativa estourada saem do adaptador da persistência, que é quem vê reserva
sem liquidação e custo acima do teto. A causa de volta quebrada é o decorador da entrada 84 (passo 1.6).

## Decisões

1. **Portas novas ou mudar `Spending` e `Suggestions`.** a) `reserve`/`settle` dentro de `Spending`, no
   lugar de `add`, como a tabela diz; perde: `DynamoSpending` deixa de compilar, fora do meu limite. b)
   `SpendReservations` e `SuggestionProgress` ao lado. **Escolhida: b**, como a entrada 81
   (`TurnInference`). Diverge do texto da tabela: a confirmar.
2. **Onde fica o progresso** (etapa, parcial, posse). a) componentes novos em `Suggestion`; perde: quebra
   `SuggestionItems`. b) porta própria e `partial` na `Proposal`, que já é gravada como valores.
   **Escolhida: b.**
3. **Como as ferramentas chegam ao caso de uso** (desenho 2.2: montadas por sugestão na composição). a)
   lista no construtor; perde: não é por sugestão. b) porta `SuggestionTools`. **Escolhida: b.** Os
   decoradores ficam em `consumer/.../adapters/in/tool` (entrada 79) e a composição os junta.
4. **Número da reserva.** `LoopRun` numera a volta como `history.size() + 1`, e a última, sem chamada,
   não entra no histórico: na segunda execução (entrada 82) o número se repetiria, sobre uma reserva já
   liquidada. a) mudar a lib; fora do limite. b) a porta numera as reservas dela. **Escolhida: b.**
5. **Histórico para o ajuste.** O `LoopReport` não devolve as trocas. a) mudar a lib; b) o serviço o
   reconstrói dentro da execução (a porta guarda o `ToolCall` de `admitCall`, um decorador interno guarda
   o resultado, `turnEnded` fecha a volta); c) mandar só as partes em `input`. **Escolhida: b** para o
   ajuste (a entrada 82 pede o histórico) e **c** para a tentativa 2, em que a memória se perdeu. É
   interno: não pede assinatura. Chamada recusada pela lib antes de `admitCall` fica fora do histórico.
6. **Sem resposta de permissão.** a) falha do `Uni`: atravessa o laço e devolve a mensagem à fila; b)
   valor `Unavailable`. **Escolhida: b**, com o motivo novo `access_unavailable`. **Lacuna**: o desenho
   (4.3) lista só `permission_revoked`, `workspace_deleted` e `provider_error`.
7. **`context_too_large` no meio** (2.4). Não havia motivo de falha: acrescentado.
8. **Teto no meio.** a) ficar com o parcial; b) falhar. **Escolhida: b**: o parcial é escolha da pessoa
   (ADR 0065, "Parar no meio"), e o conjunto não passou pela conferência.
9. **`TURN_LIMIT`.** O desenho diz "`timed_out` ou `answer_too_long`". **Escolhida: `answer_too_long`**:
   o prazo tem motivo próprio pela porta.
10. **Exemplos.** Contradição: os tipos de parte (3.2) e as ferramentas (2.3) não têm exemplo, e hoje
    `editBranch` e `editField` entregam exemplos, cobertos por teste. a) perder os exemplos; b) sexto
    tipo `EXAMPLE`. **Escolhida: b.** A confirmar; o painel e o OpenAPI precisam saber.
11. **Cinco leituras, três serviços.** `read_decision` é `ReadStepDetail` numa decisão e `read_field` é
    `ReadForm` com `fieldId`. Fonte: tabela do passo anterior.
12. **`TurnGate` com quatro métodos em `application/service`.** A rule `services-java` pede um `execute`
    por caso de uso, e a tabela pede a porta ali. **Escolhida: a tabela**, classe de pacote, não é caso
    de uso. **Lacuna** na rule.
13. **Prazo total de 2 min.** Já é o `deadline` da sugestão; não repeti em `AnswerLimits`.
14. **`processes:read`** (desenho 2.1) não existia em `AssistancePermission`: acrescentada.
15. **Parar com conjunto recusado.** Não há nova execução: a pessoa pediu para parar de gerar.

## O que falta fora deste passo

- **Lib** (não editei): o `LoopReport` não devolve o histórico, e a numeração da volta repete entre
  execuções. Com o determinístico, o roteiro do ajuste precisa casar pelo `input.refusal` (vem antes na
  lista) e ter voltas até o índice `history.size()`.
- **Parar**: não há caso de uso nem método de porta que grave o pedido (`POST .../stop`, passo 1.6).
- **Etapas** (`stage`, `revision`, desenho 3.3): sem assinatura aqui; entram com o canal (1.6).
- **Persistência**: `SpendReservations`, `SuggestionProgress`, `partial` nos valores.
- **Consumidor e API**: decoradores, `SuggestionTools`, `MemberPermissions`, relatório novo, motivos
  novos no OpenAPI.
- **`access`**: a rota de permissões para máquina.

## Testes atuais que deixam de compilar

| Teste (`core/src/test`)                    | Por quê                                                                             |
| ------------------------------------------ | ----------------------------------------------------------------------------------- |
| `application/service/AnswerSuggestionTest` | construtor do caso de uso, `AnswerLimits` (linha 39), `SuggestionReport` (linha 58) |
| `domain/model/SharedDesignTest`            | `modelRequest` (linha 235) e `AnswerLimits` (linha 236)                             |

`ScriptedAnswers` segue compilando (implementa `Inference`), mas não serve mais ao caso de uso: passa a
simular `TurnInference`. `InMemoryAssistance` e `StaleSuggestions` seguem valendo; faltam os dublês de
`SuggestionProgress`, `SpendReservations`, `MemberPermissions` e `SuggestionTools`. Persistência, API e
consumidor não usam nada do que quebrou (busca por `AnswerSuggestion`, `AnswerLimits`, `modelRequest`,
`SuggestionReport`).

## O que o qa deve cobrir

- Cada linha de "Casos pedidos" e de "Desfecho por fim do laço".
- Reserva antes de cada volta e liquidação depois; reserva sem liquidação continua contada; `n` não se
  repete no ajuste.
- Permissão conferida antes da volta, da ferramenta e do desfecho; `processes:read` ausente.
- Parte recusada por tipo, seleção, referência, dado e `sourceExcerpt`; `seq` sem buraco entre tentativas.
- Conjunto recusado uma vez e corrigido; recusado duas vezes; os limites que sobraram.
- Leitura com campo proibido, referência desconhecida e resposta acima de `readingLength` (recusa, sem
  cortar).
- Parar com e sem operação; cancelar no meio; posse perdida.
- `partial` ida e volta por `toValues`/`ofValues`.
- Relatório com os contadores, inclusive nos desfechos de falha.
- Nenhum texto da pessoa ou do modelo no relatório.

As linhas de log, as medidas e os traces são testados no consumidor, com os decoradores.
