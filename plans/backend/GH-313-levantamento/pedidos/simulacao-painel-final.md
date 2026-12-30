# Pedido: pacote 2, acabamento do painel (tipos, sabotagens e texto)

Leia antes `regras-comuns.md` e os retornos `simulacao-frontend-2.md` e `simulacao-qa-5.md`. Neste pedido você é dono de `apps/frontend/backoffice` e `apps/frontend/backoffice-e2e` inteiros, código e testes.

1. **Tipos**: o `typecheck` do painel falha em vários specs (chave ausente, dublê incompleto, atribuição a campo só de leitura). Conserte na causa, sem `any`, sem `as unknown as` e sem afrouxar o tipo de produção; se vários specs precisam do mesmo dublê, use o que já existe em `shared`. Você **pode** rodar o typecheck, só por este comando, que passa pela trava única:

   ```bash
   cd /home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-326 && PAINEIS=GH-353 zsh tmp/time/pesado.sh "zsh $PWD/tmp/time/paineis.sh"
   ```

   Ele roda também o Biome com correção nos arquivos alterados. Junte as correções e rode poucas vezes.
2. **Texto do `412` de um conjunto de exemplo**: diz que o processo mudou; tem de falar do conjunto e dizer que a lista foi relida. Com teste.
3. **`shared/api/sample-set-fake.ts`**: a exclusão recusada não apaga, e a revisão é conferida na exclusão, como no serviço.
4. **Sabotagens**: rode cada linha da tabela "Sabotagem que derruba cada prova" do `simulacao-qa-5.md`, uma por vez: guarde uma cópia do arquivo, mude, rode só o spec da linha, restaure da cópia e confira com `cmp`. Relate por linha: caiu ou não caiu. Onde não cair, o teste não prova: melhore-o.
5. **e2e**: rode o `tsc --noEmit -p tsconfig.json` do `backoffice-e2e` pela mesma trava (`zsh tmp/time/pesado.sh "cd <worktree>/apps/frontend/backoffice-e2e && ../../../node_modules/.bin/tsc --noEmit -p tsconfig.json"`) e conserte o que aparecer. Os contratos do `run` e do `task` já foram regravados com a chave: se o `requiringKey` virou redundante, tire-o.

Vitest de um arquivo por vez, pelo `~/.claude/bin/heavy-run`. Retorno: `../retornos/simulacao-painel-final.md`.
