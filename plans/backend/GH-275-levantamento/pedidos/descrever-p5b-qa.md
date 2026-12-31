# Pedido P5b: testes que faltam em "Descrever processo" (#278, qa)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 3, 4 e 7), `../retornos/descrever-p2-backend.md` e `../retornos/descrever-p5-frontend.md`, e o código que eles citam.

## Entregar

1. Painel (`apps/frontend/backoffice/src`), em specs NOVOS ao lado do código: os casos da seção "Sem teste" do retorno do P5. O outro agente escreve as telas em `processos/description/*.tsx`: não toque nelas nem em `description-screen.spec.tsx`.
2. Um teste que falha hoje: rascunho da versão 1 com bloco Esperar (`timerMode`, `duration`, `until`) e evento de borda (`exceptionTrigger`, `timeout`) não tem propriedade desconhecida (entrada 115 do relatório). E um que passa: as mesmas chaves num bloco de outro tipo continuam acusadas.
3. Serviço (`apps/backend/assistance/**/src/test`), em classes novas: dois `setDefaultBranch` na mesma decisão; `document: null` explícito igual a ausente no resumo do pedido repetido; sugestão que some entre a leitura e a escrita do desfecho (404). Este Java você não roda: diga no retorno.
4. Sabote cada proteção do painel que os testes novos cobrem (uma por vez, com cópia em `/tmp/claude-backups`) e confira que o teste cai. Restaure e confira com `cmp`.

## Regras

- Nenhum código de produção muda. Defeito encontrado vai no retorno, com o teste que o mostra.
- Um arquivo do Vitest por chamada, por `~/.claude/bin/heavy-run`. Nada de `tsc`, `nx`, Gradle, `javac`, build, e2e, commit, `git add`, `stash` ou subagente.
- Retorno em `../retornos/descrever-p5b-qa.md`, gravado antes de encerrar.
