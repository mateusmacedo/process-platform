# Retorno da fatia 19.2 (#232): impressão do diagrama em páginas

Situação: FINAL 3

As seções 1 a 8 são da primeira rodada. As seções 9 e 10 são as rodadas de correções e valem sobre elas: os itens 7a e 7b estão resolvidos, e a D12 mudou de padrão. **Eu não executei nada em nenhuma das rodadas.**

Siglas: FE = `apps/frontend/backoffice/src/app/(painel)/processos`; PRINT = `FE/print`; E2E = `apps/frontend/backoffice-e2e/src`.

## 1. O que foi feito

- **Folhas (funções puras).** `print-paper.ts` (papel, orientação, escala, área impressa, regra `@page`), `axis-cuts.ts` (onde cortar um eixo), `print-pages.ts` (limites do nível, folhas e o que cai em cada uma), `line-area.ts` (trecho de linha dentro de uma área).
- **Cortes (funções puras).** `page-breaks.ts` (onde cada ligação cruza a borda, a letra do par e o número da outra folha), `symbol-places.ts` (lugar do símbolo na folha, sem um cobrir o outro), `print-plan.ts` (junta folhas e símbolos; blocos que a cópia de cada folha precisa ter; teto de 60 folhas).
- **Medida.** `print-levels.ts` (processo principal e cada subprocesso, com as marcas da execução quando há), `level-ruler.tsx` (desenha o nível fora da tela), `measure-level.ts` (lê blocos, textos e o traço de cada ligação).
- **Tela.** `print-dialog.tsx`, `use-print-dialog.ts` (estado e prazo de 15 s), `print-options.tsx`, `print-preview.tsx` (uma folha por vez), `print-page.tsx`, `off-page-connector.tsx`, `print-flow.tsx` (cópia parada do React Flow), `run-print.tsx` (entrada no diagrama da execução).
- **Papel.** `print-job.tsx`: monta as folhas direto no `body`, espera todas ficarem prontas, chama `window.print()` e desmonta no `afterprint`. `_process-print.scss` tem as regras `@media print`.
- Nenhuma biblioteca nova.

## 2. Arquivos

**backoffice, criados**

- `PRINT/`: `axis-cuts.ts`, `level-ruler.tsx`, `line-area.ts`, `measure-level.ts`, `off-page-connector.tsx`, `page-breaks.ts`, `print-dialog.tsx`, `print-flow.tsx`, `print-job.tsx`, `print-levels.ts`, `print-options.tsx`, `print-page.tsx`, `print-pages.ts`, `print-paper.ts`, `print-plan.ts`, `print-preview.tsx`, `run-print.tsx`, `symbol-places.ts`, `use-print-dialog.ts`
- `PRINT/` (testes): `line-area.spec.ts`, `measure-level.spec.ts`, `off-page-connector.spec.tsx`, `page-breaks.spec.ts`, `print-dialog.spec.tsx`, `print-levels.spec.ts`, `print-pages.spec.ts`, `print-paper.spec.ts`, `print-plan.spec.ts`, `symbol-places.spec.ts`
- `apps/frontend/backoffice/src/scss/_process-print.scss`

**backoffice, alterados**

- `FE/editor-toolbar.tsx` e `editor-toolbar.spec.tsx` (botão "Imprimir")
- `FE/viewer/process-run-viewer.tsx` e `process-run-viewer.spec.tsx` (entrada da impressão)
- `apps/frontend/backoffice/src/scss/styles.scss` (uma linha)

**backoffice-e2e, criados**

- `E2E/process-print.spec.ts` e `E2E/support/process-print.ts`

## 3. Decisões

**D1. Como o botão do editor abre a janela.**
Opções: (A) `onPrint` opcional na barra, como o `onSimulate`, e quem chama abre a janela: segue o padrão, mas pede mudança em `editor-top.tsx`; (B) a barra lê o grafo do React Flow e abre a janela sozinha: nada fora da lista, mas só alcança o nível aberto, sem raias nem processo principal, e quebra os testes da barra, que a montam sem o provedor.
Escolhida: A. Fonte: `FE/editor-toolbar.tsx:29`, `FE/editor-top.tsx:53`.

**D2. Como cada folha é desenhada.**
Opções: (A) uma cópia parada do React Flow por folha: mesmos blocos e ligações, mais pesada; (B) clonar o DOM do canvas: leve, mas repete ids, e a seta some quando o canvas original fica com `display: none`; (C) desenho próprio em SVG: duplica a notação.
Escolhida: A, com provedor e `id` próprios. Fonte: desenho, risco 6 (linha 1261); comentário de `MarkerDefinitions.tsx` no source map do pacote 13.0.2.

**D3. Com que aparência o editor imprime.**
Opções: (A) os blocos e as ligações do diagrama da execução, sem marcas: um desenho só para as duas telas, sem o "+" nem marca de problema; (B) os do editor, escondendo o que é da tela.
Escolhida: A. Consequência: **problema de validação não sai no papel**. O nome da ligação e a barra do caminho padrão da 6.1 saem sozinhos, porque vêm de `run-edge.tsx`.

**D4. Onde cortar.**
Opções: (A) o corte recua para não partir bloco nem texto, desde que a folha fique ao menos meio cheia; (B) corte fixo no tamanho da folha: mais simples, parte blocos ao meio.
Escolhida: A. Bloco maior que a folha é partido, porque não há outro jeito.

**D5. De onde vem o traço da ligação.**
Opções: (A) ler o `d` do SVG desenhado; (B) recalcular com `getSmoothStepPath`.
Escolhida: A, porque é a linha que a pessoa vê, e não depende do que a 6.1 muda no componente.

**D6. Símbolo do par.**
O evento Link (círculo duplo com seta), cheio onde a ligação sai e vazado onde recomeça, com a letra e "folha N". Letra única na impressão inteira; ligação que atravessa uma folha do meio tem dois pares. O símbolo não encolhe com a escala. Fonte: D25 do desenho e requisito 10:10-218 (`13-requisitos/artefatos-e-notacao.md:135`).

**D7. Prévia.**
Opções: (A) uma folha por vez, com "Folha anterior" e "Próxima folha"; (B) todas juntas, mais pesada.
Escolhida: A. O desenho pede as folhas na prévia (linha 801) e avisa do peso (linha 1261).

**D8. Regra `@page`.**
Opções: (A) `<style>` montado só enquanto há impressão, com o papel escolhido; (B) páginas nomeadas no SCSS: tudo na folha de estilo, mas não pude conferir o comportamento do tamanho por página nomeada.
Escolhida: A. Margem de 10 mm.

**D9. Opções oferecidas.**
Papel A4, A3 e Carta; retrato e paisagem; 100%, 75%, 50% e 25%. Começa em A4, retrato, 100%, com o nível aberto na tela marcado (no diagrama da execução, o processo principal). Teto de 60 folhas e prazo de 15 s são números meus, em constantes (`MAX_SHEETS`, `DRAWING_TIMEOUT`). **Precisa do mantenedor**, se quiser outros valores.

**D10. Desenho congelado.**
A janela imprime o desenho e as marcas de quando abriu; a execução em andamento muda por baixo e recomeçaria a medida.

**D11. Blocos arrastados no diagrama da execução não mudam a impressão.** **Precisa do mantenedor.**
Opções: (A) sai o desenho publicado; (B) sai a arrumação da tela, o que pede mudança em `run-levels.tsx`, onde esse estado mora.
Escolhida: A. Perde: um desenho com blocos sobrepostos sai sobreposto, mesmo depois de "Organizar".

**D12. Simulação.** **Precisa do mantenedor.**
A simulação usa o mesmo diagrama e já está numa janela. Duas janelas do CoreUI abertas fecham juntas no Escape, e a prisão de foco da primeira puxa o foco de volta. Criei a propriedade `printable` (padrão: oferece) para a simulação desligar; a linha está na seção 7.

**D13. Raias no papel.**
Terminam junto do último bloco (no canvas elas sobram para soltar o próximo, o que daria folha vazia), e o nome fica centralizado na parte que aparece em cada folha.

**D14. O que não sai no papel.**
Pontos de ligação e o botão "Abrir" do subprocesso. A folha é sempre clara, mesmo com o painel no tema escuro.

## 4. O que a tela mostra e a prova

| Item                                                        | Prova (escrita, não executada)                                                                                          |
| ----------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------- |
| Papel, orientação, escala e níveis                          | `print-dialog.spec.tsx`: "refaz as folhas pelo papel, pela orientação e pela escala", "avisa do nível sem elementos..." |
| Número de folhas antes de imprimir                          | `print-dialog.spec.tsx`: "avisa que prepara as folhas e diz quantas são"                                                |
| Par com a mesma letra e o número da outra folha (01:01-680) | `page-breaks.spec.ts`: "dá à ligação cortada um par..."; `print-dialog.spec.tsx`; e2e "o processo de duas folhas..."    |
| Desenho que cabe numa folha não tem símbolo                 | `page-breaks.spec.ts`, `print-dialog.spec.tsx` e e2e                                                                    |
| Aviso do nível sem elementos                                | `print-dialog.spec.tsx` e e2e                                                                                           |
| Erro quando a medida não fica pronta, com nova tentativa    | `print-dialog.spec.tsx`, na prévia e na hora de imprimir                                                                |
| Só as folhas vão para o papel                               | e2e "no papel saem só as folhas...", com `emulateMedia`                                                                 |
| Botão da barra                                              | `editor-toolbar.spec.tsx`                                                                                               |
| Entrada no diagrama da execução, com as marcas              | `process-run-viewer.spec.tsx` e e2e                                                                                     |

Observabilidade: a impressão não faz pedido nenhum; o que falha aparece na janela (`ErrorState`).

## 5. Testes que já existiam

Só ganharam casos; nenhuma asserção antiga mudou.

- `editor-toolbar.spec.tsx`: `onPrint` nos handlers e dois casos.
- `process-run-viewer.spec.tsx`: dois casos.

## 6. Não testado e não conferido

- **Não testado:** tudo. Tipos, formatação, lint, testes unitários, e2e e cobertura.
- **Não conferido no navegador:** número de páginas do PDF (folha em branco a mais), `@page` em Firefox e Safari, setas e cores no papel, aparência do símbolo, tempo com muitas folhas. O fechamento pede imprimir em PDF um processo de três folhas e conferir as letras.
- **Limite conhecido:** duas ligações que cruzam a borda no mesmo ponto têm os símbolos afastados, e um deles fica ao lado da linha.
- O crédito "React Flow" aparece em cada folha, como nos outros diagramas do painel; não o removi.

## 7. Mudanças necessárias fora da minha lista

**a) `FE/editor-top.tsx` (aplicada na seção 9).**

```tsx
import { PrintDialog } from './print/print-dialog';
// junto do estado `simulating`
const [printing, setPrinting] = useState(false);
// no <EditorToolbar>, depois de onSimulate
onPrint={() => setPrinting(true)}
// depois do bloco da SimulationDialog
{printing ? (
  <PrintDialog
    document={editor.document}
    openPath={editor.path}
    onClose={() => setPrinting(false)}
  />
) : null}
```

A documentação do componente passa a citar "e a simulação e a impressão que ela abre". Falta também um teste do editor que abra a janela por esse botão; hoje só o e2e cobre essa ligação.

**b) `FE/simulation-run.tsx` (não é mais necessária; veja a seção 9).** No `<ProcessRunViewer>`: `printable={false}`.

**c) `apps/frontend/backoffice/README.md`.**

- Na tabela, depois da linha "Simulação": `| Impressão | "Imprimir", na barra do editor e no diagrama da execução, divide o desenho em folhas pelo papel, pela orientação e pela escala, com os níveis que a pessoa marca. A ligação que passa para outra folha leva o Off-Page Connector nas duas, com a mesma letra e o número da outra. Sai pela impressão do navegador, até 60 folhas por vez. |`
- Na árvore, depois de `viewer/`: `print/    # impressão do diagrama em folhas: cortes, prévia e o Off-Page Connector`

**d) `apps/frontend/backoffice-e2e/AGENTS.md`.** Na lista de apoio: "Impressão do diagrama (`src/support/process-print.ts`): `tallProcess()` ocupa duas folhas A4; `countPrints(page)`, antes do `goto`, troca a janela de impressão do navegador por uma contagem, e `finishPrinting(page)` a fecha. Exemplo: `src/process-print.spec.ts`."

**e) ADRs 0016 e 0017** (a impressão nos dois diagramas; desenho, linha 743) e o requisito **01:01-680** para "atendido" em `13-requisitos/artefatos-e-notacao.md:36`, depois da prova.

## 8. Validação, um comando por vez

1. `pnpm format` (há linhas que o formatador vai quebrar) e depois `pnpm format:check`
2. `~/.claude/bin/heavy-run 'pnpm nx test backoffice -- src/app/\(painel\)/processos/print'` (não conferi se o alvo aceita o filtro assim)
3. Os specs `editor-toolbar`, `viewer/process-run-viewer` e `simulation-dialog`, do mesmo jeito
4. `pnpm lint`
5. `pnpm nx typecheck backoffice-e2e`
6. `pnpm nx build backoffice` (é ele que confere os tipos do painel)
7. `pnpm nx e2e backoffice-e2e -- src/process-print.spec.ts`

## 9. Rodada de correções

### 9.1 O que mudou

1. **`noSvgWithoutTitle`.** O `<svg>` do símbolo ganhou o próprio `aria-hidden="true"`, como em `FE/edges/sequence-flow-marks.tsx:82`. O texto falado continua no `visually-hidden`.
2. **Os quatro `!important` saíram** de `_process-print.scss`. Quem tira o resto da tela do papel agora é `PRINT/isolate-sheets.ts`, chamado pelo `print-job.tsx` enquanto a janela de impressão está aberta e desfeito no `afterprint` ou no desmonte (decisão D15).
3. **Botão do editor ligado.** `FE/editor-top.tsx` abre a `PrintDialog` com o desenho do editor e o nível aberto. Teste novo em `FE/editor-top.spec.tsx`: o botão abre a janela com as folhas, e o subprocesso aberto já vem marcado.
4. **`printable` com padrão `false`.** `FE/execucao/run-situation.tsx` passa `printable`; a simulação fica sem a entrada, e `simulation-run.tsx` não foi tocado. Testes: `process-run-viewer.spec.tsx` (com e sem), `run-diagram.spec.tsx` (a tela da execução oferece) e um caso no e2e (a simulação não oferece).

### 9.2 Decisões

**D15. Como tirar o resto da tela do papel sem `!important`.**

- (A) Seletor mais específico: não funciona. A janela tem `display: block` no próprio elemento (`CModal.js:104`), e a casca do painel usa `d-flex` (`default-layout.tsx:131`), que no tema é `display: flex !important`.
- (B) Guardar e devolver o estilo em linha do `body`: resolve o `overflow`, mas não o `display`. E, se a janela for desmontada no meio da impressão, a limpeza dela roda antes da nossa, e devolver o valor guardado deixaria a página sem rolagem.
- (C) Classes do tema: `d-print-none` em cada vizinho das folhas no `body` e `overflow-visible` no `body`, postas e tiradas pelo código.

Escolhida: **C**. O painel já usa `d-print-none` no cabeçalho, no menu e no rodapé (`app-header.tsx:94`, `app-sidebar.tsx:98`, `app-footer.tsx:10`), a classe vem depois do `d-flex` no CSS do tema, e o estilo em linha do `body` não é tocado. O `!important` continua existindo, mas dentro do CoreUI. Quem já tinha `d-print-none` continua com ela.
Consequência: o isolamento vale só com a janela de impressão aberta, e não mais desde a montagem das folhas; nesse intervalo a página de trás volta a ter rolagem.
Retirei também a regra de altura do `html` e do `body`: nem o painel nem o reboot do CoreUI define altura neles.

**D12, revista.** O padrão invertido foi definido por você: só quem pede oferece a impressão.

### 9.3 Arquivos desta rodada

- **backoffice, criados:** `PRINT/isolate-sheets.ts`, `PRINT/isolate-sheets.spec.ts`, `FE/editor-top.spec.tsx`
- **backoffice, alterados:** `PRINT/off-page-connector.tsx`, `PRINT/print-job.tsx`, `PRINT/print-dialog.spec.tsx`, `FE/editor-top.tsx`, `FE/viewer/process-run-viewer.tsx`, `FE/viewer/process-run-viewer.spec.tsx`, `FE/execucao/run-situation.tsx`, `FE/execucao/run-diagram.spec.tsx`, `apps/frontend/backoffice/src/scss/_process-print.scss`
- **backoffice-e2e, alterado:** `E2E/process-print.spec.ts`

`run-diagram.spec.tsx` já existia e ganhou só um caso.

### 9.4 Não testado

Nada desta rodada foi executado: tipos, Biome, testes e e2e. O jsdom não aplica o CSS, então os testes unitários conferem que as classes entram e saem; que só as folhas aparecem no papel é o caso "no papel saem só as folhas..." do e2e que confere. Continua valendo a lista da seção 6 para o navegador.

### 9.5 Validação, um comando por vez

1. `pnpm format`, depois `pnpm lint`
2. Os specs de `processos/print`, `processos/editor-top`, `processos/viewer/process-run-viewer`, `processos/execucao/run-diagram` e `processos/simulation-dialog`
3. A checagem de tipos do painel e do e2e, como na rodada anterior
4. `pnpm nx e2e backoffice-e2e -- src/process-print.spec.ts` (agora com 6 casos)

## 10. Rodada da esteira

### 10.1 A causa do e2e

A área de ferramentas não cobre o canvas, e a minha entrada não estava nela: era **uma linha própria acima da legenda**. O problema é a altura.

- A partir de 992 px, o canvas ocupa "a altura que sobra", sem mínimo (`_process-viewer.scss`, `min-height: 0`). O teste usa a janela padrão, de 1280 x 720.
- Cada linha acima do canvas sai da altura dele. Com ele baixo demais, o desenho não cabe nem no menor zoom (0,1), e "Preencher o pedido", o segundo bloco de cima, fica cortado para fora. No ponto do clique está a barra de ferramentas, que é o que o Playwright relatou.

O PR tirou altura em dois lugares (estimativa pelas regras de estilo e pela largura dos textos em três fontes; a esteira não guardou artefato, só o registro):

|                                                                      | Altura interna do canvas neste teste |
| -------------------------------------------------------------------- | ------------------------------------ |
| Antes do PR                                                          | cerca de 144 px                      |
| Linha própria do "Imprimir" (19.2)                                   | menos 39 px                          |
| Item "Caminho padrão" na legenda, que passa de 3 para 4 linhas (6.1) | menos 22 px                          |
| Com as duas                                                          | cerca de 83 px                       |
| Mínimo para o centro do bloco aparecer                               | cerca de 87 px                       |
| Depois desta correção                                                | cerca de 122 px                      |

A conta bate com a falha, mas é estimativa: quem confirma é o e2e.

### 10.2 O que mudou

1. **E2E.** O "Imprimir" foi para a linha do "Organizar" e do "Voltar ao desenho", em `run-levels.tsx`. O texto de ajuda ocupa o que sobra ao lado dos botões e, se precisar, quebra em duas linhas que cabem na altura de um botão. A barra fica com a mesma altura de antes do PR. O teste do e2e não foi tocado; em `process-run-viewer.spec.tsx`, o caso da impressão confere que o botão está junto do "Organizar".
2. **S7761.** `measure-level.ts` lê `edge.dataset.id`. Era o único `data-*` lido por `getAttribute`; o que resta é o `d` do traço, que não é `data-*`.
3. **S7776.** `LATERAL_SIDES` é um `Set`. O mesmo padrão existia com `edgeIds.includes`, em `print-page.tsx` e em `print-plan.ts`: virou `sheetEdges()`, em `print-plan.ts`, com `Set` e teste próprio. Não sobrou `includes` em `print/`.

### 10.3 Decisões

**D16. Como a entrada deixa de tirar altura do canvas.**

- (A) Na linha dos controles, com o texto de ajuda encolhendo ao lado: altura zero a mais, e muda só a barra.
- (B) Na linha dos controles, sem mexer no texto: em duas das três fontes que medi, o texto cai para outra linha e tira cerca de 29 px.
- (C) A barra deixar passar o clique: não resolve, porque o bloco está fora da área visível do canvas, e não embaixo da barra.
- (D) Altura mínima no canvas: ataca a origem, mas muda a rolagem da página inteira e está fora do trecho liberado.

Escolhida: **A**.

**Para decidir depois (D).** A 1280 x 720 o diagrama da execução tem pouco mais de 100 px de altura, e já era assim antes. Qualquer linha nova acima dele, inclusive uma quebra da legenda, volta a causar isto. Recomendo uma altura mínima no canvas a partir de 992 px, numa issue própria.

### 10.4 Outros e2e no mesmo caso

| Teste                                                                        | Janela      | Situação                                                   |
| ---------------------------------------------------------------------------- | ----------- | ---------------------------------------------------------- |
| `process-subprocess.spec.ts:85` ("Abrir Pagamento", perto do fim do desenho) | 1280 x 720  | Mesmo risco. Passou com o canvas menor do que fica agora   |
| `process-run-access.spec.ts:201` (etapa atual)                               | 1280 x 720  | Mesmo risco, com desenho menor. Passou                     |
| `process-run-activity`, `process-run-signals`, `process-run-timer`           | 1600 x 1000 | Sem risco                                                  |
| `process-loop`, `process-sequence-flows`, `process-print`                    | 1600 x 1000 | Não clicam em bloco do diagrama da execução perto da barra |

### 10.5 Arquivos alterados (só backoffice)

- `FE/viewer/run-levels.tsx`, `FE/viewer/process-run-viewer.tsx`, `FE/viewer/process-run-viewer.spec.tsx`
- `PRINT/run-print.tsx`, `PRINT/measure-level.ts`, `PRINT/print-page.tsx`, `PRINT/print-plan.ts`, `PRINT/print-plan.spec.ts`
- `apps/frontend/backoffice/src/scss/_process-viewer.scss` (só `.process-run-viewer__tools`)

### 10.6 Não testado

Nada desta rodada foi executado. Para conferir: formatação e lint, tipos, os specs de `print/` e `viewer/process-run-viewer`, e na esteira `process-runs.spec.ts`, `process-subprocess.spec.ts` e `process-print.spec.ts`. A regra do texto de ajuda vale também na simulação, que usa a mesma barra; não vi o resultado na tela.
