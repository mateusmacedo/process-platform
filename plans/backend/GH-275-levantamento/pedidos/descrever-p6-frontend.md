# Pedido P6: telas de "Descrever processo" (#278, frontend)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md`, `../levantamento-editor.md`, `../retornos/descrever-p0b-frontend.md`, `../retornos/descrever-p5-frontend.md`, `../retornos/descrever-p4-qa.md`, os `AGENTS.md` do `backoffice` e de `apps/frontend` e as skills `skill-react-best-practices` e `skill-react-component-structure`.

## Entregar

- As telas da seção 3 e 4 nos arquivos do passo P6 da seção 8, até os testes de tela do qa passarem.
- O fluxo aparece à medida que o agente devolve: bloco, ligação e parâmetros, um a um. Nunca tudo de uma vez, nem quando várias partes chegam juntas.
- Bloco na tela não se move; o foco e a posição da tela não mudam sozinhos; `prefers-reduced-motion` respeitado; o leitor de tela recebe resumos, e não uma frase por parte.
- Estados: pensando, chegando, pausado, parado com o que existe, perguntas, pronto, recusado, falhou, obsoleto, sem permissão, chave desligada, limite do mês.

## Regras

- Não mude teste. Defeito de teste vai no retorno.
- Um arquivo do Vitest por chamada, pelo `heavy-run`. Nada de `tsc`, `nx`, build, e2e, commit, `git add` ou subagente. Biome pelo `heavy-run`.
- Retorno em `../retornos/descrever-p6-frontend.md`, com cada estado e o arquivo dele, gravado antes de encerrar.
