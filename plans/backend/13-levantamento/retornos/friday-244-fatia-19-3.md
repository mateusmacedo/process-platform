# Retorno da fatia 19.3 (#244): a forma do BPMN no lugar do cartão

Situação: FINAL

**Nada foi executado**: nenhum teste, lint, typecheck, build, formatação, Sass nem e2e. Tudo foi conferido por leitura e por conta. Os scripts que rodei só leram arquivos: comparação de texto, extração do fonte do React Flow, cálculo de contraste e o `git apply --check` do patch da seção 2.

Siglas: FE = `apps/frontend/backoffice/src/app/(painel)/processos`; SCSS = `apps/frontend/backoffice/src/scss`; E2E = `apps/frontend/backoffice-e2e/src`; RF = o fonte do `@xyflow/react` 13.0.2 e do `@xyflow/system` 1.0.0, lido do sourcemap do pacote instalado.

## 1. O que a sessão precisa fazer

1. **Aplicar o patch da seção 2** em `print/measure-level.ts`. Sem ele, a impressão funciona, mas uma folha pode cortar o nome de um evento ou de um desvio, que agora fica fora da caixa do bloco.
2. Rodar `pnpm format`: segui o estilo à mão, sem o Biome.
3. Rodar a validação da seção 15.
4. Acrescentar as frases de documentação da seção 14.

## 2. Patch fora da minha lista: `print/measure-level.ts` e o spec

Motivo: a impressão mede a caixa de cada bloco e uma lista fixa do que é desenhado fora dela. O nome do evento e do desvio, o nome da saída solta e o losango que passa da altura da caixa não estão nessa lista. O patch passa no `git apply --check`.

```diff
--- a/apps/frontend/backoffice/src/app/(painel)/processos/print/measure-level.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/print/measure-level.spec.ts
@@ -106,15 +106,23 @@
         <svg><g class="react-flow__edge" data-id="a-out-b"><path class="react-flow__edge-path" d="M90 64L90 200" /></g></svg>
         <svg><g class="react-flow__edge" data-id="lost"></g></svg>
         <div class="process-edge-label">Sim</div>
+        <div class="process-element"><div class="process-block__text">Início</div></div>
+        <div class="process-activity"><div class="process-block__text">Conferir</div></div>
         <span class="process-run-badge"></span>
       </div>`;
     const viewport = host.querySelector('.react-flow__viewport');
     const label = host.querySelector('.process-edge-label');
-    if (viewport === null || label === null) {
-      throw new Error('O desenho do teste não tem a janela e o rótulo.');
+    const name = host.querySelector('.process-element > .process-block__text');
+    const inside = host.querySelector(
+      '.process-activity > .process-block__text',
+    );
+    if (!viewport || !label || !name || !inside) {
+      throw new Error('O desenho do teste não tem a janela e os textos.');
     }
     placeAt({ element: viewport, rect: new DOMRect(-1000, 0, 500, 500) });
     placeAt({ element: label, rect: new DOMRect(-930, 120, 40, 20) });
+    placeAt({ element: name, rect: new DOMRect(-880, 10, 90, 20) });
+    placeAt({ element: inside, rect: new DOMRect(-990, 210, 90, 20) });
 
     const measure = measureLevel({
       host,
@@ -137,6 +145,7 @@
     ]);
     expect(measure.texts).toEqual([
       { left: 70, top: 120, right: 110, bottom: 140 },
+      { left: 120, top: 10, right: 210, bottom: 30 },
     ]);
     expect(measure.lanes).toEqual([
       { id: 'l', name: 'Compras', left: 0, top: -64, right: 256, bottom: 328 },
--- a/apps/frontend/backoffice/src/app/(painel)/processos/print/measure-level.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/print/measure-level.ts
@@ -70,16 +70,26 @@
   return lines;
 }
 
-/** O que os blocos e as ligações escrevem fora da própria caixa. */
-const TEXTS =
-  '.process-edge-label, .process-exception__caption, .process-run-badge, .process-run-progress';
+/**
+ * O que os blocos e as ligações desenham fora da própria caixa. NOTE: a forma entra por causa do losango, que passa da
+ * altura da caixa quando tem muitas saídas.
+ */
+const OUTSIDE_THE_BOX = [
+  '.process-edge-label',
+  '.process-element > .process-block__text',
+  '.process-exception__caption',
+  '.process-port-name',
+  '.process-shape',
+  '.process-run-badge',
+  '.process-run-progress',
+].join(', ');
 
 function textAreas(host: Element): Area[] {
   const origin = host
     .querySelector('.react-flow__viewport')
     ?.getBoundingClientRect();
   const areas: Area[] = [];
-  for (const text of host.querySelectorAll(TEXTS)) {
+  for (const text of host.querySelectorAll(OUTSIDE_THE_BOX)) {
     const box = text.getBoundingClientRect();
     if (origin === undefined || box.width === 0) {
       continue;
```

## 3. O que foi feito

1. **Geometria** (`model/shape-geometry.ts`, funções puras): a figura de cada tipo, o tamanho, o centro na caixa nominal e o lugar de cada saída. Evento: 40 de diâmetro. Desvio: 56 de diagonal ou, com quatro saídas ou mais, 16 por saída. Atividade: a caixa de 180 por 64, que cresce com o texto. Nenhuma posição gravada muda.
2. **Nós** (`nodes/element-shape.tsx`): círculo de linha fina, dupla fina e grossa; losango de linha fina com o marcador dentro; retângulo com o tipo no canto e os marcadores na base; borda grossa só na chamada de processo. O nome do evento e do desvio fica à direita da forma, e o da atividade, dentro.
3. **Saídas** (`nodes/block-ports.tsx`): na borda da forma, com os mesmos ids. O nome aparece ao lado do ponto só enquanto nada sai por ele.
4. **Ponta presa**: `outlineOf` devolve o contorno real, e a conta parte da caixa da forma, e não da do bloco. As faixas do arraste acompanham a figura (`nodes/zone-styles.ts`).
5. **Realces**: seleção, foco, problema, aviso e marca da execução ficam em volta da forma, em linha contínua.
6. **Ponteiro**: no evento e no desvio, só a forma e o nome o recebem.
7. **Execução, simulação e papel**: usam os mesmos nós. O selo fica à esquerda do evento e do desvio, que têm o nome à direita.
8. **Itens 6a a 6d do acréscimo**: seções 8 e 9.

## 4. Arquivos

**FE, alterados:** `model/geometry.ts` (só a descrição), `edges/anchor-point.ts`, `edges/anchored-ends.ts`, `block-symbol.tsx`, `process-graph.ts`, `nodes/block-body.tsx`, `nodes/block-node.tsx`, `nodes/border-zones.tsx`, `nodes/event-node.tsx`, `nodes/gateway-node.tsx`, `viewer/run-node-types.tsx`, `viewer/run-mark-badge.tsx`.

**FE, criados:** `model/shape-geometry.ts`, `nodes/element-shape.tsx`, `nodes/block-ports.tsx`, `nodes/zone-styles.ts`; apoios de teste `stylesheet-test-kit.ts` e `nodes/node-test-kit.tsx`.

`nodes/issue-marker.tsx` estava na lista e não precisou mudar: o lugar do marcador sai do CSS.

**FE, specs alterados:** `block-symbol`, `lanes-layer`, `process-graph`, `edges/anchor-point`, `edges/anchored-ends`, `edges/process-edge`, `nodes/annotation-node`, `nodes/block-node`, `nodes/block-ports`, `nodes/border-zones`, `nodes/gateway-node`, `viewer/run-edge`. **Criados:** `stylesheet-test-kit`, `model/shape-geometry`, `nodes/element-shape`, `nodes/saved-drawing`, `nodes/zone-styles`, `viewer/run-node-types`.

**SCSS:** `_custom.scss`, `_process-notation.scss`, `_process-viewer.scss` e `styles.scss` alterados; `_process-editor.scss` e `_process-shapes.scss` criados.

**E2E, alterados:** `process-diagram-lines.spec.ts`, `process-edge-anchors.spec.ts`, `process-editor-toolbar.spec.ts`, `process-node-catalog.spec.ts`, `process-run-diagram-height.spec.ts`. **Criados:** `process-element-shapes.spec.ts`, `support/process-element-shapes.ts`, `support/process-shapes-sample.ts`.

**Documentação:** ADR 0016, ADR 0017 e a linha "Blocos" do `README.md` do painel.

**Saí da letra da lista em três pontos.** Confira se concorda:

- `edges/process-edge.spec.tsx` e `viewer/run-edge.spec.tsx` não estão nela, mas prendem pontas em eventos e falhariam com o contorno novo.
- O e2e tem dois apoios novos, e não um: a amostra ficou em arquivo próprio pelo limite de tamanho, como em `process-lines-sample.ts`.
- `support/flow-geometry.ts` não mudou: os lugares da borda da forma foram para o apoio novo.

O `BlockPorts` saiu de `block-node.tsx` para `block-ports.tsx`, porque a forma e o nó da atividade se importariam em ciclo. A correção da vista inicial foi junto, igual, e nenhum nó chama `updateNodeInternals` na montagem.

## 5. Onde um tipo novo registra o marcador (para a outra frente)

- **Tipo de bloco:** uma entrada em `NOTATION_BY_KIND`, em `model/block-notation.ts`. A figura sai do campo `shape` (`FIGURE_BY_SHAPE`, em `model/shape-geometry.ts`), sem outro cadastro.
- **Tipo de evento:** os mapas `BOUNDARY_BY_TYPE`, `END_BY_TYPE` e `THROW_BY_TYPE` e as funções `startNotation` e `waitNotation`, em `model/event-notation.ts`.
- **Desenho do marcador:** `block-symbol.tsx`, em `MARKER_ICON` (ícone), `MARKER_SIGN` (sinal) ou `markerContent` (SVG próprio).
- **Lugar na atividade:** o canto superior esquerdo é o padrão e não pede nada. Só o marcador da base entra em `BASE_MARKERS`, no mesmo arquivo.

Exemplo, para a tarefa de recebimento: acrescentar `'receive'` a `NotationMarker`, a entrada do tipo com `shape: 'task'` e `marker: 'receive'`, e o envelope em `MARKER_ICON`. A forma, o canto, a biblioteca, a execução e o papel vêm sozinhos.

### Junção com a outra frente (aviso das 10:15)

- **`nodeDetail`:** continua dentro do componente `BlockNode`, em `FE/nodes/block-node.tsx:48`, logo depois de `useCanvasActions()` (linha 45). O `useDeclarations()` pode ser lido ali. O detalhe é desenhado no mesmo componente, dentro do `BlockBody`. As importações do arquivo mudaram, então a junção deve pedir uma conferência no topo dele.
- **`block-symbol.tsx`:** as linhas 1 a 101 são **iguais às do HEAD** (conferido com `diff`), com `MARKER_ICON` (13), `MARKER_SIGN` (23) e `markerContent` (84) sem mudança de nome, de assinatura nem de corpo. O que acrescentei ou mudei vem todo depois, da linha 103 em diante: `BASE_MARKERS`, `markerPlace`, `BlockMarker` e o `BlockSymbol`. O `message-throw` e o `receive` vão para o canto da atividade sem cadastro nenhum.
- **Marcador que depende das definições:** a atividade lê a notação em `FE/nodes/element-shape.tsx`, no `ActivityShape`, com `nodeNotation(node)`, sem as declarações, como o cartão fazia. Se o símbolo do envio ou do recebimento passar a depender delas, é ali que elas entram.
- **Vista inicial:** o único `updateNodeInternals` dos nós está em `FE/nodes/block-ports.tsx:111`, e só roda quando as saídas mudam.
- **Relógio falso:** nenhum spec desta fatia usa `vi.useFakeTimers`.

## 6. Decisões

Cada uma traz as opções, a escolhida, o porquê e a fonte. Valem as recomendadas D09, D10 e D11 do desenho.

**6.1 CSS ou SVG para as formas.** (a) SVG: traço exato, mas cada realce (seleção, estado, foco) vira mais um desenho em cada figura. (b) CSS, com o losango como quadrado girado 45 graus: a borda, o contorno e o anel acompanham a figura sozinhos. Escolhida: (b). Por quê: é como os símbolos já eram feitos, e os testes de borda e de contorno da 19.1 continuam servindo. Consequência: a estimativa da fatia falava em SVG. Fonte: ADR 0016 ("formas em CSS e ícones do CoreUI"); `SCSS/_process-notation.scss`.

**6.2 De que lado fica o nome.** (a) Embaixo: cruza com as saídas. (b) À direita, centralizado: a conexão que sai pela direita passa por cima do texto. (c) À direita, terminando na altura do meio da forma. Escolhida: (c). Por quê: a entrada chega por cima, as saídas por baixo e a conexão lateral passa sob o texto. A largura máxima é de 96px, que cabe no vão de 48 entre colunas do layout automático: 90 + 28 + 10 + 96 = 224, menor que 180 + 48 = 228. Fonte: `model/auto-layout.ts`, `COLUMN_GAP`.

**6.3 Cor da linha.** (a) A cor pura do tipo: o amarelo tem contraste 1,85 e o verde claro do Laço, 1,61 no tema claro, e agora a linha é o que mostra a forma. (b) Só a cor do texto: perde a cor por tipo. (c) 55% da cor do tipo com a do texto (`color-mix`). Escolhida: (c). O menor contraste passa a ser 3,56 (o Laço, no claro), acima dos 3:1 pedidos para elementos gráficos. **Muda também o tom da borda das atividades.** Fonte: cálculo sobre o `coreui.css` 5.9.1.

**6.4 O que recebe a ponta durante o arraste.** (a) Só a borda, como no cartão. (b) A forma inteira no círculo e no losango. Escolhida: (b). Por quê: no losango de 56, o centro fica a 19,8px dos pontos de saída, e o React Flow puxa a ponta para o ponto a até 20px; soltar no meio seria recusado. Na atividade nada muda. Fonte: RF `xyhandle/utils.ts:35`.

**6.5 Caixa que deixa passar o ponteiro.** (a) CSS: não vence, porque o React Flow liga o ponteiro por estilo direto no elemento. (b) O `style` do nó, em `displayNodes`. Escolhida: (b). Ele só vai ao canvas e não entra no rascunho. Fonte: RF `components/NodeWrapper/index.tsx:199`.

**6.6 Selo da execução.** (a) No canto de cima da caixa: cobre o nome. (b) À esquerda da forma, com o andamento do Laço embaixo dele. Escolhida: (b). Na atividade o selo não mudou; o andamento do "Para cada" desceu 8px, para não cobrir as três linhas da base.

**6.7 Foco do teclado.** (a) Manter em volta da caixa: mostraria um retângulo que o desenho não tem. (b) Em volta da forma. Escolhida: (b), pela D12.

**6.8 `PILL_OUTLINE`.** Nenhum bloco é mais pílula. Opções: manter sem uso ou remover. Escolhida: remover. O teste dela continua, com um raio escrito nele, porque a regra provada (o raio não passa da metade do lado) vale para o círculo.

**6.9 "Mais" do subprocesso.** (a) Desenhar em SVG. (b) O sinal de hoje dentro de um quadrado de CSS. Escolhida: (b). Os desenhos novos dos marcadores são da 19.4.

**6.10 Muitas saídas.** (a) Limitar o losango. (b) Deixar crescer. Escolhida: (b), como pede a D11. Com 12 saídas ou mais, ele chega à linha de cima e à de baixo do layout automático. O cartão antigo também crescia, só para baixo.

## 7. Prova dos requisitos

Todos em **atendido**, desde que os testes passem. Abaixo, "e2e" é `E2E/process-element-shapes.spec.ts` e "forma" é `FE/nodes/element-shape.spec.tsx`.

| Requisito                                             | Prova                                                                                                                                                        |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-483, 01:01-542, 01:01-561                       | e2e:78, e2e:89 (nos dois temas) e e2e:114 (simulação); a amostra é conferida contra o catálogo em e2e:71; forma:32                                           |
| 01:01-558, 10:10-050, 10:10-140, 10:10-187            | e2e:130 (o fundo do círculo é o do canvas)                                                                                                                   |
| 10:10-051, 10:10-052, 10:10-141, 10:10-142, 10:10-188 | forma:258 e 281; e2e:130                                                                                                                                     |
| 01:01-604, 10:10-236, 10:10-237                       | forma:288; e2e:166                                                                                                                                           |
| 10:10-072, 10:10-155                                  | forma:195                                                                                                                                                    |
| 10:10-074, 10:10-077, 10:10-205                       | forma:204                                                                                                                                                    |
| 01:01-620, 12:12-003, 12:12-047, 12:12-065            | e2e:188; `FE/nodes/gateway-node.spec.tsx`, "GatewayNode: borda"                                                                                              |
| 01:01-622, 12:12-028, 12:12-029                       | e2e:188: todo gateway exclusivo leva o X, sem mistura. A opção de tirá-lo é da 19.4                                                                          |
| 01:01-637                                             | e2e:188, no fim do teste                                                                                                                                     |
| 01:01-612, 07:07-174                                  | e2e:221; forma:164                                                                                                                                           |
| 01:01-678                                             | forma:164 (um marcador só na base)                                                                                                                           |
| 07:07-080, 07:07-082, 07:07-124                       | forma:131 e 137; e2e:221                                                                                                                                     |
| 08:08-060                                             | e2e:221; forma:179 e 305                                                                                                                                     |
| 08:08-115                                             | forma:151; e2e:221                                                                                                                                           |
| 01:01-700                                             | e2e:269; forma:104 e 115                                                                                                                                     |
| 12:12-009                                             | `E2E/process-edge-anchors.spec.ts`, "prende as conexões do desvio fora dos vértices"; `FE/edges/anchored-ends.spec.ts`, "no desvio, toca a borda do losango" |

- **Posição e centro:** `FE/model/shape-geometry.spec.ts`, "mantém o centro de %s onde ele foi gravado"; `FE/nodes/saved-drawing.spec.tsx`; e2e:371.
- **Observabilidade:** nenhum sinal novo. A prova é a do rascunho antigo sem alteração a salvar, na linha acima.
- **Figuras da especificação:** não as consultei. As formas e as espessuras saem do texto dos requisitos.

## 8. Itens 6a, 6b e 6c

**6a. Contraste da lista de problemas.** O texto passou a ter o fundo `-bg-subtle` que combina com ele, o mesmo par dos selos.

|       | claro, antes | claro, agora | escuro, antes | escuro, agora |
| ----- | ------------ | ------------ | ------------- | ------------- |
| Erro  | 12,45        | 9,13         | 1,21          | 9,20          |
| Aviso | 7,85         | 6,74         | 1,86          | 7,00          |

O e2e também mede: `process-diagram-lines.spec.ts`, "o erro e o aviso se leem na lista de problemas do painel".

**6b. Comentário da cor do sinal.** A regra da seleção **ainda é necessária**: sem ela, a barra do caminho padrão não acompanha a linha selecionada. A **ordem** estava errada: o estilo do React Flow fica em `@layer xyflow`, então a linha com problema continua vermelha quando selecionada, e a barra ficava da outra cor. O problema agora vem depois, e o comentário diz isso.

**6c. `_process-editor.scss`.** Separei primeiro, sem mudar nada, e comparei: `_custom.scss` + linha em branco + `_process-editor.scss` dava o texto exato do `_custom.scss` antigo. Só depois mexi nas regras do cartão. Por isso o CSS final **não** é igual ao de antes. Para conferir só a separação, compile os dois lados a partir do HEAD, **antes de commitar esta fatia**:

```bash
D=$(mktemp -d)
git archive HEAD apps/frontend/backoffice/src/scss | tar -x -C "$D"
cp -r "$D/apps/frontend/backoffice/src/scss" "$D/antes"
cp -r "$D/apps/frontend/backoffice/src/scss" "$D/depois"
sed -n '1,262p' "$D/antes/_custom.scss" > "$D/depois/_custom.scss"
sed -n '264,$p' "$D/antes/_custom.scss" > "$D/depois/_process-editor.scss"
sed -i "s/^@use 'custom';/@use 'custom';\n@use 'process-editor';/" "$D/depois/styles.scss"
cd apps/frontend/backoffice
pnpm exec sass --no-source-map --quiet-deps --load-path=node_modules "$D/antes/styles.scss" "$D/antes.css"
pnpm exec sass --no-source-map --quiet-deps --load-path=node_modules "$D/depois/styles.scss" "$D/depois.css"
cmp "$D/antes.css" "$D/depois.css" && echo iguais
```

Não rodei esses comandos. Se o `simplebar` não for achado, acrescente `--load-path=../../../node_modules`.

## 9. Item 6d

O apoio é `FE/stylesheet-test-kit.ts`, com spec próprio. Os três specs que passaram a usá-lo: `lanes-layer.spec.tsx`, `nodes/annotation-node.spec.tsx` e `nodes/gateway-node.spec.tsx`. O `element-shape.spec.tsx`, novo, também o usa.

## 10. Testes que já existiam e mudaram

**E2e.** Todos conferiam o cartão.

| Arquivo                              | Mudança                                                                                                                                                 | Motivo                                                                                                 |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| `process-diagram-lines.spec.ts`      | o tracejado se lê no círculo; a linha fina dos desvios, no losango; a grossa, no próprio bloco da chamada; o contorno da espera e da exceção, na figura | o bloco do evento e do desvio virou uma caixa sem borda. Ganhou o teste do item 6a                     |
| `process-edge-anchors.spec.ts`       | os lugares da borda são os da forma; a saída do desvio é solta no meio do lado de **cima** à direita, e não no de baixo                                 | no losango, o meio do lado de baixo à direita é onde o ponto "Não" já fica: soltar ali não prende nada |
| `process-node-catalog.spec.ts`       | os dois seletores do canvas                                                                                                                             | o símbolo do evento é a forma dele, e a engrenagem fica no canto da atividade                          |
| `process-editor-toolbar.spec.ts`     | o foco se lê em volta do círculo do Início                                                                                                              | decisão 6.7                                                                                            |
| `process-run-diagram-height.spec.ts` | o clique vai no nome do bloco                                                                                                                           | ele mirava um quarto da caixa, que no evento e no desvio agora deixa passar o ponteiro                 |

**Vitest.**

- `anchor-point`: contorno dos eventos e dos desvios; o caso da pílula (decisão 6.8).
- `process-edge` e `run-edge`: no jsdom o bloco mede 1 por 1, e o círculo de 40 vai de -19,5 a 20,5. Daí 20,5 e 380,5, e as alças em 30,5 e 370,5 (raio 10).
- `block-node`: o tipo se lê no canto ou na base, e não num símbolo.
- `gateway-node`: a borda conferida é a do losango.
- `block-ports`: o import do arquivo novo e os casos das saídas.
- `lanes-layer` e `annotation-node`: só o apoio de leitura.
- `block-symbol`, `anchored-ends`, `border-zones` e `process-graph`: só ganharam casos.

## 11. De onde vem cada número do e2e novo

- **70, 12, 40 e 62, 4, 56:** (180 - 40) / 2, (64 - 40) / 2, (180 - 56) / 2 e (64 - 56) / 2. São medidas sem zoom (`offsetLeft`, `offsetWidth`). Na exceção, 0, 0, 40, 40.
- **50% e 6px:** o raio do círculo e o `--cui-border-radius` de 0,375rem.
- **Matriz 0,7071:** o seno e o cosseno de 45 graus.
- **0,75 do ponto "Não":** a segunda de duas saídas fica a (1 + 0,5) / 2 da largura; no losango, a altura ali é 1 - 0,25.
- **1px, 3px, 2px:** as bordas e o `outline-offset` da folha.
- **1,5px de folga:** o arredondamento de duas caixas na tela.
- **`UPPER_RIGHT_SIDE` a 0,25:** cai em (42, 14) na forma de 56. O ponto do "Não" fica em (42, 42), a 28px, e a linha dele começa 3px abaixo. Desfeito o arraste, a distância é 31, acima da tolerância de 5.

## 12. O que conferi por leitura

- **Raia:** usa a posição e a altura medida do bloco, que continua sendo a da caixa. O losango com cinco saídas ou mais passa da caixa, mas a margem da raia é de 64px.
- **Layout automático:** centraliza pela largura medida, agora sempre 180 no evento e no desvio. O nome cabe no vão entre colunas (decisão 6.2).
- **Alinhar, distribuir e ponto de soltar:** usam `BLOCK_SIZE`, sem mudança.
- **Minimapa:** desenha a caixa de cada bloco, como antes, em retângulo.
- **Impressão:** usa os mesmos nós. Precisa do patch da seção 2.
- **Simulação:** usa o mesmo diagrama da execução; tem e2e.
- **Exceção presa:** continua a 16px da borda real da etapa. Com a altura mínima de 64, a posição gravada e a real coincidem na etapa de uma linha.
- **Vista inicial:** o evento passa de cerca de 57 para 64 de altura, e a caixa do desvio fica em 64 (antes crescia com a faixa de ramos). No processo da base, a altura total vai de 337 para 344, e o zoom continua no máximo de 1,2. O nome que sai da caixa não conta no enquadramento, mas cabe na margem de 10% dele.
- **Cliques ao abrir:** o centro da caixa é o centro da forma, então `selectNode` e os cliques em bloco seguem valendo.

## 13. O que não foi testado nem conferido

- Nada rodou (topo). O maior risco está nos testes do Vitest que leem o estilo de `::before` no jsdom: vi no fonte do jsdom 31 que ele calcula pseudo-elementos, mas não os executei.
- A aparência: não vi a tela. Confira nos dois temas, em especial o nome do evento em três linhas e o selo à esquerda.
- Firefox e WebKit: `color-mix` e `:has` pedem versões recentes; não conferi a lista de navegadores do painel.
- O nome de uma saída solta na atividade pode ficar sob um Evento de exceção preso no mesmo trecho da borda. Só acontece enquanto a saída está sem conexão.
- `process-element-shapes.spec.ts` tem 387 linhas, acima das 300 de referência. `process-graph.ts` foi de 307 para 317.

## 14. Documentação a acrescentar, fora da minha lista

- `apps/frontend/backoffice-e2e/AGENTS.md`, depois da frase das linhas do diagrama: "Formas dos elementos: `shapesProcess()` (`src/support/process-shapes-sample.ts`) tem um bloco de cada tipo do catálogo; em `src/support/process-element-shapes.ts`, `expectBpmnShapes(diagrama)` confere a figura de cada um, e `outlineOnCanvas` e `outlineOnScreen` dão um lugar da borda da forma, que no evento e no desvio não é a da caixa do bloco. No evento e no desvio, clique no centro do bloco ou no nome: o resto da caixa deixa passar o ponteiro. Exemplo: `src/process-element-shapes.spec.ts`."
- `apps/frontend/.agents/skills/skill-react-component-structure/SKILL.md`, linhas 46 e 102: citam `_custom.scss` como lugar do ajuste global. Continua certo; vale acrescentar que o editor de processos tem as folhas `_process-*.scss`.
- `plans/backend/13-requisitos/artefatos-e-notacao.md` e `fluxos-de-sequencia.md`: os 37 requisitos e o 12:12-009, com as provas da seção 7.

**ADRs, em resumo.** 0016: a forma do BPMN no canvas, a caixa nominal, as saídas na borda, os realces e as alternativas descartadas; o texto dos símbolos agora fala da biblioteca. 0017: as mesmas formas na execução, na simulação e no papel, e o lugar do selo e do andamento.

## 15. Validação, um comando por vez

Pela trava de validação e pelo `heavy-run`, a partir da raiz e depois do patch da seção 2:

```bash
pnpm format
pnpm format:check
pnpm nx lint backoffice
pnpm nx lint backoffice-e2e
pnpm nx typecheck backoffice-e2e
VITEST_MAX_WORKERS=2 pnpm nx test backoffice
```

Os tipos do painel se conferem com o `tsc` do projeto ou com o `next build` da esteira. Para rodar menos no Vitest, os arquivos são os specs da seção 4, mais `nodes/event-node.spec.tsx`, `process-editor.spec.tsx`, `process-canvas.spec.tsx`, `connection-line.spec.tsx`, `print/measure-level.spec.ts` e `print/print-dialog.spec.tsx`.

E2e, na esteira: os seis da seção 4 e os que arrastam ou medem blocos sem ter mudado: `process-editor.spec.ts`, `process-editor-reference.spec.ts`, `process-editor-acceptance.spec.ts`, `process-editor-acceptance-view.spec.ts`, `process-editor-operations.spec.ts`, `process-sequence-flows.spec.ts` e `process-print.spec.ts`.
