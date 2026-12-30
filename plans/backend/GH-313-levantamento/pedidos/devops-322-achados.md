# Pedido ao devops: achados M6 e B9 do revisor (#322)

Leia antes `regras-comuns.md`, `../retornos/revisor-pacote-1.md` (M6 e B9), a seção 5 de `../desenho-pacote-1.md` e o guia `docs/guides/observabilidade-de-recurso-novo.md`. Worktree `GH-322`.

## O que fazer

1. **M6**: gráfico de `DeletedWorkspaceRefusals` e de `WorkspaceStatusUnavailable`, por `effect`, nos painéis `integrations` e `board` da pilha local, no padrão dos gráficos vizinhos. Confira no código Java o nome, o namespace e as dimensões que cada serviço emite, e não pelo desenho. Se o painel do `run` também recebe a medida e já existe, inclua. Acrescente aos guias de observabilidade onde ver cada um.
2. **B9**: `tools/ai/check-workspace-deletion.mjs` hoje aceita como prova de consumo o tipo do evento escrito em qualquer arquivo de produção, e uma constante sem uso passa. Escreva primeiro o teste com esse caso, veja falhar, e então exija que o tipo seja tratado no código do consumidor. Os serviços de hoje continuam passando.

## Limites, e por quê

Só `infra/**`, `tools/**` com os testes próprios e `docs/guides/**`. Os containers do Floci ficam parados: não suba nem aplique nada, porque a conferência no ambiente acontece uma vez, no fim da entrega.

## Validação

Um arquivo do Vitest por vez, pelo `~/.claude/bin/heavy-run`, e a checagem que o repositório tiver para os painéis.

## Retorno

`../retornos/devops-322-achados.md`: arquivos, a fonte de cada nome de medida, as decisões com opções, os testes com a saída real (antes e depois) e o que não foi conferido.
