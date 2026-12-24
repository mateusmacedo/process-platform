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
