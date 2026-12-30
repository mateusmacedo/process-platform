# Retorno do backend: o código do laço das ferramentas de leitura (#276, passo 1.4.5)

**Não compilado, não formatado e não testado.** Gradle cabe a quem orquestra. Os operadores do Mutiny foram conferidos com `javap` e nos fontes do jar 3.3.0 (`UniOrCombination`, `Multi.toUni`); o comportamento só a rodada prova.

Para rodar, na worktree `GH-276`, um de cada vez:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:test'
```

## Arquivos (em `packages/inference/`)

| Arquivo                                                | Mudança                                                                             |
| ------------------------------------------------------ | ----------------------------------------------------------------------------------- |
| `src/main/java/.../ToolLoop.java`                      | registra as ferramentas (recusa nome repetido) e inicia a execução                  |
| `.../LoopRun.java` (novo)                              | o laço: volta, chamadas, liquidação e relatório                                     |
| `.../RegisteredTool.java` (novo)                       | ferramenta e definição                                                              |
| `.../TurnInferenceByProvider.java`                     | roteador com prazo da volta inteira                                                 |
| `.../DeterministicTurnInference.java`                  | voltas roteirizadas                                                                 |
| `.../InputPath.java`, `.../ScriptedCase.java`          | a condição `when` passou para `InputPath.matches`, usada pelos dois determinísticos |
| `.../domain/model/LoopLimits.java`, `TurnRequest.java` | faixas                                                                              |
| `README.md`                                            | tabela "O que tem" e seção do laço                                                  |

Nenhuma assinatura pública mudou.

## Dinheiro

`TurnGate.turnEnded` só é chamado com um `TurnEnded` recebido do adaptador, fora da corrida com a interrupção, e a volta seguinte espera a liquidação. Não liquidam: fim sem `TurnEnded`, quebra, prazo, interrupção, `admitCall` negado, `PART_LIMIT`, `REPEATED_REFUSALS`, desistência de quem chamou e falha de ferramenta.

## Decisões

| Questão                                     | Opções                                                            | Escolhida e porquê                                                                                                                                                                                                                                      |
| ------------------------------------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Chamada em curso quando a interrupção chega | esperar terminar; cancelar junto                                  | **cancelar junto** (contrato: "cancela a assinatura"; esperar prenderia o laço numa gravação travada). Perde: a gravação pode terminar depois do relatório e não aparece em `calls`; `reads`/`parts` já a contam. O serviço trata a tabela como verdade |
| Prazo do roteador e tempo das ferramentas   | prazo sobre o consumo do laço; guardar os eventos depois do corte | **guardar** (`select().first(prazo)` e `onOverflow().bufferUnconditionally()`): o prazo é do fornecedor, e uma leitura lenta não descarta o `TurnEnded` que já chegou                                                                                   |
| Prazo de leitura em ferramenta `PART`       | aplicar; não aplicar                                              | **não aplicar**: recusar uma gravação que ainda pode acontecer faria o modelo repetir a parte                                                                                                                                                           |
| Parte acima do limite no relatório          | fora; dentro                                                      | **dentro**, com `call_limit_reached` (entrada 83: todas as pedidas)                                                                                                                                                                                     |
| Chamada negada por `admitCall`              | fora do relatório; com o motivo                                   | **com o motivo** (`outcome` = constante do serviço), para `reads + parts` bater com `calls`, salvo a interrompida                                                                                                                                       |
| Parte acima do limite e fora do formato     | `PART_LIMIT`; `invalid_arguments`                                 | **`invalid_arguments`**: a ordem do contrato é nome, forma, limite                                                                                                                                                                                      |
| `afterReading`                              | exato; sem diferença de maiúsculas                                | **sem diferença**, como o `when`                                                                                                                                                                                                                        |
| `callId` do determinístico                  | aleatório; volta e posição                                        | `call-<volta>-<posição>`, como o contrato                                                                                                                                                                                                               |
| Liquidação ao receber o `TurnEnded`         | cortar a transmissão nele; esperar ela terminar                   | **esperar**: eventos depois do fim são ignorados; o prazo do roteador limita um adaptador que não termine                                                                                                                                               |

## Lacunas e testes que faltam (qa)

- **Causa da quebra**: o `LoopReport` não a carrega, e a entrada 83 manda o serviço registrá-la. Sem mudar assinatura, quem a registra é o adaptador ou um decorador da `TurnInference`. **Quem orquestra decide** se entra campo no relatório.
- **Laço sem o roteador**: um adaptador que nunca termina só é parado por `interrupted()`.
- `LoopLimits` recusa 0 voltas: a segunda execução do ajuste (entrada 82) sem volta sobrando não pode construir os limites; o serviço confere antes.
- Sem teste: prazo do roteador por volta contra por item; eventos guardados com ferramenta lenta além do prazo; interrupção durante a reserva ou a liquidação; `interrupted()` que já responde na assinatura (a volta ainda é pedida ao adaptador e cancelada); `lastStatus` sem nenhum fim; parte inválida acima do limite; recusas seguidas entre voltas; `PART` sem prazo; `calls`/`parts` em `PART_LIMIT` e em `admitCall` negado; maiúsculas no `when` e no `afterReading`.
- Observabilidade: a lib não tem logger; log, medida e trace se provam no serviço.
- O relatório de decisões fica com quem orquestra.
