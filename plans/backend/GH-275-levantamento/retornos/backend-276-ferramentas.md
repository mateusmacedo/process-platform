# Retorno do backend: assinaturas das ferramentas de leitura (#276, passo 1.4.5, primeira parte)

**Não compilado nem testado.** Gradle cabe a quem orquestra. Só houve adição em `packages/inference/src/main`: nenhum arquivo existente mudou e nenhuma assinatura foi quebrada. Nada foi commitado.

Para rodar, na worktree `GH-276`, um de cada vez e pela trava:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:testClasses :assistance-core:testClasses'
```

## Arquivos

Todos novos, sob `packages/inference/src/main/java/dev/processplatform/inference/`.

| Pasta              | Arquivos                                                                                                                                                                                                                           |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `domain/model/`    | `ToolKind`, `ToolDefinition`, `ToolCall`, `ToolResult`, `ToolExchange`, `PastTurn`, `TurnRequest`, `TurnStatus`, `InferenceEvent` (`ToolRequested`, `TurnEnded`), `Admission`, `LoopLimits`, `LoopEnd`, `CallRecord`, `LoopReport` |
| `domain/port/out/` | `TurnInference`, `InferenceTool`, `TurnGate`                                                                                                                                                                                       |
| raiz               | `ToolLoop`, `TurnInferenceByProvider`, `DeterministicTurnInference`, `ScriptedConversation`, `ScriptedTurn`, `ScriptedCall`                                                                                                        |

## Corpos mínimos (o que cada um devolve hoje)

| Método                                              | Devolve                                                                                                       |
| --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `ToolLoop.execute`                                  | `LoopReport(FINISHED, COMPLETED, "", 0 voltas, 0 leituras, 0 partes, InferenceUsage.NONE, [], Duration.ZERO)` |
| `TurnInferenceByProvider.turn` / `maxCostMicros`    | `Multi` vazio / `0`                                                                                           |
| `DeterministicTurnInference.turn` / `maxCostMicros` | `Multi` vazio / `0` (o `turnCeilingMicros` do construtor ainda não é devolvido)                               |

Atenção para o qa: um teste que só afirme `FINISHED`, `COMPLETED`, listas vazias ou custo zero passa por acaso. Afirmar também contagens, eventos ou a recusa.

Já funcionam, por serem só valor: os construtores (cópia e nulos, **sem validação de faixa**), `Admission.admitted/denied/isAdmitted` e `ToolResult.of/refused/refusalCode`. A faixa (limites positivos, nome de ferramenta repetido, teto de tokens) entra no passo verde; o teste dela falha hoje na asserção, porque nada é lançado.

## Contrato

### Laço (`ToolLoop.execute`)

Para cada volta, numerada a partir de `history.size() + 1` (a numeração é da sugestão, e não da chamada de `execute`; é a chave `CALL#<tentativa>#<turno>` e a posição que o determinístico usa):

1. `tools` do pedido = definições das ferramentas registradas. `maxCostMicros(pedido)` e `gate.admitTurn(pedido, volta, teto)`. Negada: `GATE` com o motivo, sem chamar o fornecedor.
2. `turn(pedido)`, em corrida com `gate.interrupted()`. Interrompida: cancela a assinatura, `GATE` com o motivo, sem `turnEnded`.
3. Cada `ToolRequested` é tratado na ordem de chegada, um por vez, sem esperar o fim da volta: nome conhecido, argumentos pela forma (`ObjectOf.mismatch`), limite, `gate.admitCall`, `tool.call`. Admissão negada: cancela e encerra com `GATE`.
4. `TurnEnded`: `gate.turnEnded(volta, fim)`. `COMPLETED` sem chamadas: `FINISHED`. `COMPLETED` com chamadas: junta a volta ao histórico e segue. Outro estado: `PROVIDER`, com `lastStatus` e `retryAfter`.
5. Volta que termina sem `TurnEnded`: tratada como `UNAVAILABLE`, sem liquidar.
6. A falha do `Uni` de porta ou ferramenta atravessa o laço (a mensagem volta à fila). Não vira recusa ao modelo.

Instruções e entrada saem iguais em todas as voltas; só o histórico cresce. O `usage` do relatório soma os das voltas (`InferenceUsage.plus`).

Códigos de recusa da lib: `unknown_tool`, `invalid_arguments`, `call_limit_reached`, `timed_out` (leitura acima de `readTimeout`). Os demais são da ferramenta.

### Casos difíceis

| Caso                                 | Contrato                                                                                                                                                                                                                                                                                             |
| ------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Excesso de leituras                  | Recusa `call_limit_reached` sem rodar; o laço segue com o que há.                                                                                                                                                                                                                                    |
| Excesso de partes                    | A parte que passa do limite não roda; o laço termina em `PART_LIMIT` (o serviço traduz em `answer_too_long`).                                                                                                                                                                                        |
| Excesso de voltas                    | Depois da última permitida, `TURN_LIMIT`, sem nova reserva.                                                                                                                                                                                                                                          |
| Ferramenta desconhecida              | Recusa `unknown_tool`, sem `admitCall`; no relatório, o nome é `unknown` (o nome é texto do modelo).                                                                                                                                                                                                 |
| Argumento fora do formato            | Recusa `invalid_arguments`, sem rodar. O caminho do campo errado não vai para o relatório: pode ser nome inventado pelo modelo.                                                                                                                                                                      |
| Recusas seguidas                     | Ao chegar a `consecutiveRefusals`, `REPEATED_REFUSALS`. Atendida zera a conta; `call_limit_reached` não conta.                                                                                                                                                                                       |
| Permissão retirada no meio           | Negação em `admitTurn`, `admitCall` ou `interrupted`: `GATE` com o motivo. A chamada negada não roda, e o que já foi entregue fica.                                                                                                                                                                  |
| Cancelar e parar na volta            | `interrupted()` termina com o motivo do serviço; o laço cancela a assinatura, e o adaptador real chama `StreamingHandle.cancel()`. Sem `turnEnded`: a reserva fica contada. A diferença entre cancelar e parar é só do serviço, pelo motivo. Gravação de parte já iniciada é condicional no serviço. |
| Queda entre a volta e a liquidação   | A ordem é reservar, chamar, gravar partes, liquidar. Sem liquidação, o teto fica contado; a entrega seguinte chama `execute` com o histórico que o serviço reconstruir e os limites que sobraram.                                                                                                    |
| Parte inteira de uma vez             | Cada chamada continua sendo tratada e conferida uma a uma, na ordem; a lib não espaça nem fatia.                                                                                                                                                                                                     |
| Instrução escondida no conteúdo lido | O resultado só existe em `ToolExchange`, no `history`; `instructions` nunca é concatenado. Lista fechada, forma estrita e `admitCall` valem também para o modelo que obedece.                                                                                                                        |

### Determinístico

Vale o primeiro roteiro cujo `when` casa com a entrada; a volta usada é a de índice `history.size()`; depois da última, `COMPLETED` sem chamadas; o histórico só tem voltas com chamadas; sem roteiro, `REFUSED`. `callId` = volta e posição. Argumentos saem como escritos (sem `$caminho`). `pause` antecede cada evento (pausa zero = tudo junto; pausa longa = volta que não termina). `usage` `NONE` roteiriza volta sem uso informado. `afterReading` faz as chamadas só saírem se um resultado anterior contém o trecho.

### O que sai em log e medida

A lib não tem logger (só o Mutiny). O serviço registra a partir do `LoopReport`, **uma linha por sugestão**, sem texto do processo, da pessoa ou do modelo:

| Desfecho                                        | Linha (campos além dos da #276)                                             | Medida                                                         |
| ----------------------------------------------- | --------------------------------------------------------------------------- | -------------------------------------------------------------- |
| `FINISHED`                                      | `end`, voltas, leituras, partes                                             | `ToolCalls{Tool,Outcome}` por `CallRecord`                     |
| `PROVIDER`                                      | mais `status` e `retryAfter`; `MISCONFIGURED` em `ERROR`, o resto em `WARN` | por `status`                                                   |
| `GATE`                                          | mais `gateReason`                                                           | recusa de permissão, espaço excluído, cancelamento por `Stage` |
| `TURN_LIMIT`, `PART_LIMIT`, `REPEATED_REFUSALS` | `WARN` com o `end`                                                          | `PartsRejected{Reason}` pelos códigos                          |
| Falha do `Uni`                                  | o erro, uma vez, na borda                                                   | falha da mensagem                                              |

`gateReason` e os códigos de recusa das ferramentas são constantes do serviço, nunca texto livre. Trace: span por volta em `admitTurn`/`turnEnded` (e no cancelamento) e por ferramenta no decorador. O gasto que passar do reservado é acusado na liquidação.

## Decisões

1. **Porta da volta.** Opções: (a) trocar `infer` por `turn` em `Inference`, como o esboço da seção 2.2; quebra o `AnswerSuggestion` e o `ScriptedAnswers` (teste) do `assistance-core`; (b) acrescentar `default` em `Inference`; é o "esconder" que o pedido recusa; (c) porta nova `TurnInference` ao lado. **Escolhida: (c)**, temporária: `Inference`, `InferenceByProvider`, `DeterministicInference` e `InferenceOutcome` saem quando o núcleo migrar. Fonte: pedido ("O que já compila e passa hoje continua"), `AnswerSuggestion.java:142-167`.
2. **Estado da volta.** Opções: constantes novas em `InferenceOutcome.Status` (quebra o `switch` sem `default` de `AnswerSuggestion.java:158`); tipo próprio. **Escolhida: `TurnStatus`**, com `MISCONFIGURED` para o `provider_error` da seção 4.8 e `retryAfter` no `TurnEnded`.
3. **Pedido da volta.** Opções: estender `InferenceRequest` (exige `shape`, sem ferramenta nem histórico); tipo novo. **Escolhida: `TurnRequest`.** Fonte: `InferenceRequest.java:18`, seção 2.5 e 3.1.
4. **Leitura x parte** (lacuna: o esboço não distingue, e os estouros são diferentes, seção 2.4). Opções: o serviço contar; dois registros de ferramentas; `ToolKind` na definição. **Escolhida: `ToolKind`.**
5. **Código de recusa** (lacuna: `ToolResult` do esboço só tem `refused`). Opções: campo novo; chave `code` no valor. **Escolhida: chave `code`**, mantendo a assinatura do desenho.
6. **Interrupção.** Opções: o serviço cancelar o `Uni` do laço por fora (perde o relatório); `boolean` consultado pelo laço (põe o intervalo na lib); `interrupted()` no `TurnGate`. **Escolhida: `interrupted()`**: a consulta de 2 s (4.6) fica no serviço.
7. **Liquidação.** Opções: o laço decidir o que liquidar; entregar o `TurnEnded` ao serviço. **Escolhida: entregar.** Fonte: seção 2.2 ("dinheiro sob controle do serviço").
8. **Negação.** Opções: falha tipada no `Uni`; valor `Admission`. **Escolhida: valor**, porque negar é desfecho esperado.
9. **Onde ficam o laço e os roteiros.** Opções: `application/service/RunToolLoop` (regra "um caso de uso por classe" da rule `services-java`, mas pacote que a lib não tem); raiz do pacote, como `InferenceByProvider`. **Escolhida: raiz, `ToolLoop` (nome do desenho) com `execute`.** A conferir por quem orquestra: a rule manda lib de domínio manter as camadas do núcleo.
10. **Outros limites** (lacuna sobre onde moram). Voltas, leituras, partes, recusas seguidas e prazo de leitura em `LoopLimits`; 8.000 caracteres por resposta e 60.000 de contexto ficam no serviço (a ferramenta recusa; `admitTurn` nega), porque só ele sabe serializar; 45 s no `TurnRequest.timeout` (o roteador aplica como prazo da volta inteira); 2 min e tentativas no serviço, por `interrupted()`.
11. **O que "conta no limite"** (lacuna, 2.2). Toda chamada pedida conta no limite do tipo dela, atendida ou recusada; a desconhecida conta como leitura, o orçamento menor e sem efeito. Opção descartada: não contar recusa, que deixaria o modelo repetir sem gasto de orçamento.
12. **Recusas seguidas** (contradição: 4.8 fala em "parte fora do esquema" e 2.4 diz que leitura acima do limite "segue"). Contam as recusas de qualquer ferramenta, menos `call_limit_reached`.
13. **Determinístico.** Opções: construtor novo e `turn` em `DeterministicInference`; classe separada. **Escolhida: separada**, para o antigo sair inteiro depois.

14. **Consumo `NONE` e prazo estourado (dinheiro).** `NONE` chega tanto em `429` ou fornecedor sem adaptador (custo zero de fato) quanto quando não se sabe o gasto. Opções: (a) o serviço liquidar zero sempre que `NONE`: um prazo estourado soltaria a reserva e o teto poderia passar (4.4, item 3); (b) manter o teto sempre que `NONE`: uma sequência de `429` esgota o limite do espaço sem gasto; (c) campo novo no `TurnEnded`; (d) regra de emissão: `LIMITED`, `UNAVAILABLE` e `MISCONFIGURED` só quando nada foi gerado, e prazo estourado ou stream cortado **nunca** emitem `TurnEnded`. **Escolhida: (d)**, sem mudar assinatura. Vale para os adaptadores da #277 e para o roteador: nos 45 s ele cancela a chamada e encerra o `Multi` sem `TurnEnded` (o laço cai no item 5 e a reserva fica); sem adaptador, emite `TurnEnded(UNAVAILABLE, NONE)`.

## Lacuna em aberto: o ajuste no fim (seção 3.2)

Quando o conjunto é recusado, o modelo precisa receber o motivo e corrigir por `revision`. As assinaturas não têm um caminho próprio: `turnEnded` devolve `Uni<Void>`, o laço termina em `FINISHED` e o `PastTurn` só carrega trocas de ferramenta.

| Opção                                                                                   | Cabe nas assinaturas de hoje?                 |
| --------------------------------------------------------------------------------------- | --------------------------------------------- |
| Ferramenta de fechamento (`PART`) que recusa com o motivo enquanto o conjunto não passa | Sim. Depende de o modelo chamá-la.            |
| Novo `execute`, com o histórico e o motivo dentro de `input` (dado, não instrução)      | Sim. O serviço passa os limites que sobraram. |
| `turnEnded`, ou uma porta nova, que devolve a continuação                               | Não: muda o `TurnGate` e o `PastTurn`.        |

Não escolhi: é do passo do núcleo, e quem orquestra decide.

## O que muda no `assistance-core` (passo seguinte; não editado)

| Arquivo (sob `core/`)                       | Mudança                                                                                                                                                                                                 |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `application/service/AnswerSuggestion.java` | Recebe `TurnInference` no lugar de `Inference`; monta `ToolLoop` por sugestão; `charge`/`judge` passam a ler o `LoopReport`.                                                                            |
| `domain/model/Suggestion.java:142`          | `TurnRequest turnRequest(InferenceProvider, AnswerLimits, Instant)` no lugar de `modelRequest`; desfaz o `shape` único em ferramentas de parte.                                                         |
| `domain/port/out/Spending.java`             | `Uni<Boolean> reserve(Suggestion attempted, int turn, long ceilingMicros, Instant at)` e `Uni<Void> settle(Suggestion attempted, int turn, long costMicros, Instant at)` no lugar de `add` (seção 4.4). |
| `domain/port/out/Suggestions.java`          | Gravar parte (transação com a posse), renovar a posse, ler pedido de parar/cancelar.                                                                                                                    |
| `domain/port/out/` (nova)                   | Porta da permissão atual da pessoa (2.1).                                                                                                                                                               |
| `application/service/` (novo)               | Implementação de `TurnGate` (permissão, chave, reserva, parada) e `ReadStepDetail`, `ListDataBefore`, `ReadForm`; os `InferenceTool` ficam em `consumer/.../adapters/in/tool` (entrada 79, item 6).     |
| `domain/model/AnswerLimits.java`            | `LoopLimits` e o total de 2 min.                                                                                                                                                                        |
| `SuggestionFailure` e `SuggestionReport`    | Motivos novos e contadores do laço.                                                                                                                                                                     |
| `src/test/.../ScriptedAnswers.java` (qa)    | Passa a simular `TurnInference`.                                                                                                                                                                        |

Quando ambos migrarem, saem `Inference`, `InferenceByProvider`, `DeterministicInference`, `ScriptedCase`, `InferenceRequest` e `InferenceOutcome` (com os testes deles). Os 98,8% de cobertura citados no pedido não foram medidos por mim.

## Depende de outros

- **qa**: testes de `ToolLoop`, roteador, determinístico e valores, com um `TurnGate` e ferramentas falsos.
- **documentação**: `packages/inference/README.md` (tabela "O que tem"), fora do meu limite.
- **orquestrador**: registrar no relatório de decisões as entradas acima; o ADR 0065 diz "a porta" no singular e passa a haver duas enquanto durar a transição.

## O que não foi rodado

Compilação, Spotless, testes e cobertura. Uma contagem de linhas por `awk` apontou 8 acima de 80, provavelmente por contar bytes dos acentos; o `spotlessApply` decide. Os adaptadores LangChain4j não existem ainda (#277), então "cancelar a assinatura cancela no fornecedor" é contrato, não conferido.
