# Retorno: provas e2e da operação assistida (#379)

Nenhum e2e rodou. Só `biome check` nos arquivos alterados (sem pendências). Tipos não conferidos; o e2e usa serviços simulados e não prova o serviço real. Testes em `apps/frontend/backoffice-e2e/src/`.

## Por item

1. #275.5 e #282.3: `process-assistance-disabled.spec.ts`, "o rascunho aceito e a versão publicada continuam iguais". Aplica a regra, grava, publica, desliga a chave, recarrega: o comando some, a condição continua, rascunho e versões guardados são iguais e não há gravação no `process`.
2. #278.9: `process-description.spec.ts`, "com o limite de gasto atingido, o pedido é recusado com o motivo, sem nada no rascunho" (409 `spend_limit_reached`) e "com o fornecedor fora do ar, mostra o motivo, sem nada no rascunho, e deixa tentar de novo".
3. #281.9, cartão (`process-card-explanation.spec.ts`): "cartão sem execução: diz que ainda não há registros dela", "com a explicação indisponível, diz o motivo e oferece tentar de novo" (503) e "com o serviço em erro, diz que não explicou e a nova tentativa traz o caminho" (500).
   Tarefa (`process-task-field-help.spec.ts`): "erro na resposta: ...", "fornecedor fora do ar: mostra o motivo, e a tarefa segue à mão" e "limite de gasto atingido: o pedido é recusado com o motivo, e a tarefa segue à mão".
4. #280.6: `process-expectations.spec.ts`, "com o serviço de simulação em falha, cada linha diz o motivo e a nova rodada traz os resultados".
5. #279.5: `process-assisted-rules.spec.ts`, "dado inexistente: recusa mostrando os dados disponíveis, e a regra não muda".

## Lacunas e defeitos

- Nenhum defeito confirmado (nada rodou).
- "Limite atingido" não existe na explicação do cartão: `ExplainPath` não usa inferência nem gasto, e `refusalOf` (`path-explanation.tsx`) não tem esse estado. "Fornecedor fora do ar" também não; o mais próximo é o 503. O critério #281.9 precisa de decisão sobre isso.
- #279.5: a mensagem não nomeia o dado que falta (já apontado no levantamento).

## Decisões

- "Limite atingido": opções `429 too_many_suggestions`, falha durante a resposta, ou `409` de teto no pedido. Escolhido o `409`: o pedido fala em gasto, e com o teto cheio o serviço recusa já no pedido (`RequestSuggestion`, `requireRoom`).
- Como o falso recusa: opt-in novo ou o gasto já semeado. Escolhido o gasto semeado (`committed >= limit`, como `isExhausted()`); o padrão não muda.
- Desligar a chave: pela tela (fixture `access`, outro espaço) ou `changeElsewhere`. Escolhido `changeElsewhere`; a tela de desligar já tem `assistance-settings.spec.ts`.
- Falha 500 (cartão e simulação): falha no falso ou `mockScenario`. Escolhido `mockScenario`, que já existe. Para o 503 do cartão, opt-in `loseExplanation`.
- Casos novos em spec nova ou existente: existentes, para reaproveitar os ajudantes sem extrair.

## Pendências de quem orquestra

- `AGENTS.md` do e2e (fora da minha lista): descrever `loseExplanation` e a recusa por gasto cheio.
- Acima de ~300 linhas: `process-task-field-help.spec.ts` (396), `process-assisted-rules.spec.ts` (378), `process-card-explanation.spec.ts` (318). `processWrites` ficou duplicado entre duas specs.

## Arquivos alterados (projeto backoffice-e2e)

- `src/process-assistance-disabled.spec.ts` (novo)
- `src/process-assisted-rules.spec.ts`
- `src/process-card-explanation.spec.ts`
- `src/process-description.spec.ts`
- `src/process-expectations.spec.ts`
- `src/process-task-field-help.spec.ts`
- `src/support/assistance-service/assistance-world.ts`
- `src/support/assistance-service/suggestion-handlers.ts`
