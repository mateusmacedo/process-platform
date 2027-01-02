# Pedido ao agente papel-395 (issue #395)

Worktree: `.claude/worktrees/GH-275`, branch `feat/GH-392-instruct-open-process`. Use caminhos absolutos: o diretório da sessão muda sozinho.

## Objetivo

No editor de processos do painel, o campo "Papel responsável" (e "Papel aprovador", na aprovação) deixa de ser texto livre e vira uma seleção com os papéis do espaço. Leia a issue com `gh issue view 395 -R mateusmacedo/process-platform`.

## O que já se sabe

Pasta base: `apps/frontend/backoffice/src/app/(painel)/processos/`.

- O campo livre é o `RoleField`, em `properties/block-fields.tsx` (perto da linha 132). Com raias, o papel vem da raia e isso não muda.
- A seleção de papéis já existe em `properties/assignee-field.tsx`: `ChosenAssigneeSelect`, `useWorkspaceDirectory` e os textos de carregando, vazia, indisponível e valor fora da lista. Reaproveite; não crie outra leitura de papéis.
- `role` grava o **nome** do papel, e não o identificador. `nodes/node-details.ts`, `model/search.ts`, as raias (`properties/lanes-editor.tsx`, `LaneRules.java`) e a validação do serviço leem esse nome. Mantenha o formato gravado: o valor da opção é o nome.
- O valor antigo sem papel correspondente continua visível, identificado como não encontrado no espaço, e não se perde ao abrir nem ao salvar.

## Arquivos que são seus

- `properties/block-fields.tsx` e o teste dele
- `properties/assignee-field.tsx` e o teste dele, só se precisar extrair algo para reaproveitar
- arquivo novo em `properties/` para o campo, com teste
- testes do painel que preenchiam o papel como texto livre
- em `apps/frontend/backoffice-e2e/src/`, só os roteiros que preenchem "Papel responsável" ou "Papel aprovador"

Não toque em `description/`, `process-editor.tsx`, `process-switcher.tsx`, `apps/backend/`, `packages/` nem `plans/`, fora o arquivo de retorno: quem orquestra edita esses agora. Se precisar de um deles, pare e diga no retorno.

## Restrições, com o motivo

- Não rode Gradle, `nx`, `tsc`, build, e2e nem a suíte inteira: a máquina só aguenta uma validação pesada por vez, e quem orquestra a roda. Pode rodar um arquivo do Vitest por vez, com `~/.claude/bin/heavy-run`, a partir de `apps/frontend/backoffice`.
- Não use outro caminho para chegar ao mesmo resultado de um comando proibido. Se esbarrar numa restrição, pare e diga o que precisa.
- Não faça commit, push, `git stash` nem troca de branch. Não apague arquivo com `rm`: use `trash`.
- Não abra outro agente.
- Comentário só acima da declaração, com `WHY:` ou `NOTE:`, e só quando o nome não basta. Código e nomes de teste em inglês; texto da tela em português com acentos.
- Nada específico de um processo de exemplo: o campo vale para qualquer processo.
- Leia antes `apps/frontend/backoffice/AGENTS.md` e as rules que ele aponta.
- Espere tarefas dentro do seu turno, com comando bloqueante e tempo limite. Encerre o turno só com o retorno gravado.

## Pronto quando

- O campo lista os papéis do espaço, sem texto livre; mostra carregando, vazia e falha de leitura; funciona só com o teclado e tem nome acessível.
- O valor antigo aparece identificado e é preservado.
- Há teste para cada um desses casos, e os arquivos de teste que você alterou passam.

## Retorno

Grave em `plans/backend/GH-275-levantamento/retornos/papel-395.md`: arquivos alterados, cada decisão com as opções, a escolhida e o porquê, os testes rodados com o resultado e o que não foi testado. Na mensagem final, só um resumo de até 40 linhas, em português, com o caminho do retorno.
