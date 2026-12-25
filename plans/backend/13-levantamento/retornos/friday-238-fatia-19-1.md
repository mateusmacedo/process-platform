# Retorno da fatia 19.1 (#238): linhas reservadas, borda fina e Anotação em retângulo aberto

Situação: FINAL

Nada foi executado: nenhum teste, lint, typecheck, build ou formatação. Tudo abaixo foi conferido por leitura.

Siglas: FE = `apps/frontend/backoffice/src/app/(painel)/processos`; SCSS = `apps/frontend/backoffice/src/scss`; E2E = `apps/frontend/backoffice-e2e/src`; SPEC = `../../../tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt` (o caminho existe e foi lido).

## 1. O que foi feito

1. **Estilos.** O tracejado, o pontilhado e a linha dupla saíram do que não é uso reservado. O bloco do canvas tem uma linha de 1px igual nos quatro lados, na cor do tipo. As reuniões perderam a borda dupla. Problema, aviso, espera e exceção acionada têm contorno contínuo, fora da borda.
2. **Ligação no editor.** Sempre contínua, com seta cheia. A que tem problema fica com 3px e ganha uma etiqueta com ícone e o texto do problema, que vem de `process-graph.ts` (`label`). O nome lido pelo leitor de tela é o mesmo de antes.
3. **Linha arrastada.** Contínua; ganhou a seta cheia, que não existia; a recusada fica com 3px e o motivo escrito ao lado, como já era.
4. **Diagrama da execução.** A ligação que chega ficou contínua. As do bloco selecionado ganham "Sai" e "Chega", montadas em `run-graph.ts`.
5. **Anotação.** Retângulo aberto à direita, linha simples contínua, texto dentro, fundo do canvas.
6. **Legendas.** A do editor explica a etiqueta do problema; a da execução explica "Sai" e "Chega".
7. **Testes.** Specs dos componentes e o e2e novo, que lê o estilo calculado.

## 2. Arquivos

**backoffice, alterados:** SCSS/`_custom.scss`, `_process-notation.scss`, `_process-viewer.scss`; FE/`process-graph.ts`, `connection-line.tsx`, `block-picker.tsx`, `edges/process-edge.tsx`, `nodes/annotation-node.tsx`, `nodes/gateway-node.tsx` (só o comentário), `viewer/run-edge.tsx`, `viewer/run-graph.ts`, `viewer/run-legend.tsx`; specs FE/`process-graph.spec.ts`, `block-picker.spec.tsx`, `edges/process-edge.spec.tsx`, `nodes/annotation-node.spec.tsx`, `nodes/gateway-node.spec.tsx`, `viewer/run-edge.spec.tsx`, `viewer/run-graph.spec.ts`, `viewer/run-legend.spec.tsx`.

**backoffice, criados:** FE/`edges/edge-problem.tsx`, `edges/edge-problem.spec.tsx`, `connection-line.spec.tsx`.

**backoffice-e2e, criados:** E2E/`process-diagram-lines.spec.ts` e `support/process-diagram-lines.ts`.

## 3. Cada traço encontrado

As linhas da coluna "Onde" são as de antes da mudança.

| Onde                        | O que desenha                                         | Decisão                                                               | Fonte                                                                               |
| --------------------------- | ----------------------------------------------------- | --------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| `_custom.scss:70`           | coluna bloqueada do quadro                            | fica: não é o diagrama                                                | pedido, "nada muda fora do diagrama"                                                |
| `_custom.scss:261`          | célula bloqueada das linhas por card pai, no quadro   | fica: não é o diagrama                                                | idem                                                                                |
| `_custom.scss:277`          | retângulo de seleção por área do canvas, pontilhado   | muda para contínuo                                                    | o pontilhado é da Association (SPEC L4191) e do Event Sub-Process (L7748); D12      |
| `_custom.scss:354`          | faixa de 4px à esquerda de todo bloco                 | muda para 1px nos quatro lados; a faixa fica só no item da biblioteca | 07:07-063, 07:07-065, 07:07-170                                                     |
| `_custom.scss:407`          | contorno do bloco com erro                            | muda para contínuo                                                    | D12; 07:07-066                                                                      |
| `_custom.scss:412`          | contorno do bloco com aviso                           | muda para contínuo                                                    | D12; 07:07-066                                                                      |
| `_custom.scss:469`          | borda dupla das reuniões                              | sai; a borda é a mesma da decisão                                     | D08; o duplo é da transação (L7750, L8687) e do evento intermediário (L11603)       |
| `_custom.scss:483`          | borda do Fim, 3px com 4px à esquerda                  | muda para 3px iguais: a linha grossa é a do evento de fim             | SPEC L11424: `An End Event is a circle that MUST be drawn with a single thick line` |
| `_custom.scss:501`          | círculo da exceção que não interrompe                 | fica: uso reservado                                                   | L2712 e L11801 (`the boundary of the Event is dashed`)                              |
| `_custom.scss:717`          | borda da Anotação                                     | muda para o retângulo aberto contínuo                                 | 02:02-063 (L4381); o tracejado é do Group (L4257)                                   |
| `_custom.scss:757`          | ligação com problema e linha recusada no arraste      | muda para contínua, com 3px                                           | 03:03-089 (L5330); L3238                                                            |
| `_process-notation.scss:41` | símbolo do evento que não interrompe                  | fica: uso reservado                                                   | L2712, L11801                                                                       |
| `_process-notation.scss:30` | segundo círculo do evento intermediário e do de borda | fica: uso reservado                                                   | L11603                                                                              |
| `_process-viewer.scss:149`  | moldura do bloco em espera                            | muda para contínua                                                    | D12                                                                                 |
| `_process-viewer.scss:153`  | moldura da exceção acionada, pontilhada               | muda para contínua                                                    | D12                                                                                 |
| `_process-viewer.scss:202`  | ligação que chega ao bloco selecionado                | muda para contínua, com "Chega"                                       | 03:03-089; 01:01-709; o tracejado é do Message Flow (L6235)                         |
| `_process-viewer.scss:256`  | amostra dela na legenda                               | muda para contínua                                                    | idem                                                                                |
| `_form-builder.scss:35`     | área do construtor de formulário                      | fica: não é o diagrama, e está fora da lista                          | pedido                                                                              |

## 4. Decisões

**4.1 Cor da borda do bloco.** Opções: (a) a cor do tipo nos quatro lados: mantém o sinal que existia e a linha fica igual; perde contraste em tipos de cor clara. (b) Cor neutra em todos: mais sóbria, mas o tipo perde a cor. Escolhida: (a). Por quê: `nodes/issue-marker.tsx:12` diz que o tipo define a cor, e 01:01-707 permite. Exceção: os desvios paralelos usam a cor do texto, porque `--cui-dark` tem contraste 1,00 com o fundo no tema escuro, e a borda inteira sumiria.

**4.2 Por onde a etiqueta chega à ligação.** Opções: (a) o campo `label` da ligação do React Flow, que ele repassa ao componente: nenhum contexto novo. (b) O `EdgeDisplay` do contexto: exigiria passar os problemas a `edgeDisplays`, usado por mais quatro arquivos. Escolhida: (a). Conferido no `index.js` do `@xyflow/react` 13.0.2 (`label:D.label`) e em `model/draft.ts:56-64`, que não grava esse campo no documento.

**4.3 Etiqueta e leitor de tela.** Opções: (a) `aria-hidden` na etiqueta: o nome da ligação já diz tudo. (b) Deixar o texto exposto: o problema seria lido duas vezes, e "Sai" solto não diz nada. Escolhida: (a). Fonte: pedido, item 2 ("continua lendo o mesmo nome").

**4.4 Lugar da etiqueta do problema.** Opções: (a) à direita do rótulo, fora do fluxo, com até 12rem e quebra de linha: o "+" continua no meio da linha. (b) Dentro do rótulo: o texto longo tiraria o "+" do lugar. Escolhida: (a). O rótulo com problema sobe acima dos blocos (`z-index: 1`). Consequência: um rótulo com problema que caia sobre um bloco cobre parte dele, e o "+" recebe o clique ali.

**4.5 Contraste no tema escuro.** Achado: no CoreUI 5.9.1, `--cui-*-text-emphasis` continua escuro no tema escuro e só contrasta com o `--cui-*-bg-subtle` do par. Opções: (a) usar o par: contrasta nos dois temas. (b) Deixar como estava: os selos do diagrama e o motivo da recusa ficam ilegíveis no escuro. Escolhida: (a), nos selos da execução, no ícone do aviso, na etiqueta do problema e no motivo da recusa. O "caminho percorrido" passou a `--cui-success`.

| Par                                                 | Claro | Escuro |
| --------------------------------------------------- | ----- | ------ |
| etiqueta do problema e selo da exceção (danger)     | 9,13  | 9,20   |
| selo da etapa atual (primary)                       | 6,03  | 5,77   |
| selo de espera e ícone de aviso (warning)           | 6,74  | 7,00   |
| selo de concluída (success)                         | 6,91  | 7,22   |
| "Sai" e "Chega" no canvas                           | 12,22 | 11,78  |
| "Sai" e "Chega" na legenda                          | 5,08  | 6,38   |
| antes: danger-text-emphasis sobre o fundo do canvas | 12,45 | 1,21   |

Os números saem dos valores do `coreui.css`, por cálculo, e não da tela. Ficam abaixo de 3 a linha "Sai" no escuro (2,83), a "Chega" no claro (2,94) e o contorno do aviso no claro (1,85). São cores que já existiam; quem carrega o sentido é a etiqueta ou o ícone.

**4.6 Ícone do aviso.** A cor do aviso era anulada por uma regra posterior de mesma força (`.process-block__issue`), e o ícone saía vermelho. A regra foi movida para depois dela.

**4.7 Fundo da Anotação.** Opções: (a) o fundo do canvas. (b) Manter o amarelo: o fim do preenchimento desenharia o quarto lado. Escolhida: (a). O colchete pequeno saiu do bloco, porque a própria forma é o colchete; na biblioteca ele continua.

**4.8 Aviso numa ligação.** O painel já trata erro e aviso de ligação do mesmo jeito (vermelho, "Problema"). Mantido. No `GraphValidator`, `ParallelJumpRule` e `UndeclaredLoopRule`, a ligação nasce como erro (`ValidationIssue.ofEdge`).

**4.9 Legenda do editor.** Só sinais de ligação, porque a lista se chama "Legenda das conexões". O contorno do bloco com problema não entrou nela: o ícone dele já traz o texto. **Precisa do mantenedor** se a intenção for uma legenda de todos os sinais do canvas.

**4.10 Código do navegador no e2e.** O pedido diz "como texto" e cita dois exemplos. `run-diagram-height.ts` usa função tipada com interface mínima, e segui essa, porque o Playwright não chama uma função passada em texto a um `Locator` (conferido no `playwright-core` 1.65.0, `lib/coreBundle.js`: manda `isFunction: typeof pageFunction === "function"` e só chama com `true`), e a tipada passa pelo typecheck.

## 5. Os 23 requisitos

"e2e" é E2E/`process-diagram-lines.spec.ts`. Os testes foram escritos, mas não rodaram: "atendido" depende da esteira verde.

| Requisito                                                                   | Situação                                          | Código                                                                  | Teste                                                                                                                       |
| --------------------------------------------------------------------------- | ------------------------------------------------- | ----------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- |
| 01:01-477, 01:01-481, 01:01-701, 01:01-702, 01:01-705, 01:01-706, 01:01-707 | atendido (permissões)                             | `_custom.scss:393-407`, `726`                                           | e2e:211                                                                                                                     |
| 01:01-482, 01:01-708, 01:01-709                                             | atendido                                          | as três folhas (seção 3)                                                | e2e:102, 233, 265                                                                                                           |
| 02:02-063                                                                   | atendido                                          | `_custom.scss:726`                                                      | e2e:198; `annotation-node.spec.tsx:61`                                                                                      |
| 02:02-064                                                                   | atendido                                          | `_custom.scss:726`                                                      | e2e:198 e 211; `annotation-node.spec.tsx:79`                                                                                |
| 02:02-067                                                                   | atendido                                          | `annotation-node.tsx:9-15`                                              | e2e:198; `annotation-node.spec.tsx:35`                                                                                      |
| 03:03-089                                                                   | atendido                                          | `_custom.scss:770`; `_process-viewer.scss:194`; `connection-line.tsx`   | e2e:141, 155, 233; `process-edge.spec.tsx:174`; `run-edge.spec.tsx:174`; `connection-line.spec.tsx:44`                      |
| 03:03-090                                                                   | atendido                                          | os de 03:03-089; `process-graph.ts` (`displayEdges`); `run-graph.ts:66` | os de 03:03-089; `process-graph.spec.ts:183`; `process-edge.spec.tsx:165`; `run-graph.spec.ts:146`; `run-edge.spec.tsx:161` |
| 07:07-063, 07:07-064                                                        | atendido                                          | `_custom.scss:354`, `393`                                               | e2e:115 e 211                                                                                                               |
| 07:07-065                                                                   | atendido                                          | `_custom.scss:354`; `_process-notation.scss:52`                         | e2e:115 e 127. A borda grossa no bloco da chamada, e não só no símbolo, é da 19.3                                           |
| 07:07-066, 07:07-067                                                        | atendido                                          | `_custom.scss:419`, `424`                                               | e2e:102, 115, 182                                                                                                           |
| 07:07-170, 07:07-171                                                        | atendido                                          | `_custom.scss:354`                                                      | e2e:115 e 127                                                                                                               |
| 12:12-004                                                                   | atendido (D08, sem a exceção que o texto anuncia) | `_custom.scss:354`, `478`                                               | e2e:115; `gateway-node.spec.tsx:127` e `147`                                                                                |

Observabilidade: nenhum sinal sai do navegador. Cada etiqueta tem teste: problema (`edge-problem.spec.tsx:6`, `process-edge.spec.tsx:165`), "Sai" e "Chega" (`run-edge.spec.tsx:161`), legendas (`block-picker.spec.tsx:203`, `run-legend.spec.tsx:25`, e2e:290 e 312).

## 6. Teste que já existia e mudou

- `annotation-node.spec.tsx`, "mostra o texto da nota ao lado do colchete da notação": conferia o símbolo dentro da caixa, que saiu (4.7). Agora confere o texto dentro da forma e a ausência do símbolo.

Nos demais specs só entraram casos novos.

## 7. Não testado e não conferido

- Nada rodou: nem testes, nem tipos, nem a compilação do SCSS, nem o Biome. A quebra de linha foi feita à mão.
- O resultado visual não foi visto em navegador, em nenhum tema.
- O e2e supõe que o Chromium devolve `3px` em `stroke-width` e `none` em `stroke-dasharray`.
- Os testes de forma injetam a regra da folha no jsdom, como `lanes-layer.spec.tsx:69`; `border-right: 0` depois de uma `border` com variável não foi exercitado ali.
- Sobreposição da etiqueta do problema em desenhos apertados: o arranjo automático deixa 64px entre linhas (`model/auto-layout.ts:6`); num desenho à mão pode sobrepor.

## 8. Mudanças fora da minha lista

- FE/`nodes/issue-marker.tsx:12`: o comentário diz "o contorno tracejado"; trocar por "o contorno".
- `apps/frontend/backoffice/README.md:145`, linha "Conexões": acrescentar "A conexão é sempre uma linha contínua com seta. A que quebra uma regra fica mais grossa e leva ao lado uma etiqueta com o problema; no diagrama da execução, as do bloco selecionado levam as etiquetas "Sai" e "Chega"."
- `apps/frontend/backoffice/README.md:144`, linha "Blocos": acrescentar "A Anotação é o retângulo aberto do BPMN, com o texto dentro."
- `apps/frontend/backoffice-e2e/AGENTS.md`, item "Semeie e leia os processos", no fim: "Linhas do diagrama (`src/support/process-diagram-lines.ts`): `linesProcess()` tem cada elemento com regra de linha no BPMN, `strayLines(diagrama)` lista o tracejado, o pontilhado e o duplo fora do uso reservado, e `contrastOf(elemento)` mede o contraste do texto. Exemplo: `src/process-diagram-lines.spec.ts`."

Achados, sem alteração:

- `.process-issue--error` e `.process-issue--warning` (`_custom.scss`, lista de problemas no painel) usam `text-emphasis` sobre o fundo do painel: contraste de 1,21 e 1,86 no tema escuro.
- `_process-notation.scss:93-94`: o comentário diz que o estilo do React Flow carrega depois. Na 13 ele está em `@layer xyflow`, e o do painel vence: na ligação com problema selecionada, a linha fica vermelha e a barra do caminho padrão, na cor da seleção.
- `_custom.scss` tem 789 linhas (eram 773). As regras do editor, de `.react-flow` até o fim, caberiam num `_process-editor.scss`.
- A leitura de uma regra da folha para teste existe agora em três specs (`lanes-layer`, `annotation-node`, `gateway-node`); caberia num `*-test-kit.ts`, que não estava na minha lista.
- `support/process-diagram-lines.ts` tem 368 linhas, boa parte dados do processo; a lista permitia um arquivo de apoio só.

## 9. Validação, um comando por vez

1. `pnpm format`, para acertar as quebras de linha, e depois `pnpm format:check`
2. `pnpm nx lint backoffice`
3. `pnpm nx lint backoffice-e2e`
4. `pnpm nx typecheck backoffice-e2e`
5. `pnpm nx test backoffice -- edge-problem connection-line process-edge annotation-node gateway-node run-edge run-graph run-legend process-graph block-picker`
6. `pnpm nx build backoffice` (faz a checagem de tipos do painel e compila o SCSS)
7. `pnpm nx e2e backoffice-e2e -- src/process-diagram-lines.spec.ts`
8. `pnpm nx e2e backoffice-e2e -- src/process-loop.spec.ts src/process-sequence-flows.spec.ts src/process-editor-acceptance.spec.ts src/process-run-diagram-height.spec.ts`

Os alvos `lint` e `typecheck` são inferidos pelo `nx.json` (linhas 30 e 54); não rodei `nx show project` para confirmar os de cada projeto. O `AGENTS.md` do backoffice diz que ele não tem alvo `typecheck`.
