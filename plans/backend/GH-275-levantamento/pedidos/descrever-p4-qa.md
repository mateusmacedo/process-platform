# Pedido P4: testes do painel de "Descrever processo" (#278, qa)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 3, 4, 6 e 7), `../levantamento-editor.md`, `../retornos/descrever-p0a-backend.md`, `../retornos/descrever-p0b-frontend.md`, os `AGENTS.md` do `backoffice` e os testes vizinhos.

## Entregar (vermelho primeiro)

- `apps/frontend/backoffice/src/app/(painel)/processos/description/**/*.spec.ts(x)`, `shared/api/assistance-*.spec.ts`, `use-document-history.spec.tsx` e o que o desenho citar de `catalog-dialogs`: os casos da tabela 7.2 que são da tela.
- Provas que não podem faltar: `materialize` igual na prévia e no aplicar; **a posição de um bloco não muda depois que ele aparece**; foco parado enquanto as partes chegam; pausar congela só a exibição; parar oferece "ficar com o que existe"; um passo só no histórico; descartar não muda nem grava; resposta obsoleta depois de editar, desfazer e arrastar; duas instâncias; responsável pendente com `candidates: []` que sobrevive a salvar e reabrir; documento da versão 1 e com listas vazias não bloqueia.
- Para cada teste, a sabotagem de uma linha que o derruba, em tabela.

## Regras

- Papel e nome acessível nos seletores; relógio falso para os 250 ms; sem `sleep`.
- Um arquivo do Vitest por chamada, pelo `heavy-run`. Nada de `tsc`, `nx`, build, e2e, commit, `git add` ou subagente. Biome: `~/.claude/bin/heavy-run 'pnpm biome check --write <arquivos>'`.
- Não toque em código de produção. Retorno em `../retornos/descrever-p4-qa.md`, gravado antes de encerrar.
- **Muda o retorno do P0b** (entrada 112 do relatório): tarefa ou aprovação nova sem `setAssignee` também sai com `candidates: []` e `pending` `{kind:'assignee', ref, text:''}`.
- As assinaturas planejadas do P5 (`resolveSuggestion`, `editorChange`, `revisionNumber`) valem para os testes. O ritmo de 250 ms é testado na tela, com relógio falso.
