# Pedido: testes de unidade do painel (#379)

Objetivo: escrever os testes de unidade do painel que faltam para provar critérios da operação assistida já implementados.

## Itens

1. #278.3: na prévia de Descrever processo, escolher o responsável, aplicar e conferir os candidatos no rascunho. Hoje a ligação entre o seletor e o aplicar não é exercitada.
2. #278.9: a tela de Descrever processo com o fornecedor fora do ar.
3. #279.2: trocar o operador de uma condição num documento que tem outra regra de ramo e um campo com `visibleWhen`, e comparar o documento: só o operador muda.
4. #279.3: desfazer e refazer a mudança e comparar o documento inteiro, e não só a condição.
5. #280.6: na tabela de expectativas, a linha com falha do serviço (`failure`) e a que não chega à decisão (`limit`).

## Arquivos

Só `*.spec.ts` e `*.spec.tsx` em `apps/frontend/backoffice/src/app/(painel)/processos/`, novos ou existentes. Nenhum arquivo de produção.

Pode rodar um arquivo do Vitest por vez, pelo `heavy-run`: `~/.claude/bin/heavy-run 'cd apps/frontend/backoffice && pnpm exec vitest run <arquivo> --maxWorkers=2'`. Cada item precisa ter rodado e passado, menos o que revelar defeito.

## Regras

- Worktree: `.claude/worktrees/GH-379`, branch `test/GH-379-missing-proofs`. Escreva só nos arquivos da sua lista. Outro agente e quem orquestra editam os demais.
- Leia antes o critério e as provas existentes em `plans/backend/GH-275-levantamento/prova-por-criterio.md`, e o teste vizinho, para seguir o mesmo estilo e reaproveitar os apoios.
- Teste que falha por defeito do produto: não mude o produto nem adapte o teste. Pare naquele item, deixe o teste escrito e relate o defeito com arquivo e linha. Quem orquestra decide a correção.
- Não rode Gradle, Nx, `tsc`, build, e2e, Playwright, a suíte inteira nem Docker, e não chame o ambiente local: a validação pesada é uma por vez na máquina, e o ambiente está em uso por outra sessão. Se um item só se prova assim, escreva o teste e diga no retorno que ele não rodou. Não chegue ao mesmo resultado por outro caminho.
- Sem commit, sem push, sem `git stash` e sem subagente.
- Comentário só acima da declaração e só para o porquê. `interface` nomeada para props, sem `any`, sem ternário aninhado. Nomes de teste no idioma do arquivo vizinho.
- Formate só os seus arquivos: `pnpm exec biome check --write <arquivos>`.
- O shell é zsh: aspas em padrões e em caminhos com parênteses. Saída acima de uns 4 KB vem cortada: leia em pedaços.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite. Encerre o turno só com o retorno final.

## Retorno

Em português, até 40 linhas: por item, o teste (arquivo e nome), o que ele prova, se rodou e o resultado; defeitos achados; decisões, cada uma com as opções, a escolhida e o porquê; a lista de arquivos alterados.
