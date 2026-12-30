# Pedido ao frontend: passo 1.8, segunda rodada do painel da operação assistida

Leia antes: `regras-comuns.md`; a entrada 99 do relatório; os retornos `frontend-276.md` e `backend-276-contrato.md`; o contrato `apps/backend/assistance/openapi/openapi.yaml`. Você é dono de `apps/frontend/backoffice` inteiro nesta worktree, código e testes de unidade.

1. **Cartão**: o teto e o gasto do mês, com barra e texto (o percentual não depende só da cor), aviso acima de 80%, e o que mostrar quando o gasto não vier. Só quem tem `workspace:manage` recebe esses campos (entrada 100); para os demais eles vêm ausentes, e o cartão não mostra a área nem um erro.
2. **Desligar com a lista de pedidos indisponível**: não bloqueia. A confirmação diz que pode haver pedidos em andamento e que eles param.
3. **Partes uma a uma**: quando uma leitura traz várias partes, o gancho as entrega em ordem, uma a uma, com intervalo curto (proponha o valor) e um limite de tempo total para alcançar o que já chegou, acelerando quando a fila cresce. O desfecho final só aparece depois da última parte. Cancelar, parar, sair da tela e pausar funcionam no meio da fila, sem temporizador vazando. Com `prefers-reduced-motion`, continua gradual, sem animação (a animação é da tela).
4. **Etapas**: use a etapa, a revisão e o prazo do contrato novo no lugar do que foi derivado; o texto do anúncio diz a etapa real.
5. **Mutações**: rode as que o seu antecessor marcou como "não conferidas" e as dos itens acima, uma por vez, restaurando de uma cópia e conferindo com `cmp`. Onde o teste não cair, melhore o teste.
6. O README do painel.

Fluxo vermelho, verde, refatoração. Vitest de um arquivo por vez, pelo `~/.claude/bin/heavy-run`. O typecheck e o Biome, só por este comando, que passa pela trava única (junte as correções e rode poucas vezes):

```bash
cd <worktrees>/GH-326 && PAINEIS=GH-276 zsh tmp/time/pesado.sh "zsh $PWD/tmp/time/paineis.sh"
```

Retorno: `../retornos/frontend-276-2.md`.
