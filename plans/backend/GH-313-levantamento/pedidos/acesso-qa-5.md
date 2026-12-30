# Pedido ao qa: a lib da tradução e a espera do `run/worker` (passo 3, segunda parte)

Leia antes `acesso-regras.md`, `regras-comuns.md`, `../retornos/acesso-backend-4.md` e as entradas 29, 59 e 61 do relatório da worktree GH-322.

## O que entregar

1. Em `packages/rest-errors/src/test`, a lista "O que o qa deve cobrir em `rest-errors`". Devem dar verde.
2. No `run/worker`, em vermelho, a entrada 29: com o `access` sem responder, a etapa não abre sem candidatos: espera, com intervalo crescente e teto, e abre com os candidatos quando ele volta. A recusa e as outras falhas continuam como hoje. A espera deixa uma linha de log e a medida, e não uma por tentativa.
3. O replay: um histórico gravado antes da mudança continua valendo. Use o que o repositório já tem para isso (procure os testes de replay do `run/worker`); se não houver, diga o que falta.

A proposta do backend está na seção "4.2" do retorno. Ela é uma proposta: se um teste mostrar que não serve, diga.

## Limites, e por quê

- Só `packages/rest-errors/src/test` e `apps/backend/run/worker/src/test`. Uma rodada do Gradle dos cinco serviços está na fila sobre esta worktree: crie arquivos novos completos, sem deixar um existente pela metade.
- Gradle quem roda é quem orquestra.

Retorno: `../retornos/acesso-qa-5.md`, no formato de sempre.
