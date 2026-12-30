# Pedido ao qa: a desativação repetida sem permissão (entradas 56 e 58)

Faça depois de gravar o retorno do passo 3. Leia `../retornos/acesso-backend-3.md` ("Para o qa" e "Pendências") e as entradas 56 e 58 do relatório da worktree GH-322.

## O que entregar

No `RevokedPermissionReplayTest` (`access/core`), os itens 1 a 3 de "Para o qa": nenhum passo no provedor na repetição de quem perdeu a administração, o mesmo na corrida perdida, e a resposta guardada que sai com o alvo já apagado por outra pessoa. Devem dar verde.

Em `apps/backend/access/src/test`, pela REST: a repetição que pula os passos do provedor deixa uma linha de log própria, com a operação e o motivo, sem nome, e-mail nem identificador de pessoa; a repetição de quem ainda administra não a deixa. Nasce vermelho.

## Limites

Só testes do `access`. Gradle quem roda é quem orquestra. Retorno: `../retornos/acesso-qa-4.md`, no mesmo formato.

## Também: `AccessPeople` (entrada 59)

No `board` e no `task`, atribuir um cartão ou uma tarefa com o `access` fora do ar responde `503 access_unavailable`, com sessão recusada responde `401`, e `403` de corpo ilegível responde `403 forbidden` (este último em `AccessFailureRoutesTest` do `task`). Nascem vermelhos.
