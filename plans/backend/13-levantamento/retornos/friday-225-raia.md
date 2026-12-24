# Retorno: F1 da parte 15 (#225), raia na forma do BPMN

Worktree: `.`. Sem commit, sem validação do projeto.

## O que foi feito

- A raia virou retângulo fechado: borda de 1 px sólida nos quatro lados, cantos retos.
- O comprimento deixou de ser fixo (8000 px) e passou a sair dos blocos do nível: sobe acima do primeiro bloco quando ele está perto do topo ou em y negativo, e passa do último.
- O nome fica dentro, no topo, sem borda inferior e sem faixa de fundo própria.
- Bordas de raias vizinhas se sobrepõem em 1 px, para a divisa ser uma linha só.
- A alça de largura usa o mesmo começo e comprimento da raia.
- Editor, simulação (mesmo canvas do editor) e diagrama da execução usam o mesmo `LanesLayer` e as mesmas classes: os três mudam juntos sem tocar em outro arquivo.

## Onde a raia é desenhada (conferido)

| Lugar                                              | Situação                                         |
| -------------------------------------------------- | ------------------------------------------------ |
| Editor (`process-canvas.tsx:165`)                  | usa `LanesLayer`, só no nível principal          |
| Simulação                                          | é o canvas do editor; não há outro `<ReactFlow>` |
| Diagrama da execução (`viewer/run-canvas.tsx:150`) | usa `LanesLayer`; vazio dentro de subprocesso    |
| Miniatura (`MiniMap`)                              | desenha só os blocos; nunca desenhou raia        |
| Impressão                                          | não há folha de impressão no `src`               |
| `properties/lanes-editor.tsx`                      | só o campo de largura; não depende da forma      |

## Arquivos

Alterados (nenhum criado):

- backoffice
  - `apps/frontend/backoffice/src/app/(painel)/processos/lanes-layer.tsx`
  - `apps/frontend/backoffice/src/app/(painel)/processos/lanes-layer.spec.tsx` (já existia)
  - `apps/frontend/backoffice/src/scss/_custom.scss` (só regras da raia)
- backoffice-e2e
  - `apps/frontend/backoffice-e2e/src/process-editor.spec.ts`
  - `apps/frontend/backoffice-e2e/src/support/process-editor-screen.ts`

O `git status` mostra outras mudanças na worktree (task, task-persistence): não são minhas e não toquei.

## Provas por requisito

| Requisito | Unidade (`lanes-layer.spec.tsx`)                                              | E2E (`process-editor.spec.ts`, "editor de processos: forma da raia")                         |
| --------- | ----------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| 04:04-157 | nome é o primeiro filho da raia; comprimento envolve os blocos                | nome dentro da caixa, no topo, acima dos blocos                                              |
| 04:04-158 | estilo calculado: quatro bordas `solid` de 1px e raios 0px; divisa sobreposta | `toHaveCSS` nas quatro bordas e quatro cantos; raia inteira cabe no canvas ao afastar o zoom |
| 04:04-159 | nome sem borda inferior e com fundo transparente; um filho só na raia         | idem no navegador, mais `box-shadow: none`                                                   |

Teste existente: os casos e as asserções não mudaram. Só o auxiliar `renderLayer` passou a receber um objeto (regra "duas ou mais entradas, um objeto") e o comentário do `laneGrip` no e2e foi ajustado, porque a alça deixou de ter 8000 px.

## Decisões

1. **Onde calcular o comprimento.** (a) no `LanesLayer`, com `useNodes` e `getNodesBounds`: cobre editor e execução sem mexer nos canvas; a camada redesenha a cada mudança de bloco (só quando há raias). (b) os canvas calculam e passam por prop: explícito, mas mexe em `process-canvas.tsx` e `run-canvas.tsx`, fora da lista. Escolhida: a. Fonte: os dois canvas já montam `LanesLayer` dentro do `<ReactFlow>`; `plans/backend/13-partes/15-processo-raias-instancias.md:594`.
2. **Fórmula (precisa do mantenedor: os números não têm fonte de convenção).** Topo `min(0, primeiro bloco - 64)`; fim `max(480, último bloco + 64)`. Alternativas: topo fixo em 0 (nome coberto por bloco em y=0, caso do processo de exemplo, e bloco em y negativo fica fora da forma); comprimento fixo (o retângulo não fecha na tela). 64 é o mesmo `LANE_HEADER` de `model/auto-layout.ts:9`; 480 (30 passos da grade) é o mínimo para raia sem blocos ou com poucos, escolha minha.
3. **Quais blocos contam.** Todos do nível (inclusive soltos e anotações) ou só os com `laneId`. Escolhida: todos. Raias do mesmo conjunto têm o mesmo comprimento e a forma acompanha o desenho; a pertença é só horizontal (`model/document.ts:57-67`).
4. **Divisa entre vizinhas.** Sobrepor 1 px (linha única, cada raia mantém as quatro bordas; a última passa 1 px da largura lógica); deixar as duas bordas (linha de 2 px); tirar a borda esquerda das seguintes (raia não fecha sozinha). Escolhida: sobrepor.
5. **Fundo do nome.** Tirar só a borda, ou a borda e a faixa `--cui-tertiary-bg`. Escolhida: as duas; a faixa separa o nome do conteúdo como uma linha. Fonte: linha do 04:04-159 no anexo do desenho (`:948`).
6. **Nome longo.** `overflow-wrap: anywhere`, para uma palavra sem espaço não sair da forma (mesmo recurso de `.process-block__text`).
7. **Prova de CSS na unidade (precisa do mantenedor: não há precedente no repositório).** (a) ler as regras `.process-lane` e `.process-lane__name` de `_custom.scss` e aplicá-las no jsdom: prova o estilo sem navegador; depende de as regras seguirem sem aninhamento. (b) só estrutura: não prova bordas nem cantos. (c) compilar com `sass`: o pacote não é dependência do backoffice e a resolução sob jsdom não foi conferida. Escolhida: a.
8. **Onde ficam os casos e2e.** Em `process-editor.spec.ts`, o arquivo da lista. Ele foi a 391 linhas (referência ~300): proposta de movê-los para `process-lanes.spec.ts` quando a F3 criar esse arquivo.

## Não testado

Nada do projeto rodou: nem vitest, playwright, tsc, biome, lint ou build.

A única execução foi uma sondagem com `node` e o jsdom 31 instalado (scripts em `scratchpad/friday-13/pacote-224/probe/`), com as regras reais da folha: bordas `solid` 1px nos quatro lados, raios 0px, nome sem borda e com fundo `rgba(0, 0, 0, 0)`. Ela mostrou que sem a variável `--cui-border-color` o jsdom descarta a borda; por isso o teste a define.

Pontos a olhar na primeira rodada:

- e2e de 04:04-158: a conta do "cabe no canvas depois de três cliques em Diminuir o zoom" foi feita no papel (canvas com 360 px de altura ou mais).
- e2e existente "a borda da raia se arrasta": o ponto de arraste agora fica mais alto (a alça começa acima do bloco Início); pela conta continua sobre a alça e fora dos blocos.

## Não conferido

- O texto da especificação para 04:04-157 a 159: usei o desenho da parte 15.
- O desenho no navegador (claro e escuro), Firefox e WebKit.

## Fora da minha lista

Nada é necessário para os três requisitos. Dois pontos opcionais:

- `model/auto-layout.ts:9` tem `LANE_HEADER = 4 * GRID_STEP` e o `lanes-layer.tsx` tem `LANE_MARGIN` com o mesmo valor. Dá para mover para `model/geometry.ts` e importar nos dois.
- Não há e2e da forma da raia no diagrama da execução: é o mesmo componente e CSS, coberto pela unidade e pelo e2e do editor. Se quiser a asserção lá, o lugar é um spec de execução (`backoffice-e2e/src/process-runs.spec.ts`), com um processo que tenha raia.

ADRs 0016 e 0017: não citam a forma da raia (busca por "raia" e "coluna"); sem revisão nesta fatia.

## Validação para a sessão rodar

Uma por vez, pela trava:

```bash
pnpm format:check
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- processos'
~/.claude/bin/heavy-run 'pnpm nx lint backoffice'
~/.claude/bin/heavy-run 'pnpm nx lint backoffice-e2e'
~/.claude/bin/heavy-run 'pnpm nx build backoffice'
```

E2E (no CI; local só com o painel no Floci): `pnpm nx e2e backoffice-e2e -- src/process-editor.spec.ts`. Se houver target `typecheck` para o `backoffice-e2e`, rodar também (não conferi a lista de targets inferidos).
