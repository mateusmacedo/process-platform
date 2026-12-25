# Pedido ao agente `requisitos-179`

Aberto em 24/12/2026, 22:20. Descrição: marcar como atendidos, com a citação do código conferida, os requisitos das fatias F1 (#179), F2 (#180) e F3 (#181) na lista de requisitos da parte 1 da entrega 13.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-179` do checkout principal (branch `feat/GH-179-bpmn-errors`). O código do pacote (erros, escalações e sinais do BPMN, do motor à tela) está pronto, com a esteira verde. Falta o primeiro critério de aceite das três issues: "Os N requisitos da fatia estão em 'atendido' na lista da parte, com a citação do código." Hoje a lista da parte 1 (`plans/backend/13-requisitos/mensagens-sinais-erros.md`) ainda diz "199 requisitos, 148 ausentes, 51 parciais e 0 atendidos".

## Fontes, para ler antes de escrever

1. `plans/backend/13-requisitos/README.md`: como ler uma linha da lista e como as listas foram feitas.
2. O modelo de como um requisito é marcado como atendido: a lista da parte 9, que a outra sessão já atualizou (`plans/backend/13-requisitos/recursos-e-interacao-humana.md`, seção "Atendidos"), e o commit que fez isso (`git log --oneline -5 -- plans/backend/13-requisitos/recursos-e-interacao-humana.md` e `git show <commit> -- plans/backend/13-requisitos/recursos-e-interacao-humana.md`). Siga a mesma forma: onde a linha fica, o que ela ganha, como o cabeçalho e os títulos das seções mudam.
3. O desenho da parte 1 (`plans/backend/13-partes/01-mensagens-sinais-erros.md`): as fatias F1, F2 e F3 (seção "5. Fatias") trazem a lista dos requisitos de cada uma (36, 15 e 8), e a tabela de requisitos do fim do arquivo traz, para cada um, o estado do levantamento e a citação do código de então.
4. O código do pacote, para conferir cada requisito: `git diff --stat origin/main...HEAD -- apps packages` lista o que o pacote criou; os testes de conformidade estão em `packages/process-graph/src/test` (a suíte e o `requirements.tsv`).

## O que fazer

Para cada um dos 59 requisitos das três fatias:

1. Ache, no código que está na worktree, onde o requisito é atendido (motor, validação, execução, contrato ou tela, conforme o requisito) e o teste que o prova. A citação é `arquivo:linha` com o trecho da linha, como no modelo.
2. Se o requisito está atendido por inteiro, mova a linha dele para a seção dos atendidos, na forma do modelo, com a citação.
3. Se o requisito NÃO está atendido por inteiro (falta parte, só existe no motor e não na tela, ou não há teste), NÃO o marque: deixe a linha onde está e liste-o no retorno, com o que falta e onde você olhou. Não escreva código para completar.
4. No fim, acerte as contagens do cabeçalho e dos títulos das seções da lista.

Confira também se o desenho da parte 1 e o plano (`plans/backend/13-catalogo-de-nos-bpmn.md`) repetem essas contagens ou o estado desses requisitos; NÃO edite esses dois arquivos: diga no retorno a linha e o texto que mudaria.

## Regras

- Arquivo que você pode alterar: só `plans/backend/13-requisitos/mensagens-sinais-erros.md` e o seu retorno. Se algum dos 59 requisitos estiver na lista de outra parte, não edite: diga no retorno.
- Nada deduzido nem suposto: cada requisito marcado tem a citação conferida por leitura do arquivo, na linha citada; o que não conferir, não marque.
- NÃO rode gradle, nx, pnpm, build nem teste. NÃO abra subagentes. NÃO faça commit, push nem PR; não crie nem edite issue.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`.
- Texto em PT-BR com acentuação correta; nenhum caminho da máquina (o caminho do checkout) no documento; nenhuma menção a IA, assistente, agente ou ferramenta de geração.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-179-requisitos.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada fatia concluída. O retorno traz: por fatia, quantos requisitos foram marcados e quais não foram, com o motivo de cada um; as contagens novas da lista; cada decisão com opções, escolhida, porquê e fonte; o que o desenho e o plano repetem e mudaria; e o que não foi conferido. Devolva um resumo de até 20 linhas com o caminho do retorno.
