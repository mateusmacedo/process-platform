# Pedido ao frontend: duas oscilações do E2E do PR #368

Leia antes `regras-comuns.md` e o log `tmp/time/e2e368-limpo.txt` (itens 5 e 6). Os dois testes passaram na segunda tentativa: descubra a corrida, e não a contorne no teste.

1. `workspace-access.spec.ts:153`: por 5 s o endereço ficou `?quadro=board-second&espaco=ws-e2e`, com os cartões do `board-1` na tela. Hipótese a conferir: duas gravações do endereço (o quadro e o espaço) partem do mesmo endereço lido, e a segunda apaga a primeira.
2. `workspace-switch.spec.ts:294`: depois de recarregar e inserir um bloco, o `voltar` navegou para o espaço 2 **sem perguntar** do rascunho não gravado. Hipóteses a conferir: a guarda do histórico só é armada num efeito depois da alteração, ou perde a posição da entrada depois do `reload`. Para a pessoa, isso é perda de trabalho.

Para cada uma: a causa no código, com arquivo e linha; um teste do Vitest que falha **sempre** antes da correção (ordem das gravações ou do evento forçada, sem relógio); a correção no painel. Se a causa for só do teste, prove com o código e corrija o teste. Diga se a mesma corrida existe em outra tela que grava o endereço.

Seus arquivos: `apps/frontend/backoffice/src` e os dois `*.spec.ts` do e2e. Os vitest de um arquivo por vez você roda pelo `~/.claude/bin/heavy-run`. Retorno: `plans/backend/GH-313-levantamento/retornos/acesso-oscilacoes.md`.
