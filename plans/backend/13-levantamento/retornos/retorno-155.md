# Retorno: GH-155 (worktree .claude/worktrees/GH-155)

Sem commit, push, PR ou issue.

## Decisões

### 1. Como o arranjo lê a largura medida

- Opções: (a) interface local `MeasuredNode extends GraphNode` em `auto-layout.ts`; (b) campo `measured` em `GraphNode` (`blocks.ts`, fora da lista); (c) passar mapa de larguras pelo chamador (mexe em `structure-commands.ts` e `use-run-levels.ts`, fora da lista).
- Escolhida: (a). Por quê: não altera chamador nem importa o React Flow. O editor e o visualizador já passam os nós com `measured` (o `changes.applyTo` de `use-document-history.ts` e `use-run-levels.ts` grava a medida; `process-graph.ts` já lê `node.measured?.width`).

### 2. O que é "coluna"

- Opções: (a) coluna por raia e posição na linha, com a largura do bloco mais largo em qualquer camada, e o bloco no meio da coluna; (b) cada linha empacota com as próprias larguras.
- Escolhida: (a). Por quê: é o texto do achado ("a coluna usa a largura do bloco mais largo dela"). Com tudo em 180 px as posições são idênticas às de antes.
- Efeito: um bloco largo afasta também os blocos da mesma coluna/linhas vizinhas com duas ou mais colunas; bloco sozinho na linha fica no mesmo centro.
- A raia e a coluna sem raia passaram a usar a soma das colunas medidas (antes `quantidade * 228 + 48`).
- Sem piso de 180 para medida menor: o CSS tem `.process-block { min-width: 11.25rem }` e exceção e anotação ficam fora do arranjo.

### 3. Lugar da normalização

- Opções: `src/shared/process/` ou pasta nova em `src/shared`.
- Escolhida: `src/shared/process/text-match.ts`. Fonte: AGENTS.md do painel, "O que os dois dividem mora em `src/shared/process`".

### 4. As três funções diferiam

- `processos/model/text-match.ts` e `draft-legacy.ts`: NFD, sem diacrítico, minúsculo e `trim`. `quadro/model/search.ts`: o mesmo, sem `trim`.
- Opções: (a) duas exportações, `foldedText` (sem trim) e `normalizedText` (`foldedText(...).trim()`); (b) só a com trim (muda o quadro: `card-types`, `labels`, ordenação em `views`); (c) só a sem trim e `.trim()` em cada chamador de processos.
- Escolhida: (a). Por quê: preserva cada comportamento trocando só import e nome.
- Removidos para a lixeira: `processos/model/text-match.ts` e o spec. O caso de `labels.spec.ts` continua lá, com o nome novo.
- Fora do escopo, não tocado: `processos/model/document.ts:442` normaliza de outro jeito (trim e `toLocaleLowerCase('pt-BR')`, com acento).

### 5. Link do README

- Não há título "Processos" no README. Opções: apontar para `#o-que-o-painel-faz` ou tirar o link. Escolhida: tirar "[Processos](#processos)" da frase (os processos aparecem nas subseções de "Quadro"), conforme a instrução do pedido.

### 6. Frase do ADR 0016

- Agora: regras de edição (conexão, histórico, ramos, duplicação) em `processos/model`; validação do grafo no serviço `process` (ADR 0039, linha 8).
- Conferido: `connections.ts`, `history.ts`, `editing.ts` (ramos), `clipboard.ts` (`duplicateSelection`). `validation-graph.ts` é só travessia do grafo usada por `data-catalog.ts`. `validation-step-fields.ts` ainda aponta problemas dos campos no construtor de formulário; a frase fala só do grafo.

### 7. Como rodar os specs

- `pnpm nx test backoffice --output-style=static -- <spec>` pelo `heavy-run`, um por vez, com `NX_DAEMON=false`, `NX_NO_CLOUD=true` e Gradle sem daemon.

## Specs rodados (todos passaram)

| Spec                                              | Testes |
| ------------------------------------------------- | ------ |
| processos/model/auto-layout                       | 9      |
| processos/model/search                            | 4      |
| processos/model/block-search                      | 16     |
| processos/model/draft-fields (cobre draft-legacy) | 41     |
| processos/use-process-editor                      | 32     |
| processos/viewer/process-run-viewer               | 23     |
| quadro/model/card-types                           | 6      |
| quadro/model/labels                               | 8      |
| quadro/model/workspace                            | 3      |
| quadro/model/views                                | 4      |
| shared/process/text-match                         | 4      |

`biome check` nos arquivos alterados: sem pendências (o `--write` formatou antes dos testes). `check-legacy-name`: ok.

## Não testado

- typecheck/`next build` (o Vitest não confere tipos), lint de fronteiras, suíte inteira, e2e e navegador. As larguras de 214 e 194 px são as do pedido; não medi no navegador.
- `quadro/model/people.ts` e `quadro/store/fake-board-labels.ts` não têm spec homônimo e não rodei specs que os cubram indiretamente.

## Avisos

- `auto-layout.ts` tem 354 linhas (referência ~300). Proposta: extrair `columnWidths`, `paddedWidth` e `rowPositions` para `processos/model/layout-columns.ts`; não fiz por estar fora da lista.
- Achado (não corrigido): `arrange.ts` (alinhar), `document.ts` (ajuste das raias e raia do bloco) e `composite.ts` (inserir ao lado) ainda usam `BLOCK_SIZE.width` para blocos que passam de 180 px.

## Arquivos (relativos a apps/frontend/backoffice, salvo o ADR)

- README.md
- ../../../docs/adr/0016-react-flow-no-editor-de-processos.md
- src/shared/process/text-match.ts e .spec.ts (novos)
- src/app/(painel)/processos/model/auto-layout.ts e .spec.ts
- src/app/(painel)/processos/model/{block-search,draft-legacy,search}.ts
- src/app/(painel)/processos/model/text-match.ts e .spec.ts (removidos)
- src/app/(painel)/quadro/model/{card-types,labels,people,search,views,workspace}.ts e labels.spec.ts
- src/app/(painel)/quadro/store/fake-board-labels.ts
