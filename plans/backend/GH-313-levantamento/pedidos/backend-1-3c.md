# Pedido ao backend: recusa da exclusão inválida e andamento no board (passo 1.3)

Leia antes `regras-comuns.md`. Worktree: `.claude/worktrees/GH-322`.

## O vermelho, já provado pelo Gradle (30/12/2026, `tmp/time/rodada3.log`)

- `refusesEveryInvalidDeletionWithoutAnyEffect` falha com `other-origin.json` e `version-zero.json` em `InboxHandlerTest` (integration-consumer), `InboxCommandsWorkspaceDeletedTest` (board-consumer) e `WorkspaceDeletedRouteTest` (run-worker): os três consumidores aceitam o evento que o contrato `packages/contracts/schemas/workspace.deleted.v1.json` proíbe.
- `InboxCommandsWorkspaceDeletedTest.logsTheProgressOfTheDeletionThatFailed`: o `board` não escreve o andamento quando o desligamento falha no meio (desenho-pacote-1.md, linha 234).

## O que fazer

1. **Origem e versão**, nos três consumidores: `workspace.deleted.v1` só vale com `origin` igual a `access` e `aggregateVersion` inteiro maior ou igual a 1. O resto é mensagem malformada, pelo caminho que cada consumidor já usa (volta à fila e vai para a DLQ, com log), sem nenhum efeito. No `run-worker`, o `InboxMessage` ainda não leva os dois campos; no `board`, a versão ausente ou negativa vira 0, então confira que ela é recusada. Não mude a leitura dos outros tipos de evento.
2. **Andamento no `board`**: linha `Workspace shutdown progressed workspaceId=... disabled=...`, INFO, a cada entrega, também na que falha, com a contagem do que foi mesmo desligado. Copie o padrão do `integration`: `ShutDownWorkspace.Progress` e `InboxHandler.shutDownWorkspace`.
3. **Construtores curtos** que deixam o desligamento ou a marca nulos (lista em `../retornos/qa-1-3.md`): `InboxHandler` sem `ShutDownWorkspace`, `WorkspaceDeletedRoute` sem `WorkspaceClosures` e os equivalentes do `board`. Remova os de produção: a dependência é obrigatória, e o `if (closures == null)` sai junto. Se um teste usa o construtor curto, não edite o teste: liste-o no retorno, com a linha.

4. **Os outros construtores curtos de produção** (achado A3 de `../retornos/revisor-pacote-1.md`, com a lista de arquivos e linhas): os que caem em `DeletedWorkspaces.none()`. Remova todos do `src/main`: a conferência é obrigatória, e quem não a passa não compila. Não edite os testes que os usam: liste cada um, com a linha e a chamada nova, para o qa adaptar. `DeletedWorkspaces.none()` sai de produção se nada mais a usar.
5. **Comentários falsos ou soltos**: B2, B3, B4 e B5 da mesma revisão. Corrija o texto ou remova-o.

Os achados M1 a M5 e B1 não entram agora: recebem o teste antes, num pedido seguinte.

## Arquivos

Só `src/main` de `apps/backend/integration` (com `core` e `consumer`), `apps/backend/board` (com `core` e `consumer`), `apps/backend/run/core`, `apps/backend/run/worker` e `packages/integration-persistence`. Teste não se edita, nem para passar.

## Limites, e por quê

- Você não roda Gradle, e não compila Java por outro caminho (`javac`, JUnit, `java`). A máquina aguenta uma validação pesada por vez, e só a rodada do Gradle usa a configuração do projeto: o resultado de fora dele não prova nada. Em 30/12 dois agentes fizeram isso, e o trabalho teve de ser refeito. Escreva, diga que não rodou e peça a rodada.
- Esbarrou numa restrição: pare e leve a quem orquestra. Seus comandos são conferidos no registro.

## Retorno

`../retornos/backend-1-3c.md`: arquivos alterados, cada decisão com opções, escolhida e porquê, o que não foi testado, os testes a adaptar e a sabotagem que prova cada proteção (arquivo, linha, troca e teste que falha).
