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
