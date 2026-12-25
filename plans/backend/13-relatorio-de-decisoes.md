# Entrega 13: relatório de decisões

Relatório da entrega 13, aberto em 24/12/2026, às 03:18, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. Cada escolha fica registrada aqui no momento em que é feita. O progresso de cada passo fica no [plano da entrega](./13-catalogo-de-nos-bpmn.md).

## Decididas pelo mantenedor nesta sessão

O pedido (24/12 03:12) foi "oferecer um catálogo de nós para criar e modelar processos com recursos inspirados em BPMN", com as condições abaixo. O assistente apresentou o plano com a recomendação de uma notação visual e de uma milestone nova, e o mantenedor respondeu com a meta de 03:15.

| Quando      | Questão                  | Escolha                                                                                                                                                                                                                                                                                                                                             |
| ----------- | ------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 24/12 03:12 | O que não refazer        | A biblioteca com arraste e inserção por botão, o catálogo de tipos lido do serviço e os nós de eventos, atividades, desvios, subprocessos e anotações já existem: não duplicar e não supor a troca do React Flow                                                                                                                                    |
| 24/12 03:12 | Limite do escopo         | Sem conformidade BPMN completa, sem importar nem exportar e sem tipos de nó novos, a não ser que a análise confirme a necessidade. A natureza do resultado (notação visual ou compatibilidade BPMN 2.0) é definida pela análise, sem presumir a segunda                                                                                             |
| 24/12 03:12 | Arquitetura              | React Flow como camada visual, regras do grafo no modelo e catálogo do serviço como fonte dos tipos; rascunho, validação, simulação e publicação continuam compatíveis                                                                                                                                                                              |
| 24/12 03:12 | Registro do trabalho     | Issue de Feature pelo script do projeto, com Contexto, Escopo por camada e Critérios de aceite, antes da branch; reaproveitar issue equivalente, se houver                                                                                                                                                                                          |
| 24/12 03:15 | Até onde levar a entrega | Meta gravada na sessão: "seguir ate finalizar a entrega todas issues na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto; não deve interromper mais a entrega". O assistente entende que commit, push, PR e merge desta entrega estão autorizados, como na entrega 12 (linha de 22/12 22:50 do relatório dela) |
| 24/12 03:15 | Recomendações do plano   | Adotadas pela meta acima: notação visual inspirada em BPMN, só no painel, e milestone nova `13 Catálogo de nós BPMN`                                                                                                                                                                                                                                |

## Escolhidas pelo assistente

### Análise (24/12 03:14): notação visual, sem compatibilidade BPMN 2.0

- **Questão**: o que "recursos inspirados em BPMN" pede: uma notação visual ou compatibilidade com BPMN 2.0 (importar e exportar XML).
- **Opções**: 1) notação visual inspirada em BPMN, só no painel: ganha o reconhecimento dos elementos por quem conhece BPMN, sem mexer no grafo, no motor nem no contrato; perde a troca de diagramas com outras ferramentas. 2) compatibilidade BPMN 2.0 com `bpmn-moddle` (MIT): ganha a troca de arquivos; perde, porque o motor é o interpretador do grafo do produto, os 20 tipos não têm par exato no BPMN (Laço, Aprovação, "para cada", Etapa), as expressões são CEL e o BPMN usa FEEL, e a importação pediria um mapeamento com perda nos dois sentidos, além de dependência nova.
- **Escolhida**: 1.
- **Por quê**: o pedido diz "inspirados em BPMN" e não cita XML; o ADR 0039 fixa o grafo do produto como contrato e o interpretador como única semântica; a pesquisa do programa só prevê o `bpmn-moddle` "se importar e exportar BPMN virar requisito", e o `bpmn-js` saiu por exigir marca d'água.
- **Fonte**: `docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md`; `plans/backend/pesquisa-open-source.md` (linhas do `bpmn-js`, do `bpmn-moddle` e do FEEL); busca por "bpmn" no repositório (só dois comentários no painel, além dos planos).

### Análise (24/12 03:14): o que já funciona e o que falta

- **Questão**: qual é a lacuna real, já que a biblioteca, o catálogo do serviço e os nós existem.
- **Opções**: 1) tratar a biblioteca como pronta e só documentar: não entrega nada novo. 2) refazer a biblioteca como catálogo novo: duplica o que existe. 3) completar o que existe: símbolo do tipo, nome equivalente em BPMN e busca na biblioteca e no seletor; marcadores nos nós; "Aguardar evento" e "Temporizador" desenhados como eventos.
- **Escolhida**: 3.
- **Por quê**: a biblioteca e o seletor mostram só texto (`block-palette.tsx`, `block-picker.tsx`); só os desvios têm símbolo, e só no canvas (`nodes/gateway-node.tsx`); "Aguardar evento" e "Temporizador" são da categoria Eventos e usam o componente das atividades (`nodes/node-types.ts`); o ícone do Início e o da exceção não mudam com o gatilho (`nodes/event-node.tsx`). Não há busca de tipos de bloco: a busca do editor procura blocos do desenho (`model/search.ts`).
- **Fonte**: os arquivos citados, lidos em 24/12 03:13, iguais na `main` remota (`git diff fde514535 origin/main` vazio nesses caminhos).

### Análise (24/12 03:14): a notação mora no painel, e o serviço não muda

- **Questão**: onde ficam o símbolo, o nome equivalente em BPMN e os termos de busca de cada tipo.
- **Opções**: 1) no painel, em `processos/model`, ao lado do rótulo e da dica: ganha uma mudança só de tela, sem versão nova do catálogo; perde o reuso por outro cliente, que hoje não existe. 2) no catálogo do serviço (`GET /node-types`, versão 6): ganha uma fonte única para qualquer cliente; perde, porque muda o contrato, o BFF simulado do e2e e três projetos para servir texto de apresentação.
- **Escolhida**: 1.
- **Por quê**: o serviço já fixa a fronteira: "rótulo e ícone de cada tipo ficam no painel; o catálogo diz o que o tipo é". A rule `services-bff` proíbe campo de API criado para uma tela.
- **Fonte**: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java` (NOTE da classe); `apps/backend/.agents/rules/services-bff.md` ("Limite da API de domínio").

### Início (24/12 03:16): milestone nova, uma issue e um PR

- **Questão**: em qual milestone o trabalho nasce e como é dividido.
- **Opções**: 1) milestone nova `13 Catálogo de nós BPMN`, com uma issue de Feature e um PR: ganha o rito das entregas do roadmap para um recurso novo de produto; perde uma milestone para um trabalho pequeno. 2) milestone de tema `Processo e ferramentas`: errada, porque ela recebe o processo de trabalho e as ferramentas, e isto é recurso de produto. 3) reabrir a `02 Modelagem e publicação`: mexe no histórico e nos indicadores de uma entrega fechada. 4) várias sub-issues, como na entrega 12: rito repetido para uma mudança só de painel, que cabe numa sessão.
- **Escolhida**: 1. Milestone 23 e issue [#147](https://github.com/mateusmacedo/process-platform/issues/147), sem issue mãe e sem "bloqueada por" (as entregas 02 e 12, de que ela depende, estão fechadas).
- **Por quê**: a rule `github-tracking` define a milestone como a entrega do roadmap em que o trabalho nasceu; não há entrega em andamento (00 a 12 fechadas) nem tema aberto que cubra recurso de produto.
- **Fonte**: lista de milestones e de issues do repositório, lida em 24/12 03:12 (nenhuma issue aberta; nenhuma fechada trata de BPMN); `.agents/rules/github-tracking.md`.

### Início (24/12 03:16): prazo, prioridade, estimativa e áreas

- **Questão**: os campos que a issue exige e que o mantenedor não informou.
- **Opções**: 1) estimativa 5, prioridade P1, prazo em 25/12, áreas `area:backoffice`, `area:e2e` e `area:docs`. 2) estimativa 8 e prazo em 26/12, como a parte 1 da entrega 12.
- **Escolhida**: 1.
- **Por quê**: a mudança fica num projeto (o painel), mais o e2e e a documentação, sem contrato nem serviço; a parte 1 da entrega 12, também só de painel e maior (o construtor de formulários), foi estimada em 8 e levou um dia. P1 porque é a única entrega aberta.
- **Fonte**: `plans/backend/README.md` (cronograma dos formulários dinâmicos); Project 6.

### Início (24/12 03:17): worktree a partir da `main` remota

- **Questão**: de onde nasce a branch, já que o checkout principal está 31 commits atrás da `main` remota e tem uma alteração local que não é desta sessão (`.serena/project.yml`).
- **Opções**: 1) worktree interna `.claude/worktrees/GH-147`, criada de `origin/main`: não toca o checkout principal. 2) atualizar o checkout principal e criar a branch nele: mexe numa alteração local de outra origem.
- **Escolhida**: 1. Branch `feat/GH-147-bpmn-node-catalog`, sem upstream até o primeiro push.
- **Por quê**: a branch de trabalho nasce da principal atualizada, e a regra das worktrees manda usar a pasta interna.
- **Fonte**: `git status -sb` (`main...origin/main [atrás 31]`), 24/12 03:16.

### Desenho (24/12 03:18): símbolos próprios, sem biblioteca nova

- **Questão**: de onde vêm os símbolos da notação.
- **Opções**: 1) um componente de símbolo do painel, com as formas em CSS (círculo de traço fino, duplo ou grosso, retângulo arredondado, losango, nota) e o marcador com os ícones do `@coreui/icons` que o painel já usa, mais os sinais de texto que os desvios já têm (×, ○, +, ↻): sem dependência nova. 2) `bpmn-js` ou a fonte de ícones dele: o `bpmn-js` foi descartado pela pesquisa do programa (marca d'água), e a fonte traria um pacote novo para vinte desenhos simples. 3) desenhar cada símbolo em SVG à mão: mais código para o mesmo efeito das formas em CSS que o canvas já usa.
- **Escolhida**: 1.
- **Por quê**: o repositório já tem os ícones (`cilUser`, `cilSettings`, `cilEnvelopeClosed`, `cilClock`, `cilBolt`, `cilMediaPlay`, `cilMediaStop`, `cilLayers`, `cilList`, `cilCheckCircle`, `cilBell`, `cilNotes`, conferidos no pacote instalado) e as formas do losango e do círculo no SCSS do editor; a rule `process-enforcement` manda usar primeiro o que o repositório tem.
- **Fonte**: `node_modules/.pnpm/@coreui+icons@3.1.0` (arquivos `cil-*.d.ts`); `apps/frontend/backoffice/src/scss/_custom.scss` (`.process-gateway__symbol`, `.process-exception`); `plans/backend/pesquisa-open-source.md`.

### Desenho (24/12 03:18): o símbolo entra no bloco, sem trocar a forma do nó

- **Questão**: como os nós do canvas mostram a notação.
- **Opções**: 1) o símbolo BPMN do tipo à esquerda do nome, dentro do bloco de sempre: ganha a notação sem mudar medidas; perde a fidelidade da forma (o evento não vira um círculo solto). 2) formas puras do BPMN (círculo de 36 px, losango de 50 px, com o nome embaixo): mais fiel; perde, porque o arranjo automático, o alinhamento e a posição da exceção supõem o bloco de 180 por 64 (`BLOCK_SIZE`), as saídas com nome ficam na base do bloco e os rascunhos gravados têm as posições calculadas para esse tamanho.
- **Escolhida**: 1.
- **Por quê**: preserva os rascunhos e o arranjo, que o pedido manda manter compatíveis; os desvios e a exceção já seguem esse desenho.
- **Fonte**: `processos/model/geometry.ts` (`BLOCK_SIZE`); usos em `model/arrange.ts`, `model/auto-layout.ts` e `model/composite.ts`.

### Desenho (24/12 03:18): busca no cliente, sobre os tipos que o serviço devolveu

- **Questão**: como a biblioteca e o seletor filtram os blocos.
- **Opções**: 1) filtro no painel, em função pura do modelo, sobre a lista que o catálogo do serviço já devolveu, sem acento nem maiúsculas, pelo nome, pela dica, pelo nome equivalente em BPMN e pelos termos de busca: ganha resposta imediata, sem rota nova. 2) parâmetro de busca no `GET /node-types`: rota nova para filtrar vinte itens que a tela já tem.
- **Escolhida**: 1, com a normalização de texto de `model/search.ts` extraída para um arquivo próprio do modelo, para a busca de blocos do desenho e a busca de tipos usarem a mesma.
- **Por quê**: a lista tem vinte itens e já está na tela; a função de normalização existe e passa a ter dois consumidores na mesma pasta.
- **Fonte**: `processos/model/search.ts` (`normalized`); `processos/block-catalog.ts`.

### Orquestração (24/12 03:18): um workflow de construção e um de revisão, com até três agentes

- **Questão**: como dividir a construção entre agentes.
- **Opções**: 1) um agente para o modelo e o componente de símbolo; depois três em paralelo, com listas exclusivas de arquivos (biblioteca e seletor; nós do canvas e SCSS; e2e e documentação); depois a revisão por dimensões com conferência adversarial: respeita o teto de três agentes e a lista exclusiva de arquivos. 2) tudo por um agente só: sem paralelismo. 3) cada agente numa worktree própria: instalaria as dependências várias vezes, com o disco em 95%.
- **Escolhida**: 1. Os agentes rodam só os testes leves (um arquivo do Vitest pelo `heavy-run`); formatação, lint, tipos e compilação ficam com quem orquestra, uma vez.
- **Por quê**: rules `agent-orchestration` e `local-ci-first`.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `df -h /` (95%, 23 GB livres), 24/12 03:13.

### 13.2 (24/12 03:28): decisões do agente da fundação

Origem: retorno do agente da fundação (modelo da notação, busca e símbolo), lido às 03:29. O briefing fixava os nomes exportados, a tabela de forma, marcador e nome em BPMN por tipo e os textos de tela; as decisões abaixo são as que ele não fixava.

- **Campos fixos da tabela de notação**. **Opções**: 1) repetir `adapted` e `interrupting` nas 20 entradas (310 linhas); 2) tirar `interrupting` do tipo e completar em `notationOf`; 3) constantes `EXACT` e `ADAPTED` espalhadas em cada entrada. **Escolhida**: 3. **Por quê**: mantém `Record<BlockKind, BlockNotation>`, que faz o compilador cobrar os 20 tipos, sem literal repetido e abaixo de 300 linhas. **Fonte**: rules `file-size-limits` e `typescript`.
- **Termos de busca das variações**. **Opções**: 1) só os termos do tipo padrão; 2) incluir as variações que dependem da configuração (início por mensagem e por timer, borda de erro e de timer, atividade de chamada). **Escolhida**: 2. **Por quê**: a biblioteca usa a notação padrão do tipo, e sem isso "call activity" não acharia o Subprocesso. Efeito: "timer" acha Início, Temporizador e Evento de exceção. **Fonte**: objetivo do plano.
- **Laço e o termo "gateway"**. **Opções**: 1) incluir (a busca acharia 7 blocos); 2) não incluir (acha os 6 desvios que são gateway). **Escolhida**: 2. **Por quê**: o Laço é adaptação do produto, e não um gateway do BPMN. **Fonte**: briefing (requisito do teste da busca).
- **Atividade de chamada**. **Opções**: 1) sem marcador; 2) manter o "+" de recolhido. **Escolhida**: 2. **Por quê**: no BPMN, a atividade de chamada recolhida leva o "+", e o traço grosso a distingue. **Fonte**: opções não registradas além destas no retorno.
- **Casamento da busca**. **Opções**: 1) trecho da palavra em qualquer posição; 2) só o início da palavra. **Escolhida**: 1. **Por quê**: é o que a busca de blocos do desenho já faz. **Fonte**: `processos/model/search.ts`.
- **Cor do traço do símbolo**. **Opções**: 1) uma variável `--cui-*` fixa; 2) `currentcolor`. **Escolhida**: 2, com `--cui-body-color` só dentro do losango. **Por quê**: o símbolo segue a cor de quem o contém (o botão do seletor no hover, a cor de perigo da exceção) e funciona nos dois temas. **Fonte**: `block-picker.tsx` e `_process-viewer.scss`.
- **Traço duplo dos eventos intermediários e de borda**. **Opções**: 1) `border: 3px double` (não fica duplo e tracejado ao mesmo tempo); 2) `outline` negativo; 3) `::before` com `border-style: inherit`. **Escolhida**: 3. **Por quê**: é a única que mantém o tracejado do evento que não interrompe. **Fonte**: retorno do agente.
- **Anotação**. **Opções**: 1) borda em três lados; 2) colchete "[" por `::before`. **Escolhida**: 2. **Por quê**: é o desenho da anotação de texto do BPMN. **Fonte**: retorno do agente.
- **Posição do parcial no `styles.scss`**. **Opções**: 1) antes de `custom`; 2) junto dos parciais de processo, depois de `process-run`. **Escolhida**: 2. **Por quê**: os ajustes por contexto usam duas classes, e a ordem não interfere. **Fonte**: `src/scss/styles.scss`.
- **Comentários dos campos de `BlockNotation`**. **Opções**: 1) um comentário por campo; 2) tudo na docstring da interface. **Escolhida**: 2. **Por quê**: comentário só acima da declaração. **Fonte**: `AGENTS.md` da raiz.
- **Correção de fato do briefing**: os ícones do `@coreui/icons` 3.1.0 estão em `dist/esm/free`, e não em `js/free`; os seis usados foram conferidos lá.
- **Validação do agente**: 6 arquivos do Vitest, 70 testes, todos passaram (notação, busca de tipos, normalização, busca do desenho, símbolo e o componente de busca do processo). Não testado: Biome, `next build`, e2e e a aparência no navegador.

### 13.2 (24/12 03:30): exceção por erro que não interrompe conta como adaptação

- **Questão**: o agente da fundação apontou, sem conferir, que no BPMN 2.0 o evento de borda de erro sempre interrompe; o painel deixa o Evento de exceção por erro abrir um caminho a mais sem interromper.
- **Opções**: 1) manter "Evento de borda de erro" como par exato também quando não interrompe: mais simples; diz que é BPMN o que o BPMN não tem. 2) marcar essa combinação como adaptação do produto (`adapted`), com o mesmo nome mais próximo: uma linha no modelo e um teste. 3) proibir a combinação: muda a semântica, fora do escopo.
- **Escolhida**: 2, aplicada por quem orquestra depois que os agentes das telas terminarem (o arquivo é lido por eles).
- **Por quê**: a especificação BPMN 2.0 define o evento de borda de erro como sempre interruptivo (o atributo `cancelActivity` não se aplica ao erro); o risco já estava no plano ("tipos sem par exato são marcados como adaptação").
- **Fonte**: busca na web em 24/12 03:31, só com fontes secundárias que citam a especificação (seção 13.4.3 e tabela 10.92 do BPMN 2.0: continuar a atividade "só é possível para eventos de mensagem, sinal, timer e condicional, e não para eventos de erro"): https://bugzilla.redhat.com/show_bug.cgi?id=1091366 e https://issues.omg.org/issues/BPMN2-169; o texto da especificação não foi lido direto. `processos/model/blocks.ts` (`interrupting`).

### 13.2 (24/12 03:30): achado fora do escopo

- `quadro/model/search.ts` (`normalizeText`) repete a normalização de `processos/model/text-match.ts`; candidato a `src/shared`. Fica como achado do Escoteiro, sem entrar na entrega (`quadro` e `processos` não se importam).

### 13.3 (24/12 03:37): decisões do agente da biblioteca e do seletor

Origem: retorno do agente da biblioteca e do seletor, lido às 03:38.

- **Legenda e nome acessível no seletor**. **Opções**: 1) legenda dentro do botão, entrando no nome acessível: menos código, muda o nome que os testes e o leitor de tela conhecem; 2) `aria-labelledby` (rótulo e dica) e `aria-describedby` (legenda): o nome fica igual ao de antes, e a legenda ainda é anunciada; 3) legenda fora do botão: nome igual, área clicável estranha. **Escolhida**: 2. **Por quê**: o briefing pedia para não mudar o nome acessível dos botões. **Fonte**: `block-picker.tsx`.
- **Divisão dos componentes**. **Opções**: 1) repetir símbolo, textos e campo de busca na biblioteca e no seletor; 2) `BlockCatalogEntry` (símbolo e textos) e `BlockCatalogSearch` (campo e aviso), usados pelos dois. **Escolhida**: 2. **Por quê**: dois consumidores na mesma pasta. **Fonte**: rule `file-organization`.
- **Região do aviso de busca vazia**. **Opções**: 1) elemento montado só quando há aviso: o leitor de tela pode não anunciar a mudança; 2) `<output>` sempre montado e vazio sem aviso. **Escolhida**: 2. **Por quê**: a região viva precisa existir antes de mudar, e `<output>` é o padrão dos arquivos vizinhos. **Fonte**: `block-palette.tsx` ("Carregando os blocos…").
- **Quando avisar**. **Opções**: 1) sempre que a lista estiver vazia; 2) só com texto digitado. **Escolhida**: 2. **Por quê**: o aviso é da busca sem resultado, e não do catálogo vazio. **Fonte**: critérios de aceite da issue #147.
- **Reinício da busca no seletor**. **Opções**: 1) `useEffect` que limpa o texto: uma renderização a mais; 2) contar só com a desmontagem do corpo do diálogo: não cobre o pedido que muda com o diálogo aberto; 3) guardar o texto junto do pedido em que foi digitado e derivar. **Escolhida**: 3. **Por quê**: estado derivado, sem efeito. **Fonte**: `CModal` do CoreUI (`unmountOnClose`); skill `skill-react-best-practices`.
- **Aparência do campo**. **Opções**: 1) grupo com a lupa, sem texto de exemplo; 2) o mesmo com `placeholder`. **Escolhida**: 1. **Por quê**: é o desenho dos outros campos de busca do painel, e o `placeholder` criaria um texto de tela fora do combinado. **Fonte**: `process-search.tsx` e `quadro/toolbar/search-box.tsx`.
- **Estilo**. **Opções**: 1) parcial `_process-catalog.scss`; 2) só as classes utilitárias do CoreUI. **Escolhida**: 2. **Por quê**: não precisou de estilo próprio. **Fonte**: retorno do agente.
- **Escape no campo**. **Opções**: 1) limpar o texto e segurar o evento, como no quadro; 2) comportamento padrão (no seletor, fecha o diálogo). **Escolhida**: 2. **Por quê**: não foi pedido. **Fonte**: `quadro/toolbar/search-box.tsx`.
- **Ordem no DOM**. **Opções**: 1) símbolo antes do texto, igual à ordem visual; 2) texto antes, com `order` no CSS. **Escolhida**: 1. **Consequência**: o texto de um item cujo símbolo é um sinal de texto (desvios, "para cada" e subprocesso) começa pelo sinal; o e2e que procura um item pelo começo do texto só vale para os tipos sem sinal (hoje, só "Etapa"). **Fonte**: `backoffice-e2e/src/process-editor.spec.ts` (`dropBlock`).
- **Validação do agente**: 15 arquivos do Vitest, 138 testes, todos passaram (biblioteca, seletor, os dois componentes novos, o editor, os diálogos e a tela do processo). Não testado: aparência, arraste real, leitor de tela, lint, `next build` e e2e.

### 13.4 (24/12 03:37): decisões do agente dos nós do canvas

Origem: retorno do agente dos nós, lido às 03:38.

- **Onde fica o desenho "símbolo ao lado do texto"**. **Opções**: 1) componente comum `BlockBody`, usado pelos nós de atividade, de evento e de desvio: um lugar só; muda o DOM interno dos três; 2) repetir símbolo e título nos três nós: diff menor, três cópias; 3) flex direto no bloco, como no desvio: não serve à atividade, que empilha várias linhas. **Escolhida**: 1. **Por quê**: os três nós já repetiam tipo e nome. **Fonte**: `nodes/gateway-node.tsx`, `event-node.tsx` e `block-node.tsx` antes da mudança.
- **Alinhamento vertical do símbolo**. **Opções**: 1) centro, como o desvio e o evento já faziam; 2) topo, como o marcador da tarefa no BPMN. **Escolhida**: 1. **Por quê**: um desenho só para todos os nós. **Fonte**: `_custom.scss`.
- **Símbolo dentro do círculo da exceção**. **Opções**: 1) o símbolo da notação dentro do círculo, sem a borda externa dele, de modo que o círculo do nó e o traço interno formam o anel duplo do evento de borda; 2) manter um ícone escolhido pelo gatilho, sem o símbolo; 3) o símbolo como o próprio círculo: perde o traço contínuo ou tracejado que o nó já tinha e que o e2e procura. **Escolhida**: 1. **Fonte**: `_process-notation.scss`; `backoffice-e2e/src/process-editor-operations.spec.ts` (`.process-exception--non-interrupting`).
- **Reunião (join) no losango**. **Opções**: 1) fundo próprio no símbolo das reuniões; 2) só o traço duplo do bloco. **Escolhida**: 1, sem o `outline` antigo, que o `clip-path` recortava e não aparecia. **Fonte**: `_custom.scss`.
- **Anotação**: ganhou o colchete à esquerda; o texto continua sendo filho direto do bloco (a edição é no painel de propriedades, e o nó só exibe). **Opções**: texto direto ou `<span>` com classe própria; escolhido o texto direto, a menor mudança.
- **CSS órfão removido**: o layout flex de `.process-gateway` e de `.process-event`, `.process-gateway__symbol`, `.process-event__icon` e `.process-gateway .process-branches`. Ficam `process-gateway`, `--split`, `--join` e `process-event`.
- **Auxiliar de teste**. **Opções**: 1) `nodes/symbol-test-kit.ts`; 2) a mesma função copiada em quatro specs. **Escolhida**: 1. **Fonte**: `execucao/run-screen-test-kit.tsx` (precedente).
- **`min-width: 0` no texto do bloco**: sem ele, as entradas e saídas longas do subprocesso (`nowrap`) alargariam o item além do bloco.
- **Desvio do briefing**: o agente rodou uma vez `biome check` (leitura) em `nodes/` e `_custom.scss`, que inclui lint, e depois `biome format --write` nos mesmos arquivos. Aceito: a rule `agent-orchestration` põe o Biome entre as validações leves, fora da trava.
- **Medidas (calculadas pelo CSS, não medidas no navegador)**: o bloco só com o nome passa de cerca de 39 px para cerca de 50 px de altura, abaixo dos 64 px de referência do arranjo; o símbolo ocupa 40 px da largura.
- **Validação do agente**: 15 arquivos do Vitest, 152 testes, todos passaram (nós, visualizador da execução, diagrama da execução, grafo, raias, editor e diálogos). Não testado: aparência no navegador, compilação do SCSS, tipos e e2e.

### 13.5 (24/12 03:44): decisões do agente do e2e e da documentação

Origem: retorno do agente do e2e e da documentação, lido às 03:45.

- **Bloco buscado no seletor do e2e**. **Opções**: 1) repetir "timer", como no teste da biblioteca; 2) "service task", termo em inglês do BPMN, com outro par de forma e marcador. **Escolhida**: 2. **Fonte**: `model/block-notation.ts` e a avaliação de `searchBlockSpecs` pelo Node.
- **Força da asserção de "gateway"**. **Opções**: 1) só a presença de um desvio; 2) os 6 botões "Inserir" dos desvios que são gateway. **Escolhida**: 2. **Por quê**: prova o filtro. **Fonte**: a mesma avaliação.
- **Legenda adaptada no e2e**. **Opções**: 1) só a legenda de um par exato; 2) também a do Laço, que é adaptação. **Escolhida**: 2. **Por quê**: o texto é outro.
- **Ajudantes do e2e**. **Opções**: 1) em `support/process-editor-screen.ts`, fora da lista de arquivos do agente; 2) no próprio spec. **Escolhida**: 2.
- **README do painel**. **Opções**: 1) seção nova "Processos"; 2) a linha da rota na tabela do topo; 3) uma linha na tabela da seção "Catálogo". **Escolhida**: 3. **Por quê**: é o estilo do texto vizinho.
- **Data do ADR 0016**. **Opções**: 1) mudar a data; 2) mantê-la. **Escolhida**: 2. **Por quê**: não há convenção de "atualizado em" em `docs/adr/`. **Fonte**: os ADRs alterados em entregas anteriores.
- **Forma do ADR**. **Opções**: 1) um parágrafo único; 2) itens (notação, onde fica, limite, alternativas). **Escolhida**: 2, como o resto da Decisão.
- **Fato conferido pelo agente**: a licença do `bpmn-js` exige manter o logo do bpmn.io (Context7 `/bpmn-io/bpmn-js`).
- **Validação do agente**: nenhuma execução (o e2e roda na esteira); a busca foi avaliada pelo Node nos termos usados pelo e2e ("gateway" devolve os 6 desvios; "decisao", 3 blocos; "timer", Início, Temporizador e Evento de exceção; "service task" entre os tipos compatíveis com a conexão, só Tarefa automatizada).
- **Achados fora do escopo** (Escoteiro, não entram na entrega): a linha 23 do README do painel aponta para `#processos`, seção que não existe; o ADR 0016 ainda diz que a validação do processo fica em `processos/model`, e hoje ela é do serviço `process`.

### 13.6 (24/12 04:00): revisão em três dimensões e o destino de cada achado

Origem: três revisores (comportamento e regressão; convenções do projeto; SCSS e desenho), cada um seguido de um verificador que tentou refutar os achados. Nove achados e um ponto que os revisores não viram, nenhum bloqueante. O e2e novo foi conferido por leitura contra o DOM, o catálogo simulado e o processo de exemplo, sem divergência; nenhum e2e existente depende das classes removidas.

- **Busca que casa trecho em qualquer posição (confirmado)**. "or gateway", termo dos gateways inclusivos, devolvia também os exclusivos e a abertura paralela, porque "or" é trecho de "xor" e de "fork". **Opções**: 1) manter o trecho, como a busca de blocos do desenho; 2) casar só o começo de palavra, com a fronteira no início do texto ou depois de um caractere que não é letra nem número; 3) exigir palavra inteira só para termos curtos: duas regras. **Escolhida**: 2, só na busca de tipos; a busca do desenho não muda. Substitui a decisão "Casamento da busca" de 03:28. **Por quê**: termos de BPMN são curtos ("or", "and", "xor"), e o trecho solto tira a utilidade deles; todas as consultas dos testes e do e2e dão o mesmo resultado. **Fonte**: conferência com os módulos reais pelo Node, feita pelo verificador.
- **Nomes em português das variações do Início fora dos termos (não visto pelos revisores, achado pelo verificador)**. "início por mensagem" não achava nada. **Escolhida**: acrescentar aos termos os nomes em BPMN que o próprio módulo dá às variações (Início por mensagem e por timer, borda de timer, atividade de chamada). **Por quê**: é a decisão de 03:28 ("incluir as variações"), que ficou incompleta. **Fonte**: `model/block-notation.ts`.
- **Nome em BPMN e marca de adaptação do nó sem lugar na tela (confirmado)**. A notação do nó conforme a configuração só alimentava o símbolo; o nome ("Evento de início por mensagem", "Atividade de chamada") e a adaptação do erro que não interrompe não apareciam. **Opções**: 1) tirar do modelo o que a tela não mostra: menos código; a decisão de 03:30 fica sem efeito, e quem configura o gatilho não vê o nome do elemento; 2) `title` no símbolo do canvas: encobre o `title` que a exceção já tem ("nome, presa a etapa"); 3) uma linha com a legenda da notação no painel de propriedades do bloco selecionado, sob o nome e a dica do tipo. **Escolhida**: 3, com o terceiro caso de adaptação citado no ADR 0016. **Por quê**: o painel de propriedades é onde a pessoa muda o gatilho e a interrupção, e é ali que a legenda muda junto; não mexe nos nós nem nos títulos. **Fonte**: `properties/block-properties.tsx` (linha do nome e da dica do tipo); `nodes/event-node.tsx` (`title` da exceção).
- **Modo do Temporizador não muda o marcador (confirmado: faltava o registro)**. O escopo da issue citava o "modo do Temporizador". **Opções**: 1) um marcador para duração e outro para data; 2) o mesmo relógio nos dois modos. **Escolhida**: 2, sem mudança de código; a linha do escopo da issue #147 é corrigida. **Por quê**: no BPMN, data, duração e ciclo são atributos da mesma definição de evento de timer, com um marcador só, e o nó já mostra "Até ..." ou "Espera ..." em texto. **Fonte**: https://issues.omg.org/issues/BPMN2-168 e a documentação de eventos de timer do Camunda (fontes citadas pelo verificador); `nodes/node-details.ts`.
- **Texto longo sem ponto de quebra vaza do bloco (confirmado, medido pelo verificador num Chromium sem interface, com o CSS compilado e a marcação reconstruída)**. Com o símbolo, a coluna de texto do bloco cai de 211 px para 171 px, e um e-mail no destinatário ou um endereço numa anotação passa da borda (de 3 px para 43 px; na anotação, de 21 px para 61 px). **Escolhida**: `overflow-wrap: anywhere` no texto do bloco e na anotação. **Fonte**: `_custom.scss` (`.multiline-text` já usa a mesma regra).
- **Contraste da dica e da legenda no seletor (confirmado, com a severidade elevada a importante)**. Com o ponteiro ou o foco no botão do seletor, o fundo fica cinza e os textos secundários ficam com contraste de 2,18:1 no tema claro e 2,73:1 no escuro (o mínimo é 4,5:1). A dica já tinha o defeito antes; a mudança o estendeu à legenda. **Opções**: 1) `!important` sobre o utilitário do CoreUI no hover; 2) classe própria para os textos secundários do item do catálogo, com a cor secundária em repouso e a cor herdada do botão no hover, no foco e no clique. **Escolhida**: 2. **Por quê**: corrige a causa nos dois textos, sem `!important`; branco sobre o cinza dá 4,56:1 nos dois temas. **Fonte**: medição do verificador; `@coreui/coreui/scss/_buttons.scss`.
- **Auxiliares de teste com duas entradas posicionais (parcial)**. A rule `typescript` pede um objeto de parâmetros nomeados; os specs vizinhos são mistos (mais de 30 auxiliares posicionais já existiam). **Opções**: 1) deixar, como a prática vizinha; 2) seguir o texto da regra nos três auxiliares novos. **Escolhida**: 2. **Por quê**: código novo segue a regra escrita. **Fonte**: `.agents/rules/typescript.md`.
- **Cópia da normalização em `model/draft-legacy.ts` (confirmado, já existia)**. Fica como achado do Escoteiro, junto com a cópia de `quadro/model/search.ts`: o arquivo não é desta entrega.
- **Divergência aceita**: a conferência visual no navegador (temas, a pílula do "Aguardar evento" com as duas saídas, o arraste real e o leitor de tela) fica para o 13.8, no painel do Floci, como manda a rule `local-ci-first`.

### 13.6 (24/12 04:06): decisões do agente das correções

Origem: retorno do agente que aplicou as correções da revisão, lido às 04:07.

- **Onde pôr a legenda no painel de propriedades**. **Opções**: 1) um `span` em bloco dentro do parágrafo do nome e da dica; 2) um parágrafo irmão. **Escolhida**: 1. **Por quê**: herda o texto pequeno e secundário, sem mudar o espaçamento nem o texto que os testes já procuram. **Fonte**: `properties/block-properties.tsx`.
- **Como manter `block-notation.ts` abaixo de 300 linhas com os termos novos**. **Opções**: 1) os termos numa tabela própria (`model/block-notation-keywords.ts`), juntada em `notationOf`; 2) cada entrada apontando para a chave dela (20 linhas repetidas); 3) mover os tipos. **Escolhida**: 1. **Por quê**: o compilador segue cobrando os 20 tipos nas duas tabelas, e os nomes exportados não mudam; o arquivo caiu de 297 para 255 linhas. **Fonte**: rule `file-size-limits`.
- **Fronteira de palavra na busca**. **Opções**: 1) achar a ocorrência e olhar o caractere anterior; 2) dividir o texto em palavras e usar `startsWith`: a consulta "e-mail" deixaria de casar. **Escolhida**: 1. **Fonte**: `model/block-search.ts`.
- **Onde ficam os testes da legenda**. **Opções**: 1) `properties/block-properties-flow.spec.tsx`, que já cobre eventos e subprocesso; 2) spec novo; 3) o spec do Laço. **Escolhida**: 1.
- **Estado `.show` do botão do seletor**: o CSS do CoreUI também o trata como ativo; ficou fora da regra de contraste, porque o botão do seletor nunca recebe essa classe.
- **Validação do agente**: 27 arquivos do Vitest em quatro lotes (314 testes) e, depois da formatação, 5 arquivos de novo (79 testes), todos passando; Biome sem apontamentos nos 13 arquivos mexidos; comparação da busca antes e depois pelo Node (só mudaram "or gateway", de 5 para 2; "ateway", de 6 para 0; e "início por mensagem" e "início por timer", de 0 para 1). Não testado: tipos, fronteiras do Nx, e2e, SCSS completo e aparência.

### 13.6 (24/12 04:14): conferência das correções

Origem: verificador independente das correções, lido às 04:13. Os sete itens foram dados como certos, com a busca avaliada pelo Node em cerca de 100 consultas de borda (sem erro nem laço sem fim) e 22 arquivos do Vitest passando (244 testes). Um apontamento novo: as duas funções internas da busca por começo de palavra tinham duas entradas posicionais, a mesma regra do item dos auxiliares de teste.

- **Opções**: 1) deixar, por serem funções internas de duas linhas; 2) um objeto de parâmetros nomeados na função que procura o prefixo e uma função de uma entrada só para a fronteira de palavra. **Escolhida**: 2, aplicada por quem orquestra. **Por quê**: é a regra escrita, já adotada nesta entrega. **Validação**: Biome sem apontamentos e os specs da busca, da biblioteca e do seletor passando.

### 13.7 (24/12 04:18): o que foi validado na máquina antes do PR

- **Questão**: quais checagens rodar na máquina, e como conferir os tipos do painel, que não tem alvo `typecheck`.
- **Opções**: 1) só o que a rule `local-ci-first` lista (formatação, checagens de texto, `sync:check`, `affected -t lint` e `-t typecheck`), deixando os tipos do painel para o `next build` da esteira: um erro de tipo só apareceria no GitHub; 2) o mesmo, mais o `tsc --noEmit` do painel, uma vez, pela trava e pelo `heavy-run`; 3) rodar também a suíte do painel e o build: a rule proíbe por rito.
- **Escolhida**: 2. **Por quê**: o `AGENTS.md` da raiz manda compilar o que mudou antes do push, e a rule `agent-orchestration` prevê o `tsc` do painel entre as validações pesadas que passam pela trava.
- **Resultado** (24/12, 04:14 a 04:17, uma checagem por vez, com `GRADLE_OPTS=-Dorg.gradle.daemon=false`): `pnpm format:check` (Biome, formatação e lint, no repositório inteiro), `check-instructions`, `check-floci-only` e `check-legacy-name` sem apontamentos; `pnpm nx sync:check` em dia; `pnpm nx affected -t lint --base=origin/main` e `-t typecheck` passando; `tsc --noEmit` do painel sem erro. Testes de unidade: só os arquivos ligados à mudança, rodados pelos agentes (lista nas entradas acima). Suíte inteira, build, e2e e Sonar ficam com a esteira do PR.
- **Fonte**: `/tmp/claude-1000/s/802215762291/scratchpad/checks.status` e os registros `check-*.log` da sessão.

### 13.7 (24/12 04:18): mensagens de commit em inglês, apesar da skill `nx-commit` carregada

- **Questão**: a skill `nx-commit` que a sessão carregou (do repositório `jusdocs`, outro diretório de trabalho da sessão) manda escrever a mensagem em PT-BR; o `AGENTS.md` deste repositório e o `commitlint.config.mjs` mandam inglês, só ASCII.
- **Opções**: 1) seguir a skill: o hook `commit-msg` recusaria; 2) seguir o repositório nas mensagens e aproveitar da skill só a estrutura (um projeto do Nx por commit, ordem de precedência, sem trailers).
- **Escolhida**: 2. **Por quê**: a skill é de outro repositório, e aqui a configuração executável prevalece sobre a prosa.
- **Fonte**: `AGENTS.md` da raiz (seções "Idioma" e "Git"); `commitlint.config.mjs`.

### 13.7 (24/12 04:18): divisão dos commits

- **Opções**: 1) um commit só do painel; 2) commits por parte coesa do painel (modelo e símbolo; biblioteca e seletor; nós; propriedades), mais um do e2e e os de documentação. **Escolhida**: 2. **Por quê**: um commit por mudança, como pede o merge por rebase, sem misturar projetos do Nx.

### 13.7 (24/12 04:31): PR em rascunho, esteira e o que vem antes do merge

- **Fato**: PR [#148](https://github.com/mateusmacedo/process-platform/pull/148) aberto em rascunho pelo `pr-create.mjs` às 04:20, com 8 commits. A esteira terminou verde na primeira rodada, nos 12 checks: `Format`, `Checks`, `E2E` (com o `process-node-catalog.spec.ts` novo), `Análise`, `PR rules`, `Labels`, `actionlint` e os cinco do CodeQL. No Sonar do PR: quality gate `OK`; as quatro notas do código novo em A; cobertura do código novo em 99,3%; duplicação em 0%; nenhum achado aberto e nenhum hotspot a revisar.
- **Questão**: como levar o registro deste passo ao PR sem repetir a esteira à toa, e quando marcar o PR como pronto e mesclar.
- **Opções**: 1) mesclar já e registrar tudo no fechamento: o relatório entraria na `main` sem a decisão do merge, registrada depois do ato; 2) registrar agora, enviar, esperar a esteira do último commit, marcar como pronto e mesclar por rebase; custa uma rodada da esteira no GitHub (cerca de 9 minutos), sem ocupar a máquina; 3) parar no PR pronto e deixar o merge com o mantenedor: contraria a meta gravada na sessão.
- **Escolhida**: 2. **Por quê**: a rule `decision-report` manda registrar a escolha antes da ação que depende dela, e o merge exige os checks verdes no último commit; o merge está autorizado pela meta do mantenedor (linha de 24/12 03:15).
- **O que fica para depois do merge (13.8)**: a conferência da tela no painel do Floci, com o código na `main`; o fechamento (issue e milestone fechadas, datas e status update no Project, plano, relatório e índice em dia, worktree removida) entra por uma issue de documentação e um PR próprios, como no fechamento da entrega 12 (#145 e PR #146), porque a branch desta entrega é apagada no merge.
- **Fonte**: `gh pr checks 148`; registro do job `Análise` (execução 51534862419).

### 13.8 (24/12 04:44): merge, issue de fechamento e de onde o painel do Floci é montado

- **Fato**: a esteira do último commit do PR #148 passou nos 12 checks; o PR foi marcado como pronto e mesclado por rebase às 04:41 (9 commits, de `4703312a2` a `ce1ff6a62`), e a issue #147 fechou com ele. A análise do Sonar da `main` anterior ao merge estava com o quality gate `OK`.
- **Issue do fechamento**. **Opções**: 1) issue de documentação na milestone `Processo e ferramentas`, como a #145 da entrega 12, que nasceu com a milestone 12 já fechada; 2) issue de documentação na milestone `13 Catálogo de nós BPMN`, ainda aberta, que só fecha depois dela. **Escolhida**: 2, a issue [#149](https://github.com/mateusmacedo/process-platform/issues/149) (`Docs`, P1, estimativa 1). **Por quê**: a conferência no Floci e o registro do fechamento são trabalho da entrega 13, e a milestone é a entrega em que o trabalho nasceu. **Fonte**: rule `github-tracking`.
- **Worktree**. **Opções**: 1) mandar a worktree `GH-147` para a lixeira e criar outra para a #149: mais uma instalação de dependências, com o disco em 95%; 2) mover a worktree para `.claude/worktrees/GH-149` (`git worktree move`), trocar para a branch `docs/GH-149-delivery-13-closing`, criada da `main` remota, e apagar a branch local da #147. **Escolhida**: 2. **Por quê**: a worktree da #147 estava sem alteração local e com todos os commits na `main` (`git cherry -v origin/main` só com `-`); a pasta com o nome da issue concluída deixa de existir, que é o que a rule `github-tracking` quer, sem repetir a instalação. Branch local apagada: `feat/GH-147-bpmn-node-catalog` (era `25a823585`).
- **De onde montar o painel do Floci para a conferência**. O painel estava montado da worktree `GH-116`, com o código de antes da entrega. **Opções**: 1) do checkout principal, avançado para a `main` remota por fast-forward (`git merge --ff-only origin/main`, porque o `git pull` recusou com a alteração local de `.serena/project.yml`, que não é desta sessão e não foi tocada); 2) da worktree `GH-149`, que tem o mesmo código: o painel voltaria a ficar preso a uma worktree que será removida. **Escolhida**: 1. **Por quê**: é o passo previsto na nota de continuidade da sessão anterior, e a conferência final é com o código da `main`.
- **Worktree `GH-116`**: fica onde está. A nota de continuidade diz que `GH-116/tmp/floci-2.6.0` é a reserva de antes do Floci 2.7.0; mandar a pasta para a lixeira é decisão do mantenedor.
- **Fonte**: `gh pr view 148`; `git worktree list`; `docker inspect` do container do painel (montagem em `.claude/worktrees/GH-116`), 24/12 04:42.

### 13.8 (24/12 04:47): com que pessoa entrar no painel do Floci

- **Fato**: o painel foi reaplicado do checkout principal (`pnpm nx dev backoffice`, pela trava, 1 min 6 s), e o container novo monta a pasta do checkout principal. O Cognito local só tem uma pessoa, `gh112-form@example.test`, dado de teste da entrega 12, cuja senha esta sessão não conhece.
- **Opções**: 1) trocar a senha dessa pessoa pelo administrador do provedor: altera um dado de teste de outra entrega; 2) criar uma pessoa só para esta conferência, `gh149-check@example.test`, no grupo `platform-admins`, pelo comando da seção "Usuário local" do README do BFF, e removê-la do grupo e do Cognito no fim; 3) conferir só pelo e2e da esteira, sem navegador: a rule `frontend-delivery` pede a conferência pela tela.
- **Escolhida**: 2. **Por quê**: não mexe no dado de teste que já existe, usa o caminho documentado e é desfeita no fim. O Floci é local, com credenciais fictícias.
- **Fonte**: `aws cognito-idp list-users` no Floci (24/12 04:46); `apps/backend/backoffice-bff/README.md` ("Usuário local").

### 13.8 (24/12 04:50 a 05:05): conferência da tela no painel do Floci

- **Como foi feita**. O navegador compartilhado da sessão recusou o certificado autoassinado do Floci (`ERR_CERT_AUTHORITY_INVALID`). **Opções**: 1) importar o certificado no navegador compartilhado: mexe num serviço que outras sessões usam; 2) um roteiro com o Playwright que o repositório já tem (`@playwright/test` do `backoffice-e2e`), com `ignoreHTTPSErrors`, como o e2e local faz: é cliente que roda e sai, permitido pela rule `floci-only`; 3) o e2e local inteiro contra o Floci: valida o que a esteira já validou e não mostra a tela. **Escolhida**: 2, com capturas de tela nos temas claro e escuro, sem gravar o rascunho do processo aberto ("Compra A2", dado de teste da entrega 12). **Fonte**: `docs/onboarding/setup-local.md` (seção do e2e local).
- **Primeira tentativa**: "O serviço de processos não respondeu a tempo" (500 e 502). As Lambdas do `process` estavam em partida a frio depois da reaplicação do painel; na segunda tentativa, dois minutos depois, a tela abriu. Não é da mudança.
- **O que foi visto** (painel montado do checkout principal, na `main` em `ce1ff6a62`):
  - Biblioteca "Blocos": 20 itens, cada um com símbolo, nome, dica e legenda ("BPMN: Evento de início"; na Aprovação, "Próprio da plataforma; no BPMN, o mais próximo é Tarefa de usuário").
  - Busca: "gateway" deixa os 6 desvios que são gateway; "decisao" acha Decisão exclusiva, Decisão inclusiva e Junção inclusiva; "or gateway" acha só os dois inclusivos; "início por mensagem" acha o Início; "inexistente" mostra "Nenhum bloco encontrado."; limpar devolve os 20.
  - Canvas: os 20 tipos inseridos pela biblioteca mostram o símbolo certo (forma e marcador conferidos pela classe e pela imagem); "Aguardar evento" e "Temporizador" aparecem como eventos, com as saídas com nome e o detalhe; os dois temas estão legíveis.
  - Propriedades: o Início mostra "BPMN: Evento de início"; ao trocar o gatilho para "Por mensagem", a legenda vira "BPMN: Evento de início por mensagem" e o símbolo ganha o envelope.
  - Seletor pelo "+" de uma conexão: a busca "service task" deixa só a Tarefa automatizada, com o nome acessível igual ao de antes e a legenda como descrição; com o ponteiro no item, a dica e a legenda ficam com contraste de 4,56:1 nos dois temas (medido pelas cores computadas); escolher insere o bloco (de 4 para 5 nós).
  - Console do navegador: sem erro da aplicação além do aviso de navegação instantânea do Next, que o programa já decidiu manter.
- **Medida dos blocos no navegador, sem zoom**: o bloco só com o nome tem 180 por 50; com tipo, nome e detalhe, 75 de altura, como antes. Com o símbolo, três atividades com o nome padrão passam dos 180 de largura que o arranjo automático supõe: Tarefa automatizada (214), Enviar mensagem (194) e Subprocesso (194). Os desvios de nome longo já passavam (Convergência de alternativas, 240; Sincronização paralela, 228).
- **Destino da medida**. **Opções**: 1) fixar a largura do bloco em 180 e deixar o nome quebrar em duas linhas: muda a aparência de todo bloco de nome longo, que hoje se estende até 240; 2) fazer o arranjo automático usar a largura medida de cada bloco: mexe na regra do arranjo e nos testes dela, fora do escopo desta entrega; 3) aceitar: depois do arranjo automático, o vão entre uma Tarefa automatizada e o bloco ao lado cai de 48 para 14 px, sem sobreposição com os nomes padrão. **Escolhida**: 3, como divergência aceita, com o item 2 registrado como achado do Escoteiro. **Por quê**: não há sobreposição nos nomes padrão, o limite do arranjo com blocos largos já existia e os rascunhos gravados não mudam de posição.
- **Não conferido**: o arraste real da biblioteca para o canvas e o leitor de tela (o arraste é coberto pelos testes de unidade e pelo e2e que já existia); o Evento de exceção preso a uma etapa só foi conferido pelas classes do símbolo, e não por imagem.
- **Dados locais**: a pessoa `gh149-check@example.test` foi tirada do grupo e apagada do Cognito do Floci no fim; nada foi gravado no processo aberto.
- **Fonte**: roteiros e capturas em `/tmp/claude-1000/s/802215762291/scratchpad/floci/` (arquivos da sessão, fora do repositório).

### 13.8 (24/12 05:06): fechamento

- **Esteira da `main` no commit do merge (`ce1ff6a62`)**: `CI`, `Push on main` e `SonarQube` verdes. No Sonar da `main`: quality gate `OK`, as quatro notas em A, cobertura de linhas em 98,1% e de ramos em 94,4%, duplicação em 1,1%.
- **Ordem do fechamento**, depois que o PR da #149 entrar na `main`: fechar a milestone `13 Catálogo de nós BPMN` com o prazo no dia do último fechamento (24/12); gravar o `Target date` da #149; publicar o status update `COMPLETE` no Project; mandar a worktree `GH-149` para a lixeira e apagar a branch local. A worktree `GH-116` e a alteração local de `.serena/project.yml` do checkout principal ficam como estão.
- **Achados do Escoteiro, sem issue aberta**: o arranjo automático supõe blocos de 180 px e poderia usar a largura medida; a normalização de texto repetida em `processos/model/draft-legacy.ts` e em `quadro/model/search.ts`; a âncora `#processos` quebrada na linha 23 do README do painel; o ADR 0016 ainda diz que a validação do processo fica em `processos/model`.

### 13.8 (24/12 05:16): check `Format` vermelho no PR do fechamento

- **Fato**: no PR [#150](https://github.com/mateusmacedo/process-platform/pull/150), 11 dos 12 checks passaram, e o `Format` falhou no passo "Nome do projeto" (`check-legacy-name`): a entrada de 04:47 deste relatório trazia o caminho absoluto do checkout principal, cuja pasta ainda leva o nome do template de origem.
- **Causa**: o registro foi enviado só com a formatação conferida, sem as três checagens de texto que a rule `local-ci-first` manda rodar antes de todo push.
- **Opções**: 1) pôr o arquivo na lista de exceções da checagem: exceção nova é decisão do mantenedor, e o caminho não acrescenta nada ao registro; 2) tirar o caminho do texto. **Escolhida**: 2, com `check-instructions`, `check-floci-only`, `check-legacy-name` e `format:check` rodados antes do novo push.
- **Fonte**: registro do job `Format` (execução 51541811835); `node tools/ai/check-legacy-name.mjs` na worktree.

## Retomada de 24/12/2026

A primeira passagem da entrega ficou só na notação visual. Às 09:32 o mantenedor apontou que o pedido era a paleta BPMN completa e funcional, e a entrega foi reaberta. As decisões abaixo foram registradas num rascunho fora do repositório, com a hora de cada uma, enquanto não existiam a issue e a branch desta parte (#152), e transcritas aqui na primeira gravação.

### Decididas pelo mantenedor na retomada

| Quando      | Questão                              | Escolha                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| ----------- | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 24/12 09:32 | Propósito do pedido                  | "toda a paleta de node BPMN funcionais e totalmente utilizáveis com os comportamentos que o BPMN dá pra cada um deles". A entrega que ficou só na notação visual não atende                                                                                                                                                                                                                                                                                                                                                                |
| 24/12 09:39 | Registro                             | Criar as issues e as milestones, e não repetir o "1:1"                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 24/12 09:44 | Conferência por agentes              | Sem etapas de agentes conferindo e revisando: as ferramentas e os verificadores do projeto acusam o erro. O modo Ultracode é para implementar                                                                                                                                                                                                                                                                                                                                                                                              |
| 24/12 09:48 | Milestone                            | "Milestone agrupa um conjunto de issues": não uma milestone por issue nem por família                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| 24/12 09:50 | Instruções                           | Parar tudo e ler todas as instruções de trabalho do projeto                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 24/12 09:51 | Recomeço                             | Descartar o que foi feito na retomada e começar tudo de novo                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| 24/12 09:54 | Rigor                                | Nada deduzido, suposto ou pressuposto; tudo confirmado e conferido; só vale confiança acima de 98%                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| 24/12 09:58 | Fontes                               | Buscar em outras fontes a informação negada; nunca iniciar nada sem todas as informações necessárias                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| 24/12 10:00 | Código da entrega 13 na `main`       | Manter (símbolo, legenda e busca), para não gastar mais recursos removendo                                                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| 24/12 10:05 | Extras, como compensação pelos erros | "TUDO": os três oferecidos entram na entrega. 1) Trava contra a repetição: rule do projeto e checagem no script de issue (escopo confirmado elemento a elemento antes do plano; nenhuma entrega abre segunda milestone). 2) Suíte de conformidade BPMN: um processo de teste por elemento da especificação, rodando no interpretador a cada PR. 3) Os três achados do Escoteiro da entrega 13: arranjo automático com a largura real dos blocos, normalização de texto duplicada, âncora e frase erradas no README do painel e no ADR 0016 |
| 24/12 10:11 | Escopo                               | "TODOS OS ELEMENTOS DEVEM ENTREGAR 100% DO SEU FUNCIONAMENTO, DO FRONT AO BACK, NADA DEVE SER SUPRIMIDO OU PODADO, IMPLEMENTAR TUDO O QUE FOR NECESSARIO PARA QUE CADA COMPORTAMENTO, ASPECTO E CARACTERISTICA DOS ELEMENTOS BMPN SEJA UTILIZAVEIS, FUNCIONAIS E EXECUTAVEIS, NADA DEVE SER CONCEITUAL, TUDO DEVE FUNCIONAR". Vale também para o que a especificação chama de não operacional (capítulo 13, linhas 19803 a 19828 do texto extraído)                                                                                        |
| 24/12 11:10 | Até onde levar a entrega             | Meta gravada na sessão: "seguir ate finalizar a entrega todas issues na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto; não deve interromper mais a entrega". O assistente entende, como na entrega 12 (linha de 22/12 22:50 do relatório dela), que commit, push, PR e merge das partes desta entrega estão autorizados; force push só `--force-with-lease` na branch do próprio PR                                                                                                                |

### Escolhidas pelo assistente na retomada

As entradas seguem a ordem em que foram escritas.

#### Retomada (24/12 09:52): descarte do que foi criado na retomada

- **Questão**: o que descartar do que foi feito depois de 09:32.
- **Opções**: 1) só parar os agentes; 2) remover também a milestone 24 e mandar o levantamento para a lixeira.
- **Escolhida**: 2. Milestones 24 a 31 removidas (25 a 31 às 09:48, 24 às 09:52), dois workflows parados, levantamento na lixeira com cópia em `/tmp/claude-backups/20261224_095226`.
- **Por quê**: o mantenedor mandou descartar tudo e recomeçar.
- **Fonte**: mensagem de 09:51; saída do `gh api` de 09:52.

#### Retomada (24/12 09:55): fonte da lista de elementos do BPMN

- **Questão**: de onde tirar a lista de elementos, sem usar memória.
- **Opções**: 1) a especificação da OMG (o site devolveu 403 a download automático nas três URLs); 2) o metamodelo `bpmn.json` do `bpmn-io/bpmn-moddle` (MIT, commit `7b5ec9cf2`, namespace `http://www.omg.org/spec/BPMN/20100524/MODEL`); 3) documentação de fornecedor.
- **Escolhida**: 2, para tipos e atributos.
- **Por quê**: é o metamodelo da especificação em formato legível por programa, e a contagem sai por script.
- **Fonte**: `gh api repos/bpmn-io/bpmn-moddle/...` de 09:55.

#### Retomada (24/12 09:55): não contornar o bloqueio do site da OMG

- **Questão**: como obter a especificação com o `omg.org` devolvendo 403.
- **Opções**: 1) trocar a identificação do cliente ou usar o navegador automatizado no próprio site; 2) procurar outra fonte pública.
- **Escolhida**: 2.
- **Por quê**: o bloqueio é do site contra cliente automatizado; o mantenedor mandou buscar em outras fontes (09:58).
- **Fonte**: retorno do agente de busca (403 nas três URLs); lista pública da ISO fechada; `web.archive.org` recusado pela ferramenta.

#### Retomada (24/12 10:01): fonte da semântica de execução

- **Questão**: qual texto vale para o comportamento de cada elemento.
- **Opções**: 1) BPMN 2.0.2 (formal/2013-12-09), sem acesso; 2) BPMN 2.0 (formal/2011-01-03, janeiro de 2011, 538 páginas), baixada de espelho público e identificada pela folha de rosto; 3) documentação de motores (Camunda, Red Hat).
- **Escolhida**: 2. Texto extraído em `tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`.
- **Por quê**: é o documento formal da OMG; o capítulo 13 traz a semântica de execução e a lista dos elementos não operacionais (linhas 19796 a 19828 do texto extraído).
- **Limite**: as diferenças entre a 2.0 e a 2.0.2 não foram conferidas.
- **Fonte**: `pdfinfo` e as primeiras linhas do texto extraído (10:01).

#### Retomada (24/12 09:57): análise do motor com citação conferida por script

- **Questão**: como chegar a mais de 98% de confiança no que a plataforma executa, sem agentes verificadores.
- **Opções**: 1) agentes verificadores (vetados às 09:44); 2) cada afirmação com arquivo, linha e trecho, conferidos por script (`tmp/bpmn-13/tools/check_citations.py`).
- **Escolhida**: 2.
- **Por quê**: a conferência é mecânica e não consome agente.
- **Fonte**: workflow `wf_fc523827-0c8`.

#### Retomada (24/12 10:25): extração exaustiva da especificação

- **Questão**: quanto extrair do texto da especificação antes do plano.
- **Opções**: 1) só o capítulo 13 (semântica de execução); 2) capítulos 2, 7.2 a 7.5, 8.3, 8.4, 9, 10, 11 e 13, linha por linha, em doze faixas.
- **Escolhida**: 2. Resultado: 3.493 requisitos (539 elementos, 771 atributos, 713 regras, 761 de semântica, 271 de notação e 438 respostas), 10.376 citações, todas conferidas por script.
- **Por quê**: o mantenedor definiu às 10:11 que cada comportamento, aspecto e característica entra, sem poda, e às 09:58 que nada começa sem todas as informações.
- **Fonte**: `tmp/bpmn-13/bpmn-spec/req/*.json`; saída do `check_citations.py` de 10:58.

#### Retomada (24/12 10:57): material de trabalho em pasta que sobrevive a reinício

- **Questão**: onde guardar o material levantado, que estava só no scratchpad da sessão (`/tmp`).
- **Opções**: 1) deixar no scratchpad; 2) copiar para `tmp/bpmn-13/` do repositório, que o git ignora (`.gitignore:5`); 3) pasta fora do repositório.
- **Escolhida**: 2.
- **Por quê**: um reinício apaga o `/tmp`; a rule `instruction-scope` pede que o trabalho do projeto fique no projeto.
- **Fonte**: `git check-ignore -v tmp/bpmn-13/x`.

#### Retomada (24/12 10:58): perguntas que o texto da especificação não responde

- **Questão**: o que fazer com as 37 perguntas sem resposta e as 85 com resposta parcial (de 314).
- **Opções**: 1) responder de memória; 2) registrar cada uma no plano como decisão pendente do mantenedor, com a recomendação e a parte que ela bloqueia, como o índice do programa faz (P01 a P54).
- **Escolhida**: 2.
- **Por quê**: nada pode ser suposto, e o índice do programa manda levar a pendência ao mantenedor, sem decidir sozinho (`plans/backend/README.md`, "Como retomar numa sessão nova", item 8).
- **Fonte**: `tmp/bpmn-13/consolidado/perguntas-sem-resposta.md`.

#### Retomada (24/12 11:00): matriz de rastreabilidade por requisito

- **Questão**: em que nível cruzar a especificação com a plataforma.
- **Opções**: 1) por elemento (354 combinações do mapa); 2) por requisito (cada um dos 3.055 requisitos que não são resposta), com status, citação de código, o que falta, camadas e parte de trabalho.
- **Escolhida**: 2. Workflow `wf_0526995c-d6a`, saída em `tmp/bpmn-13/rtm/*.json`.
- **Por quê**: é o nível que prova "cada comportamento, aspecto e característica"; a mesma matriz vira o critério de aceite de cada issue e a lista de casos da suíte de conformidade.
- **Fonte**: definição do mantenedor de 10:11.

#### Retomada (24/12 12:06): resultado da matriz

- **Fato conferido**: 3.055 requisitos cruzados (368 atendidos, 778 parciais, 1.909 ausentes); cada requisito com uma linha; 8.948 citações de código, todas batem; 191 pontos em que o texto da especificação pede decisão.
- **Fonte**: `tmp/bpmn-13/rtm/*.json`; saída do `check_citations.py` e do `build_parts.py` de 12:06.

#### Retomada (24/12 12:08): registro da entrega no GitHub

- **Questão**: em qual milestone e com quantas issues registrar.
- **Opções**: 1) milestone nova `14`; 2) reabrir a milestone 23 (`13 Catálogo de nós BPMN`), com a issue da entrega e uma sub-issue por parte; 3) uma milestone por família (apagadas às 09:48).
- **Escolhida**: 2. Uma milestone para o recurso inteiro, issue da entrega, 20 partes do BPMN e 4 de apoio (registro, suíte de conformidade, trava e achados do Escoteiro), todas como sub-issues.
- **Por quê**: o trabalho nasceu na entrega 13 e ela não atende o pedido; a correção do mantenedor de 22/12 22:50 é "uma só para o recurso inteiro, e não uma por issue"; o modelo é o da entrega 12 (`plans/backend/README.md:112`).
- **Fonte**: `plans/backend/12-relatorio-de-decisoes.md:19`; mensagens do mantenedor de 09:39, 09:48 e 10:00.

#### Retomada (24/12 12:08): ordem das partes

- **Questão**: em que ordem implementar as 20 partes.
- **Opções**: 1) pela quantidade de requisitos; 2) pela dependência: definições de mensagem, sinal, erro e escalação antes dos eventos que as usam; eventos de borda, de início, intermediários e de fim; fluxos e gateways; tarefas, recursos, laços; subprocessos, chamada, compensação e transação; dados; processo e raias; colaboração, conversações e coreografia; notação; conformidade e intercâmbio.
- **Escolhida**: 2.
- **Por quê**: os pré-requisitos do motor apontados no mapa (definição de evento no nó, assinatura de borda, instanciação por evento, propagação por escopo) servem a várias partes.
- **Fonte**: campo `prerequisites` de `tmp/bpmn-13/analise/*.json`.

#### Retomada (24/12 12:08): prazo, prioridade e estimativa

- **Questão**: os campos que a issue exige.
- **Opções**: 1) estimativa 13 em tudo; 2) estimativa pela quantidade de requisitos a implementar de cada parte (até 60: 8; até 110: 13; até 170: 21; até 260: 34; acima: 55), prioridade P1 nas partes e P0 no registro, prazo planejado da milestone em 15/01/2027.
- **Escolhida**: 2.
- **Por quê**: a estimativa segue o tamanho medido; o prazo usa o ritmo da entrega 12 (cinco partes, 60 pontos, de 22/12 a 23/12) e é revisto a cada parte fechada, como manda a rule `github-tracking`.
- **Fonte**: `tmp/bpmn-13/consolidado/partes.json`; milestone 17 fechada com prazo 23/12.

#### Retomada (24/12 12:08): importar e exportar XML

- **Questão**: a parte de conformidade e intercâmbio inclui importar e exportar XML BPMN?
- **Opções**: 1) incluir agora; 2) deixar como decisão pendente do mantenedor, a decidir quando a parte chegar, com a recomendação de incluir só o que a conformidade de execução exige (importação).
- **Escolhida**: 2.
- **Por quê**: o pedido original excluiu importar e exportar "sem necessidade confirmada"; a definição de 10:11 fala dos elementos e dos comportamentos deles, e intercâmbio é capacidade da ferramenta. A parte é a última, então a pendência não bloqueia nada.
- **Fonte**: pedido de 24/12 03:12; seção 2.2.2 da especificação (linhas 1679 a 1682 do texto extraído).

#### Retomada (24/12 09:35): primeira tentativa, desfeita

Escolhas erradas, corrigidas pelo mantenedor no mesmo dia. Ficam como registro do que foi feito.

- **O que foi feito**: às 09:35, um levantamento com verificador adversarial por família e um agente de síntese; às 09:46, oito milestones (24 a 31), uma por família do BPMN.
- **Correções do mantenedor**: sem agentes conferindo e revisando (09:44); milestone agrupa um conjunto de issues (09:48); parar e ler todas as instruções (09:50); descartar e recomeçar (09:51).
- **O que foi desfeito**: os verificadores foram parados às 09:46; as milestones 25 a 31 foram apagadas às 09:48 e a 24 às 09:52; o levantamento foi para a lixeira.
- **Causa**: o assistente não tinha relido o relatório da entrega 12, onde a mesma correção das milestones está registrada (linha de 22/12 22:50).
- **Fonte**: mensagens do mantenedor; saídas do `gh api` de 09:46, 09:48 e 09:52.

#### Retomada (24/12 12:12): issue criada sem terminar o passo do Project

- **Questão**: a #154 foi criada pelo `issue-create.mjs`, que parou com "Content already exists in this project" (a automação que traz sub-issues para o Project chegou antes do script).
- **Opções**: 1) recriar a issue; 2) completar os campos que faltaram (`Priority` e `Estimate`) pelo `gh project item-edit` e seguir com as demais pelo script.
- **Escolhida**: 2. As outras 21 sub-issues passaram pelo script sem o erro.
- **Por quê**: a issue já tinha tipo, áreas, milestone, responsável e issue mãe; recriar duplicaria o registro.
- **Fonte**: saída do script (12:11); conferência de 12:15 (25 itens no Project, nenhum sem prioridade, estimativa ou status; 24 sub-issues da #151; soma das estimativas 446).

#### Retomada (24/12 12:20): forma do registro no repositório

- **Questão**: como guardar no repositório o plano, os requisitos e o material do levantamento.
- **Opções**: 1) plano novo, apagando o da primeira passagem; 2) reescrever o topo do plano 13 e manter o texto da primeira passagem no fim do arquivo; requisitos em listas por parte (`13-requisitos/`), e não em tabelas; os JSON com todas as citações fora do git, em `tmp/bpmn-13/`.
- **Escolhida**: 2.
- **Por quê**: a rule de edições conservadoras manda mover o conteúdo, e não remover seção; o Biome alinha as colunas de tabela Markdown, o que multiplicaria o tamanho de 3.055 linhas; os JSON somam 8 MB e não são texto para revisão.
- **Fonte**: `plans/backend/13-requisitos/README.md`; `du` de `tmp/bpmn-13` (12:06).

#### Retomada (24/12 12:20): texto do ADR 0016

- **Questão**: o ADR diz que "a notação é só visual, sem compatibilidade com BPMN 2.0".
- **Opções**: 1) deixar até os elementos novos existirem; 2) trocar pela decisão que continua valendo: a notação é a camada visual dos tipos do catálogo, e o editor não importa nem exporta XML.
- **Escolhida**: 2.
- **Por quê**: a frase antiga registra como decisão a leitura que o mantenedor recusou; a nova não descreve nada que ainda não existe (regra "roadmap não é realidade" do `AGENTS.md`).
- **Fonte**: `docs/adr/0016-react-flow-no-editor-de-processos.md`, linha 20.

#### Retomada (24/12 12:30): três frentes em paralelo depois do registro

- **Questão**: o que fazer enquanto a esteira do PR #176 roda.
- **Opções**: 1) esperar o merge; 2) abrir três frentes com arquivos exclusivos: a trava (#154), a suíte de conformidade (#153) e o primeiro passo da parte 1 (#156), que é só leitura; a #155 espera o merge do #176, porque mexe no ADR 0016, que o #176 também altera.
- **Escolhida**: 2.
- **Por quê**: a rule `agent-orchestration` permite até 3 agentes com listas exclusivas, e a `local-ci-first` manda o código primeiro.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `git worktree list` de 12:28.

#### Retomada (24/12 12:30): o que a trava do `issue-create.mjs` recusa (#154)

- **Questão**: que regra mecânica impede a repetição das milestones a mais.
- **Opções**: 1) recusar só milestone com o mesmo número de entrega e título diferente; 2) recusar a sub-issue cuja milestone difere da milestone da issue mãe, e recusar issue numa milestone de entrega (`NN Nome`) enquanto outra milestone de entrega tem issue aberta.
- **Escolhida**: 2.
- **Por quê**: nos dois casos (22/12, milestones 17 a 21; 24/12, milestones 24 a 31) as milestones a mais tinham números diferentes, e a opção 1 não as pegaria; a regra do programa é uma entrega por vez (`plans/backend/README.md`, "Regras que valem para todo o programa").
- **Fonte**: `plans/backend/12-relatorio-de-decisoes.md:19`; `gh api` de 09:46.

#### Retomada (24/12 12:30): forma da suíte de conformidade (#153)

- **Questão**: onde ficam o índice dos requisitos e os casos.
- **Opções**: 1) índice em JSON e casos em JSON, com biblioteca de leitura; 2) índice em TSV nos recursos de teste da `process-graph` (761 requisitos de semântica, com seção e linha da especificação) e casos escritos em Java com os montadores de teste que o pacote já tem.
- **Escolhida**: 2.
- **Por quê**: a `process-graph` é Java puro, sem dependência (`packages/process-graph/build.gradle`), e dependência nova pede regenerar os locks; o código de teste cita a especificação, e não o plano.
- **Fonte**: `packages/process-graph/build.gradle`, linhas 9 a 18; `tmp/bpmn-13/consolidado/semantica-atendida.json` (64 requisitos de semântica já atendidos).

#### Retomada (24/12 12:30): merge da parte de registro (#152)

- **Fato conferido**: PR #176 com 12 checks verdes no último commit, inclusive `Análise` (Sonar) e `E2E`; marcado como pronto e mesclado por rebase às 12:29 (`ffd4cef94`); issue #152 fechada pelo `Closes`, com `Start date` e `Target date` em 24/12.
- **Fonte**: `gh pr checks 176` (12:29); `gh pr view 176` (MERGED).

#### Retomada (24/12 12:36): ajustes na trava pedidos pelo retorno do agente (#154)

- **Questão**: o agente da trava deixou dois pontos para decisão: a rule `github-tracking` manda ligar entregas por "bloqueada por", o que supõe issues de entregas futuras abertas, e a recusa nova as impede; e a rule nova não dizia que uma meta geral não confirma o escopo.
- **Opções**: 1) deixar os dois como estão; 2) dizer na `github-tracking` que a issue de uma entrega futura nasce quando a entrega em andamento não tem mais issue aberta, e acrescentar à `scope-confirmation` que a meta geral vale para as escolhas do caminho, e não para o escopo.
- **Escolhida**: 2, que é a recomendação do agente nos dois pontos.
- **Por quê**: "uma entrega por vez" é regra do programa; e a meta geral de 24/12 03:15 foi o que deixou a notação visual passar sem confirmação.
- **Fonte**: retorno do agente da trava (decisões 1 a 12 e os dois pontos para o mantenedor); `.agents/rules/scope-confirmation.md`; `.agents/rules/github-tracking.md`.

#### Retomada (24/12 12:36): decisões do agente da trava (#154)

- Onde mora a regra: no `issue-create.mjs`, e não no `tracking.mjs`, porque há um consumidor só. A contagem de issues abertas entra na consulta `creation` do `gh.mjs`, numa requisição só.
- Só as milestones abertas contam; a mãe sem milestone é recusada; as duas recusas aparecem juntas quando valem as duas; a mensagem manda usar a entrega aberta com `--parent`.
- Testes: 21 no `issue-create.spec.mjs` e 14 no `gh.spec.mjs` passaram; o `--dry-run` contra o GitHub aceitou a milestone 13 com e sem `--parent 151`, aceitou `Escoteiros` e recusou `Escoteiros` com `--parent 151`.
- **Não testado**: a recusa de "outra entrega aberta" contra o GitHub real (hoje só a 13 tem issue aberta), coberta por teste com `gh` falso.
- **O que a trava não cobre**: a criação da milestone em si, a parte posta em milestone sem número e sem `--parent`, a troca de milestone depois da criação e a issue criada pela interface.
- **Fonte**: retorno do agente, com a tabela das 12 decisões.

#### Retomada (24/12 12:36): commit que falhou fora da trava de validação

- **Fato**: o primeiro commit da worktree da #154 rodou fora da trava; o commitlint monta o grafo do Nx (que chama o Gradle) e falhou depois de 201 s, e os arquivos já preparados entraram no commit seguinte, com a mensagem errada.
- **Correção**: os dois commits locais foram desfeitos (`git reset --soft`), sem nada enviado, e refeitos na ordem certa; o primeiro commit de worktree nova passa a rodar pela trava e pelo `heavy-run`, como a rule `agent-orchestration` manda.
- **Fonte**: saída do commit de 12:33 e de 12:36.

#### Retomada (24/12 12:45): decisões do agente da suíte de conformidade (#153)

- Pacote novo `conformance`, só com a API pública do modelo; casos divididos por assunto, com um registro único; leitura do índice com a biblioteca padrão; relatório gravado no `@AfterAll` da suíte (o `build.gradle` não muda), o que faz um resultado vindo do cache não recriar o relatório.
- 64 casos para 60 dos 64 requisitos já atendidos. Sem caso, com o motivo no código e no relatório: 07:07-146 e 07:07-163 (o comportamento é do serviço `task`), 07:07-229 e 08:08-188 (é do workflow do `run`).
- Um caso por comportamento quando o requisito tem mais de um (12:12-042, 12:12-074 e 04:04-160). Onde a citação atravessa serviços, o caso prova só a parte do interpretador.
- **Provas fracas**: 07:07-205 (por determinismo, porque o interpretador não recebe relógio) e 10:10-025 (a mensagem recebida não tem conteúdo).
- **Contradição apontada**: o código do `process-graph` usa Javadoc descritivo, e a regra do `AGENTS.md` pede comentário só do porquê; o agente seguiu a regra no código novo.
- **Validação de quem orquestra**: `spotlessApply` e `testClasses` do `process-graph` passaram de primeira (12:48). Os casos rodam na esteira do PR #178.
- **Fonte**: retorno do agente, com as 15 decisões.

#### Retomada (24/12 12:50): primeiro passo da parte 1 (#156): nove fatias e 128 pontos

- **Fato conferido pelo agente**: os 199 requisitos da parte foram conferidos de novo na `main` (148 ausentes, 51 parciais, nenhum atendido), sem mudança de estado; as 461 citações da matriz batem.
- **Divisão**: nove fatias, F1 a F9 (erros; escalações; sinais; mensagens; correlação por chave; correlação por contexto; Interface e Operation; WSDL e EndPoint; colaboração definicional), cada requisito em exatamente uma. Sub-issues #179 a #187 da #156, criadas pelo `issue-create.mjs`.
- **Tamanho**: as fatias somam 128 pontos, contra os 34 registrados para a parte. A estimativa da #156 passou a 0, e os pontos ficam nas fatias.
- **Decisões do desenho**: 13 pontos estavam marcados como "precisa da resposta do mantenedor". Adotada a opção recomendada em cada um, pela meta de 11:10; as opções, a recomendada, o porquê e a fonte de cada um ficam no documento da parte, que entra no repositório com a fatia F1.
- **Fonte**: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md` (seções 3 e 5); saída do `issue-create.mjs` de 12:53.

#### Retomada (24/12 12:55): falhas de infraestrutura na esteira

- **Fato**: o check `PR rules` do PR #177 ficou 11 minutos preso e falhou com erro do grafo do Nx (plugin do Gradle); o check `Análise` do PR #178 falhou com "Received status code 429" do Maven Central. Nenhuma das duas falhas é do código do PR.
- **Opções**: 1) commit vazio para disparar de novo; 2) `gh run rerun <id> --failed`.
- **Escolhida**: 2, como a rule `local-ci-first` manda. O `PR rules` do #177 passou na segunda rodada, e o PR foi mesclado (`5ef9ec906`).
- **Fonte**: `gh run view 51616468089 --log-failed`; `gh run view 51618920813 --log-failed`.

#### Retomada (24/12 12:58): decisões do agente dos achados do Escoteiro (#155)

- Arranjo: a largura medida é lida por uma interface local em `auto-layout.ts`, sem mudar o chamador nem importar o React Flow; a coluna usa a largura do bloco mais largo dela; com tudo em 180 px as posições são as de antes.
- Normalização: as três funções não eram iguais (a do quadro não fazia `trim`). Ficaram duas exportações em `src/shared/process/text-match.ts`: `foldedText` (sem `trim`) e `normalizedText` (com `trim`), para cada chamador manter o comportamento.
- README do painel: o link para uma seção "Processos" que não existe saiu da frase. ADR 0016: as regras de edição ficam em `processos/model`, e a validação do grafo é do serviço `process`.
- **Validação**: 11 specs rodados, um por vez, todos passaram; `tsc --noEmit` do painel sem erro (12:57).
- **Não testado**: e2e e navegador; as larguras de 214 e 194 px são as do levantamento da primeira passagem.
- **Achado fora do escopo**: `processos/model/document.ts:442` normaliza de outro jeito (com acento).
- **Fonte**: retorno do agente, com as 7 decisões.

## Sessão friday (24/12/2026): partes 8, 9 e 15

A partir das 14:52 de 24/12/2026 a entrega passou a ser feita por duas sessões: a jarvis, que conduz a trilha de eventos (partes 1 a 5), e a friday, com as partes 8, 9 e 15. Esta seção é o registro da friday; os horários são os da escolha.

### Decididas pelo mantenedor na sessão friday

#### Friday (24/12 14:52): a sessão friday divide a entrega 13 com a sessão jarvis

- **Definição**: "vc deve ser parceiro da sessão jarvis no trabalho que ela tem objetivo de cumprir, a partir de agora vcs vão dividir o trabalho para acelerar a entrega; notifique e peça para ela confirmar".
- **Fonte**: mensagem do mantenedor na sessão friday, 14:52. A jarvis informou que ele confirmou na sessão dela às 14:53 ("jarvis friday vai te ajudar"); esse trecho vem da mensagem da jarvis, e não foi visto por esta sessão.

#### Friday (24/12 15:41): as autorizações dadas à jarvis valem para a friday

- **Pergunta**: se as autorizações da jarvis (criar as issues das fatias, commit, push, PR em rascunho e merge com a esteira verde) valem para a sessão friday.
- **Opções**: mesmas da jarvis (recomendada); até o PR em rascunho; só código local.
- **Resposta**: "Mesmas da jarvis": issues das fatias pelo `issue-create.mjs`, worktree e branch próprias, commit, push, PR em rascunho e merge por rebase só com todos os checks verdes e o Sonar em A; force push só com `--force-with-lease` na branch do próprio PR.

#### Friday (24/12 15:42): meta da sessão

- **Definição**: "seguir ate finalizar a entrega todas issues na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto; não deve interromper mais a entrega." É o mesmo texto que ele fixou para a jarvis às 11:10 (confirmado com ela às 15:46).

#### Friday (24/12 15:43): o material da friday fica no repositório

- **Pergunta**: onde ficam os desenhos das partes 9 e 15 e o rascunho das decisões, depois de o gancho do plugin recusar a gravação em `tmp/bpmn-13/` na `main`.
- **Opções**: no repositório, em `plans/backend/13-partes/`, na worktree do primeiro pacote (recomendada); em `tmp/bpmn-13/` por comando; só no scratchpad.
- **Resposta**: "No repositório".

#### Friday (24/12 15:44): só as duas issues do primeiro pacote

- **Pergunta**: como registrar no GitHub o primeiro pacote (fatia 9.1 e F1 da parte 15), dado que ele reclamou às 14:43 de as issues crescerem mais rápido que a entrega.
- **Opções**: abrir só essas duas (recomendada); nenhuma issue nova; esperar a jarvis.
- **Resposta**: "Abrir só essas duas". Criadas a #224 (filha de #164) e a #225 (filha de #170).

#### Friday (24/12 16:51): observabilidade dos recursos novos

- **Definição**: "percebi que observabilidade vou deixada de lado, o projeto conta com uma solida base já implementada que já pega alguma coisa, porem com os novos recursos isso devia ter sido considerado, falha de planejamento novamente da parte de vcs tanto friday quanto jarvis, alinhem esse demanda".
- **Fatos conferidos**: a base existe (ADRs 0051, 0052, 0055 e 0056, `docs/guides/observabilidade-local.md` e a categoria de métricas `dev.processplatform.metrics`, em `apps/backend/task/src/main/resources/application.properties:17`); os desenhos não a consideravam (menções a observabilidade, métrica, trace, span, painel ou alerta: 0 no da parte 1, 1 no da 8, 1 no da 9, 3 no da 15 e 1 no plano), e nenhuma fatia nem issue tinha critério de observabilidade.

#### Friday (24/12 16:53): troca de conta

- **Definição** (relatada pela jarvis às 16:57; o texto dele foi dado na sessão dela): "vou trocar de conta". O login vale para as duas sessões.

#### Friday (24/12 16:57): troca de conta feita

- **Definição**: "troca de conta realizada continua como mecanica estabelece". A meta foi fixada de novo, com o mesmo texto de 15:42.
- **Estado conferido na retomada (16:57)**: worktree GH-224 limpa e igual à branch remota (`7044c9394`); `gh` logado na conta `mateusmacedo`; os 12 checks do PR #227 verdes; `origin/main` ainda em `8adf06af9`; a mesma sessão continuou (não foi preciso abrir outra), e o workflow das partes 10 e 14 terminou sozinho às 16:58.

#### Friday (24/12 18:49): parar num ponto seguro por causa do teto de memória

- **Pedido** (repassado pela sessão "Sessões jarvis e friday travadas"; o texto dele não foi visto por esta sessão): a friday para num ponto seguro e grava a nota de continuidade; ele retoma numa sessão nova. Sem validação pesada nova e sem agente novo.
- **Fatos conferidos pela friday às 18:50**: `claude.slice` com 10,0 GB de 10 GB (`systemctl --user show claude.slice`); no `journalctl`, às 17:44:39 o kernel matou processos por falta de memória e às 17:44:43 o `systemd-oomd` matou 14 processos da unidade da jarvis (`run-p400249`). É a causa da saída da jarvis registrada às 17:57.

#### Friday (24/12 19:39): retomada da friday em sessão nova

- **Definição** (primeira mensagem da sessão nova): "Você é a sessão friday. Leia o bloco "Sessão friday" de .remember/remember.md inteiro [...] Comece pelo passo 0 dos "Próximos passos" do bloco (conferir a memória), depois o passo 1 (estado real da GH-228) e siga a ordem: terminar a tela de tarefas da fatia 9.2, que o agente 4 deixou pela metade e sem a qual o painel não compila. Regrave o seu bloco da nota no primeiro marco."
- **Fatos dados na mesma mensagem**: a jarvis foi morta pelo `systemd-oomd` às 17:44:43 e também é retomada em sessão nova; estado conferido às 18:55 por outra sessão (worktree `GH-228`, `cf7c4bbed`, 213 arquivos sem commit, nenhum agente, o daemon do Nx encerrado às 18:52).
- **Às 19:40**: ele interrompeu uma chamada da friday ao Serena (`get_current_config`) e mandou continuar.

#### Friday (24/12 20:02): meta fixada de novo na sessão nova

- **Definição**: "seguir ate finalizar a entrega todas issues na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto; não deve interromper mais a entrega; alinhar com jarvis que vai receber a mesma mensagem".
- **O que muda**: é o texto de 15:42, com o pedido de alinhar com a jarvis. O alinhamento de 19:44 a 20:00 (sete itens, mais a terceira vaga de agente e o ADR 0058) fica valendo; falta combinar a divisão das partes sem dono.

#### Friday (24/12 20:06): mesma mecânica de memória e de contexto até o fim da entrega

- **Definição** (dada na sessão da jarvis e repassada por ela às 20:07; o texto não foi visto por esta sessão): "continuar colaborando entre si para entregar o TODO com a mesma mecanica de compartilhamento e mantenimento da memoria e contexto, alinhar com a friday para confirmar que estão sincronizados com este formato de trabalho".

### Escolhidas pela sessão friday

#### Friday (24/12 14:57): divisão do trabalho entre as duas sessões

- **Questão**: que partes ficam com cada sessão.
- **Opções**:
  1. A divisão proposta pela jarvis: ela fica com a trilha de eventos (partes 1 a 5, #156 a #160) e a friday com as partes 9 (#164), 15 (#170) e 8 (#163), nessa ordem. Ganha: as partes da friday mexem em `apps/backend/task`, `packages/task-persistence` e nas raias, longe dos arquivos que o primeiro pacote da jarvis altera. Perde: no plano, a parte 9 depende da 8 e a 15 depende da 9, e a ordem proposta começa pela 9.
  2. As partes sem dependência no plano (6, fluxos de sequência, e 19, artefatos e notação). Ganha: nenhuma espera por outra parte. Perde: a parte 6 mexe na ligação e no interpretador, os mesmos arquivos do primeiro pacote da jarvis.
- **Escolhida**: 1, com a dependência do plano conferida no desenho de cada parte, antes de qualquer implementação.
- **Por quê**: quem conhece o estado real do trabalho em andamento é a jarvis, e o primeiro passo de uma parte é só leitura: ele mede a dependência com fonte antes de alguém escrever código.
- **Fonte**: mensagem da jarvis de 14:55; tabela "Partes" de `plans/backend/13-catalogo-de-nos-bpmn.md` (colunas "Depende de" das partes 8, 9 e 15).

#### Friday (24/12 15:00): como fazer o primeiro passo das partes 9 e 15

- **Questão**: como conferir os requisitos e escrever o desenho das duas partes.
- **Opções**:
  1. Um agente por parte, em duas etapas seguidas (conferência de cada requisito na `main`, depois o desenho), no máximo dois agentes ao mesmo tempo, sem agente de revisão; as citações são conferidas pelo `tmp/bpmn-13/tools/check_citations.py` e a cobertura dos requisitos por script. Ganha: respeita o limite combinado de agentes e a definição de 24/12 de não usar agentes de conferência. Perde: mais lento que dividir cada parte em lotes.
  2. Vários agentes por parte, em lotes de requisitos. Ganha: tempo. Perde: passa do limite de agentes com a máquina carregada (carga 13,5 em 8 CPUs às 14:56).
- **Escolhida**: 1.
- **Por quê**: a máquina estava acima do limite de carga e a jarvis já tinha três agentes escrevendo.
- **Fonte**: `uptime` de 14:56; mensagem da jarvis de 14:55 (limite de agentes); plano, seção "O que o mantenedor definiu".
- **Execução**: workflow `wf_519b9182-a05`.

#### Friday (24/12 15:03): onde ficam os arquivos de trabalho desta sessão

- **Questão**: a jarvis pediu o rascunho e os desenhos em `tmp/bpmn-13/` do checkout principal, gravados por script, porque o hook do plugin bloqueia Write e Edit na `main`, mesmo em pasta que o git ignora.
- **Opções**:
  1. Gravar em `tmp/bpmn-13/` por script. Ganha: tudo num lugar só, que sobrevive a um reboot. Perde: contorna um bloqueio do hook sem o mantenedor ter dito a esta sessão que pode.
  2. Gravar no scratchpad desta sessão e informar o caminho à jarvis e ao mantenedor. Ganha: nenhum bloqueio contornado. Perde: o scratchpad pode ser limpo num reboot, e os arquivos ficam em dois lugares.
- **Escolhida**: 2, até o mantenedor dizer se a cópia para `tmp/bpmn-13/` pode ser feita.
- **Por quê**: o hook recusou o Write às 15:03 ("edit bloqueado em branch protegida"), e bloqueio de hook não se contorna por conta própria (rule `scope-confirmation`).
- **Fonte**: saída do hook `mmda-flow` na tentativa de Write em `tmp/bpmn-13/decisoes-13-friday.md`.

#### Friday (24/12 15:26): primeiro passo da parte 8 junto com o das partes 9 e 15

- **Questão**: no plano, a parte 9 depende da 8, e a conferência da 9 confirmou um ponto concreto (a Manual Task, requisito 07:07-139, não existe, e a lista de tarefas é a dona dela). Fazer o primeiro passo da parte 8 agora ou depois dos desenhos da 9 e da 15.
- **Opções**:
  1. Agora, com mais um agente só de leitura. Ganha: os três desenhos saem juntos e a ordem de implementação é decidida com as três dependências medidas. Perde: um terceiro agente desta sessão na máquina.
  2. Depois dos desenhos da 9 e da 15. Ganha: menos carga. Perde: a ordem de implementação fica sem a parte da qual a 9 depende.
- **Escolhida**: 1.
- **Por quê**: a carga estava dentro do limite combinado com a jarvis (6,37 no minuto e 7,5 GB disponíveis às 15:24), e o agente só lê.
- **Fonte**: `uptime` e `free -m` de 15:24; `conferencia-09-resumo.md`, seção "Dependências que a conferência encontrou"; mensagem da jarvis de 15:09 (limite de carga).
- **Execução**: workflow `wf_515ec9e1-019`.

#### Friday (24/12 15:40): resultado do primeiro passo das partes 9 e 15

- **Parte 9**: 72 requisitos (8 atendidos, 35 parciais, 29 ausentes), 32 decisões, 9 fatias, 75 pontos. As decisões estão na seção 3 do desenho; valem as recomendadas, pela meta.
- **Parte 15**: 93 requisitos (12 atendidos, 34 parciais, 47 ausentes), 33 decisões, 13 fatias, 108 pontos. As decisões estão na seção 3 do desenho.
- **Fonte**: retorno do workflow `wf_519b9182-a05`; citações conferidas pelo `check_citations.py` (0 que não batem).

#### Friday (24/12 15:41): primeiro pacote da friday

- **Questão**: por onde começar a implementação.
- **Opções**:
  1. Fatia 9.1 e F1 da parte 15, num PR só. Ganha: são as únicas, com a 9.2, que não tocam nenhum dos 378 arquivos da branch da jarvis, e não dependem de outra parte. Perde: junta duas partes num PR.
  2. Esperar o primeiro pacote da jarvis entrar na `main`. Ganha: nenhum risco de conflito. Perde: a sessão fica sem implementar.
  3. Começar também a 9.2. Perde: ela pede as decisões D07 e D08, que mudam o que entra no produto.
- **Escolhida**: 1; a 9.2 vem em seguida, pelas recomendadas de D07 e D08, depois da meta de 15:42.
- **Por quê**: o cruzamento de arquivos foi conferido com `git diff --name-only` e `git status` da worktree da jarvis (só leitura), e a jarvis concordou às 15:40.
- **Fonte**: lista dos arquivos da branch `feat/GH-179-bpmn-errors` em 15:42; desenhos das partes 9 e 15, seção de fatias.

#### Friday (24/12 15:44): worktree, branch e rascunhos

- **Escolhida**: worktree `.claude/worktrees/GH-224`, branch `feat/GH-224-task-instance-attributes`, criada da `origin/main` em `8adf06af9`; desenhos em `plans/backend/13-partes/`; rascunhos e conferências numa pasta da worktree que o git ignora e que sobrevive a um reinício, transcritos para este relatório no PR.
- **Por quê**: a branch leva a chave da issue principal do pacote (rule `github-tracking`); o relatório é editado também pela jarvis, e transcrever no fim, com a branch em dia, evita conflito no meio do trabalho (combinado com ela às 14:55).

#### Friday (24/12 15:45): como implementar o pacote

- **Questão**: como dividir a escrita.
- **Opções**:
  1. Três agentes com arquivos exclusivos: serviço de tarefas; raia; e, depois do contrato do task, BFF, tela e e2e de tarefas. Sem rodar teste nem `nx`; a sessão valida pela trava. Ganha: no máximo dois ao mesmo tempo, sem disputa de arquivo. Perde: os agentes escrevem sem compilar.
  2. Um agente por camada, todos ao mesmo tempo. Perde: a tela depende do contrato do serviço.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (lista exclusiva, validação com quem orquestra) e o pedido da jarvis de 15:16 de não rodar teste enquanto se escreve.
- **Execução**: workflow `wf_b51f4fbe-b40`.

#### Friday (24/12 15:49): a nota de continuidade das duas sessões cai no mesmo arquivo

- **O que aconteceu**: gravei a nota de continuidade pelo script do plugin, a partir da worktree GH-224, esperando que ela ficasse na worktree. O script gravou em `.remember/remember.md` do checkout principal, o mesmo arquivo da nota da jarvis, e cada gravação substitui a anterior. A última nota conhecida ali era a de 13:33 (a que esta sessão recebeu ao iniciar, às 14:52); não sei se a jarvis gravou outra depois disso.
- **Opções**:
  1. O arquivo comum fica com a jarvis, que regrava a nota dela com uma linha apontando para a minha; a minha fica num arquivo da worktree GH-224. Ganha: nenhuma nota apaga a outra. Perde: a minha nota não é injetada sozinha numa sessão nova.
  2. As duas sessões gravam no arquivo comum, cada uma incluindo o estado da outra. Perde: quem grava por último pode levar um estado velho da outra.
- **Escolhida**: 1.
- **Por quê**: a jarvis conduz a entrega e é ela quem fecha (Floci, status update, milestone); uma sessão nova que comece pela nota dela acha a minha pelo ponteiro.
- **Fonte**: saída do script, que informou a gravação em `.remember/remember.md` do checkout principal; `.remember/tmp/handoff-path.<sessão>`.

#### Friday (24/12 15:52): modelo dos agentes depois da mudança do mantenedor no settings global

- **Definição do mantenedor (15:50)**: "fiz uma atualização no settings global que afeta o modelo de subagent consegue carregar ela e aplicar a partir de agora". O `~/.claude/settings.json`, alterado às 15:49, traz `CLAUDE_CODE_SUBAGENT_MODEL=claude-opus-5-6` e `CLAUDE_CODE_SUBAGENT_EFFORT=xhigh`.
- **Fato**: os agentes lançados antes (workflows `wf_519b9182-a05`, `wf_515ec9e1-019` e `wf_b51f4fbe-b40`) rodaram quase todos em `claude-sonnet-5-6`, pelo registro de cada agente.
- **Opções**:
  1. Deixar terminar os agentes em andamento e passar o modelo Opus e o esforço `xhigh` de forma explícita em todo agente novo. Ganha: não perde o que já foi escrito. Perde: o primeiro pacote sai escrito pelo modelo anterior.
  2. Parar os agentes em andamento e relançar com o modelo novo. Perde: os arquivos já estão meio editados na worktree, e o relançamento recomeça do zero sobre eles.
- **Escolhida**: 1. O que os agentes do primeiro pacote escreveram passa pela validação da sessão e pela esteira; as correções saem com agentes no modelo novo.
- **Por quê**: o pedido diz "a partir de agora".
- **Não conferido**: se a sessão aberta passa a usar a configuração nova sem o modelo explícito; por isso o modelo vai explícito.

#### Friday (24/12 15:56): decisões do agente da raia (#225, F1 da parte 15)

Origem: retorno do agente `raia:F1-15` do workflow `wf_b51f4fbe-b40`, com as opções de cada decisão.

1. **Onde calcular o comprimento da raia**. Opções: no `LanesLayer`, lendo os blocos do nível (cobre editor e execução sem mexer nos canvas); ou nos canvas, passando por propriedade (mexe em `process-canvas.tsx` e `run-canvas.tsx`, arquivos da jarvis). Escolhida: no `LanesLayer`. Por quê: os dois canvas já montam a camada dentro do `ReactFlow`.
2. **Fórmula do comprimento**. Opções: topo `min(0, primeiro bloco - 64)` e fim `max(480, último bloco + 64)`; topo fixo em 0 (um bloco em y=0 cobre o nome); comprimento fixo (o retângulo não fecha na tela). Escolhida: a primeira. Por quê: 64 é o `LANE_HEADER` de `model/auto-layout.ts:9`; 480 é o mínimo para raia vazia, sem fonte de convenção. **Pede o mantenedor**: os números; vale a recomendada.
3. **Quais blocos contam**. Opções: todos do nível; só os da raia. Escolhida: todos, para raias do mesmo conjunto terem o mesmo comprimento.
4. **Divisa entre raias vizinhas**. Opções: sobrepor 1 px; deixar as duas bordas (linha de 2 px); tirar a borda esquerda das seguintes (a raia não fecha sozinha). Escolhida: sobrepor.
5. **Fundo do nome**. Opções: tirar só a borda; tirar a borda e a faixa de fundo. Escolhida: as duas, porque a faixa separa o nome do conteúdo como uma linha (04:04-159).
6. **Nome longo**: quebra em qualquer ponto, como `.process-block__text`.
7. **Prova de CSS no teste de unidade**. Opções: ler as regras da raia em `_custom.scss` e aplicá-las no jsdom; provar só a estrutura (não prova bordas nem cantos); compilar com `sass` (não é dependência do backoffice). Escolhida: a primeira. **Pede o mantenedor**: não há precedente no repositório; vale a recomendada.
8. **Onde ficam os casos de e2e**: em `process-editor.spec.ts` (391 linhas); movê-los para `process-lanes.spec.ts` quando a F3 criar esse arquivo.

#### Friday (24/12 15:59): decisões do agente do serviço de tarefas (#224, fatia 9.1)

Origem: retorno do agente `task:9.1` do workflow `wf_b51f4fbe-b40`, com as opções de cada decisão.

1. **Nome do estado do ciclo de vida na API**. Opções: `activityState` (não quebra nada; não é o nome literal do BPMN); trocar os valores de `state` (nome literal; quebra o filtro `?state=`, o painel, o BFF e o e2e, e perde `decided` e `blocked`); `lifecycleState`; `lifecycle` (já é o nome usado pelo `run` para outro conjunto de valores). Escolhida: `activityState`. Por quê: `state` já existe com o estado da tarefa. **Pede o mantenedor**: o texto da fatia diz "state"; vale a recomendada.
2. **Valores em minúsculas** (`active`, `completed`, `terminated`), como todo enum do contrato do `task`. A fatia 9.5 decide como a expressão compara.
3. **`Withdrawn` e os demais estados** ficam fora: nada no `task` os produz hoje (`Withdrawn` é da parte 7). Fonte: D23 da parte 9.
4. **`activityState` derivado de `TaskState`**, e não gravado (D23, opção A).
5. **`actualOwner` derivado de `claim`**. Opções: derivar (sem redundância); gravar à parte (duas fontes); renomear `claim` (quebra o painel). Escolhida: derivar.
6. **Rota `PUT .../tasks/{taskId}/priority`**. Opções: `PUT` no atributo (idempotente, convenção do `board` em `/cards/{cardId}/assignee`, `/due` e `/wip-limit`); `POST .../priorities` (não há coleção). Escolhida: `PUT`.
7. **Tarefa em estado final recusa a mudança**; `decided` e `blocked` aceitam: mesma regra de reatribuir, a outra ação de `tasks:assign`.
8. **Mudar a prioridade marca a tarefa como tocada**, e a herança da migração não a sobrescreve. Opções: marcar (a escolha recente vence); não marcar (a herança apaga a prioridade recém-dada); marca própria (mais um atributo gravado). Escolhida: marcar.
9. **A tarefa da migração herda a prioridade**, como o responsável e o prazo.
10. **Atributo `priority` sempre gravado**; item antigo sem o atributo lê 5.
11. **Escala de 0 a 10, padrão 5** (D21 da parte 9, recomendada).
12. **Sem filtro por prioridade na API**: a D21 diz que a caixa mostra e filtra sem mudar a ordem das páginas; o filtro é da tela sobre a página lida. **Pede o mantenedor** se o filtro tiver de ser do servidor; vale a recomendada.
13. **`TaskHistoryRecordsTest`**: a lista de "todos os fatos" não tinha `TaskInherited` (falha anterior à fatia); o agente incluiu, junto com `TaskPrioritized`.

#### Friday (24/12 16:02): resultado do primeiro passo da parte 8 e o contrato do task

- **Parte 8**: 103 requisitos (26 atendidos, 45 parciais, 32 ausentes; o 08:08-203 passou de parcial a ausente por ser o mesmo requisito do 07:07-243), 21 decisões (na seção 3 do desenho, valem as recomendadas), 12 fatias, 84 pontos. Só a fatia 8.1 (envelope preenchido no Enviar mensagem, 1 ponto) não toca arquivo do primeiro pacote da jarvis. Fonte: retorno do workflow `wf_515ec9e1-019`; 360 citações conferidas, 0 que não batem.
- **Contrato OpenAPI do `task`**: o arquivo é gerado pelo build do Quarkus (`quarkus.smallrye-openapi.store-schema-directory=openapi`, `apps/backend/task/src/main/resources/application.properties:155`). Opções: manter o escrito à mão pelo agente; gerar de novo com `pnpm nx build task`, pela trava. Escolhida: gerar de novo. Por quê: o e2e confere cada pedido e resposta contra esse arquivo, e ele tem de ser o que o serviço responde. Resultado: o gerado difere do escrito só na ordem de duas chaves (`minimum`).
- **Testes na máquina**: os testes do `task` não rodam aqui antes do PR (rule `local-ci-first`); rodaram só a formatação (`spotlessApply`) e a compilação do código e dos testes (`testClasses`) dos quatro projetos do `task`, sem erro.

#### Friday (24/12 16:13): nota de continuidade comum, com um bloco por sessão

- **Questão**: como as duas sessões guardam o estado para uma sessão nova retomar, inclusive na troca de conta que o mantenedor avisou à jarvis às 15:53.
- **Opções**: cada sessão com a própria nota, em arquivos diferentes (a de 15:49); ou a nota comum com um bloco por sessão, gravada só pelo programa `tools/ai/session-note.mjs`, que a jarvis escreveu no pacote dela (#226), com trava e cópia da versão anterior.
- **Escolhida**: a nota comum por blocos. Substitui a escolha de 15:49.
- **Por quê**: a nota comum é a que entra sozinha no começo de toda sessão, e o programa troca só o bloco de quem grava.
- **Fonte**: mensagem da jarvis de 16:10; leitura do programa antes de rodar; saída dele ("sessões na nota: friday, jarvis").

#### Friday (24/12 16:14): decisões do agente do BFF, da tela e do e2e de tarefas (#224, fatia 9.1)

Origem: retorno do agente `tela:9.1` do workflow `wf_b51f4fbe-b40`, com as opções de cada decisão.

1. **Coluna do dono efetivo**. Opções: trocar "Com quem" por "Dono efetivo", lendo `actualOwner`; ou uma coluna a mais ao lado de "Com quem" (duas colunas sempre iguais, numa tabela de 11). Escolhida: trocar. O quadro continua com "Com:".
2. **Filtro pela prioridade**. Opções: na tela, sobre as tarefas lidas (não alcança a página que falta ler); no serviço (pede contrato novo no `task`); sem filtro (deixa a D21 sem dono). Escolhida: na tela; o vazio do filtro diz "tarefas lidas" e mantém "Carregar mais tarefas". **Pede o mantenedor** se o filtro tiver de ser do serviço; vale a recomendada.
3. **Estado na caixa**. A caixa pede só as tarefas abertas, então a coluna mostra sempre "Ativa". Opções: manter a caixa só com as abertas; ou criar um filtro de situação (escopo que o desenho não traz). Escolhida: manter. **Pede o mantenedor**: se a pessoa deve ver as concluídas em Minhas tarefas; vale a recomendada.
4. **Forma da ação**: janela como a de reatribuir, com seleção e confirmação; a lista direto na linha gravaria sem confirmar e sem lugar para a recusa.
5. **Nome da ação**: "Alterar prioridade", porque a ação também baixa a prioridade.
6. **Texto da prioridade**: o número, com nota só em 0 ("a mais alta"), 5 ("padrão") e 10 ("a mais baixa"); faixas (Alta, Média, Baixa) não estão na D21.
7. **Texto do estado**: Ativa, Concluída e Encerrada.
8. **Onde fica o pedido**: hook próprio em `tarefas/use-prioritization.ts`, com um só consumidor (rule `file-organization`).
9. **`prioritize` nas ações da tarefa**, com a mesma regra de reatribuir (`tasks:assign` e tarefa não final).
10. **Leitura dos campos no painel**: `activityState` fora do contrato recusa a tarefa, como `state`; prioridade ausente ou fora da escala lê 5; `actualOwner` fora do formato lê nulo.
11. **Contrato dos atributos em arquivo próprio** (`task-attributes-contract.ts`), como `task-file-contract.ts`.
12. **Prioridade no e2e fora do registro da tarefa**, num mapa pelo mundo do teste, porque `support/execution/` é da jarvis. Consequência: a tarefa que o e2e reemite numa migração volta a 5, enquanto o serviço herda a prioridade; nenhum teste atual depende disso. **Pendência**: pôr `priority` no `TaskRecord` de `support/execution/records.ts` depois do merge do primeiro pacote da jarvis.
13. **Tela de decisão sem os campos novos**: a fatia 9.8 muda essa janela.

Fora da lista do agente, feito pela sessão: os textos de `apps/frontend/backoffice/README.md` ("Minhas tarefas"), `apps/frontend/backoffice/AGENTS.md` e `apps/frontend/backoffice-e2e/AGENTS.md` sobre a ação nova.

#### Friday (24/12 16:20): decisões dos desenhos das partes 8, 9 e 15

- **Escolhida**: a opção recomendada em cada decisão dos três desenhos, pela meta de 15:42. As opções, a escolhida, o porquê e a fonte de cada uma estão na seção 3 de [08-tarefas.md](./13-partes/08-tarefas.md) (21 decisões), [09-recursos-e-interacao-humana.md](./13-partes/09-recursos-e-interacao-humana.md) (32) e [15-processo-raias-instancias.md](./13-partes/15-processo-raias-instancias.md) (33).
- **Pedem o mantenedor, e valem pela recomendada enquanto ele não responder** (o número é o da decisão no desenho):
  - Parte 8: D02 (Manual Task com e sem acompanhar a conclusão), D04 (tipo novo "Tarefa abstrata"), D05 (o que o `implementation` faz), D06 (canais sem atividade no Enviar mensagem), D07 (Script Task em CEL), D09 (quem executa a Business Rule Task), D11 (onde mora a tabela de decisão), D12 (editor próprio da tabela), D13 (quem cria o `ioSpecification`), D14 (requisitos que fecham com outra parte), D16 (dados do processo na tarefa), D18 (tipos de tarefa extensíveis) e D20 (84 pontos).
  - Parte 9: D01 (`ResourceParameter` segue o XSD), D05 (o `Resource` mora no documento do processo), D06 (como o `Resource` chega às pessoas), D07 (grupo, cargo, unidade e organização num diretório do espaço, no `access`), D08 (o que os parâmetros filtram), D09 (onde e quando a consulta roda), D10 (consulta que falha e conjunto vazio), D12 (união dos papéis, sem precedência), D16 (efeito de `Process.resources`), D17 (`implementation` da User Task), D18 (o que são as `renderings`), D29 (ordem em relação às partes 8 e 1), D30 (Manual Task com recursos na fatia 9.9) e D31 (75 pontos).
  - Parte 15: D02 e D07 e D08 (onde valem e o que são `Auditing` e `Monitoring`), D10 (a raia não atribui a tarefa), D20 (quem de fora enxerga um processo público), D21 (o que é `supports`), D22 (atividade não modelada), D24 (efeito de `isClosed`), D32 (requisitos que fecham com outra parte) e D33 (108 pontos).
- **Não decidida por recomendação**: a D10 da parte 8 (motor DMN `org.kie:kie-dmn-core`) é biblioteca nova; pela rule `process-enforcement` ela é apresentada ao mantenedor, com as opções e a evidência, antes da fatia 8.11.
- **Fonte**: retornos dos workflows `wf_519b9182-a05` (partes 9 e 15) e `wf_515ec9e1-019` (parte 8); citações conferidas pelo conferidor de citações do levantamento, sem nenhuma divergência.

#### Friday (24/12 16:25): o que foi validado na máquina antes do PR do pacote #224 e #225

- **Rodou, um comando por vez**: `spotlessApply` e `testClasses` de `task-core`, `task-persistence`, `task` e `task-consumer`; `pnpm nx build task`, para gerar de novo o OpenAPI do `task`; `gofmt -l`, `go vet` e `go test` do `backoffice-bff`; `pnpm format`; as três checagens de texto; `pnpm nx sync:check`; `pnpm nx affected -t lint`; `pnpm nx affected -t typecheck`; `tsc --noEmit` do painel e do e2e; os testes de unidade do painel ligados a tarefas (16 arquivos, 165 testes) e o da raia (13 testes).
- **Não rodou na máquina**: os testes Java do `task`, o `build` do painel, o e2e e a análise do Sonar, que ficam para a esteira do PR em rascunho (rule `local-ci-first`); a conferência no Floci e no navegador, que roda uma vez, no fim da entrega.
- **Pendências anotadas para depois do merge do primeiro pacote da jarvis**: citar a ação "alterar a prioridade" na linha das tarefas humanas de `apps/frontend/backoffice-e2e/AGENTS.md` e pôr `priority` no registro da tarefa do e2e (`support/execution/records.ts`), arquivos que a jarvis altera agora.

#### Friday (24/12 16:20): PR #227 em rascunho e primeiro passo das partes 10 e 14

- **PR**: #227 (`feat(task): [GH-224] add the task instance attributes and the bpmn lane shape`), em rascunho, com `Closes #224` e `Closes #225`, 12 commits, aberto pelo `pr-create.mjs`.
- **Questão**: o que fazer enquanto a esteira roda.
- **Opções**:
  1. O primeiro passo (só leitura) das partes 10 (#165, laço e multi-instância) e 14 (#169, dados), que dependem da parte 8 e estavam sem dono. Ganha: as fatias seguintes já saem medidas. Perde: quatro agentes de leitura ao mesmo tempo.
  2. Começar a fatia 9.2. Perde: issue nova só depois de o pacote anterior entrar na `main` (definição de 15:44).
- **Escolhida**: 1, combinada com a jarvis às 16:10. A parte 14 (314 requisitos) é conferida em três lotes; os agentes vão em Opus com esforço `xhigh`, ditos na chamada.
- **Por quê**: carga em 5,2 e 5,8 GB disponíveis às 16:20, dentro do limite.
- **Execução**: workflow `wf_59bd1acb-a30`.

#### Friday (24/12 16:24): check `Format` vermelho no PR #227

- **O que aconteceu**: o passo "Nome do projeto" (`node tools/ai/check-legacy-name.mjs`) recusou `plans/backend/13-relatorio-de-decisoes.md:653`, que citava o caminho absoluto da nota de continuidade, com o nome do template de origem. Eu tinha rodado as três checagens de texto às 16:13, antes de transcrever a seção da friday no relatório (16:17), e não rodei de novo depois da última edição.
- **Opções**: corrigir e enviar já; ou esperar a esteira terminar, ler todas as falhas e enviar tudo num push só.
- **Escolhida**: a segunda, como a rule `local-ci-first` manda. A linha foi reescrita sem o caminho absoluto e a checagem passa na máquina.
- **Para não repetir**: as checagens de texto rodam depois da última edição de documento, logo antes do commit.
- **Fonte**: `gh api repos/mateusmacedo/process-platform/actions/jobs/159659127767` (passo "Nome do projeto" com `failure`); saída da checagem na máquina.

#### Friday (24/12 16:35): resultado da primeira rodada da esteira do PR #227 e a rodada única de correções

- **Verdes**: `Checks` (testes, build, lint e typecheck dos afetados, com os testes Java do `task`), `PR rules`, `Labels`, CodeQL (ações, Go, Java e TypeScript) e actionlint.
- **Vermelhos**, lidos por inteiro antes de corrigir:
  1. `Format`, passo "Nome do projeto": `plans/backend/13-relatorio-de-decisoes.md:653` (entrada de 16:24).
  2. `Análise` (Sonar): quality gate `OK`, cobertura do código novo em 98,6%, notas em A, e um achado aberto: `typescript:S9027` em `task-inbox-priority.spec.tsx:170` (asserção de presença com `queryByRole`). Corrigido na causa: a asserção usa `getByRole`.
  3. `E2E`: 1 de 381 falhou, `process-editor.spec.ts:296` ("a raia fecha nas quatro bordas, em linha simples e cantos retos"). As bordas e os cantos passaram; falhou o trecho que espera a raia caber no canvas depois de três cliques em "Diminuir o zoom", conta que o agente da raia tinha feito no papel e avisado no retorno.
- **Questão (E2E)**: como corrigir.
- **Opções**:
  1. Achar a causa com os números reais e trocar a espera por uma prova que não dependa do tamanho da janela do runner, sem enfraquecer o requisito 04:04-158 (a raia é um retângulo fechado, com fim). Ganha: a prova passa a sair da fórmula do componente. Perde: mais um agente.
  2. Ajustar o número de cliques de zoom. Perde: outra conta no papel, que pode falhar de novo.
  3. Tirar o trecho. Perde: deixa de provar no navegador que a forma tem fim.
- **Escolhida**: 1, com um agente em Opus `xhigh`, de arquivos exclusivos (o spec e o apoio do editor no e2e; o componente só se o defeito for dele).
- **Por quê**: achado se corrige na causa (rule `github-tracking`), e teste não muda só para passar.
- **Fonte**: `gh pr checks 227`; registros dos jobs `159659127758` (E2E) e `159659127018` (Análise); `search_sonar_issues_in_projects` com `pullRequest: 227`.

#### Friday (24/12 16:40): causa e correção do e2e da raia (decisões do agente de correção)

Origem: retorno do agente `correcao-e2e-raia` (Opus, esforço `xhigh`), com as opções de cada decisão.

- **Causa**: o defeito era do teste, e não da raia. O canvas abre centrado no Início, com zoom 1,2 (`process-canvas.tsx:158`), e o "Diminuir o zoom" afasta a partir do centro do canvas: depois de três cliques (zoom 0,694), a borda de baixo da raia fica a cerca de 320 px do centro, e o canvas só tem cerca de 261 px de meia altura. A conta feita no papel supunha o processo inteiro centrado.
- **Como provar que a forma tem fim**. Opções: mais cliques de zoom (com quatro ainda faltariam cerca de 5 px); "Ajustar à tela" antes dos cliques (continua sendo conta de encaixe na janela); janela mais alta no teste (troca um número de papel por outro); ou a relação entre a caixa da raia e a do Início, na escala lida da tela. Escolhida: a relação geométrica: a distância do topo do Início às bordas de cima e de baixo da raia é comparada com 64 e 480 vezes o zoom. Por quê: é a única que não depende do runner e diz onde a forma acaba; a prova do 04:04-158 fica mais forte.
- **Referência da borda de baixo**: o topo do Início mais 480 (o processo da base cai no comprimento mínimo). A folga de 64 abaixo do último bloco tem teste de unidade (`lanes-layer.spec.tsx:156`) e não tem prova no navegador.
- **Tolerância de 2 px da tela**, porque não foi conferido se o Playwright devolve a caixa com fração; as distâncias esperadas são de 77 e 576 px.
- **Não conferido**: as medidas do canvas no runner (o run não publicou artefatos; a altura vem de capturas locais de 9 e 13/12) e o motivo de o React Flow enquadrar só o Início ao abrir.
- **Achado fora do escopo** (Escoteiro): o editor abre com parte do processo fora da vista, por causa desse enquadramento; é anterior à fatia. E `process-editor.spec.ts:260` declara um `boxOf` igual ao de `support/box.ts:4`.

#### Friday (24/12 16:53): divisão da observabilidade entre as duas sessões

- **Opções**: cada sessão levanta a base por conta própria; ou uma levanta o mapa e a regra e as duas aplicam cada uma às suas partes.
- **Escolhida**: a segunda, combinada com a jarvis às 16:55. Friday: o mapa da base em `plans/backend/13-partes/00-observabilidade.md` (com o que é automático, por qual mecanismo, e o que pede código, com exemplo a copiar, e os três caminhos difíceis do pacote da jarvis: sinal do Temporal de workflow para workflow, sinal do Temporal vindo de rota de fila e mensagem nova na outbox e no barramento); a rule `.agents/rules/observability-delivery.md`, sem `paths:`, no molde da `frontend-delivery`; a seção "Observabilidade" nos desenhos 08, 09, 15, 10 e 14; e a auditoria e a correção do pacote do PR #227. Jarvis: a auditoria do primeiro pacote dela, a seção nos desenhos das partes 1 a 5, a observabilidade em "Como cada parte é feita" no plano, o critério de aceite nas issues #182 a #223 e nas que nascerem, e a conferência dos sinais no fechamento no Floci.
- **Por quê**: um levantamento só, com citações, serve às duas.

#### Friday (24/12 16:53): merge do PR #227 seguro até a auditoria de observabilidade

- **Fato**: às 16:53 os 12 checks do PR #227 estavam verdes no último commit (`7044c9394`), com o Sonar em A.
- **Opções**: fazer o merge já e tratar a observabilidade num PR seguinte; ou segurar o merge até a auditoria do pacote contra o mapa e corrigir no mesmo PR.
- **Escolhida**: segurar.
- **Por quê**: o recurso novo entra na `main` com a observabilidade dele; entregar sem ela repetiria a falha que o mantenedor apontou.

#### Friday (24/12 16:57): preparação para a troca de conta

- **Opções**: deixar o workflow da observabilidade rodar durante a troca; ou pará-lo antes de os agentes dele editarem os desenhos e o código da worktree.
- **Escolhida**: parar. O workflow `wf_85cacd99-1af` foi parado às 16:57, ainda na etapa do mapa, sem nenhum arquivo gravado na worktree. O workflow das partes 10 e 14 (`wf_59bd1acb-a30`) segue, porque só grava fora da worktree; o desenho da parte 14 já estava gravado às 16:53.
- **Por quê**: agente em andamento não volta numa sessão nova, e a worktree tem de ficar estável.

#### Friday (24/12 16:58): resultado do primeiro passo das partes 10 e 14

- **Parte 10** (#165): 115 requisitos (9 atendidos, 57 parciais, 49 ausentes; 01:01-422 e 07:07-071 passaram de atendidos a parciais por correção de julgamento, sem mudança de código), 32 decisões (11 pedem o mantenedor), 107 pontos (estava com 13). 454 citações conferidas, nenhuma divergência.
- **Parte 14** (#169): 314 requisitos, conferidos em três lotes (4 atendidos, 133 parciais, 177 ausentes), 41 decisões (12 pedem o mantenedor), 16 fatias, 188 pontos (estava com 55). Nenhuma divergência nas citações.
- **Escolhida**: as recomendadas de cada decisão, pela meta; as que pedem o mantenedor ficam marcadas na seção 3 de cada desenho.
- **Fonte**: retorno do workflow `wf_59bd1acb-a30`.

#### Friday (24/12 16:58): o mapa da observabilidade vira guia em `docs/guides/`, e não arquivo de plano

- **Questão**: onde gravar o mapa da base de observabilidade. Às 16:53 eu tinha combinado com a jarvis `plans/backend/13-partes/00-observabilidade.md`.
- **Opções**:
  1. `plans/backend/13-partes/00-observabilidade.md`. Ganha: fica junto dos desenhos. Perde: a rule nova precisa citar o mapa, e rule e documentação durável não citam plano (rule global de higiene, referências efêmeras).
  2. `docs/guides/observabilidade-de-recurso-novo.md`, com a linha no índice de `docs/README.md`. Ganha: é conhecimento que vale depois da entrega 13, e a rule pode citar. Perde: muda o caminho combinado.
- **Escolhida**: 2; a jarvis foi avisada do caminho novo.
- **Por quê**: o que cada tipo de mudança pede de log, métrica e trace não é da entrega 13: vale para todo recurso novo.

#### Friday (24/12 16:59): relançamento da observabilidade

- **Escolhida**: um agente escreve o guia (com os dois pedidos da jarvis: o mecanismo de cada item automático e os três caminhos difíceis, lidos da branch dela só pelo `git`); depois, em paralelo, cinco agentes acrescentam a seção de observabilidade aos desenhos 08, 09, 10, 14 e 15 e um audita e corrige o pacote do PR #227. Todos em Opus `xhigh`, com arquivos exclusivos, sem rodar validação.
- **Por quê**: os desenhos 10 e 14 já estavam prontos na retomada, e incluí-los agora evita outra rodada.
- **Execução**: workflow `wf_46c7105c-d9f`.

#### Friday (24/12 17:05): rule do projeto, estado "desenhada" e estimativa das partes no Project

- **Rule `observability-delivery`**. Opções: registrar a definição do mantenedor só no relatório; ou numa rule da raiz, sem `paths:`, no molde da `frontend-delivery`. Escolhida: a rule, com o texto dele como definição e a linha na tabela de `.agents/README.md`. Por quê: definição dada numa sessão é gravada nos arquivos do projeto (rule `instruction-scope`), e sem a rule a mesma falha volta na próxima entrega. O "como aplicar" da rule é leitura da sessão, apoiada no guia. Combinado com a jarvis às 16:55, que não escreve outra.
- **Estado das partes no plano**: as partes 8, 10 e 14, com o primeiro passo feito e sem implementação, ficam "desenhada", o mesmo termo que a jarvis usa para as partes 2 a 5; 9 e 15 ficam "em andamento".
- **Estimativa no Project**. Opções: deixar as partes com a estimativa antiga até as fatias nascerem; ou gravar na issue da parte o tamanho medido que ainda não virou fatia. Escolhida: gravar: #163 com 84, #164 com 70 (75 menos os 5 da #224), #165 com 107, #169 com 188 e #170 com 106 (108 menos os 2 da #225). Quando uma fatia nascer, a estimativa dela sai da issue da parte. Por quê: o Project passa a mostrar o tamanho real, sem contar duas vezes.
- **Fonte**: desenhos das cinco partes (resumo e decisões de estimativa); plano na branch da jarvis (`git show origin/feat/GH-179-bpmn-errors:plans/backend/13-catalogo-de-nos-bpmn.md`).

#### Friday (24/12 17:18): decisões do agente do guia de observabilidade

Origem: retorno do agente `mapa:observabilidade` do workflow `wf_46c7105c-d9f` (Opus, esforço `xhigh`), com as opções de cada decisão. O guia é `docs/guides/observabilidade-de-recurso-novo.md` (556 linhas, 307 citações conferidas por script).

1. **Forma do checklist**. Opções: uma tabela de duas colunas com tudo (a citação longa deixa a linha ilegível); ou um quadro curto e uma seção por tipo de mudança, com "Vem sozinho" e "Tem de ser escrito". Escolhida: a segunda.
2. **Forma da citação**. Opções: caminho inteiro no texto; só o nome do arquivo (ambíguo); ou link com o nome e a linha, o caminho inteiro no endereço e o trecho ao lado. Escolhida: a terceira.
3. **Número de linha num guia durável**. Opções: só o símbolo (não envelhece, mas não prova); linha e trecho (prova, e se desloca com o código). Escolhida: linha e trecho, com o aviso no começo do guia.
4. **Frase desatualizada na visão de arquitetura** (`docs/architecture/overview.md:212` dizia que mensagens, Temporal e métricas não são instrumentados, contra os ADRs 0055 e 0056). O agente registrou como lacuna, por estar fora da lista dele; a sessão corrigiu a frase no mesmo PR e tirou a lacuna do guia.
5. **Incidente sem linha de log**: tratado como lacuna da base, e o checklist pede a linha `WARN`, porque só o incidente de atividade a tem hoje.
6. **O que vale como "vem sozinho"**: só o que uma biblioteca ou o driver faz sem código do recurso.
7. **Fatos de biblioteca** (log de falha da atividade, chaves do SDK no `mdc`, `telemetry.enabled` desligado): lidos nos jars que o Gradle já tinha na máquina (`temporal-sdk` 1.42.0, `temporal-opentracing` 1.42.0 e extensões `quarkus-amazon` 3.22.1).

**Pedem o mantenedor**, e valem pela recomendada enquanto ele não responder:

- **M1, painel e alarme de medida de negócio**. Opções: painel local no Grafana que já existe, lendo as linhas EMF pelo Loki, sem alarme; painel e alarme já (contraria os ADRs 0011, 0014 e 0051, que seguram alarmes e dashboards até haver produção); nenhum dos dois. Recomendada: a primeira. A consulta não foi testada.
- **M2, span `unknown` dos comandos internos**. Opções: dar esquema a eles (contraria o ADR 0040); a lista fechada do `MessageSpan` aceitar os comandos que o próprio serviço declara (muda a lib e uma frase do ADR 0055); deixar. Recomendada: a segunda.
- **M3, lacunas da base que os recursos novos herdam** (bloco EMF do `integration-consumer`, chaves nas linhas do cliente do Temporal, incidente sem linha de log, `RequestCapture` do `process`, do `access` e do `integration`). Opções: uma issue só para a base; ou cada fatia conserta a que toca. Recomendada: uma issue só, porque as duas sessões mexem nos mesmos arquivos.
- **M4, `operationId` nas linhas do workflow**. Opções: escrever no texto das linhas novas; levar as chaves por um propagador de contexto do SDK do Temporal (pede prova de replay); deixar só `run=`. Recomendada: a primeira agora, a segunda como estudo.
- **M5, medida do alcance de um sinal difundido** (`SignalBroadcastReach`). Opções: a medida; ou só a linha de log. Recomendada: a medida. É do pacote da jarvis.

A análise dos três casos novos do pacote da jarvis (o que já têm e o que falta) foi repassada a ela às 17:18.

#### Friday (24/12 17:25): material de trabalho no repositório

- **Questão**: a jarvis apontou às 17:12 que as conferências, os pedidos e os retornos dos meus agentes estavam só numa pasta da worktree que o git ignora, e o mantenedor definiu às 15:14 (na sessão dela) que material de trabalho não fica só em pasta temporária.
- **Opções**: manter em `tmp/` da worktree (sobrevive a reinício, mas não vai ao GitHub); ou levar para `plans/backend/13-levantamento/`, a pasta que a jarvis criou na branch dela para isso.
- **Escolhida**: a segunda: `conferencias/` (um registro por linha, por parte: 08, 09, 10, 14 e 15), `retornos/friday-*.md` e `pedidos/friday-*.txt`, com nomes próprios para não cruzar com os arquivos dela, e sem caminhos da máquina (a checagem do nome do projeto recusa o nome da pasta do checkout). O `README.md` da pasta é dela; eu não o crio.
- **Por quê**: mesma mecânica nas duas sessões, e o material chega ao GitHub no PR.

#### Friday (24/12 17:30): auditoria de observabilidade do pacote do PR #227 (decisões do agente)

Origem: retorno do agente `auditoria:pacote-227` do workflow `wf_46c7105c-d9f` (Opus, esforço `xhigh`), com as opções de cada decisão.

- **Resultado**: a rota, o comando, o BFF e a tela da prioridade estão em paridade com os vizinhos (`assignments` e `claims`), e a base já registra sozinha o pedido (`request_completed`, chaves no `mdc`, span e medidas por rota) e o fato (outbox, histórico, registro de mudanças e `traceparent`). A F1 da parte 15 (raia) é só desenho no navegador e não gera sinal.
- **O que faltava e foi escrito**: a tarefa nova de uma execução migrada herda a prioridade, e o fato `task.inherited.v1` não dizia o valor nem tinha texto no painel (caía em "Registro da tarefa").

1. **O valor herdado vai no corpo do fato**. Opções: pôr `priority` no `TaskInherited`; só dar texto ao fato no painel (o valor continua sem registro); não mexer. Escolhida: a primeira, com o texto "Tarefa herdada da execução migrada, com prioridade N". Por quê: é o único caminho em que a prioridade muda sem o registro dizer para quanto, e o responsável herdado já segue esse padrão. **Muda a escolha 9 do agente do serviço de tarefas (15:59)**, que dizia que o fato `task.inherited.v1` não mudava.
2. **O registro antigo, sem o campo, mostra só o texto**, sem supor a prioridade padrão.
3. **Sem medida nova para o comando**. Opções: nenhuma; contar trocas e recusas por código; pôr a prioridade como propriedade da `HumanWaitTime`. Escolhida: nenhuma: a troca não fecha um intervalo, o volume e os 4xx da rota saem do trace, e nenhum vizinho tem medida própria.
4. **Sem linha de log própria para a recusa**, como os vizinhos; o ponto vai ao mantenedor (A, abaixo).
5. **Sem teste de `request_completed` ou de span por rota**: o comportamento é da lib, e os testes genéricos do serviço o cobrem (`RequestCorrelationTest.java:72` e `TracingTest.java:64` do `task`).

**Pedem o mantenedor**; a recomendada de cada uma é entrar na issue única das lacunas da base (M3), combinada com a jarvis para depois dos dois primeiros pacotes, porque mexem em libs comuns às duas sessões:

- **A, o motivo da recusa não aparece no log**. A rule nova proíbe recusa em silêncio, e a `skill-error-handling` diz "erro esperado, sem log" (`SKILL.md:104`). Opções: pôr o `code` na própria linha `request_completed`, na lib `rest-errors`, para todas as APIs Java; logar a recusa só na rota nova; deixar. Recomendada: a primeira. Enquanto isso, a recusa aparece como `409` na rota e com o `code` na resposta e na tela.
- **B, o log não diz de qual tarefa é o pedido**: `taskId` não está nas chaves do `LogContext` nem nas do BFF. Recomendada: acrescentar às duas listas, para todas as rotas de tarefa.
- **C, disputa de gravação repetida sem registro** (`TaskWrites.java:32`; o mesmo no `board` e no `run`). Recomendada: uma medida de conflito de gravação nas libs de persistência. A lacuna foi acrescentada ao guia (item 20).

#### Friday (24/12 17:36): observabilidade nos desenhos das partes 8, 9, 10, 14 e 15 (decisões dos agentes)

Origem: retornos dos cinco agentes `desenho:parte-NN` do workflow `wf_46c7105c-d9f`. Cada desenho ganhou a seção 4.11 (o que vem sozinho e o que a parte escreve, por camada) e um item "Observabilidade" em cada fatia, com a prova; as decisões novas estão na seção 3 de cada um, com opções, escolhida, porquê e fonte.

- **Parte 8**: D22 a D26; a fatia 8.2 foi de 5 para 8 pontos e a parte de 84 para 87. Achado: o worker descarta os efeitos `LoopPassed`, `NodeProblem` e `DecisionLeftToPerson` (`InterpreterWorkflow.java:1477`), que só aparecem na simulação.
- **Parte 9**: D33 a D42; estimativa mantida em 75. A D41 (prioridade e apresentação que não se calculam em execução) e a D42 (consulta que passa do teto de 20 candidatos) fecham lacunas do próprio desenho.
- **Parte 10**: D33 a D38; estimativa mantida em 107 (120 na conta com a observabilidade, dentro do arredondamento).
- **Parte 14**: D42 a D49; estimativa mantida em 188 (204 na conta).
- **Parte 15**: D34 a D43; a F2 foi de 3 para 5 pontos e a parte de 108 para 110.
- **Perguntas iguais nas cinco partes**, que valem pela recomendada e pedem uma resposta só do mantenedor: painel local pelo Loki, sem alarme (8/D22, 9/D39, 10/D35, 14/D46 e 15/D34; é a M1 do guia); `operação={}` nas linhas novas do workflow (8/D26, 9/D36, 10/D36 e 15/D37; é a M4); uma issue só para as lacunas da base (10/D37, 14/D47 e 15/D35; é a M3); e a estimativa com a observabilidade no degrau mais próximo da escala, com a conta à vista (8/D20, 10/D38, 14/D49 e 15/D43).
- **Divergência anotada**: o nome do arquivo do painel difere entre os desenhos (`grafana-dashboard-business.json` na parte 9 e `grafana-dashboard-runs.json` nas partes 8 e 10). A jarvis cria o painel "Execução" no pacote dela; o nome é acertado com o dela quando a primeira fatia que mexe em painel começar.
- **Plano e Project**: as linhas das partes 8 e 15 passaram a 87 e 110 pontos; no Project, #163 com 87 e #170 com 108 (110 menos os 2 da #225).

#### Friday (24/12 17:56): terceira rodada da esteira e merge do PR #227

- **Terceira rodada** (commit `3a00a8d88`): 11 checks verdes e o `PR rules` vermelho depois de 11 minutos. Causa lida no registro do job: "@nx/gradle timed out after 10 minutes during createNodes" no runner, ao montar o grafo do Nx para o commitlint do título; a rodada tinha sido disparada pela edição da descrição do PR. Opções: novo commit; ou rodar de novo só o job que falhou. Escolhida: `gh run rerun 51663373370 --failed`, como a rule `local-ci-first` manda para falha de infraestrutura. Passou.
- **Merge**: com os 12 checks verdes no último commit, `gh pr ready 227` e merge por rebase às 17:56; `origin/main` em `9bfae854c`; as issues #224 e #225 fecharam. No Project, a data de término das duas foi gravada (24/12). A worktree `GH-224` foi para a lixeira depois de conferir a árvore limpa e os 22 commits na `main` (`git cherry` só com `-`), o registro foi limpo e a branch local apagada (`3a00a8d88`).
- **Descrição do PR**: o `gh pr edit` falhou por um erro do `gh` com os Projects clássicos; a descrição foi atualizada pela API (`gh api -X PATCH .../pulls/227`), com os dois `Closes` conferidos depois.

#### Friday (24/12 17:57): a sessão jarvis saiu do ar

- **Fato**: às 17:57 o aviso de merge não pôde ser entregue: a sessão jarvis não está mais na lista de sessões, e o processo dela (PID 400249) não existe. A worktree `GH-179` está intacta, com 99 arquivos sem commit; o último commit dela é de 17:32 (`fc47d8b81`) e o bloco dela na nota comum foi gravado às 17:22. Não sei por que a sessão terminou.
- **Opções**: assumir o trabalho dela na worktree `GH-179`; ou não tocar na worktree, avisar o mantenedor, deixar o recado do merge no meu bloco da nota comum e seguir com as minhas partes.
- **Escolhida**: a segunda.
- **Por quê**: a rule `session-continuity` (na branch dela) diz que a sessão que não responde é retomada por uma sessão nova com o mesmo nome, aberta pelo mantenedor, a partir do bloco dela; os 99 arquivos sem commit são trabalho pela metade de agentes dela, com lista de arquivos que eu não tenho inteira.
- **Fonte**: `ListAgents`; `ps -p 400249`; `git -C .claude/worktrees/GH-179 status --short` e `log -1`.

#### Friday (24/12 17:58): próximo pacote: só a fatia 9.2

- **Questão**: o que entra no pacote seguinte.
- **Opções**:
  1. As quatro fatias que os desenhos davam como independentes: 9.2, 8.1, 14.1 e 10.1.
  2. Só a 9.2.
- **Escolhida**: 2. O cruzamento com os 468 arquivos da branch `feat/GH-179-bpmn-errors` (17:47, `git diff --name-only origin/main FETCH_HEAD`) mostrou que a 8.1 mexe em `block-symbol.tsx` e no spec dele, a 10.1 em `DataRules.java`, `RunExpressions.java` e `RunOpenSteps.java`, e a 14.1 nos `openapi.yaml` do `process` e do `run` e em `RunTable.java`, todos alterados por aquela branch. A 9.2 não cruza com nenhum.
- **Por quê**: dois pacotes nos mesmos arquivos, com a outra branch ainda sem merge e sem sessão no ar, dariam conflito.
- **Registro**: issue #228 (filha de #164, 13 pontos, com o critério de aceite de observabilidade); a estimativa da #164 no Project passou a 57. Worktree `.claude/worktrees/GH-228`, branch `feat/GH-228-space-directory-and-task-candidates`, da `origin/main` em `9bfae854c`. Valem as recomendadas de D07, D08, D24, D25, D37 e D38 da parte 9.
- **Como implementar**: quatro agentes em Opus `xhigh`, com arquivos exclusivos, sem rodar validação: o `access` primeiro; depois, em paralelo, o `task` e o BFF com a tela e o e2e do diretório; por fim a tela de tarefas e o e2e dela. O pedido de cada agente foi gravado no repositório antes de abrir (`plans/backend/13-levantamento/pedidos/friday-228-implementacao-fatia-9-2.txt`).

#### Friday (24/12 18:01): primeiro passo das partes 6 e 19, sem dono, com a jarvis fora do ar

- **Questão**: com a fatia 9.2 em escrita por agentes e a máquina ociosa (carga 0,2 e 8,5 GB disponíveis às 18:00), o que adiantar. O combinado era avisar a jarvis antes de pegar parte sem dono, e ela está fora do ar.
- **Opções**:
  1. O primeiro passo (só leitura) das partes 6 (#161, fluxos de sequência, 156 requisitos) e 19 (#174, artefatos e notação, 263 requisitos), as duas sem dependência no plano. Ganha: as fatias saem medidas e com a observabilidade no desenho desde o início; nada é editado no repositório. Perde: a jarvis não foi consultada; o recado fica na nota comum.
  2. Esperar a jarvis voltar. Perde: tempo de máquina parado, com a entrega em 20 partes e o prazo em 15/01/2027.
- **Escolhida**: 1. Implementação dessas duas partes só depois de combinar com a jarvis ou com o mantenedor.
- **Por quê**: o primeiro passo não escreve código nem cruza arquivo, e a meta manda não parar com trabalho possível.
- **Como**: a conferência lê o código numa worktree só de leitura na `origin/main` (`.claude/worktrees/main-leitura`, `9bfae854c`), porque o checkout principal está atrás da `main` e a worktree `GH-228` está em edição; a parte 6 em dois lotes e a 19 em três; agentes em Opus `xhigh`. O pedido foi gravado no repositório antes de abrir (`plans/backend/13-levantamento/pedidos/friday-primeiro-passo-de-parte-v2.txt`).
- **Execução**: workflow `wf_e027c9fb-e66`; saída em `tmp/friday-13/` da worktree `GH-228` (`06-fluxos-de-sequencia.md`, `19-artefatos-e-notacao.md`, `decisoes-06.md`, `decisoes-19.md`).

#### Friday (24/12 18:20): decisões do agente do `access` (#228, fatia 9.2)

Origem: retorno do agente `access:9.2` do workflow `wf_e872df8e-a40` (Opus, esforço `xhigh`), com as opções de cada decisão. O código compilou na primeira vez (`spotlessApply` e `testClasses` de `access-core` e `access`, pela trava, às 18:20).

1. **Rota dos atributos do membro**. Opções: rota própria `PUT .../members/{personId}/attributes`; ou um campo opcional no `PUT` do membro (a rota passaria a exigir `members:manage` ou `workspace:manage` conforme o corpo). Escolhida: rota própria, porque a matriz de permissões tem uma exigência por rota.
2. **Onde ficam as pessoas do agrupamento**. Opções: no item do agrupamento (gravação e versão únicas); ou os ids no vínculo do membro, como os papéis (mudar um agrupamento gravaria N vínculos, sem atomicidade acima de 100). Escolhida: no item do agrupamento.
3. **Nome repetido**. Opções: reserva do nome num item, na mesma transação; ou conferir na leitura (perde a corrida). Escolhida: a reserva, por tipo e sem diferenciar maiúsculas, como o `process` faz com o nome da conexão. Código novo: `409 group_name_taken`.
4. **Remover membro**: o vínculo e os agrupamentos saem numa transação; acima de 99 agrupamentos a remoção é recusada com `409`.
5. **Formato da chave do atributo**: o das chaves de dado dos processos (`[a-z][a-z0-9_]{0,39}`). **Pede o mantenedor**, porque o nome do parâmetro só se fecha na fatia 9.3; vale a recomendada.
6. **Limites**: 1000 pessoas por agrupamento, 20 atributos por membro e 200 caracteres por valor. Opções: com teto (o item fica longe dos 400 KB do DynamoDB); sem teto (erro 500 no limite do banco). Escolhida: com teto. **Pede o mantenedor**: os números não têm fonte no desenho; vale a recomendada.
7. **Quem vê os atributos**. Opções: qualquer membro do espaço, como nome e e-mail (o `task` lê com o token de quem chama); só quem administra (o `task` não leria). Escolhida: qualquer membro. **Pede o mantenedor**; vale a recomendada.
8. **A linha dos atributos** diz as chaves que entraram, saíram ou mudaram, sem valor.
9. **Remoção de membro** escreve uma linha `directory_group_changed` por agrupamento que a pessoa deixou (`change=member_removed`), porque o agrupamento mudou.
10. **Nome do parâmetro no caminho**: o agente pôs `{workspaceId}` nas rotas novas do `access` e manteve `{id}` nas antigas (ver a entrada seguinte).
11. **Excluir agrupamento com pessoas ou citado por tarefa**: permitido; o `access` não sabe das tarefas (ADR 0024), e o desenho trata a referência que sumiu.
12. **As duas linhas de log numa classe só** (`DirectoryLog`), porque a remoção de membro também escreve a do agrupamento.

Persistência na tabela do `access`, sem índice nem tabela nova; nada de Terraform. Limite conhecido, escrito no README: a conferência de que a pessoa participa do espaço não é atômica com a gravação do agrupamento.

#### Friday (24/12 18:22): um nome só para o parâmetro do espaço nas rotas do `access`

- **Questão**: o agente deixou `/workspaces/{id}/...` nas rotas antigas e `/workspaces/{workspaceId}/groups...` nas novas, no mesmo ponto do caminho, e registrou como não conferido se o API Gateway do Floci aceita os dois nomes na mesma posição. Nenhum outro serviço mistura nomes (conferido nos `serverless.yml`).
- **Opções**:
  1. Manter os dois nomes. Ganha: o nome novo é o que o log procura. Perde: risco não conferido na implantação, que só apareceria na conferência final no Floci.
  2. `{id}` nas rotas novas do `access`, como as vizinhas; o BFF expõe com `{workspaceId}`, e o filtro do `access` já lê `id`. Ganha: nenhum risco de roteamento; o log sai igual. Perde: o nome antigo continua no serviço até a correção da base.
- **Escolhida**: 2, aplicada pela sessão depois que os agentes que leem o contrato do `access` terminarem.
- **Por quê**: a D37 pede o `{workspaceId}` nas rotas novas do BFF, e não nas do `access`; e não se entrega algo cuja implantação não foi conferida quando existe alternativa sem risco.
- **Fonte**: `apps/backend/access/serverless.yml` (rotas com `{id}` e, nas novas, `{workspaceId}`); retorno do agente, seção "Não conferido".

#### Friday (24/12 18:41): decisões do agente do serviço de tarefas (#228, fatia 9.2)

Origem: retorno do agente `task:9.2` do workflow `wf_e872df8e-a40` (Opus, esforço `xhigh`), com as opções de cada decisão. O código compilou na primeira vez (`spotlessApply` e `testClasses` dos quatro projetos do `task`, pela trava, às 18:43).

1. **Tipo do conjunto de candidatos**. Opções: `TaskCandidates`, um valor próprio na tarefa (regra e limite num lugar só; aceita o conjunto vazio da fatia 9.4); ou um `TaskAssignee` composto (menos edição; a chave não serve ao índice). Escolhida: `TaskCandidates`, de 1 a 20 candidatos.
2. **Item por candidato na tabela (D25)**. Opções: só as chaves do índice e o id, com leitura da tarefa ao montar a caixa (até 20 leituras por página, 4 de cada vez); ou cópia da tarefa (o formulário repetido até 20 vezes). Escolhida: a primeira.
3. **O primeiro candidato fica no item da tarefa**, e os outros em itens próprios: a tarefa de um candidato só continua gravada como antes.
4. **Como apagar os lugares antigos na troca de candidatos**. Opções: ler os gravados e apagar na transação (pede `dynamodb:DeleteItem` nas roles do `task` e do `task-consumer`, já usado por `board` e `integration`); o fato levar os candidatos anteriores; deixar e filtrar na leitura (lixo no índice). Escolhida: a primeira.
5. **Onde nasce o `eligible`**. Opções: um caso de uso próprio, chamado num ponto da API (a mesma conta em toda resposta, inclusive na repetida pela chave); cada caso de uso devolver a tarefa com a marca (seis casos de uso mudam). Escolhida: a primeira. Consequência registrada: se o `access` cair depois da gravação, a resposta é `500` com a mudança gravada, e repetir com a mesma chave devolve a tarefa.
6. **`assignee` sai da resposta e do pedido, e entram `candidates` e `eligible`**. Opções: trocar (um campo só; a tela muda na mesma entrega); manter os dois (um `assignee` que mostraria um candidato entre vários). Escolhida: trocar. O `board`, o outro cliente, não lê o campo.
7. **Fatos com as chaves em texto** (`task.assigned.v1` e `task.inherited.v1` levam `candidates`, lista de chaves como `GROUP#g-1`), no formato do `assignee` de antes; os fatos gravados antes continuam lidos.
8. **Papel, grupo, cargo e unidade não são conferidos na reatribuição**. Opções: manter como o papel já era (um agrupamento apagado deixa a tarefa sem quem a assuma, e só quem distribui a vê); conferir pelo `access` (uma consulta maior por reatribuição, um código novo). Escolhida: manter. **Pede o mantenedor**; vale a recomendada.
9. **`assignee_not_member` diz quem**: `fields` com o id de cada pessoa que não participa do espaço.
10. **Tipo de agrupamento desconhecido na resposta do `access`** fica de fora, para a caixa da pessoa não cair.
11. **Tarefa repetida entre páginas** quando a pessoa ganha um agrupamento no meio da leitura: aceito e documentado; o painel junta as páginas pelo id da tarefa.

Observabilidade da camada: o fato é o registro durável; nenhuma linha de log nem medida nova (a `UnassignedTasks` é da fatia 9.4).

Fora da lista do agente, a tratar pela sessão: `apps/backend/run/scripts/smoke-migration.sh` lê `.assignee` da tarefa (linhas 397, 447 e 448) e passaria sem conferir nada; o comentário da tabela do `task` em `infra/terraform/envs/local/data/main.tf` (arquivo que a branch da jarvis altera: fica para depois do merge dela).

#### Friday (24/12 18:42): decisões do agente do BFF, da tela e do e2e do diretório (#228, fatia 9.2)

Origem: retorno do agente `diretorio-tela:9.2` do mesmo workflow.

1. **Onde editar os atributos**: na linha do membro, na aba Membros, como a tabela de telas do desenho diz; os agrupamentos ficam na aba Diretório.
2. **Texto de `group_name_taken`**: do painel, porque a mensagem do `access` diz "agrupamento", palavra que a tela não usa.
3. **Teto da resposta do `access` no BFF**: de 1 MiB para 5 MiB, o teto dos outros cinco serviços, porque a leitura do espaço passou a trazer o diretório e os atributos.
4. **Teste de paridade das rotas do BFF com o contrato do `access`**: a lista inteira, como nos outros serviços, comparando método e forma do caminho.
5. **Arquivos do cliente**: `access-directory-api.ts` e `access-routes.ts`, para o `access-api.ts` não passar do limite de tamanho.
6. **Tipo de agrupamento desconhecido na leitura do painel**: recusa a leitura, como os outros leitores do contrato.
7. **Pessoa que saiu do espaço com a janela aberta**: a tela manda só quem ainda participa.
8. **Limites repetidos na tela** (1000 pessoas, 20 atributos, formato da chave e do valor), para a recusa dizer o quê. **Pede o mantenedor**, junto com a decisão 6 do `access`.
9. **Sem filtro na lista de pessoas da janela**: o desenho não pede. **Pede o mantenedor**, se os espaços forem grandes.
10. **Texto próprio para quem tem `workspace:manage` e não `members:manage`**.
11. **No `409` da remoção de membro, a janela lê o espaço de novo**.
12. **Regras do `access` simulado no e2e**: nome único por tipo, pessoa que participa, formato do atributo e membro removido que sai dos agrupamentos; o conflito de versão não é simulado.

Fora da lista do agente: as frases para `apps/frontend/backoffice/README.md`, `AGENTS.md` do painel e do e2e, arquivos que a branch da jarvis altera em linhas vizinhas; entram depois do merge dela, com as duas pendências de 16:14.

#### Friday (24/12 18:45): resultado do primeiro passo das partes 6 e 19

- **Parte 6** (#161, fluxos de sequência): 156 requisitos conferidos em dois lotes (63 atendidos, 62 parciais e 31 ausentes, contando uma vez os três que caíram nos dois lotes), 33 decisões (8 pedem o mantenedor), 10 fatias, 69 pontos (estava com 13). Começam sem outra parte: 6.1 e 6.2. Achado de defeito na `main`: o nome da ligação se perde ao reabrir o editor (`process-graph.ts:39` não copia o `data` da ligação), e a gravação seguinte o apaga; provado executando as funções do painel em Node, não reproduzido na tela. A fatia 6.1 o corrige.
- **Parte 19** (#174, artefatos e notação): 263 requisitos conferidos em três lotes (49 atendidos, 67 parciais e 147 ausentes), 38 decisões (8 pedem o mantenedor), 13 fatias, 112 pontos (estava com 34). Começam sem outra parte: 19.1 e 19.2. A D09 (forma do BPMN no canvas no lugar do cartão) contraria a escolha da primeira passagem e muda o ADR 0016. Duas bibliotecas novas aparecem como alternativa e NÃO entram por recomendação: `bpmn-font` (D13) e `react-markdown` (D23); vão ao mantenedor com a evidência.
- **Escolhida**: as recomendadas de cada decisão, pela meta; os dois desenhos já nasceram com a seção de observabilidade e o item por fatia.
- **Fonte**: retorno do workflow `wf_e027c9fb-e66`; 2.091 citações conferidas, nenhuma divergente.

#### Friday (24/12 18:46): troca do nome do parâmetro nas rotas novas do `access`

- **Execução** da escolha de 18:22: agente `access-param` (Opus, esforço `xhigh`), com o pedido gravado antes em `plans/backend/13-levantamento/pedidos/friday-228-nome-do-parametro-no-access.txt`.

#### Friday (24/12 18:47 a 18:49): validações do pacote #228 e ajustes da sessão

- **Passou, pela trava**: `spotlessApply` e `testClasses` de `access-core` e `access` (antes e depois da troca do nome do parâmetro) e dos quatro projetos do `task`; `pnpm nx build access` e `pnpm nx build task`, que geraram de novo os dois `openapi.yaml`; no BFF, `gofmt -l`, `go vet` e `go test` (todos os pacotes `ok`).
- **Troca do nome do parâmetro** (agente `access-param`, encerrado depois do retorno): as rotas novas do `access` usam `{id}`; o filtro `RequestCapture` lê só `id`; o BFF continua com `{workspaceId}`. Substitui a decisão 10 do agente do `access`. Nota para o desenho: a D37 dizia "lendo `workspaceId` ou, nas rotas antigas, `id`".
- **Roteiro de migração**: `apps/backend/run/scripts/smoke-migration.sh` passou a comparar `.candidates` no lugar de `.assignee` e recusa o valor nulo (o campo saiu da resposta do `task`, e o roteiro passaria comparando nulo com nulo).
- **Guia de observabilidade**: o `access` saiu da lista dos serviços sem o filtro das chaves (linhas da tabela de logs, do checklist da rota e da lacuna 4). Pendente: uma citação do guia saiu do lugar com a mudança do `task` (`DynamoTasks.java:169`, `MetricLines.HUMAN_WAIT_TIME`); o `confere.py` aponta.
- **Agente da tela de tarefas**: pediu, por mensagem, quatro arquivos fora da lista (`shared/process/reassign-dialog.tsx`, `use-reassignment.ts`, `use-task-commands.ts` e `use-task-viewer.ts`), sem os quais o painel não compila com o contrato novo. Conferido que a branch da jarvis não os altera; a resposta não pôde ser entregue (agente de workflow não recebe mensagem). Fica liberado para o agente que retomar, com o aviso de não tocar em `shared/process/task-kind-text.ts`, que a branch da jarvis altera.

#### Friday (24/12 18:51): como parar

- **Opções**: deixar o agente da tela de tarefas terminar (retorno completo, com a sessão no teto de memória por mais 10 a 15 minutos); ou interromper o workflow já e registrar o que ele deixou escrito.
- **Escolhida**: interromper. O workflow `wf_e872df8e-a40` foi parado às 18:50 com três dos quatro agentes concluídos (`access`, `task` e a tela do diretório) e o quarto (tela de tarefas) pela metade: ele escreveu só a camada `shared/api/task-*` do painel (contrato, cliente e o falso em memória, com `task-candidates-contract.ts` novo) e não gravou retorno. Nenhuma validação estava rodando.
- **Sem commit de propósito**: o commit dispara o commitlint, que monta o grafo do Nx e sobe o Gradle; com o grupo no teto de memória, isso é a validação pesada que o pedido proíbe. Os 213 arquivos alterados ou novos ficam no disco da worktree `GH-228`, descritos na nota.
- **Por quê**: uma morte por falta de memória no meio de uma edição ou de um commit custaria mais do que relançar um agente a partir do que está escrito.

#### Friday (24/12 19:42): estado conferido na retomada e o Serena fora de uso

- **Estado**: a worktree `GH-228` bate com a nota de 18:51: `cf7c4bbed`, um commit sobre a `origin/main` (`9bfae854c`), sem push, 213 arquivos sem commit, na mesma divisão por projeto (`git status --short`).
- **Memória, medida às 19:42**: `claude.slice` com 8,2 GB de 10 GB, dos quais 5,3 GB do `mcp-serena.service` (language servers do monorepo: Java com 2,0 GB e 0,8 GB, Sass com 1,4 GB). A jarvis informou que eles subiram com o `activate_project` dela às 19:39:27 e reiniciou o serviço às 19:45:50; conferido depois: o serviço com 0,15 GB e o grupo com 1,1 GB de memória anônima e 3,4 GB de cache de arquivo.
- **Opções**: seguir usando o Serena para ler e editar código, como o gancho da conta pede; ou usar só as ferramentas nativas nesta sessão e nos agentes dela, sem mexer no serviço compartilhado.
- **Escolhida**: só as ferramentas nativas, na sessão e nos agentes; o pedido de todo agente proíbe o Serena.
- **Por quê**: o projeto ativo do Serena compartilhado é o checkout principal, e não a worktree; os language servers ocupam metade do teto do grupo, e foi o teto que matou a jarvis às 17:44.

#### Friday (24/12 19:46): alinhamento com a jarvis na retomada das duas sessões

- **Proposta da jarvis** (mensagem de 19:44), em sete itens: nada de `activate_project` nem material grande em `/tmp`, e coisa pesada só com o `claude.slice` abaixo de 5,5 GB; uma validação pesada por vez na máquina, pela trava comum, sem daemon do Gradle; no máximo três agentes na máquina somando as duas sessões (um de cada uma, e o terceiro de quem pedir primeiro); os arquivos de cada uma; a ordem dos merges (entra primeiro quem tiver todos os checks verdes, com aviso antes do `gh pr ready` e depois do merge, e a segunda faz o rebase e um push só); a nota comum gravada pelo programa da worktree dela, com aviso antes do rebase; e o Floci parado.
- **Opções**: aceitar; ou contrapropor algum item.
- **Escolhida**: aceitar os sete, com um pedido: a lista inteira dos arquivos da branch dela num arquivo, porque esta sessão está isolada na worktree `GH-228` e o `git -C` em outra worktree é recusado.
- **Resultado**: a lista está em `tmp/bpmn-13/arquivos-da-branch.txt` da worktree `GH-179` (550 arquivos, com e sem commit, 19:48). Conferido por busca nela: do que a tela de tarefas precisa, só cruzam `apps/frontend/backoffice-e2e/src/support/execution/records.ts` e `apps/frontend/backoffice/src/shared/process/task-kind-text.ts`.

#### Friday (24/12 19:46 a 19:49): a lista do que quebrou sai do compilador, antes do agente

- **Opções**: abrir o agente com a lista do pedido anterior, montada por busca; ou rodar antes, uma vez, o `tsc` do painel (código e testes), pela trava, e tirar a lista do compilador.
- **Escolhida**: rodar o `tsc`. Resultado, em `tmp/friday-13/pacote-228/tsc-painel-antes.txt` e `tsc-painel-testes-antes.txt`: 8 erros em 5 arquivos de código (`task-table.tsx`, `quadro/task-facts.tsx`, `reassign-dialog.tsx`, `task-handling.ts` e `use-task-commands.ts`) e, com os testes, 50 erros em 27 arquivos. Dos 50, 28 vêm do campo `assignee`, que saiu do contrato, e 2 do diretório (`assignee-field.spec.tsx`); os outros 20, em 17 arquivos de teste, não tocam em nada desta fatia e ficam para conferir no fim se já existiam na `main`.
- **Por quê**: o agente não compila; a lista exata evita que ele procure às cegas e diz quais arquivos entram na lista exclusiva.

#### Friday (24/12 19:50): pendência do agente do parâmetro aplicada no e2e

- **Origem**: retorno `retorno-9-2-access-param.md`, seção "Pendência que quebra o e2e": o `access` simulado procura o handler pelo caminho do contrato, que passou a usar `{id}` (`apps/backend/access/openapi/openapi.yaml:841` e `:900`).
- **Feito pela sessão**: `support/access-service/access-handlers.ts` (as três rotas de agrupamento e os três usos de `params.workspaceId`) e `access-directory.spec.ts` (a operação do `failOperation`), que eram do agente do diretório, já encerrado.
- **Opções**: aplicar na sessão; ou abrir um agente para sete linhas.
- **Escolhida**: aplicar na sessão.

#### Friday (24/12 19:53): um agente para a tela de tarefas, a lista dele e o e2e com `records.ts` congelado

- **Quem escreve**. Opções: a sessão escrever a tela; ou um agente de implementação, sem validação, como a nota de 18:51 previa. Escolhida: um agente (`tela-de-tarefas-2`, modelo opus, esforço xhigh), aberto às 19:55. Por quê: a sessão fica com os documentos, as pendências dos retornos e a fila de validação, que não cruzam com os arquivos dele.
- **Candidatos no e2e**. Opções: A, pôr `candidates` no `TaskRecord` de `support/execution/records.ts` agora; ganha o registro igual ao serviço; perde porque a branch da jarvis altera esse arquivo, com e sem commit. B, um registro à parte, no padrão de `support/task-service/task-priorities.ts`, que entra no `TaskRecord` depois do merge dela; ganha nenhum cruzamento; perde um segundo lugar para ler a tarefa por algum tempo. Escolhida: B.
- **Lista exclusiva**, além da do pedido anterior: `support/execution/task-rules.ts`, `task-claims.ts`, `task-expiry.ts`, `task-opening.ts` e o novo `task-candidates.ts`; a função `callerOf` de `support/session-test.ts`; `process-task-history.spec.ts`; `processos/properties/assignee-field.spec.tsx`; e em `shared/process/` os `use-task-*`, o `use-open-tasks.ts` e os quatro arquivos que o agente anterior pediu. Nenhum está na lista da jarvis (conferido às 19:48 e de novo por busca, arquivo a arquivo). Ficam fora: `records.ts` e `task-kind-text.ts`.
- **Pedido**: `plans/backend/13-levantamento/pedidos/friday-228-tela-de-tarefas.txt`. Retorno em `tmp/friday-13/pacote-228/retorno-9-2-tela-de-tarefas.md`, gravado aos poucos, com a situação no topo.

#### Friday (24/12 19:58): pendências de texto dos retornos aplicadas pela sessão

- **Origem**: `retorno-9-2-access-param.md` ("Outras pendências fora da lista") e `retorno-9-2-task.md` ("Necessário fora da minha lista", item 5), de agentes já encerrados.
- **Feito**: em `apps/backend/backoffice-bff/README.md`, a coluna do caminho no `access` das duas linhas de agrupamento passou a `/workspaces/{id}/groups...`; em `access_directory_test.go`, o `WHY:` de `routeShapes` diz que o `access` usa `{id}` em todas as rotas; em `task_routes_test.go`, o exemplo da reatribuição usa o corpo novo (`{"candidates":[...]}`); no desenho da parte 9, a opção A da D37 diz que o filtro lê só `id`. `gofmt -l` sem saída.
- **Opções**: aplicar na sessão; ou deixar para um PR seguinte.
- **Escolhida**: aplicar na sessão, neste pacote: são textos que descrevem o que o pacote mudou.
- **Fica para depois do merge da jarvis**: o comentário da tabela do `task` em `infra/terraform/envs/local/data/main.tf`, arquivo que a branch dela altera.

#### Friday (24/12 20:00): o ADR da parte 9 entra no PR da fatia 9.2

- **Questão**: o desenho da parte 9 (seção 4.9) prevê um ADR novo ("recursos, papéis de pessoas, diretório do espaço, consulta em execução e atributos da User Task") e a revisão dos ADRs "no PR da fatia que muda o que dizem", entre eles o 0021 (o diretório é do `access`, e não do provedor). O PR #227 (fatia 9.1) entrou sem ADR, e os retornos do `access` e do `task` apontaram o ADR como pendência fora da lista. A nota de 18:51 não o trazia nos próximos passos.
- **Opções**:
  - A. ADR 0058 novo e a revisão do 0021 neste PR, descrevendo só o que existe (as fatias 9.1 e 9.2). Ganha: a decisão de arquitetura entra junto com a mudança, como a rule `process-enforcement` manda. Perde: o ADR cresce a cada fatia da parte.
  - B. Um ADR só no fim da parte. Perde: o diretório do `access` e os candidatos da tarefa ficam na `main` sem a decisão registrada.
  - C. O ADR com a parte inteira, inclusive as fatias que ainda não existem. Perde: descreve como em vigor o que é plano ("Roadmap não é realidade", `AGENTS.md` da raiz).
- **Escolhida**: A. O número é 0058: a `main` vai até o 0056 e a branch da jarvis usa o 0057 (lista dela, 19:48).
- **Cruzamento**: `docs/adr/README.md` é alterado pela branch da jarvis; cada uma acrescenta a sua linha ao índice, e quem fizer o rebase depois fica com as duas. O ADR 0043 (tipos da reatribuição) também é dela: se a 9.2 pedir revisão nele, fica descrita e espera o merge dela.
- **Quem escreve**: um agente de implementação, só em `docs/adr/` (a terceira vaga da máquina, pedida à jarvis às 20:00); sem a vaga, a própria sessão. A jarvis cedeu a vaga e confirmou às 20:00 que a branch dela não usa o 0058.

#### Friday (24/12 20:04): divisão proposta à jarvis para as partes sem dono

- **Questão**: a meta pede a entrega inteira na `main` e o alinhamento com a jarvis; as partes 6, 7, 11 a 13 e 16 a 20 estavam sem dono, e a regra era avisar antes de pegar.
- **Opções**:
  - A. Dividir agora, pela coluna "Depende de" do plano: cada parte fica com quem já tem as partes de que ela depende. Ganha: cada sessão sabe o que vem depois do pacote aberto e pode desenhar adiantado, sem esperar a outra. Perde: a divisão pode ficar desigual se uma sessão andar mais rápido.
  - B. Seguir decidindo parte por parte, quando uma sessão ficar livre. Ganha: equilíbrio. Perde: uma troca de mensagens a cada parte, e o risco de as duas desenharem a mesma.
- **Escolhida**: A, proposta à jarvis às 20:04: ela com as partes 1 a 5, 11, 12 e 13; a friday com as 8, 9, 10, 14 e 15, as 6 e 19 (já desenhadas por ela) e as 16, 17 e 18; a 7 e a 20 com quem estiver livre primeiro, avisando antes.
- **Resultado (20:04)**: a proposta dela, da mesma hora, cruzou com esta e difere em duas partes: a 7 (gateways) fica com ela, porque mexe no interpretador junto com os eventos, e a 20 (conformidade e intercâmbio) com a friday. Aceita na versão dela, com os outros itens: o combinado de 19:46 vale até o fim da entrega; um pacote por vez até o PR em rascunho, com a issue de cada fatia pelo `issue-create.mjs`, com `--parent` e a milestone 23; biblioteca nova e mudança de escopo vão ao mantenedor, uma pergunta por vez; quem ficar sem trabalho avisa e puxa a próxima parte da lista da outra; e o fechamento da entrega (conferência no Floci, status update, milestone e #151) acontece uma vez, no fim, conduzido por quem terminar por último.
- **Divisão em vigor**: jarvis com as partes 1 a 5, 7, 11, 12 e 13; friday com as 6, 8, 9, 10, 14, 15, 16, 17, 18, 19 e 20. A jarvis confirmou esta versão como a final às 20:04 e só desenha a 7 depois que o desenho da 6 estiver na `main`; a 20 fica para o fim.
- **Fonte**: `plans/backend/13-catalogo-de-nos-bpmn.md`, linhas 51 a 70 (coluna "Depende de").

#### Friday (24/12 20:08): formato de trabalho confirmado com a jarvis e commits por camada desde já

- **Origem**: mensagem da jarvis de 20:07, com o pedido que o mantenedor fez na sessão dela às 20:06 (o texto está na seção das decisões do mantenedor, acima) e o formato em nove itens: a nota comum, um bloco por sessão, regravada a cada marco e antes de encerrar o turno; o relatório de decisões, cada sessão na própria seção, no momento da escolha; o pedido de cada agente gravado antes de ele abrir e o retorno copiado quando lido; commits por camada enviados sem esperar o fim do pacote, com o PR em rascunho assim que o pacote compila; a lista de arquivos de cada branch num arquivo que a outra lê; mensagem antes de pegar parte ou arquivo fora da lista, antes e depois de rebase, antes do `gh pr ready` e depois do merge; os sete itens da máquina; o que fazer se uma sessão cair; e a divisão das partes.
- **Opções**: confirmar os nove; ou corrigir algum.
- **Escolhida**: confirmar os nove ("sincronizada"), com um limite dito no item dos commits: o gancho de envio roda `lint` e `typecheck` sobre a worktree, e o painel só volta a compilar quando o agente da tela terminar. Por isso os commits das camadas prontas (`access`, `task`, `task-persistence`, BFF, guias e planos) são gravados já, um por vez pela trava, e o envio espera o painel compilar.
- **Lista de arquivos da friday**: `tmp/friday-13/arquivos-da-branch.txt` da worktree `GH-228` (20:08: 2 com commit e 241 sem commit), regravada quando mudar de área. A lista da jarvis das 20:07 (562 arquivos) não tem nenhum arquivo de `apps/backend/access`, `apps/backend/task`, `packages/task-persistence`, `apps/backend/backoffice-bff` nem `docs/guides`, nem o `apps/backend/run/scripts/smoke-migration.sh` (conferido por busca).

#### Friday (24/12 20:10): desenhos e material das partes 6 e 19 no repositório

- **Feito**, pelo roteiro `tmp/friday-13/roteiros/material-228.py`: os desenhos `plans/backend/13-partes/06-fluxos-de-sequencia.md` e `19-artefatos-e-notacao.md`; as conferências em `plans/backend/13-levantamento/conferencias/` (156 e 263 requisitos, uma linha cada; os três requisitos da parte 6 que caíram nos dois lotes ficam com a linha do lote 1, como o anexo do desenho diz); os resumos dos cinco lotes e os retornos dos agentes da fatia 9.2 em `retornos/friday-*.md`; as listas `13-requisitos/fluxos-de-sequencia.md` (31 ausentes, 62 parciais e 63 atendidos; seis requisitos mudaram de seção) e `artefatos-e-notacao.md` (147, 67 e 49; onze mudaram), no formato que o PR #227 usou para as partes 10 e 14; e, no plano, as linhas das partes 6 e 19 (69 e 112 pontos, "desenhada", dependência medida: a parte 1) e os passos 13.20 e 13.33.
- **Citações à pasta de trabalho**. Opções: A, copiar os desenhos como estão, como foi feito com os das partes 10 e 14, que ainda citam `conferencia-10/conferencia.json`; ganha nenhuma mudança no texto; perde porque a citação aponta para uma pasta que não existe no repositório. B, trocar cada citação pelo lugar do material no repositório, sem mudar mais nada. Escolhida: B, com a troca conferida pelo roteiro (ele recusa gravar se sobrar citação à pasta de trabalho).
- **Fica como está**: os desenhos das partes 8, 9, 10, 14 e 15, já na `main`, ainda citam os nomes da pasta de trabalho; entra na lista de achados para o fim do pacote.
- **Falta**: a estimativa de #161 (69) e de #174 (112) no Project.

#### Friday (24/12 20:10): o limite de memória do grupo passa a ser medido pela memória anônima

- **Questão**: o combinado de 19:46 mandava começar coisa pesada só com o `claude.slice` abaixo de 5,5 GB, lido no `MemoryCurrent`. Às 20:10 ele marcava 7,2 GB, dos quais 2,3 GB de memória anônima (`anon` em `memory.stat` do grupo) e o resto, cache de arquivo, que o kernel devolve antes de chegar ao teto. A máquina tinha 10,4 GB disponíveis e carga de 0,9.
- **Opções**: manter a leitura pelo `MemoryCurrent`, e nenhuma das duas sessões rodaria mais nada pesado; ou medir `anon` mais `shmem` (o que está em `/tmp`), que é o que não pode ser devolvido.
- **Escolhida**: `anon` mais `shmem` abaixo de 5,5 GB, além do que o mantenedor exige e o `heavy-run` confere (carga de 1 minuto abaixo de 8 e pelo menos 3,5 GB disponíveis). Proposta à jarvis às 20:10 e aceita por ela na mesma hora; ela já usava essa medida.
- **Fonte**: `/sys/fs/cgroup/user.slice/user-1000.slice/user@1000.service/claude.slice/memory.stat`; `free -m` e `uptime` de 20:10.

#### Friday (24/12 20:11): citação do guia de observabilidade e formatação antes dos commits

- **Citação**: o guia `docs/guides/observabilidade-de-recurso-novo.md` citava `DynamoTasks.java:169` para a medida `HumanWaitTime`; com a mudança do `task`, a linha passou a ser a 230. Corrigida, e a conferência das citações (`tmp/friday-13/observabilidade/confere.py`) voltou a zero erradas em 304.
- **Formatação**. Opções: `pnpm format` no repositório inteiro, que também regravaria arquivos que os dois agentes estão editando; ou o Biome só nas pastas das camadas prontas e dos planos. Escolhida: só nas pastas prontas (`docs/guides`, `apps/backend/access`, `apps/backend/task`, `packages/task-persistence`, `apps/backend/backoffice-bff`, `apps/backend/run/scripts` e `plans/backend`): 13 arquivos ajustados. O `pnpm format` do repositório inteiro roda depois que os agentes voltarem.

#### Friday (24/12 20:14): dez commits das camadas prontas, gravados pela trava

- **Feito** (sem envio ainda; o envio espera o painel compilar): `bf04aa07e` `feat(access-core)`, `1fb6dae1e` `feat(access)`, `d43d22a7c` `feat(task-core)`, `16ae1da0e` `feat(task-persistence)`, `95f2a29f4` `feat(task)`, `e2d8ecae5` `feat(task-consumer)`, `1e02df578` `feat(backoffice-bff)`, `a4926a4f1` `test(run)` (o `smoke-migration.sh`), `bf7a73d6d` `docs(docs)` (os três guias) e `b84ff642f` `docs(docs)` (desenhos das partes 6 e 19, listas de requisitos, plano e conferências). A branch tem 11 commits sobre a `origin/main`.
- **Como**: um commit por projeto do Nx, na ordem das camadas, com o padrão dos commits da fatia 9.1; cada um pela trava e pelo `heavy-run`, com `anon` mais `shmem` do grupo entre 3,0 e 4,0 GB. O commitlint levou cerca de 9 s em cada um.
- **Opções**: gravar agora só o que está pronto; ou esperar os dois agentes e gravar tudo no fim. Escolhida: gravar agora, como combinado com a jarvis às 20:08.
- **Fica para depois dos agentes**: os commits do painel, do e2e e do ADR, e o dos registros (relatório, pedidos e retornos da fatia 9.2, e a D37 do desenho da parte 9).

#### Friday (24/12 20:15): estimativa das partes 6 e 19 no Project

- **Feito**: no Project 6, o campo `Estimate` de #161 passou de 13 a 69 e o de #174, de 34 a 112 (`gh project item-edit`, conferido com `gh project item-list`). Nenhuma das duas tem fatia aberta, então o número é o da parte inteira, como nas partes 8, 10 e 14.

#### Friday (24/12 20:16): ADR 0058, revisão do 0021 e frases de outros ADRs (decisões do agente e da sessão)

Origem: retorno do agente `adr-0058` (`plans/backend/13-levantamento/retornos/friday-228-adr.md`), lido às 20:15, com a tabela "afirmação do ADR, arquivo e linha que a prova".

- **Escrito pelo agente**: `docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md` (12 decisões: 5 do diretório e 7 da tarefa; 17 alternativas; consequências e gatilho de revisão), duas frases no item 5 do ADR 0021 (o `access` é dono do diretório, e os grupos do diretório não são os do provedor) e a linha do 0058 no índice.
- **Decisões do agente**:
  1. **O que da fatia 9.1 é arquitetura**. Opções: nada, ficando no README do `task`; ou um item com a derivação de `activityState` e `actualOwner`, a escala da prioridade e a herança dela. Escolhida: um item (o 12), porque a fonte de cada atributo e a escala são contrato da API.
  2. **Título**. Opções: o do pedido; ou alargar para citar os atributos da 9.1. Escolhida: o do pedido; os atributos são um item de doze.
  3. **Alternativas que ficaram fora do ADR**: o predicado CEL da D08, porque trata de filtrar por parâmetro, que não existe no código, e "esperar uma issue" da D37, que é processo de trabalho e não arquitetura.
  4. **Pontos que esperam o mantenedor, no gatilho de revisão**. Opções: só os do pedido; ou também os que o relatório marca. Escolhida: também estes (formato da chave do atributo, quem lê os atributos, 200 caracteres por valor e o nome `activityState`), sem número de decisão, porque ADR não cita plano.
  5. **O que o BPMN diz**: a frase do Contexto segue a lista da D07 ("indivíduo, grupo, papel ou cargo organizacional e organização"), e não a do pedido, que citava a unidade; a unidade é escolha da plataforma.
  6. **Um risco a mais nas consequências**: estar num agrupamento não dá `tasks:complete` (`ClaimTask.java:26`).
- **Conferência da sessão**: o ADR foi lido inteiro. Conferidos no código, por amostragem: o teto de 99 agrupamentos na remoção de membro (`DynamoMemberships.java`), os prazos de 1 s e 5 s da consulta ao `access` (`application.properties` do `task`), as 4 leituras de cada vez (`AssignTask.java:46` e `DynamoTasks.java:55`), os 20 atributos de até 200 caracteres (`MemberAttributes.java`), as 1000 pessoas (`DirectoryGroup.java`), o `dynamodb:DeleteItem` nos dois `serverless.yml`, a prioridade de 0 a 10 com 5 de padrão (`TaskPriority.java`) e os candidatos de 1 a 20 com `anyone` sozinho (`TaskCandidates.java`). O agente não tinha o texto da especificação; a sessão leu as linhas 7729 e 7730 da cópia em `tmp/bpmn-13/bpmn-spec/` do checkout principal ("a specific individual, a group, an organization role or position, or an organization"), e a frase do Contexto bate.
- **Fica para conferir quando o agente da tela voltar**: as três afirmações do ADR sobre o painel (usa `eligible` e não repete a regra; lê as duas formas dos fatos; junta as páginas da caixa pelo ID).
- **Frases de outros ADRs que a fatia tornou incompletas** (apontadas no retorno, fora da lista do agente). Opções: aplicar neste PR; ou deixar descrito. Escolhida: aplicar nos que a branch da jarvis não altera: o 0049 (a tarefa migrada copia os candidatos e a prioridade), o 0046 (os agrupamentos do diretório também ficam intactos na exclusão lógica do espaço) e o 0033 (a consulta do `task` traz papéis e agrupamentos; o `eligible` é calculado depois da gravação). O 0040, linha 38, é dela: a troca ("copia os candidatos, a assunção, o prazo e a prioridade para a tarefa nova") fica para quem fizer o rebase por último, avisado a ela às 20:18.
- **Guia de observabilidade**: a jarvis edita no PR dela a tabela de medidas, a lista de painéis, as lacunas 2 e 3 e as linhas das citações do workflow, combinado às 20:18; o roteiro `confere.py` desta sessão serve às duas, só para leitura.

#### Friday (24/12 20:20): decisões do agente da tela de tarefas e do e2e (#228, fatia 9.2)

Origem: retorno do agente `tela-de-tarefas-2` (`plans/backend/13-levantamento/retornos/friday-228-tela-de-tarefas.md`), FINAL às 20:16, lido inteiro às 20:20.

- **Entregue**: a janela de reatribuir com "Qualquer membro com a permissão" ou "Candidatos escolhidos" (uma caixa por pessoa, papel, grupo, cargo e unidade), nos três lugares que a usam (Minhas tarefas, cartão e visão "Etapas"); os candidatos pelo nome na coluna "Responsável" e na linha "Responde:" do quadro; `eligible` no lugar da regra repetida (saíram `eligibilityOf`, `personEligibility` e `roleEligibility` de `task-handling.ts`); `groups` no diretório lido pela tela; o histórico com a quantidade de candidatos, inclusive nos fatos gravados antes; o nome de quem não participa do espaço na recusa `assignee_not_member`; e o `task` simulado do e2e com o contrato novo. A camada `shared/api/task-*`, deixada pelo agente interrompido, estava completa e não foi editada.
- **Decisões do agente**:
  1. **Candidatos no e2e**. Opções: A, um registro à parte por mundo, em `support/execution/task-candidates.ts`; B, um campo a mais no registro da tarefa, num tipo que estende o `TaskRecord`. Escolhida: A, o desenho do pedido. Perde: a tarefa migrada, que tem outro id, não leva os candidatos.
  2. **Como a regra do e2e chega aos candidatos**. Opções: A, conferir quem responde antes, numa função chamada pelos três handlers, sem mudar assinatura; B, pôr o mundo em `TaskCaller`. Escolhida: A; estado e prazo são conferidos duas vezes.
  3. **Agrupamentos de quem pede, no e2e**. Opções: A, ler de `world.board.groupsOf(personId)` na regra; B, levar em `TaskCaller`. Escolhida: A; o `session-test.ts` não mudou.
  4. **O `assignee` do registro não muda na reatribuição**: fica o do despacho do `run`, para a etapa reaberta por vencimento voltar a quem o `run` despachou.
  5. **Forma da escolha na janela**. Opções: A, "Para quem" com duas opções e caixas por tipo, no desenho da janela do diretório; B, um seletor por candidato, com "Incluir". Escolhida: A. Sem filtro por nome; **precisa do mantenedor** se os espaços forem grandes (o mesmo ponto da decisão 9 do retorno do diretório).
  6. **Candidato que a lista do espaço não traz**. Opções: A, mostrá-lo como "Uma pessoa não encontrada no espaço", marcado, para poder ser tirado; B, escondê-lo, e o `task` recusaria todo pedido. Escolhida: A.
  7. **Quem não participa, na recusa**. Opções: A, o texto do código mais "Fora do espaço: <nome>" e a caixa marcada; B, só o texto do código. Escolhida: A.
  8. **O histórico diz quantos, e não quem**. Opções: A, a quantidade; B, os nomes pelas chaves. Escolhida: A, como o desenho pede ("o histórico diz quantos são").
  9. **Página vazia da caixa**: o contrato novo permite página vazia com `nextCursor` e tarefa repetida entre páginas. Opções: A, ler a seguinte até achar tarefa ou o fim, juntando pelo `taskId`; B, mostrar a lista vazia com "Carregar mais tarefas". Escolhida: A.
  10. **Título da coluna**: continua "Responsável".
  11. **`AssigneeFields` fica como está**: a intervenção ainda escolhe um responsável só, pelo contrato do `run`.
  12. **`task-request.ts` no e2e**: a leitura dos corpos saiu de `task-handlers.ts`, que passaria de 360 linhas.
- **Comportamento da camada `shared/api`, anotado pelo agente**: a tarefa sem `candidates` ou sem `eligible`, ou com tipo desconhecido, é recusada como resposta inesperada; antes, o responsável fora do formato virava "qualquer membro".
- **ADR 0058 contra o painel**: as três afirmações que esperavam este retorno batem com ele: a tela usa `eligible` (item 3 do retorno), lê as duas formas dos fatos (item 5) e junta as páginas da caixa pelo `taskId` (item 7).

#### Friday (24/12 20:24): validação do pacote #228 na máquina

- **Rodado, um por vez**: `pnpm format` (5 arquivos ajustados); `tsc --noEmit` do painel (0 erros), dos testes do painel (20 erros) e do e2e (0 erros), pela trava; `node tools/ai/check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs` (ok); `biome lint .` (ok); `pnpm nx sync:check` (ok); `pnpm nx affected -t lint --base=origin/main` (ok); `pnpm nx affected -t typecheck --base=origin/main` (ok); no BFF, `go vet ./...` e `go test -count=1 ./...` (ok). A compilação Java (`spotlessApply`, `testClasses` e os builds do `access` e do `task`) é a de 18:47, e os arquivos Java não mudaram depois dela.
- **Os 20 erros de tipo nos testes do painel já existiam na `main`**: são os mesmos 20 de antes do agente (comparados por arquivo e código do erro), em 17 arquivos. Quinze não foram alterados pela branch; nos dois alterados (`step-task-offers.spec.ts:10` e `access-api-invitations.spec.ts:51`), a linha do erro é igual à da `main` (`git show origin/main:<arquivo>`). Os tipos citados nas mensagens (`ProcessPermissions`, `FormAssemblyProps`, `BlockParams`, `FailureParams`, `PanelApi`, `SessionCheck`, `Person.active` e os campos `readonly` de `AccessApi` e de `TaskApi`) são os da `main`. O `typecheck` do projeto não confere os arquivos de teste, por isso a esteira não os acusa. Ficam como achado, sem correção neste pacote.
- **Testes**: não rodados na máquina; rodam na esteira do PR, como a rule `local-ci-first` manda, e o que ela reprovar volta ao agente da tela numa rodada só.
- **Roteiro novo**: `tmp/friday-13/roteiros/pesado.sh`, que pega a trava, confere `anon` mais `shmem` do grupo já com a trava na mão (espera até 4 minutos se estiver acima de 5,5 GB) e só então chama o `heavy-run`. Motivo: às 20:22 a medida feita antes de pegar a trava deu 5,7 GB, porque a jarvis ainda compilava; quando a trava chegou, a memória já tinha caído para 3,1 GB.

#### Friday (24/12 20:28): pendências do retorno da tela e os documentos do painel neste PR

- **README e AGENTS do painel e do e2e**. A nota de 18:51 deixava essas frases para depois do merge da jarvis, porque a branch dela altera os arquivos. Conferido agora pela branch dela (`git diff -U0 origin/main...feat/GH-179-bpmn-errors`): ela não altera `apps/frontend/backoffice/AGENTS.md`; no `README.md` do painel, mexe nas linhas 143 a 177 e 267, e as frases da 9.2 ficam nas linhas 11 a 22, 107, 183, 190 e 193; no `AGENTS.md` do e2e, mexe nas linhas 25 a 27, e as da 9.2 ficam nas linhas 22, 28 e 33. Opções: A, aplicar neste PR, e quem fizer o rebase depois resolve a linha 28 do e2e, que encosta na 27; B, esperar o merge dela, com a `main` descrevendo a regra antiga do painel nesse intervalo. Escolhida: A, porque a documentação muda na mesma entrega (rule `process-enforcement`). Aplicadas as frases dos retornos do diretório e da tela, com cada nome conferido no código (`assignCandidates`, `candidatesOf`, `board.defineGroup`, `board.groupsOf`, `TAX_GROUP`, `SOUTH_UNIT`, o item de menu "Espaços de trabalho"); na frase da linha 193 do README, a sessão manteve "Quem tem `tasks:assign` vê também as tarefas dos outros", que a troca proposta pelo agente apagava e continua verdadeiro.
- **Tarefa migrada no `task` simulado**. O retorno pede que `migrateRun` (`support/run-service/migration-service.ts`) passe os candidatos à tarefa nova. Opções: A, aplicar agora, com um registro a mais no histórico simulado da tarefa nova; B, deixar para a mudança do `TaskRecord` (candidatos e prioridade no registro), que espera o merge da jarvis em `records.ts` e torna a cópia automática. Escolhida: B. A prioridade da fatia 9.1 está na mesma situação, nenhum spec migra uma tarefa reatribuída, e o serviço de verdade herda (`HumanTask.inherit`, com teste no `task-core`).
- **`runs.assign` do e2e** (`support/execution/process-runs.ts`, da jarvis): continua com um responsável só; a troca por `assignCandidates` espera o merge dela.
- **Lista de requisitos e plano**: `07:07-163` e `07:07-239` já estavam em "Atendidos"; ganharam a prova da fatia 9.2 (`HumanTaskClaimsTest.java:262`, `ClaimTaskTest.java:108`, o caso `07:07-239` da suíte e `process-task-assignment.spec.ts:359` e `:418`), e o passo 13.23 do plano ganhou a linha da 9.2.

#### Friday (24/12 20:30): commits do painel, do e2e e dos documentos da fatia 9.2

- **Feito**, pela trava, um por vez: `a75917906` `feat(backoffice)` (aba Diretório e atributos do membro), `dfba69aa8` `feat(backoffice)` (reatribuição a vários candidatos e `eligible`), `b19c3b4f2` `docs(backoffice)` (README e AGENTS), `5770bcbba` `test(backoffice-e2e)` (diretório com o `access` simulado), `e2bc2d793` `test(backoffice-e2e)` (candidatos e elegibilidade com o `task` simulado) e `90ecc8da3` `docs(backoffice-e2e)`; em seguida, o do ADR 0058 com as revisões dos ADRs 0021, 0033, 0046 e 0049 e o dos registros (este relatório, os pedidos e os retornos da fatia, a D37 do desenho, a lista de requisitos da parte 9 e o passo 13.23 do plano).
- **Divisão do painel em dois commits**. Opções: um só para o painel; ou um por recurso (a tela do diretório e a tela de tarefas), como os agentes entregaram. Escolhida: um por recurso, com o cliente do `access` (`shared/api/access-*`) junto da tela que o usa.
- **Próximo**: envio pela trava (o gancho roda `lint` e `typecheck` dos afetados) e o PR em rascunho, pelo `pr-create.mjs`, com `--dry-run` antes.

#### Friday (24/12 20:32): envio da branch e PR #230 em rascunho

- **Envio** (20:31): `git push -u origin feat/GH-228-space-directory-and-task-candidates`, pela trava; o gancho rodou `lint` e `typecheck` dos afetados e passou. Dezenove commits sobre a `origin/main` (`9bfae854c`).
- **PR**: [#230](https://github.com/mateusmacedo/process-platform/pull/230), em rascunho, aberto pelo `pr-create.mjs` depois do `--dry-run`: título `feat(access): [GH-228] add the space directory and the task candidates`, `Closes #228`, labels `Feature`, `area:access`, `area:task`, `area:backoffice-bff`, `area:backoffice`, `area:e2e` e `area:docs`, milestone "13 Catálogo de nós BPMN", item no Project com `In Progress`.
- **Escopo do título**. Opções: `access`, o serviço que ganha o recurso novo; ou `task`, o que muda o contrato. Escolhida: `access`, como a nota de 18:51 previa; o corpo descreve as duas metades.
- **Próximo**: ler tudo o que a esteira reprovar e devolver ao agente da tela numa rodada só; a jarvis abriu o PR #229 às 20:24 e, se entrar primeiro, o rebase e as duas versões dos arquivos que cruzam ficam com esta sessão.

#### Friday (24/12 20:50): primeira rodada da esteira do PR #230 e a correção dos dois achados do Sonar

- **Resultado** (commit `133f19fb1`, 20:47): 11 checks verdes (`Checks`, com os testes Java do `access` e do `task`, os do painel e o build; `E2E`, em 8 min 34 s; `Format`; `PR rules`; `PR labels`; `actionlint`; `CodeQL` e os quatro `Analyze`) e a `Análise` vermelha. No registro do job: quality gate do PR `OK`, as notas novas em A, cobertura nova de 99,68%, duplicação nova de 0,42%, nenhum hotspot, e 2 achados abertos, que a meta do projeto não aceita.
- **Achados** (lidos no Sonar, pela chave do PR): `typescript:S7765` em `apps/frontend/backoffice/src/shared/api/access-contract.ts:136` (usar `includes` no lugar de `some` para conferir se o valor existe) e `java:S6878` em `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskResponse.java:98` (usar o padrão de record no lugar da variável do padrão).
- **Correção, na causa, pela sessão** (duas linhas; sem agente): em `isGroupKind`, a lista dos tipos passa por uma constante `readonly unknown[]` e a função usa `includes`, sem conversão de tipo; em `Candidate.of`, o caso do agrupamento desmonta o record (`TaskAssignee.Group(GroupRef(GroupKind kind, GroupId(String id)))`). Conferido: `spotlessApply` e `testClasses` do `task` (ok), Biome no arquivo e `tsc` do painel (0 erros).
- **Opções para o agente da tela**: mandar a ele a rodada de correções; ou encerrá-lo. Nenhuma falha da esteira é do painel de tarefas nem do e2e; ele fica parado até a segunda rodada ficar verde e é encerrado em seguida.
- **Estado da jarvis** (20:50): o PR #229 segue em rascunho, com 3 checks vermelhos e 9 verdes; a `origin/main` continua em `9bfae854c`. Quem ficar verde primeiro entra primeiro.

#### Friday (24/12 21:18): segunda rodada da esteira, merge do PR #230 e fechamento da fatia 9.2

- **Segunda rodada** (commit `1bc185fcf`, enviado às 20:52): 11 checks verdes e a `Análise` vermelha em 1 min 28 s. Causa lida no registro do job: o Maven Central respondeu `429 Too Many Requests` ao baixar o plugin do Gradle do Nx, na compilação Java, antes de qualquer análise. Opções: commit novo; ou repetir só o job que falhou. Escolhida: `gh run rerun 51689495968 --failed`, às 21:03, como a rule `local-ci-first` manda para falha de infraestrutura. Às 21:17 os 12 checks estavam verdes no último commit, com a análise do Sonar sem achado.
- **Merge**: aviso à jarvis, `gh pr ready 230` e merge por rebase às 21:18; a `origin/main` foi a `47b15f342` (22 commits), e a issue #228 fechou. Conferido: `git cherry -v origin/main` só com `-` para os 22 commits; no Project, a #228 em `Done`, com início e término em 24/12/2026.
- **Agente**: o `tela-de-tarefas-2` foi encerrado sem rodada de correções, porque nenhuma falha da esteira era do painel de tarefas nem do e2e.
- **Ficam para depois do merge da jarvis** (PR #229, em rascunho): `candidates` e `priority` no `TaskRecord` do e2e, com a migração herdando e `runs.assign` trocado por `assignCandidates`; o comentário da tabela do `task` em `infra/terraform/envs/local/data/main.tf`; a linha 38 do ADR 0040.
- **Achados sem correção neste pacote**: os 20 erros de tipo em 17 arquivos de teste do painel, iguais na `main`; os desenhos das partes 8, 9, 10, 14 e 15, que ainda citam nomes da pasta de trabalho; dois comentários de documentação seguidos em `shared/api/task-contract-readers.ts:109`; o texto de `invalid_input` em `shared/api/task-errors.ts:30`, que fala em "decisão" também na reatribuição; e `process-task-assignment.spec.ts` com cerca de 500 linhas.

#### Friday (24/12 21:20): próximo pacote: fatias 6.1 e 19.2

- **Questão**: com o #230 na `main`, qual pacote vem. As fatias que começam sem outra parte são a 6.1, a 6.2, a 19.1 e a 19.2; as demais esperam a F1 da jarvis (PR #229).
- **Fatos conferidos**: a lista de arquivos da jarvis (20:26) traz `processos/model/draft.ts`, `model/blocks.ts` e `model/clipboard.ts`, que a 6.2 altera; não traz nenhum arquivo da 6.1 (`processos/process-graph.ts`, `processos/edges/`, `viewer/run-edge.tsx`, `viewer/run-legend.tsx`, `block-picker.tsx`, `scss/_process-notation.scss`, `GraphDocumentTest.java`) nem da 19.2 (`processos/print/`, novo, `editor-toolbar.tsx`, `viewer/process-run-viewer.tsx`, `scss/_process-print.scss`, novo, e `styles.scss`). O pacote seguinte dela (F4 a F6) mexe em `definitions/`, `properties/`, `model/block-specs.ts` e em três arquivos de `viewer/` que não são esses. A 19.1 mexe em `edges/process-edge.tsx`, `viewer/run-edge.tsx`, `process-graph.ts` e `viewer/run-legend.tsx`, os mesmos da 6.1.
- **Opções**:
  - A. 6.1 e 6.2, uma depois da outra. Perde: a 6.2 cruza com três arquivos da branch da jarvis, ainda fora da `main`.
  - B. 6.1 e 19.2 ao mesmo tempo, com um agente em cada uma, em arquivos separados; a 6.2 depois do merge da jarvis e a 19.1 depois da 6.1. Ganha: 11 pontos sem cruzar com ninguém.
  - C. 6.1 e 19.1 juntas. Perde: as duas mexem nos mesmos arquivos, e um agente só faria as duas em sequência.
- **Escolhida**: B. Uma issue por fatia, filhas de #161 e de #174, na milestone 23, pelo `issue-create.mjs`, e um PR só para as duas, com a chave da 6.1 na branch.
- **Agentes**: dois, um por fatia (modelo opus, esforço xhigh, sem validação e sem Serena), com a terceira vaga da máquina pedida à jarvis às 21:18.

#### Friday (24/12 21:24): issues, worktree e agentes do pacote das fatias 6.1 e 19.2

- **Issues**, pelo `issue-create.mjs` (depois do `--dry-run`): #231, "Nome da ligação que não se perde e barra do caminho padrão nos desvios (parte 6, fatia 1)", filha de #161, 3 pontos, `area:backoffice`, `area:e2e` e `area:process`; e #232, "Impressão do diagrama em páginas, com Off-Page Connector (parte 19, fatia 2)", filha de #174, 8 pontos, `area:backoffice` e `area:e2e`. As duas em `In Progress`, com início em 24/12/2026; as mães #161 e #174 passaram a `In Progress`, com o mesmo início e a estimativa menos a da fatia (66 e 104).
- **Worktree**: `.claude/worktrees/GH-231`, branch `feat/GH-231-sequence-flow-name-and-diagram-print`, da `origin/main` em `47b15f342`; dependências instaladas pela trava. A worktree `GH-228` foi para a lixeira (árvore limpa e os 22 commits na `main`), o registro foi limpo, a branch local apagada (`1bc185fc`) e o daemon do Nx dela parado; a pasta de trabalho da sessão foi copiada antes para a worktree nova.
- **Sem daemon do Nx**. O daemon de cada worktree fica com cerca de 700 MB depois do comando. Opções: deixá-lo e pará-lo ao remover a worktree; ou rodar todo comando pesado com `NX_DAEMON=false`, como a esteira. Escolhida: `NX_DAEMON=false` no roteiro `pesado.sh`.
- **Agentes**: `fatia-6-1` e `fatia-19-2` (modelo opus, esforço xhigh, sem validação e sem Serena), com a terceira vaga da máquina cedida pela jarvis às 21:20. Pedidos em `plans/backend/13-levantamento/pedidos/friday-231-fatia-6-1.txt` e `friday-232-fatia-19-2.txt`; retornos em `tmp/friday-13/pacote-231/`.
- **Listas exclusivas**, sem arquivo em comum entre os dois e sem arquivo da lista da jarvis (20:26). A 6.1: `processos/process-graph.ts` e o spec, `processos/edges/`, `viewer/run-edge.tsx`, `viewer/run-legend.tsx`, a legenda de `block-picker.tsx`, `scss/_process-notation.scss`, `GraphDocumentTest.java` (só o teste; a jarvis altera o código de `packages/process-document`, e não esse arquivo) e o e2e novo `process-sequence-flows.spec.ts`. A 19.2: `processos/print/` (novo), o botão em `editor-toolbar.tsx`, a entrada em `viewer/process-run-viewer.tsx`, `scss/_process-print.scss` (novo), a linha de `scss/styles.scss` e o e2e novo `process-print.spec.ts`. Os arquivos de apoio do e2e que já existem ficam fora das duas listas: cada agente cria um arquivo novo, se precisar.
- **Impressão sem biblioteca nova**: o pedido da 19.2 manda usar o navegador (`window.print`, `@media print` e `@page`), como a D25 do desenho; biblioteca nova não entra por recomendação.

#### Friday (24/12 21:27): a D25 da parte 19 segue pela recomendada, com a pergunta feita ao mantenedor

- **Questão**: a fatia 19.2 constrói a impressão do diagrama em folhas, e a decisão D25 do desenho da parte 19 ("Off-Page Connector: só o evento Link ou também a impressão") está marcada como do mantenedor, por ser uma tela que ninguém pediu fora da especificação.
- **Opções** (as do desenho): A, o painel ganha a impressão em páginas, com o par de símbolos em cada ligação cortada; ganha o elemento funcionando para o que o texto diz que ele serve; perde uma tela a mais. B, só o evento Link da parte 4; perde porque o requisito 01:01-680 ficaria conceitual, o que a definição de 24/12 não aceita.
- **Escolhida**: A, a recomendada, que "vale enquanto ele não responder", como o próprio desenho diz; a fatia já está com o agente. A pergunta foi feita a ele às 21:27, na mensagem de situação, sem parar o trabalho.
- **Se ele escolher B**: o agente `fatia-19-2` é parado, os arquivos da lista dele são descartados, a #232 é fechada como não planejada e o PR sai só com a 6.1.

#### Friday (24/12 21:42): decisões do agente da fatia 6.1 (#231) e o que a sessão aplicou

Origem: retorno do agente `fatia-6-1` (`plans/backend/13-levantamento/retornos/friday-231-fatia-6-1.md`), FINAL às 21:39, lido inteiro.

- **Entregue**: `toProcessGraph` copia o `data` da ligação, e com isso o nome volta no editor, no diagrama da execução e na simulação; `displayEdges` diz "caminho padrão" no nome falado; a barra do caminho padrão sai de um campo `mark` calculado do desenho e é desenhada por um componente novo (`edges/sequence-flow-marks.tsx`), usado pelas duas linhas; a legenda entra no seletor de bloco e na legenda do diagrama da execução; em Java, o teste da ida e volta com o nome e as pontas de cada ligação e os casos da ligação sem origem e sem destino. Nenhum teste existente mudou, e nenhum sinal novo de observabilidade, como o desenho diz.
- **Decisões do agente**:
  1. **Como a conversão enxerga o nome**. Opções: A, uma interface local que estende `GraphEdge`; B, declarar `data` em `GraphEdge`, em `model/blocks.ts`, da outra sessão; C, conversão de tipo no ponto de uso. Escolhida: A, o padrão de `EdgeWithData` (`model/draft.ts:29`).
  2. **Onde o sinal é calculado**. Opções: A, campo `mark` em `EdgeDisplay`, derivado do desenho; B, gravar no `data` da ligação; C, a linha ler o bloco de origem. Escolhida: A; nada derivado é gravado.
  3. **Como desenhar o sinal**. Opções: A, um marcador SVG por ligação, com id de `useId`; B, um marcador único por canvas, que pede edição de arquivos fora da lista; C, um traço solto. Escolhida: A.
  4. **Ordem no grupo da ligação**: o marcador depois do traço, porque o `clickEdge` do e2e usa o primeiro `path`; um teste fixa a ordem.
  5. **O losango vazio**: criado e testado já, sem uso na tela até a fatia 6.5, porque a condição hoje só mora no ramo de um desvio, e a ligação que sai de desvio não leva losango.
  6. **Decisão não automática com caminho padrão**: a barra aparece sempre que há ramo padrão.
  7. **Abertura paralela com `defaultBranchId` sobrando**: ignorado; o bloco não tem caminho padrão.
  8. **"caminho padrão" no nome falado**: depois do rótulo e antes do problema e de "caminho percorrido".
  9. **Forma da legenda no seletor de bloco**: lista com nome acessível, e não seção com título, que quebraria testes que contam regiões.
  10. **Cor do sinal**: variável de CSS por estado da ligação.
  11. **Como testar as duas linhas**: montando o editor e o diagrama inteiros, como os specs vizinhos.
  12. **Casos do sinal**: em `sequence-flow-marks.spec.tsx`, e não em `process-graph.spec.ts`, que já passa de 500 linhas.
  13. **Recusa da ligação sem ponta, em Java**: casos novos no teste parametrizado que já existe.
  14. **Arquivo de apoio do e2e**: não criado; o desenho só serve a este spec.
- **Conferido pela sessão**: `spotlessApply` e `testClasses` do `process-document`, pela trava (ok). O resto da validação espera o agente da fatia 19.2, para o `tsc` não ler arquivo pela metade.
- **Critério da issue #231 corrigido**. O texto que a sessão escreveu pedia os 34 requisitos em "atendido"; o desenho (seção 6.1) deixa parte de dois para depois: o 03:03-020 fecha na 6.4, e a barra em atividade, do 03:03-099, entra na 6.5. Opções: marcar os 34; ou 32 atendidos e os dois parciais, com a parte desta fatia provada. Escolhida: a segunda, que é o que o desenho diz; o corpo da issue foi corrigido.
- **Frases fora da lista do agente, aplicadas**: a linha "Conexões" na tabela do catálogo do README do painel, a frase da barra no ADR 0016 e a do `clickEdge` no `AGENTS.md` do e2e.
- **Anexo do desenho da parte 6**. O retorno pede atualizar as citações que apontam para `BaseEdge` em `process-edge.tsx` e `run-edge.tsx`. Opções: atualizar; ou deixar o desenho como retrato da base em que foi conferido (`9bfae854c`), como nas fatias 9.1 e 9.2, e levar a prova nova para a lista de requisitos. Escolhida: deixar.
- **Não conferido, do retorno**: a inclinação da barra contra a Figura 8.34 da especificação; a ordem de carga do CSS do React Flow e do global; a aparência nos dois temas. Ficam para a conferência no navegador, no fim da entrega.

#### Friday (24/12 21:53): decisões do agente da fatia 19.2 (#232), a validação e a rodada de correções

Origem: retorno do agente `fatia-19-2` (`plans/backend/13-levantamento/retornos/friday-232-fatia-19-2.md`), FINAL às 21:49, lido inteiro.

- **Entregue**: as funções puras das folhas (`print-paper.ts`, `axis-cuts.ts`, `print-pages.ts`, `line-area.ts`) e dos cortes (`page-breaks.ts`, `symbol-places.ts`, `print-plan.ts`); a medida do nível fora da tela; a janela de impressão com papel, orientação, escala e níveis, a prévia de uma folha por vez, o número de folhas, o aviso do nível sem elementos e o estado de erro; o Off-Page Connector com a letra do par e a folha de destino; o botão "Imprimir" na barra do editor e a entrada no diagrama da execução; a folha de estilo de impressão; e o e2e. Sem biblioteca nova: a impressão sai por `window.print`.
- **Decisões do agente**:
  1. **Como o botão do editor abre a janela**. Opções: A, `onPrint` opcional na barra, como o `onSimulate`, e quem chama abre a janela, o que pede mudança em `editor-top.tsx`; B, a barra lê o grafo e abre sozinha, mas só alcança o nível aberto. Escolhida: A.
  2. **Como cada folha é desenhada**. Opções: A, uma cópia parada do React Flow por folha; B, clonar o DOM do canvas, que repete ids; C, desenho próprio em SVG, que duplica a notação. Escolhida: A.
  3. **Aparência do editor no papel**. Opções: A, os blocos e as ligações do diagrama da execução, sem marcas; B, os do editor, escondendo o que é da tela. Escolhida: A; o problema de validação não sai no papel, e o nome da ligação e a barra da fatia 6.1 saem sozinhos.
  4. **Onde cortar**. Opções: A, o corte recua para não partir bloco nem texto, desde que a folha fique ao menos meio cheia; B, corte fixo no tamanho da folha. Escolhida: A.
  5. **De onde vem o traço da ligação**: do SVG desenhado, e não recalculado.
  6. **Símbolo do par**: o do evento Link, cheio onde a ligação sai e vazado onde recomeça, com a letra e "folha N"; letra única na impressão inteira.
  7. **Prévia**: uma folha por vez, com "Folha anterior" e "Próxima folha".
  8. **Regra `@page`**: um `<style>` montado só enquanto há impressão, com o papel escolhido; margem de 10 mm.
  9. **Opções oferecidas**: papel A4, A3 e Carta; retrato e paisagem; 100%, 75%, 50% e 25%; teto de 60 folhas e prazo de 15 s para a medida. **Precisa do mantenedor**, se quiser outros valores.
  10. **Desenho congelado**: a janela imprime o desenho e as marcas de quando abriu.
  11. **Blocos arrastados no diagrama da execução não mudam a impressão**: sai o desenho publicado. **Precisa do mantenedor.**
  12. **Simulação sem a impressão**: duas janelas do CoreUI abertas fecham juntas no Escape, e a prisão de foco da primeira puxa o foco de volta. **Precisa do mantenedor.**
  13. **Raias no papel**: terminam junto do último bloco, com o nome centralizado na parte que aparece em cada folha.
  14. **O que não sai no papel**: os pontos de ligação e o botão "Abrir" do subprocesso; a folha é sempre clara.
- **Validação da sessão, com os dois agentes prontos** (21:50): `tsc` do painel e do e2e sem erro; nos testes do painel, os mesmos 20 erros de tipo que já existem na `main`; `spotlessApply` e `testClasses` do `process-document` (ok). O `pnpm format` acusou, na fatia 19.2: um erro (`lint/a11y/noSvgWithoutTitle` em `print/off-page-connector.tsx:36`) e quatro avisos (`lint/complexity/noImportantStyles` em `scss/_process-print.scss`); o painel não tinha nenhum `!important`.
- **Rodada única de correções, devolvida ao agente às 21:52**, com quatro itens: o erro do Biome; os quatro `!important`, a tirar; a ligação do botão em `processos/editor-top.tsx`, com o teste do editor que faltava; e a simulação.
- **Arquivos liberados na rodada**. `processos/editor-top.tsx` não está na lista da jarvis (20:26) nem no pacote F4 a F6 dela. `processos/simulation-run.tsx` está na branch dela. Opções para a simulação: A, a linha `printable={false}` em `simulation-run.tsx`, cruzando com ela; B, inverter o padrão: `printable` nasce desligado, e a tela da execução (`processos/execucao/run-situation.tsx`, que ela não altera) o liga. Escolhida: B, sem tocar em arquivo dela.
- **Fatia 6.1 gravada** (21:53), pela trava: `e9a34cba` `feat(backoffice)`, `9cd75619` `test(process-document)` e `15c9345b` `test(backoffice-e2e)`.

#### Friday (24/12 21:56): rodada de correções da fatia 19.2, validação do pacote e documentos

- **Volta da rodada** (retorno do agente, seção 9, 21:54): o `<svg>` do símbolo ganhou o próprio `aria-hidden`; os quatro `!important` saíram; `processos/editor-top.tsx` abre a janela de impressão pelo botão da barra, com teste novo (`editor-top.spec.tsx`); e `printable` passou a nascer desligado, ligado só pela tela da execução (`execucao/run-situation.tsx`), com um caso a mais em `execucao/run-diagram.spec.tsx` e outro no e2e (a simulação não oferece a impressão). Nenhum desses arquivos está na lista da jarvis.
- **Decisão do agente na rodada (D15): como tirar o resto da tela do papel sem `!important`**. Opções: A, seletor mais específico, que não vence o `display` em linha da janela do CoreUI nem o `d-flex` do tema; B, guardar e devolver o estilo em linha do `body`, que resolve o `overflow`, mas não o `display`, e pode devolver um valor velho se a janela desmontar no meio; C, as classes do tema (`d-print-none` em cada vizinho das folhas e `overflow-visible` no `body`), postas e tiradas pelo código enquanto a impressão está aberta. Escolhida: C, que é o que o cabeçalho, o menu e o rodapé do painel já usam.
- **Validação do pacote na máquina, toda verde** (21:54 a 21:55): `pnpm format` sem apontamento; `tsc` do painel e do e2e sem erro; nos testes do painel, só os 20 erros de tipo que já existem na `main`; as três checagens de texto; `biome lint`; `pnpm nx sync:check`; `affected -t lint` e `affected -t typecheck`; `spotlessApply` e `testClasses` do `process-document`. Os testes rodam na esteira.
- **Documentos feitos pela sessão**: no README do painel, as linhas "Conexões" e "Impressão" da tabela do editor e a pasta `print/` na árvore; no `AGENTS.md` do e2e, o `clickEdge` e o apoio da impressão; no ADR 0016, a barra do caminho padrão e a impressão em folhas; no ADR 0017, a impressão no diagrama da execução, sem a simulação; na lista da parte 6, as provas dos 34 requisitos da fatia 6.1 (30 ausentes, 59 parciais e 67 atendidos); na lista da parte 19, o 01:01-680 atendido (146, 67 e 50); e, no plano, a linha de cada fatia nos passos 13.20 e 13.33.
- **ADRs da parte 19 nesta fatia**. O desenho (seção 4.9) pede um ADR novo para os artefatos e as categorias, e a revisão dos ADRs 0016 e 0017 na fatia que muda o que dizem. Opções: criar o ADR novo já; ou só as revisões, porque a 19.2 não cria artefato nem categoria. Escolhida: só as revisões; o ADR novo nasce na fatia que criar a Association ou o Group.
- **Pontos da 19.2 que esperam o mantenedor**, pela recomendada: a própria impressão (D25, perguntada às 21:27), os papéis e as escalas oferecidos, o teto de 60 folhas e o prazo de 15 s da medida, a impressão do desenho publicado mesmo com blocos arrastados na tela da execução, e a simulação sem a impressão.

#### Friday (24/12 21:58): commits, envio e PR #233 em rascunho (fatias 6.1 e 19.2)

- **Commits** (10 sobre a `origin/main` em `47b15f342`), pela trava: `945b4839` (registros e pedidos), `e9a34cba` `feat(backoffice)`, `9cd75619` `test(process-document)` e `15c9345b` `test(backoffice-e2e)` da fatia 6.1; `e5a9712b` `feat(backoffice)` e `2541a29c` `test(backoffice-e2e)` da fatia 19.2; `9440b0a1` `docs(backoffice)`, `dad9cefc` `docs(backoffice-e2e)`, `0eb3c09b` `docs(docs)` (ADRs 0016 e 0017) e `e1f86611` `docs(docs)` (relatório, listas de requisitos, plano e retornos).
- **Envio** (21:57): `git push -u origin feat/GH-231-sequence-flow-name-and-diagram-print`, pela trava; o gancho de `lint` e `typecheck` passou.
- **PR**: [#233](https://github.com/mateusmacedo/process-platform/pull/233), em rascunho, pelo `pr-create.mjs` depois do `--dry-run`: `feat(backoffice): [GH-231] keep the sequence flow name and print the diagram in sheets`, com `Closes #231` e `Closes #232`, milestone "13 Catálogo de nós BPMN".
- **Um PR para as duas issues**. Opções: um PR por fatia; ou um só, com a chave da principal na branch e no título e um `Closes` por issue, como a rule `github-tracking` prevê para issues da mesma frente. Escolhida: um só; as duas são do painel e saíram juntas.
- **Agentes**: `fatia-6-1` e `fatia-19-2` ficam parados até a esteira ficar verde, para a rodada única de correções, e são encerrados em seguida.

#### Friday (24/12 22:13): primeira rodada da esteira do PR #233 e a rodada única de correções

- **Resultado** (commit `e1f86611`): 10 checks verdes, inclusive `Checks` (os testes de unidade do painel e do `process-document` e o build), e dois vermelhos, os dois na fatia 19.2.
- **`E2E`**: 406 passaram e 1 falhou, nas três tentativas: `process-runs.spec.ts:68` ("no diagrama, organizar separa os blocos, o selecionado mostra os registros da etapa e arrastar só arruma a tela"), um teste que já existia. O clique no bloco "Preencher o pedido" esgota o tempo porque um texto da área de ferramentas do diagrama (`.process-run-viewer__tools`) intercepta o clique: a área passou a cobrir o bloco depois que a entrada "Imprimir" entrou nela. Os e2e novos das duas fatias passaram.
- **`Análise`**: quality gate `OK`, notas novas em A, cobertura nova de 99,03%, duplicação nova de 0%, e 2 achados abertos: `typescript:S7761` em `processos/print/measure-level.ts:62` (usar `.dataset` no lugar de `getAttribute`) e `typescript:S7776` em `processos/print/print-page.tsx:24` (a lista `LATERAL_SIDES` deve ser um `Set`).
- **Opções**: corrigir na sessão; ou devolver ao agente da fatia, que ainda tem o contexto. Escolhida: devolver ao `fatia-19-2`, numa rodada só, às 22:13, com o registro do Playwright e os dois achados, pedindo a correção no produto, sem mexer no teste, e a busca dos mesmos dois padrões nos outros arquivos dele. Liberados para ele, só no trecho da área de ferramentas: `processos/viewer/run-levels.tsx` e `scss/_process-viewer.scss` (nenhum dos dois na lista da jarvis).
- **Agente `fatia-6-1` encerrado** (22:13): nenhuma falha da esteira é da fatia 6.1.

#### Friday (24/12 22:21): volta da rodada da esteira do PR #233 (decisões do agente e validação)

Origem: retorno do agente `fatia-19-2`, seção 10 (`plans/backend/13-levantamento/retornos/friday-232-fatia-19-2.md`), 22:18.

- **Causa do e2e, pela leitura do agente**: a área de ferramentas não cobre o canvas. Na janela do teste (1280 x 720), o canvas do diagrama da execução ocupa a altura que sobra, sem mínimo, e tinha cerca de 144 px. O PR tirou altura em dois lugares: a linha própria do "Imprimir" (fatia 19.2, cerca de 39 px) e o item "Caminho padrão" na legenda, que passou de 3 para 4 linhas (fatia 6.1, cerca de 22 px). Com cerca de 83 px, o desenho não cabe nem no menor zoom, e o bloco "Preencher o pedido" fica cortado para fora; no ponto do clique estava a barra. A conta é estimativa do agente, pelas regras de estilo; quem confirma é o e2e na esteira.
- **Decisão do agente (D16): como a entrada deixa de tirar altura**. Opções: A, o "Imprimir" na linha do "Organizar" e do "Voltar ao desenho", com o texto de ajuda encolhendo ao lado; B, na mesma linha, sem mexer no texto, que cairia para outra linha; C, a barra deixar passar o clique, que não resolve, porque o bloco está fora da área visível; D, altura mínima no canvas, que muda a rolagem da página e estava fora do trecho liberado. Escolhida: A; a barra fica com a altura de antes do PR, e o canvas, com cerca de 122 px.
- **Sonar**: `measure-level.ts` lê `edge.dataset.id`; `LATERAL_SIDES` virou `Set`, e o mesmo padrão com `edgeIds.includes`, em `print-page.tsx` e `print-plan.ts`, virou a função `sheetEdges()`, com `Set` e teste. Conferido por busca: nenhum `getAttribute('data-...')` nem `includes` em `processos/print/`.
- **Validação da sessão** (22:19 a 22:20): `pnpm format` sem apontamento; `tsc` do painel e do e2e sem erro; nenhum erro de tipo novo nos testes; `biome lint`; `affected -t lint`; e, por serem os arquivos que a rodada mudou, os testes `process-run-viewer.spec.tsx`, `print-plan.spec.ts` e `print-dialog.spec.tsx` rodados na máquina (passaram).
- **Achado para depois (não é desta fatia)**: a 1280 x 720 o diagrama da execução tem pouco mais de 100 px de altura, e já era assim antes do PR; qualquer linha nova acima dele, inclusive uma quebra da legenda, volta a esconder blocos. O agente recomenda uma altura mínima para o canvas a partir de 992 px. `process-subprocess.spec.ts:85` e `process-run-access.spec.ts:201` usam a mesma janela e têm o mesmo risco. Vai ao mantenedor como achado, para virar issue.
