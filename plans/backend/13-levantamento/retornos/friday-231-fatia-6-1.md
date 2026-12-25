# Retorno da fatia 6.1 (issue #231): nome da ligação e barra do caminho padrão

Situação: FINAL

Nada foi compilado, formatado nem testado: o pedido proíbe rodar validação. O que está aqui foi conferido só por leitura.

Siglas: FE é `apps/frontend/backoffice/src/app/(painel)/processos`; E2E é `apps/frontend/backoffice-e2e/src`; PDT é `packages/process-document/src/test/java/dev/processplatform/process/document`.

## O que foi feito

1. **Conversão**: `toProcessGraph` (FE/process-graph.ts) copia o `data` da ligação. Os dois chamadores ficam corrigidos sem edição: `editor-document.ts:33` (o editor, que reabre o rascunho por `editor-opening.ts` e `use-process-editor.ts:45`) e `viewer/use-run-levels.ts:86` e `:172` (a execução e a simulação). O desenho diz que `use-draft.ts` também a chama; no código, não chama. Ligação sem nome continua sem `data`, como nos documentos antigos.
2. **Nome para o leitor de tela**: `displayEdges` acrescenta "caminho padrão" depois do rótulo e antes do problema: "Conexão de Valor alto? para Pagar, Não, caminho padrão". No diagrama da execução, "caminho percorrido" continua por último.
3. **Barra**: `EdgeDisplay` ganhou o campo opcional `mark`, calculado do desenho (ramo padrão da Decisão e da Decisão inclusiva). Como é derivado, a barra muda ou some junto com o caminho padrão.
4. **Linha com sinal**: `SequenceFlowLine` (FE/edges/sequence-flow-marks.tsx, novo) desenha a linha e o marcador SVG no começo dela. As duas linhas, a do editor e a da execução, usam o mesmo componente.
5. **Nome no diagrama da execução**: `run-edge.tsx` já desenhava `display.text`; o nome não aparecia porque a conversão o perdia. A correção está no item 1.
6. **Legendas**: `DefaultFlowLegend`, no mesmo arquivo, aparece no seletor de bloco (lista "Legenda das conexões") e na "Legenda do diagrama" da execução.
7. **Estilos**: `_process-notation.scss`, só com variáveis do tema (claro e escuro). O sinal acompanha a cor da linha nos estados com problema, selecionada, percorrida, que sai e que chega.
8. **Observabilidade**: nenhum sinal novo, como diz o desenho (seção 6.1). A fatia não cria rota, comando, fato nem efeito; a prova é o nome voltar na leitura.

## Arquivos

`backoffice`:

- alterados: FE/process-graph.ts, FE/process-graph.spec.ts, FE/edges/process-edge.tsx, FE/viewer/run-edge.tsx, FE/viewer/run-legend.tsx, FE/block-picker.tsx, FE/block-picker.spec.tsx, `apps/frontend/backoffice/src/scss/_process-notation.scss`
- criados: FE/edges/sequence-flow-marks.tsx, FE/edges/sequence-flow-marks.spec.tsx, FE/edges/process-edge.spec.tsx, FE/viewer/run-edge.spec.tsx, FE/viewer/run-legend.spec.tsx

`backoffice-e2e`:

- criado: E2E/process-sequence-flows.spec.ts (sem arquivo de apoio novo)

`process-document`:

- alterado: PDT/GraphDocumentTest.java (só teste)

## Prova por requisito (34)

Os testes citados existem no código e ainda não rodaram.

- **T1**: E2E/process-sequence-flows.spec.ts, "o nome dado a uma ligação continua ao reabrir o editor e aparece no diagrama da execução". Apoio: FE/edges/process-edge.spec.tsx, "mostra o nome dado à conexão depois de salvar e reabrir o editor", e FE/viewer/run-edge.spec.tsx, "mostra o nome dado à conexão no desenho da versão".
- **T2**: PDT/GraphDocumentTest.java, `keepsTheNameAndTheEndsOfEachFlowInTheRoundTrip`, no serviço; FE/process-graph.spec.ts, "devolve igual a ligação %s" (simples, do ramo com condição, do ramo padrão e sem nome), no painel.
- **T3**: PDT/GraphDocumentTest.java, `refusesADocumentOutOfShapeNamingWhereItIs`, casos `graph.edges[0].source` (sem origem) e `graph.edges[0].target` (sem destino e com uma lista de destinos).

| Requisito | O que pede                                       | Teste                                                                                                                                                                                                                                                                                                                                                                                                                          |
| --------- | ------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 01:01-055 | ligação simples, Descriptive                     | T1 e T2                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 01:01-056 | id da simples, Descriptive                       | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-057 | nome da simples, Descriptive                     | T1 e T2                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 01:01-058 | origem da simples, Descriptive                   | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-059 | destino da simples, Descriptive                  | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-142 | id da condicional, Analytic                      | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-143 | nome da condicional, Analytic                    | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-144 | origem da condicional, Analytic                  | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-145 | destino da condicional, Analytic                 | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-148 | id da padrão, Analytic                           | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-149 | nome da padrão, Analytic                         | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-150 | origem da padrão, Analytic                       | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-151 | destino da padrão, Analytic                      | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-289 | ligação simples, Common Executable               | T1 e T2                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 01:01-290 | id da simples, Common Executable                 | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-291 | nome da simples, Common Executable               | T1 e T2                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 01:01-292 | origem da simples, Common Executable             | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-293 | destino da simples, Common Executable            | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-295 | id da condicional, Common Executable             | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-296 | nome da condicional, Common Executable           | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-297 | origem da condicional, Common Executable         | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-298 | destino da condicional, Common Executable        | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-301 | id da padrão, Common Executable                  | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-302 | nome da padrão, Common Executable                | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-303 | origem da padrão, Common Executable              | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-304 | destino da padrão, Common Executable             | T2                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 01:01-549 | elemento Sequence Flow                           | `FlowCases.movesTheTokenAlongTheFlow` (`packages/process-graph`, já existia; caso "01:01-633")                                                                                                                                                                                                                                                                                                                                 |
| 01:01-631 | elemento Normal Flow                             | o mesmo caso                                                                                                                                                                                                                                                                                                                                                                                                                   |
| 03:03-020 | nome de um elemento do fluxo                     | FE/process-graph.spec.ts, "mantém o nome dado à ligação" e "diz o nome dado à conexão". **Fecha só na 6.4**: o nome próprio na saída de nome fixo (Aprovado, Prazo expirado) não entra aqui, como diz o desenho                                                                                                                                                                                                                |
| 03:03-087 | uma origem e um destino                          | T3                                                                                                                                                                                                                                                                                                                                                                                                                             |
| 03:03-095 | condicional que sai de desvio não leva o losango | "não põe o losango vazio na conexão condicional que sai de desvio", em FE/edges/process-edge.spec.tsx e em FE/viewer/run-edge.spec.tsx                                                                                                                                                                                                                                                                                         |
| 03:03-099 | barra na ligação padrão                          | "põe a barra na conexão do ramo padrão da %s" (Decisão e Decisão inclusiva), nos dois specs das linhas; "leva a barra para outra conexão quando o caminho padrão muda, e a tira sem ele" (editor); e2e "a barra fica na ligação do caminho padrão, muda com ele e some sem ele" e "o diagrama da execução mostra a barra do caminho padrão da versão e a explica na legenda". **A barra na ligação de atividade entra na 6.5** |
| 03:03-101 | `sourceRef`                                      | T3 (sem origem) e T2                                                                                                                                                                                                                                                                                                                                                                                                           |
| 03:03-105 | `targetRef`                                      | T3 (sem destino) e T2                                                                                                                                                                                                                                                                                                                                                                                                          |

## Decisões

Nenhuma decisão depende do mantenedor para o código entrar. Há um conflito de texto entre a issue e o desenho, na seção "Mudanças fora da minha lista", item 4.

1. **Como a conversão enxerga o nome da ligação** (`GraphEdge` não declara `data`)
   - Opções: A, uma interface local `NamedEdge` que estende `GraphEdge`. Não toca o modelo, mas repete a do `draft.ts`. B, declarar `data` em `GraphEdge`. Fica um tipo só, mas muda `model/blocks.ts`, que é da outra sessão. C, conversão de tipo no ponto de uso. É curta e esconde erro do compilador.
   - Escolhida: A. É o padrão de `EdgeWithData`. Fonte: FE/model/draft.ts:29.
2. **Onde o sinal é calculado**
   - Opções: A, campo `mark` em `EdgeDisplay`, derivado do desenho a cada mudança. B, gravar o sinal no `data` da ligação. Fica à mão da linha, mas grava dado derivado no documento. C, a linha ler o bloco de origem no React Flow. Dispensa o campo, mas repete a regra em duas linhas.
   - Escolhida: A. O contexto existe para entregar o que é calculado "sem guardar dado derivado nela". Fonte: FE/edges/edge-display-context.tsx:21. O campo é opcional, e nenhum teste existente precisou mudar.
3. **Como desenhar o sinal**
   - Opções: A, um marcador SVG por ligação, dentro do grupo dela, com id de `useId`. Repete o desenho em cada ligação padrão. B, um marcador único por canvas. Evita a repetição, mas pede edição de `process-canvas.tsx` e `run-canvas.tsx`, fora da lista, e o sinal não acompanha a cor de cada linha. C, um traço solto calculado pela posição da saída. Não usa marcador, e o desenho pede marcador.
   - Escolhida: A. A simulação abre sobre o editor com as mesmas ligações na mesma página, e um id tirado da ligação se repetiria.
4. **Ordem dentro do grupo da ligação**
   - Opções: A, o marcador depois do traço. B, antes, como é comum em SVG.
   - Escolhida: A. O `clickEdge` do e2e usa o primeiro `path` do grupo (E2E/support/flow-geometry.ts:102), e com B todos os cliques em ligação padrão errariam o ponto. Um teste fixa a ordem ("mantém o traço da linha antes do desenho do sinal").
5. **O losango vazio, que nenhuma ligação usa ainda**
   - Opções: A, criar o marcador já, sem que o desenho atual o produza. Cumpre o pedido e deixa a 6.5 só com a regra, mas fica sem uso na tela até lá. B, deixar para a 6.5. Não há código sem uso, mas descumpre o item 2 do pedido.
   - Escolhida: A. A condição hoje só mora no ramo de um desvio (D07), e ligação que sai de desvio não leva losango (03:03-095). O marcador está testado; a tela não o mostra.
6. **Decisão não automática com caminho padrão**
   - Opções: A, mostrar a barra sempre que há ramo padrão. B, só na decisão automática. O sinal acompanharia a regra calculada, mas a pessoa escolheria um padrão e não veria nada.
   - Escolhida: A. O campo "Caminho padrão" aparece nos dois casos. Fonte: FE/properties/branch-editor.tsx:237.
7. **Abertura paralela com `defaultBranchId` sobrando no documento**
   - Opções: A, ignorar. B, mostrar a barra.
   - Escolhida: A. Esse bloco não tem caminho padrão; a barra exige saída com significado "condição". Fonte: FE/model/ports.ts:54.
8. **Onde entra "caminho padrão" no nome falado**
   - Opções: A, depois do rótulo e antes do problema e de "caminho percorrido". B, no fim. Mudaria a ordem de textos que testes já fixam.
   - Escolhida: A. Nenhum e2e atual compara o nome de uma ligação de ramo padrão (busca por `Conexão de` e por `defaultBranchId`).
9. **Forma da legenda no seletor de bloco**
   - Opções: A, lista com nome acessível. B, seção com título, como os grupos de blocos. Viraria uma `region` a mais e quebraria testes que contam regiões (`block-picker.spec.tsx`, "soma a busca ao que cabe no pedido").
   - Escolhida: A. É também a forma da legenda da execução.
10. **Cor do sinal**
    - Opções: A, variável de CSS por estado da ligação. B, `context-stroke`. É uma linha só, mas não conferi o suporte nos navegadores. C, cinza fixo, como a seta. É simples, mas destoa da linha em vermelho ou verde.
    - Escolhida: A.
11. **Como testar as duas linhas**
    - Opções: A, montar o `ProcessEditor` e o `ProcessRunViewer` inteiros. É mais lento, mas prova a troca do padrão pelo painel e o nome depois de salvar e reabrir. B, montar só a linha com contextos falsos. É rápido e não prova o caminho completo.
    - Escolhida: A. É a montagem dos specs vizinhos. O marcador isolado tem spec próprio.
12. **Onde ficam os casos do sinal calculado do desenho**
    - Opções: A, em `sequence-flow-marks.spec.tsx`. B, em `process-graph.spec.ts`, que já passa de 500 linhas.
    - Escolhida: A.
13. **Recusa da ligação sem ponta, em Java**
    - Opções: A, casos novos no teste parametrizado que já confere o trecho do erro. B, um teste novo.
    - Escolhida: A. Mesma asserção, sem repetir código.
14. **Arquivo de apoio do e2e (`support/sequence-flows.ts`)**
    - Opções: A, não criar. B, criar.
    - Escolhida: A. O desenho só serve a este spec, como em `process-loop.spec.ts`.

## O que a tela mostra de novo

| Tela                            | Novidade                                                    | Prova                                                      |
| ------------------------------- | ----------------------------------------------------------- | ---------------------------------------------------------- |
| Editor, `/processos`            | o nome da ligação continua depois de salvar e reabrir       | T1                                                         |
| Editor, `/processos`            | barra na ligação do caminho padrão                          | e2e "a barra fica na ligação do caminho padrão..."         |
| Editor, seletor de bloco        | lista "Legenda das conexões"                                | e2e "o seletor de bloco explica a barra do caminho padrão" |
| Execução, `/processos/execucao` | nome da ligação, barra e item novo na "Legenda do diagrama" | T1 e e2e "o diagrama da execução mostra a barra..."        |
| Simulação, no editor            | o mesmo diagrama da execução, com nome, barra e legenda     | sem teste próprio; usa o `run-edge.tsx` testado            |
| Leitor de tela, nas duas        | "caminho padrão" no nome da ligação                         | `process-graph.spec.ts`, "diz o caminho padrão no nome..." |

O painel do bloco selecionado na execução também passa a mostrar o nome da ligação livre, porque `step-details.ts:136` lê o mesmo rótulo. É efeito da correção, sem teste novo.

## Testes que já existiam e mudaram

Nenhum teste existente mudou. Em `process-graph.spec.ts`, `block-picker.spec.tsx` e `GraphDocumentTest.java` só há casos acrescentados.

## O que não foi testado

- Nada rodou: Vitest, JUnit, Playwright, build, lint e formatação. O teste que reproduz a perda do nome foi escrito antes da correção, mas não o vi falhar nem passar.
- A aparência da barra (posição perto do ponto de saída, inclinação, contraste nos dois temas) só se confere na tela.

## O que não foi conferido

- O texto da especificação: `tmp/bpmn-13` não existe nesta worktree. Usei os requisitos de `plans/backend/13-requisitos/fluxos-de-sequencia.md`. A inclinação da barra na Figura 8.34 não foi conferida.
- A ordem em que o Next carrega o CSS do React Flow e o global. Supus que o da rota vem depois. Se for o contrário, uma ligação com problema e selecionada fica com a linha vermelha e a barra na cor da seleção.
- O desenho, no jsdom, de ligações que saem de ramos ("Sim", "Não"). Os specs vizinhos só provam a saída única.
- O caminho percorrido no e2e: o `run` simulado devolve `takenExits` vazio. A barra na ligação percorrida só tem prova no spec do componente.
- A quebra de linhas exata do Biome e do Spotless: rode os formatadores antes do lint.

## Desvio do pedido

Fiz uma edição do `process-graph.spec.ts` por script Python no shell, e não pelo Edit: mover casos que eu mesmo tinha acabado de escrever. O resultado foi relido. As demais edições usaram Edit e Write.

## Mudanças fora da minha lista

1. `apps/frontend/backoffice/README.md`, linha nova na tabela depois de "Blocos" (linha 144), com o nome "Conexões":
   > Cada conexão pode ter um nome, dado em "Rótulo" no painel; o nome fica no rascunho e na versão e aparece no canvas e no diagrama da execução. Na que sai de um ramo ou de uma saída com nome fixo, vale o nome da saída. A conexão do caminho padrão da Decisão e da Decisão inclusiva começa com uma barra diagonal, como no BPMN, e o leitor de tela diz "caminho padrão". A barra está explicada no seletor de bloco e na legenda do diagrama da execução.
2. `docs/adr/0016-react-flow-no-editor-de-processos.md`, ao fim do item da linha 18:
   > A conexão do caminho padrão de um desvio leva a barra diagonal do BPMN no começo da linha, no editor e no diagrama da execução.
3. `apps/frontend/backoffice-e2e/AGENTS.md`, ao fim do item "Semeie e leia os processos" (linha 37):
   > O `clickEdge` (`src/support/flow-geometry.ts`) clica no primeiro `path` da conexão: o que uma conexão desenhar a mais vem depois do traço dela. Exemplo com nome e caminho padrão: `src/process-sequence-flows.spec.ts`.
4. **Conflito entre a issue e o desenho**: a issue pede os 34 requisitos em "atendido", mas o desenho (seção 6.1) deixa parte de dois para depois: 03:03-020 fecha na 6.4 e a barra em atividade, do 03:03-099, entra na 6.5. Recomendo marcar 32 como atendidos e manter esses dois como parciais, com a citação da fatia que os fecha.
5. Anexo de `plans/backend/13-partes/06-fluxos-de-sequencia.md`: atualizar as citações, que apontam para `BaseEdge` em `process-edge.tsx:27` e `run-edge.tsx:30`. A linha agora está em `edges/sequence-flow-marks.tsx`.

Para a fatia 19.2 (impressão): a barra vem de graça se a impressão usar o `run-edge.tsx`. A cor dela lê `--process-flow-stroke`, depois `--xy-edge-stroke` e, sem as duas, a cor do texto.

## Validação a rodar, um comando por vez

O filtro de arquivo do Vitest pelo Nx não foi conferido; por isso o comando do painel é o do projeto inteiro.

1. `pnpm format` e depois `pnpm format:check`
2. `~/.claude/bin/heavy-run './gradlew --no-daemon :process-document:spotlessApply'`
3. `~/.claude/bin/heavy-run 'pnpm lint'`
4. `~/.claude/bin/heavy-run './gradlew --no-daemon :process-document:test --tests "*GraphDocumentTest"'`
5. `~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'`
6. `~/.claude/bin/heavy-run 'pnpm nx test backoffice'`
7. `~/.claude/bin/heavy-run 'pnpm nx build backoffice'` (o painel não tem `typecheck`; o build confere os tipos)
8. `~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e -- src/process-sequence-flows.spec.ts'` (na máquina, pede o Floci; no CI, não)
