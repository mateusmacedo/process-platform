# Pedido ao revisor independente: espaço de trabalho ativo (#365)

Você não participou da construção. Leia antes `regras-comuns.md`, a issue (`gh issue view 365 -R mateusmacedo/process-platform`), os `AGENTS.md` da raiz, de `apps/frontend` e do painel, e a rule `login-required`.

O alvo é a diferença entre `origin/main` e a árvore da worktree `GH-365` (`git -C .claude/worktrees/GH-365 diff origin/main`). Os retornos `frontend-365-1.md`, `frontend-365-1b.md`, `qa-365-1.md` e `qa-365-2.md` dizem o que os autores afirmam: confira no código, e não os tome como prova.

## Perguntas

1. Cada critério da issue está cumprido? Para cada um: código, teste e o que falta.
2. Algum caminho mostra ou pede dado de um espaço que não é o do endereço: troca rápida, resposta atrasada, duas abas, voltar e avançar, recarga, link colado, aba duplicada, perda de acesso, saída e entrada de outra pessoa na mesma aba?
3. A alteração não salva se perde em algum caminho sem aviso? O aviso prende a pessoa em algum?
4. `history-position.ts` e `history-switch-guard.tsx` contra o roteador do Next instalado: a ordem dos ouvintes, `pushState` e `replaceState` do roteador, âncoras, `bfcache` e navegação para fora do painel. Leia o código do Next em `node_modules`, e cite.
5. Teclado, leitor de tela e foco no menu, no diálogo, na recusa e no rodapé.
6. Os testes provam ou só passam? Aponte cada afirmação frouxa e a sabotagem que ela não pegaria.
7. O que a issue pede de observabilidade e de documentação está feito?

## Limites, e por quê

Só leitura: você julga, e quem corrige é outro, para o julgamento não virar defesa do próprio código. Não rode testes pesados nem altere arquivo, nem para sabotar: descreva a sabotagem e quem orquestra executa.

## Retorno

`../retornos/revisor-365.md`: achados por gravidade (alto, médio, baixo), cada um com arquivo, linha, o cenário concreto que falha e a correção sugerida; a tabela dos critérios; as sabotagens a rodar; o que não foi conferido.
