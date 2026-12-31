# Pedido: testes e2e da operação assistida (#379)

Objetivo: escrever os e2e que faltam para provar critérios da operação assistida já implementados. O e2e simula o BFF no navegador, com conferência contra o OpenAPI.

## Itens

1. #275.5 e #282.3: aplicar uma proposta ao rascunho e ter um processo publicado, desligar a chave do espaço e conferir que o rascunho aceito e a versão publicada continuam iguais, comparando o conteúdo guardado antes e depois.
2. #278.9: Descrever processo com o limite de gasto atingido e com o fornecedor fora do ar.
3. #281.9: a explicação do cartão sem registros, com erro, com limite atingido e com fornecedor fora do ar; e a ajuda no campo da tarefa com erro, limite atingido e fornecedor fora do ar.
4. #280.6: expectativas com falha do serviço de simulação.
5. #279.5: pedido de regra que cita um dado inexistente: a recusa aparece com os dados disponíveis, e nada muda na regra.

## Arquivos

Só `apps/frontend/backoffice-e2e/src/`: specs `process-*.spec.ts` (novas ou existentes) e, se preciso, os apoios da operação assistida em `src/support/`. Mudança em apoio não pode alterar o que as specs existentes recebem por padrão. Leia o `AGENTS.md` do projeto e siga os textos exatos das telas, lidos no código do painel.

Estes testes não rodam na sua mão: quem orquestra os roda. Por isso confira cada seletor e cada texto no código da tela, e os corpos simulados no OpenAPI do serviço.

## Regras

- Worktree: `.claude/worktrees/GH-379` (caminho absoluto `.claude/worktrees/GH-379`), branch `test/GH-379-missing-proofs`. Escreva só nos arquivos da sua lista. Outro agente e quem orquestra editam os demais.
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
