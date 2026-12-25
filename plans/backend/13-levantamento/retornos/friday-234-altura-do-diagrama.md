# Retorno: altura mínima do diagrama da execução (issue #234)

Situação: FINAL

Nada foi executado (sem testes, build, tipos, formatador nem navegador). Toda altura abaixo é **conta**, feita pelas regras de estilo e pela largura dos textos em três fontes (Noto Sans, Liberation Sans e DejaVu Sans), e não medida na tela.

## 1. A causa, confirmada pela leitura

A partir de 992 px, a página tem a altura da janela, e cada elemento até o canvas pode encolher até zero:

| Elemento                                                     | Regra                                                  | Efeito                                         |
| ------------------------------------------------------------ | ------------------------------------------------------ | ---------------------------------------------- |
| `.wrapper`                                                   | `height: 100dvh` (`_custom.scss:120`)                  | A casca tem a altura da janela                 |
| `main.body`                                                  | `min-height: 0; overflow-y: auto` (`_custom.scss:124`) | É quem pode rolar                              |
| `.container-fluid`                                           | `flex: 1 1 0; min-height: 30rem` (`_custom.scss:131`)  | Mínimo fixo de 480 px, que não olha o conteúdo |
| `.card.page-fill`                                            | `flex: 1 1 0; min-height: 0` (`_custom.scss:139`)      | Encolhe sem limite                             |
| `.process-page__body`                                        | `min-height: 0` (`_custom.scss:316`)                   | Encolhe sem limite                             |
| `.process-run`, `.process-run-viewer`, `__body` e `__canvas` | `min-height: 0` (`_process-viewer.scss`)               | Encolhem sem limite                            |

Título, situação, botões, legenda e barra não encolhem, então toda a falta de altura cai no canvas. A área de conteúdo não rola porque nada nela fica maior que a janela.

Por isso, pôr o mínimo só no canvas não bastaria: ele vazaria do cartão, por cima da linha do tempo. A cadeia inteira precisava respeitar o conteúdo.

## 2. O que mudou

`apps/frontend/backoffice/src/scss/_process-viewer.scss`, só a partir de 992 px:

1. `.process-run-viewer__body` (o diagrama e o painel do bloco) ganhou `min-height: 24rem`; o canvas se estica até ele.
2. `.process-run` e `.process-run-viewer` perderam o `min-height: 0`.
3. O contêiner, o cartão e o corpo da página, só quando contêm `.process-run`, passam a `min-height: auto`. A lista de execuções e as outras páginas `page-fill` ficam como estavam.
4. Na página, o corpo do diagrama tem `flex-basis: 0`, para um painel de bloco comprido rolar por dentro, como hoje, em vez de aumentar a página.
5. O `WHY:` da barra foi atualizado: uma linha a mais tira altura do canvas ou, com ele no mínimo, empurra o diagrama para baixo.

Nenhum `.tsx` mudou, nem `_custom.scss` e `_process-run.scss`. Abaixo de 992 px nada muda (`70vh`, mínimo de `28rem`).

## 3. A conta da altura do canvas

Execução do "Pedido de compra", com quem pode gerir execuções. "Com dados" é depois da primeira etapa concluída, quando aparece a linha "Dados do processo".

| Janela      | Estado    | Antes        | Depois | Rolagem da página |
| ----------- | --------- | ------------ | ------ | ----------------- |
| 1280 x 720  | sem dados | 142 px       | 384 px | cerca de 242 px   |
| 1280 x 720  | com dados | 103 px       | 384 px | cerca de 281 px   |
| 1600 x 1000 | sem dados | 465 a 467 px | igual  | nenhuma           |
| 1600 x 1000 | com dados | 426 a 428 px | igual  | nenhuma           |

- **Como sai o número em 1600 x 1000, com dados.** Janela 1000, menos cabeçalho 138 e rodapé 49, dá 813. Menos margem, bordas e espaçamento do cartão (58), dá 755. As linhas em volta do canvas somam cerca de 328.
- **Janelas do meio também passam a rolar.** Em 1440 x 900, com dados, o canvas ia a 283 ou 326 px, conforme a fonte; agora fica em 384, e a página rola de 58 a 101 px.
- **O desenho depois de "Organizar".** O "Pedido de compra" tem 10 linhas, cerca de 1.213 px de altura. Com 384 px de canvas ele cabe inteiro, com zoom perto de 0,28. Com 103 px, o menor zoom (0,1) ainda pede 121 px, e as pontas ficam de fora.

## 4. Decisões

**D1. Valor da altura mínima**

- (A) `28rem` (448 px), o da tela estreita: blocos com cerca de 20 px de altura no desenho de 10 linhas. Em 1600 x 1000, com dados, sobram 426 a 428 px, e a página passaria a rolar uns 20 px, o que o pedido proíbe.
- (B) `26rem` (416 px): cabe em 1600 x 1000, mas com folga de só 10 a 12 px; uma linha a mais já criaria rolagem.
- (C) `24rem` (384 px): blocos com cerca de 17 px de altura e folga de 42 a 44 px em 1600 x 1000.

Escolhida: **C**. É o maior valor redondo que mantém a janela alta como hoje com folga de duas linhas de texto. Fonte: a conta da seção 3; `_process-viewer.scss:7` (os `28rem`); `run-canvas.tsx:36` (zoom mínimo); folga padrão de 5% no enquadramento (`@xyflow/system`, `dist/index.js:398`).

**D2. Onde a regra mora**

- (A) `_process-viewer.scss`, com `:has(.process-run)` nos elementos da página: tudo num arquivo, sem tocar as outras páginas.
- (B) Mudar `.page-fill` em `_custom.scss`: mexe também no quadro, no editor, nas tarefas, nas intervenções e nas migrações.
- (C) Classe nova em `execucao/page.tsx`: explícita, mas valeria também para a lista, que usa a mesma página.
- (D) Aumentar os `30rem` fixos do contêiner: uma linha nova acima do diagrama voltaria a escondê-lo.

Escolhida: **A**. O `:has(.page-fill)` já é o padrão da casca (`_custom.scss:120-131`).

**D3. A simulação**

- (A) Mesmo mínimo, com o painel ainda esticando o diagrama quando for mais alto, como hoje.
- (B) Mesmo mínimo, com o painel rolando por dentro: criaria uma rolagem dentro da janela, que hoje não existe.
- (C) Sem mínimo: contraria o escopo da issue, que inclui a simulação.

Escolhida: **A**. Por isso o `flex-basis: 0` vale só dentro de `.process-run`. Fonte: `tmp/friday-13/issues/altura-do-diagrama.md`, Escopo; `simulation-run.tsx:61-72`.

**D4. Que desenho o e2e usa na janela baixa**

- (A) Só o "Processo de exemplo", o nome literal do pedido: tem 3 blocos e, pela conta, já cabia inteiro antes.
- (B) Só o "Pedido de compra": é o do teste que falhou, com 13 blocos.
- (C) Os dois.

Escolhida: **C**. Sem a correção, os dois casos falham na conferência da altura mínima (140 px contra 380). Só pela posição dos blocos não falhariam, porque a execução recém-iniciada ainda não tem dados na tela.

**D5. Estado da execução no e2e da janela alta**

- (A) Recém-iniciada: mais simples, mas passaria também com `28rem`.
- (B) Com a primeira etapa concluída: mais linhas na página, e protege a escolha da D1.

Escolhida: **B**.

**D6. Apoio novo em vez de `isInsideCanvas`**

O `isInsideCanvas` de `flow-geometry.ts` só mede o canvas do editor (`canvas(page)` procura "Canvas do processo"), e o arquivo não podia ser editado. Opções: (A) função própria em `support/run-diagram-height.ts`; (B) repetir a conta dentro do spec. Escolhida: **A**, que deixa o spec só com o comportamento.

## 5. O e2e novo

`process-run-diagram-height.spec.ts`:

1. **Janela de 1280 x 720, um teste por desenho.** Depois de "Organizar": o diagrama inteiro cabe na janela depois de rolar, tem ao menos 380 px (24rem sem as bordas, com folga), a página rola, todos os blocos estão dentro dele ao mesmo tempo e o clique em cada um abre o painel daquele bloco.
2. **Janela de 1600 x 1000.** Com dados na tela: a página não rola, e o diagrama termina a no máximo 136 px do rodapé. A conta dá cerca de 118 px: linha do tempo, dados do processo e espaçamentos.

O clique vai perto do canto de cima do bloco, porque no meio do subprocesso pode estar o botão "Abrir Pagamento".

## 6. Efeito nos e2e que já existem (nenhum editado)

Janela padrão, 1280 x 720. Pela leitura, nenhuma asserção muda.

| Teste                                                                   | Efeito                                                                                                                                                                                                                |
| ----------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `process-runs.spec.ts:38`                                               | Nenhum: confere texto, link e visibilidade, que não dependem da rolagem                                                                                                                                               |
| `process-runs.spec.ts:68`                                               | Melhora: o bloco clicado passa de cerca de 6 para 17 px de altura. O arraste usa o mouse direto, sem rolar a página; origem (cerca de 517 px) e destino (cerca de 542 px) ficam acima do fim da área visível (671 px) |
| `process-runs.spec.ts:116` e `:132`                                     | Nenhum: o primeiro não tem diagrama, o segundo só confere a etapa atual                                                                                                                                               |
| `process-subprocess.spec.ts:35`                                         | Nenhum: não abre o diagrama                                                                                                                                                                                           |
| `process-subprocess.spec.ts:70`                                         | "Abrir Pagamento" fica abaixo da área visível (cerca de 790 px); o `click()` do Playwright rola a página antes. O botão fica quase três vezes maior                                                                   |
| `process-run-access.spec.ts:157` (o clique na etapa que espera o sinal) | O bloco pode ficar abaixo da área visível, e o `click()` rola a página                                                                                                                                                |
| `process-run-lists.spec.ts:47` (fora da sua lista, mesma janela)        | Nenhum: só confere a etapa atual e clica em links                                                                                                                                                                     |

Os e2e do diagrama em 1600 x 1000 não mudam enquanto sobrarem 384 px para o canvas, que é o caso nos estados da seção 3. Não fiz a conta para cada um deles.

## 7. Efeito na simulação

- Hoje, a partir de 992 px, o diagrama dela tem só a altura do painel "Etapas da execução", perto de 150 px. Passa a ter ao menos 384 px.
- Abrir, agir nas etapas e fechar não mudam: nenhum componente foi tocado.
- A janela fica mais alta, com cerca de 820 px. Em 1600 x 1000 cabe; em 1280 x 720 ela passa a rolar para chegar ao "Fechar" do rodapé, e o X do topo continua à vista.
- Os três e2e que a abrem (`process-editor-toolbar`, `process-loop` e `process-print`) usam 1600 x 1000. O clique fora da janela, em (5, 5), continua fora dela.

## 8. Arquivos

- Alterado: `apps/frontend/backoffice/src/scss/_process-viewer.scss`
- Criados: `apps/frontend/backoffice-e2e/src/process-run-diagram-height.spec.ts` e `apps/frontend/backoffice-e2e/src/support/run-diagram-height.ts`

## 9. Não testado e não conferido

- Nada foi compilado nem executado: SCSS, tipos, formatação do Biome e os e2e, novos e antigos.
- As alturas não foram medidas na tela. A mais sensível é a folga de 42 a 44 px em 1600 x 1000: se a fonte da esteira quebrar mais linhas, o teste da janela alta acusa.
- Firefox e WebKit, que só rodam no release.
- Com o ponteiro sobre o diagrama, a roda do mouse dá zoom e não rola a página, como já acontece na tela estreita. Em janela baixa, a pessoa rola fora dele.

## 10. Fora da minha lista

Nada é necessário para a correção funcionar. Frases para a documentação:

- `docs/adr/0017-diagrama-da-execucao-em-processos-execucao.md`, no item que descreve a página (linha 20): "A partir de 992 px de largura, o diagrama ocupa a altura que sobra na página, com o mínimo de 24rem; quando a janela não comporta, quem rola é a página. A simulação tem o mesmo mínimo."
- `apps/frontend/backoffice-e2e/AGENTS.md`, no fim do item dos processos (linha 37): "Altura do diagrama da execução (`src/support/run-diagram-height.ts`): `contentOverflow(page)` diz quanto a página rola, e `everyBlockIsInside(page)`, se todos os blocos estão na área visível. Exemplo: `src/process-run-diagram-height.spec.ts`."

Notei também, sem mexer:

- O canvas do editor tem a mesma regra sem mínimo (`_custom.scss:344`); a issue o deixa de fora.
- Na simulação, entre 992 e 1199 px de largura, a janela tem 800 px e o painel do bloco ocupa 320 deles: sobram cerca de 165 px de largura para o diagrama.

## 11. Validação, um comando por vez

1. `pnpm format:check`
2. `pnpm nx affected -t lint`
3. `pnpm nx affected -t typecheck`
4. Na esteira: `build` do `backoffice` (é ele que compila o SCSS) e o e2e, em especial `process-run-diagram-height`, `process-runs`, `process-subprocess`, `process-run-access`, `process-run-lists`, `process-editor-toolbar`, `process-loop` e `process-print`.
