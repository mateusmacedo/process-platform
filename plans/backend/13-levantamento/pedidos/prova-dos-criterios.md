# Pedido: a prova de cada critério das issues de apoio da entrega 13

Data: 27/12/2026. Agente de leitura: não altera código, não comenta em issue, não marca caixa e não abre outro agente.

## Objetivo

As issues abaixo já estão fechadas, com o código na `main`, mas os critérios de aceite delas continuam com a caixa vazia (`- [ ]`). Para cada critério, dizer se ele está provado na `main` e onde está a prova. A entrega só fecha com cada item provado (rule `.agents/rules/scope-confirmation.md`).

Issues: #152, #153, #154, #155, #186, #224, #225, #226, #228, #231, #232, #234, #235, #236, #238, #239, #241, #242, #244 e #245.

## De onde tirar

- O texto das issues, já baixado: `/tmp/claude-1000/s/256151452195/scratchpad/issues23.json` (número da issue para o corpo). Só valem os critérios com `- [ ]`.
- O código: a worktree `.claude/worktrees/GH-234`, que está na `f3888b023` da `main`. Só leitura. Não leia a worktree GH-185: ela tem mudanças que ainda não estão na `main`.
- O PR que fechou cada issue: `gh pr list -R mateusmacedo/process-platform --state merged --search "<n> in:body" --json number,title,mergedAt`, e o corpo dele com `gh pr view <n> -R mateusmacedo/process-platform --json body`. O corpo do PR serve para achar o lugar; a prova é o código, o teste, a configuração ou a saída do CI.
- As decisões: `plans/backend/13-relatorio-de-decisoes.md` (grande: procure pelo número da issue com `rg`, sem ler inteiro).

## Como julgar cada critério

- **Provado**: existe o teste, o código, o arquivo ou o passo do CI que o cumpre. Cite `caminho:linha` e, no teste, o nome dele. Abra o arquivo e confira que a linha diz mesmo o que o critério pede.
- **Esteira** (checks verdes, Sonar em A): cite só o PR; quem orquestra confere os checks por programa.
- **Floci** (só se prova rodando no ambiente local): diga o que teria de ser visto e em que tela ou comando.
- **Sem prova**: diga o que falta, em uma frase. Não force a prova: critério em dúvida fica aqui, com a dúvida escrita.
- **Mudou de forma**: o critério foi trocado por decisão registrada. Cite a entrada do relatório pelo título.

## Limites

- Não rode Gradle, Nx, Vitest, Playwright, build nem lint: a máquina está com a conferência em andamento. Só `rg`, `sed`, `git log`, `git show` e `gh` de leitura.
- Não use o Serena. Não escreva fora do arquivo de retorno.

## Retorno

Grave em `.claude/worktrees/GH-185/plans/backend/13-levantamento/retornos/retorno-prova-dos-criterios.md`, em português, com uma tabela por issue: número do critério na ordem da issue, situação (`provado`, `esteira`, `floci`, `sem prova` ou `mudou`), prova. No fim, a lista só dos `sem prova`, `floci` e `mudou`. Grave uma issue por vez, para nada se perder se você parar no meio.

Na mensagem final, até 30 linhas: a contagem por situação e a lista dos `sem prova`.

Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.
