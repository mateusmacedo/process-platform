# Pedido ao backend: núcleo da operação assistida, acertos do 1.4.4 (#276)

Objetivo: o "antes" mostrado à pessoa ser verdadeiro, e a prova do que nunca sai para o fornecedor cobrir todos os casos.

Pasta de trabalho: `.claude/worktrees/GH-276`. Valem as `regras-comuns.md`, trocando a pasta. Escrita: `apps/backend/assistance/core/src/**`, com os testes. Leia o `../retornos/backend-276-nucleo.md` inteiro e as entradas 48, 68, 69, 71 e 75 do relatório da GH-275.

1. **Candidatos no "antes"**: um bloco sem responsável fixo e com candidatos aparece hoje como se ninguém respondesse por ele. O `before` passa a trazer os candidatos, com o mesmo tratamento do responsável: guardados só para a revisão, nunca enviados. O "depois" diz o que acontece com eles quando a proposta define um responsável: confira a regra no `process` (`CandidateRules`, `StepBlocks`) e cite `arquivo:linha`.
2. **Prova do que não sai**: um teste percorre **todas** as intenções, com e sem seleção, com valores reconhecíveis em responsável, candidatos, regra de exibição, prazo, valor inicial, conferência por API, raias e declarações, e procura cada valor no texto inteiro do pedido ao fornecedor. A única exceção é a regra de exibição no `editField` do próprio campo.
3. **Lista do que sai**: confirme que o `ModelInput` monta o pedido só com campos escolhidos, e nunca copiando o bloco e retirando campos. Se copiar, inverta. Com isso, a separação do recorte por nome próprio deixa de ser necessária: diga no retorno.

Acrescente a seção "Acertos do 1.4.4" ao mesmo arquivo de retorno, com os comandos do Gradle a rodar.
