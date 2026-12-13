# Entrega 05: relatório de decisões

Relatório pedido pelo mantenedor em 12/12/2026, às 10:31: a entrega 05 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. Os horários com "~" foram corrigidos às 10:53: as entradas tinham horários estimados à frente do relógio; a ordem das entradas é a ordem real das escolhas. O progresso de cada passo fica no [plano da entrega](./05-paralelismo-capacidade-colecoes.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                                                                     | Escolha                                                                                                    |
| ----------- | --------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| 12/12 10:28 | Os dois achados do SonarCloud e o relatório da 04 depois do merge do PR #34 | Ficam sem commit e entram no commit da branch desta entrega (decisão registrada no relatório da 04)        |
| 12/12 10:31 | Como conduzir a entrega 05                                                  | "Seguir até finalizar a entrega adotando os caminhos recomendados", registrando tudo neste arquivo         |
| 12/12 10:31 | Pendências que bloqueiam a 05                                               | Trazidas com a recomendação e decididas por ela (a delegação acima), cada uma com a entrada própria abaixo |
| 12/12 21:34 | Commit, push, PR e merge da entrega                                         | "Segue até fechar a entrega, com merge na main"                                                            |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                           | Escolha                                                                                                                                    |
| ----- | ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| 05.1  | P25: ligação de volta não declarada | A publicação recusa o ciclo que não passa por um bloco Laço e sugere a correção; versões já publicadas seguem executáveis (entrada abaixo) |
| 05.1  | P26: tipo de dado lista nas etapas  | Lista de valores de um tipo simples (texto, número ou data), com até 100 itens, por ADR novo que amplia o ADR 0019 (entrada abaixo)        |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (12/12 10:33): qual entrega executar

- **Questão**: o pedido diz "Execute a entrega 04 (plans/backend/05-paralelismo-capacidade-colecoes.md)". O número e o arquivo apontam para entregas diferentes.
- **Opções**: 1) executar a 05, a do arquivo citado: ganha a entrega seguinte pela ordem, a que o handoff e o índice indicam; perde nada, se o "04" for engano de digitação. 2) parar e perguntar: ganha a certeza; perde o tempo de uma volta, contra a delegação do mantenedor ("seguir até finalizar").
- **Escolhida**: 1.
- **Por quê**: a 04 está concluída e integrada (PR #34, `b317869d`; issue #7 fechada), o caminho do arquivo é explícito e o índice marca a 05 como a próxima. Não há trabalho da 04 a fazer.
- **Fonte**: `plans/backend/README.md` (tabela de entregas e Registro de 12/12); `git log --oneline -3`; handoff da sessão anterior.

### Início (12/12 10:33): onde trabalhar e nome da branch

- **Questão**: o checkout principal está na `main` atualizada com 4 alterações sem commit que, por decisão do mantenedor, entram no commit desta entrega; a worktree da #33 segue separada.
- **Opções**: 1) branch nova a partir da `main` no checkout principal, levando as 4 alterações: ganha `node_modules`, caches do Gradle, `.env` e Floci já prontos, como na 04; perde nada. 2) worktree nova: ganha isolamento; perde a instalação de dependências e os caches, e as 4 alterações teriam de ser copiadas.
- **Escolhida**: 1, com a branch `feat/GH-8-parallelism-capacity-collections`.
- **Por quê**: mesmo critério da 04 (relatório da 04, "Início: onde ficam as alterações sem commit da #33"); o nome segue `tipo/GH-<n>-descricao-curta` do `AGENTS.md` da raiz, em inglês como as branches anteriores (`feat/GH-7-human-tasks`).
- **Fonte**: `git status --short`, `git worktree list` às 10:32.

### Início (12/12 10:33): datas da #8 no Project com o começo três dias antes

- **Questão**: o Project 6 tem a #8 com início em 15/12 e fim previsto em 16/12; o trabalho começa em 12/12, às 10:33.
- **Opções**: 1) manter as datas e anotar o começo real no Registro: ganha o cronograma aprovado pelo mantenedor, sem status update de mudança; perde a data de início real no Project. 2) mudar o início da #8 para 12/12: ganha o Project fiel; perde: antecipar é mudança de cronograma, que nas outras entregas foi decisão do mantenedor.
- **Escolhida**: 1.
- **Por quê**: o mesmo critério da 03 e da 04 (relatório da 04, "datas da #7 no Project"); se a 05 fechar antes, o status update de fechamento diz isso.
- **Fonte**: `gh project item-list 6` às 10:32 (#8: `Todo`, P2, estimativa 8, de 15/12 a 16/12).

### 05.1 (12/12 10:36): como levantar o estado real para realinhar o plano

- **Questão**: o plano foi escrito para o serviço único `workflow` e para o Step Functions (`Map`, `Choice`, `workflow-core`); a reescrita para os serviços `board`, `process`, `run` e `task` e para o Temporal precisa do estado real do código em três frentes (capacidade, coleções e laço, telas).
- **Opções**: 1) três agentes de inventário somente leitura em paralelo, um por frente, cada um gravando o inventário no scratchpad: ganha tempo e deixa o contexto principal limpo; perde: o resumo de cada agente pode omitir detalhe, conferido depois no arquivo dele. 2) levantar tudo no contexto principal: ganha leitura direta; perde contexto para os 15 passos e tempo.
- **Escolhida**: 1, com 3 agentes (o teto da rule `agent-orchestration`), sem edição nem validação, e a máquina sob carga do Serena indexando.
- **Por quê**: a 04 fez o mesmo no 04.1 (inventário antes de reescrever o plano); leitura não disputa arquivo nem memória de validação.
- **Fonte**: rule `agent-orchestration`; `uptime` e `free -m` às 10:32 (carga 7,48, 2,6 GB disponíveis, por causa do JDTLS do Serena).

### 05.1 (12/12 10:46): fonte ausente, a proposta do programa

- **Questão**: o plano cita a proposta (seções 1, 3, 5 e 9) como fonte do estado "aguardando vaga", da carga da coluna disputada e do roteiro da entrega 2; o retorno do inventário de capacidade diz que o arquivo não existe.
- **Opções**: 1) seguir com o que o plano 05 e os demais planos transcrevem da proposta, os ADRs e o código, e levar o achado ao mantenedor no fechamento: ganha nada parado; perde os números de carga e o texto da seção 3, que nenhum plano copiou. 2) parar e pedir o arquivo: perde a delegação ("seguir até finalizar") e repete a pergunta que a 03 já respondeu com a opção 1.
- **Escolhida**: 1. O roteiro da entrega 2 vira o do próprio plano ("os dois ramos do exemplo rodam, a revisão abre uma vez depois de ambos, a coluna cheia faz o cartão mostrar aguardando vaga, a vaga liberada faz o processo avançar uma vez, e a disputa pela última vaga respeita o limite"); a medida de carga usa o `FlociConcurrencyTest` do `board` como referência, em vez de números da proposta.
- **Por quê**: mesmo caminho da 03 (relatório da 03, C1 do 03.7); as fontes que existem cobrem o comportamento pedido.
- **Fonte**: retorno do inventário de capacidade (seção 0, item 1; `ls docs/proposals`, `git log --all -- 'docs/proposals/*'`), lido às 10:43; relatório da 03, linhas 885 a 899.

### 05.1 (12/12 ~10:47): P25, ligação de volta não declarada

- **Questão**: a validação aceita hoje ligação de volta desde que o ciclo alcance um Fim (só `no-exit` e `loops-back` barram); o teto de 1000 do interpretador (`RunSettle.AUTOMATIC_STEP_LIMIT`) é de passos automáticos por avanço, e um laço que passa por etapa humana não tem limite nenhum. A P25 decide o que a publicação faz com a ligação de volta que não foi declarada como laço.
- **Opções**: 1) (recomendada no índice) a publicação recusa o ciclo que não passa por um laço declarado, com a correção sugerida na mensagem: ganha limite explícito em todo retrabalho e saída por esgotamento desenhada; perde: o demo `validation-parity/demo-4-v1.json` e 3 fixtures com ciclo passam a dar erro e precisam do bloco novo, e quem desenha aprende um bloco a mais. 2) aceitar com limite padrão de 1000: ganha compatibilidade com os desenhos atuais; perde: exigiria um contador de iterações novo no estado de qualquer forma (o 1000 atual não conta iterações), sem saída por esgotamento desenhada, e o limite fica implícito.
- **Escolhida**: 1, com o laço declarado como **bloco** `loop` ("Laço"): entrada múltipla, campo obrigatório `maxPasses` (de 1 a 100) e duas portas, `next` ("Repetir") e `exhausted` ("Limite atingido"). A regra nova `undeclared-loop` (erro, na ligação que fecha o ciclo) aponta todo ciclo do grafo sem bloco Laço; quando o destino é uma Convergência, a mensagem sugere trocá-la por um Laço. As versões publicadas antes seguem executáveis (são imutáveis, ADR 0039), com o teto de 1000 passos automáticos mantido.
- **Por quê**: é a recomendação do índice e do plano, e o plano já aceitou o custo ("grafos antigos com ligação de volta deixam de publicar; a mensagem do erro indica a correção"). O bloco, em vez de uma marca na ligação, cabe no catálogo, na validação por nó, na marca do diagrama e na paleta do painel sem modelo novo de ligação (o inventário do painel mostra que `readEdge` é lista branca e perderia a configuração).
- **Fonte**: retorno do inventário de coleções (seções 2, 3 e 8, itens 3 e 4), lido às 10:46; `plans/backend/README.md`, linha 107; plano 05, "Riscos".

### 05.1 (12/12 ~10:47): P26, tipo de dado lista

- **Questão**: os valores das etapas são só `Double|Boolean|String` no motor, e o contrato `task.decided.v1` proíbe lista (há exemplo inválido `values-as-list.json`); o "para cada" precisa de uma fonte de lista.
- **Opções**: 1) (recomendada) lista de valores de um tipo simples, com tamanho máximo, por ADR novo que amplia o ADR 0019: ganha a fonte do "para cada" e as macros da CEL (`size`, `in`, `exists`, `all`, `filter`), que a biblioteca já traz; perde: muda os 4 enums Java, 2 esquemas de evento, o OpenAPI do `task` e 5 arquivos do painel. 2) lista de objetos com campos: ganha mais poder; perde: objeto aninhado, que o contrato também proíbe (`value-as-object.json`), formulário de tabela no painel e o dobro da mudança.
- **Escolhida**: 1. Tipo de campo `list` com `itemType` (`text`, `number` ou `date`) e até 100 itens (cada texto com o limite do campo de texto); o campo vazio continua ausente.
- **Por quê**: o gatilho de revisão do ADR 0019 já prevê "a necessidade de listas", e o ADR 0035 tem o precedente de "lista de valores" com teto; o "para cada" só precisa de uma lista de valores simples, e os resultados dele cabem como listas de valores simples (entrada seguinte).
- **Fonte**: retorno do inventário de coleções (seção 4 e anexo), lido às 10:46; ADR 0019 (gatilho de revisão); `plans/backend/README.md`, linha 108.

### 05.1 (12/12 ~10:47): o que é o "para cada" sem o Step Functions

- **Questão**: o plano descreve o "para cada" como `Map` com `MaxConcurrency` do Step Functions; o motor é o Temporal com o interpretador puro (ADR 0039), sem executor de atividade até a 07 (a etapa automatizada é concluída por pessoa, P07).
- **Opções**: 1) bloco `for-each` ("Para cada") que abre **uma atividade por item** da lista, como a tarefa automatizada de hoje (concluída por pessoa até a 07), com no máximo `maxConcurrency` (1 a 10) itens abertos ao mesmo tempo, uma ficha (`activationId`) por item, e os resultados gravados por campo como listas alinhadas à fonte (`etapas.<bloco>.<campo>` é a lista dos valores de cada item, na ordem da fonte): ganha o que o plano pede ("atividade por item; resultados por chave") com o modelo de dados da P26 e sem endereço novo de etapa; perde o corpo com várias etapas por item. 2) subprocesso por item (o corpo é um canvas interno rodado N vezes): ganha poder; perde: endereço de etapa por item em todo o interpretador, na projeção, no diagrama e no painel, muito além do tamanho da entrega. 3) usar primitivas do Temporal (`Async`, workflow filho): perde a simulação, que usa o mesmo interpretador puro (ADR 0039).
- **Escolhida**: 1, com o teto e o progresso no `RunState` puro (fichas por item e uma fila do que falta), o item (`index` e `value`) levado na ativação, no `task.dispatched.v1` (campo opcional) e no `GET .../runs/{runId}`; lista vazia sai direto pela saída.
- **Por quê**: cabe no interpretador puro, que a simulação e o workflow compartilham (ADR 0039), e no limite de 2.000 ações pendentes do Temporal com folga (teto 10); o ADR 0029 já previa o teto de concorrência como "código nosso".
- **Fonte**: retorno do inventário de coleções (seções 3, 5, 6 e 8, itens 2, 5, 7 e 9), lido às 10:46; `docs/adr/0029-*`, `docs/adr/0039-*`.

### 05.1 (12/12 ~10:48): onde mora a espera por vaga e o que o painel mostra

- **Questão**: o plano põe `CapacityWait` com `activationId` e quer o `GET .../runs/{runId}` mostrando "aguardando capacidade" com ocupação e limite; o `board` não conhece a ativação (o `card.milestone-requested.v1` não a leva) e o ADR 0040 proíbe o `run` e o `board` de se consultarem, então o `run` não sabe ocupação nem limite.
- **Opções**: 1) a espera mora só no `board` (item da espera na partição do quadro e um resumo `capacityWait` no cartão, com coluna, marco, desde quando, prazo e estado), correlacionada por `(runId, marco)` e pelo `eventId` do pedido; o `run` continua com a ativação `waiting: milestone`, e o painel compõe o estado "aguardando vaga" com o cartão e as colunas do `board`: ganha nenhuma mensagem nova entre serviços e nenhuma mudança no ADR 0040; perde o diagrama da execução sem a palavra "vaga" (mostra a etapa em espera do marco). 2) mensagem nova `board → run` ("marco na fila") e um terceiro `waiting` no `run`: ganha a execução ciente da vaga; perde contrato novo, regra nova no barramento (Terraform L2) e ainda sem ocupação e limite no `run`.
- **Escolhida**: 1.
- **Por quê**: quem tem coluna, ocupação e limite é o `board`; a face do cartão já lê o `board` (`card.run`), e o detalhe da execução já é composto no painel. O plano deixa de prometer a capacidade no `GET .../runs/{runId}`.
- **Fonte**: retorno do inventário de capacidade (seções 2.1, 2.3 e 5, itens 3, 9 e 15), lido às 10:43; retorno do inventário do painel (item 4), lido às 10:42; `docs/adr/0040-*` ("Consultas sem ciclo").

### 05.1 (12/12 ~10:48): a opção do vínculo e o que ela cobre

- **Questão**: valores, padrão e alcance de `onAutomatedMoveAtCapacity`.
- **Opções**: 1) `wait` ou `exceed`; ausente no pedido e nas versões já gravadas vale `exceed` (o comportamento da 03); o painel propõe `wait` no vínculo novo; vale só para o movimento por marco e só para o limite rígido (o flexível continua aceitando acima do limite); as políticas `FollowDoneChildren`, `CloseCardRun` e `FinishDelegatedCard` continuam recusando: ganha compatibilidade sem migrar dado e o "voltar atrás" do plano; perde o padrão `wait` para quem chama a API sem o campo. 2) `wait` obrigatório no pedido: perde a compatibilidade dos clientes e das versões gravadas. 3) estender às três políticas: perde: elas recusam por regra do quadro, e a espera delas não tem quem responda (não há execução aguardando).
- **Escolhida**: 1.
- **Por quê**: o `PUT` do vínculo substitui a versão inteira, e as versões gravadas não têm o campo; `exceed` como ausência mantém o que existe, e o painel, que é quem opera o vínculo, já entra com `wait`.
- **Fonte**: retorno do inventário de capacidade (seções 1.1 a 1.3 e 5, itens 4 e 5), lido às 10:43; retorno do inventário do painel (item 7).

### 05.1 (12/12 ~10:48): prazo da espera, quem mede e o que acontece

- **Questão**: o plano pede "prazo vencido: falha visível no cartão com ação de tentar de novo"; o workflow espera o marco sem prazo, e a recusa faz o processo seguir sem mover o cartão.
- **Opções**: 1) o reconciliador do `board` mede o prazo (configuração do serviço, 24 horas por padrão) e marca a espera como vencida: ela sai da fila, o cartão mostra a falha com "Tentar de novo" (comando novo `POST .../cards/{cardId}/capacity-retries`, com `boards:update`, a mesma permissão de mover o cartão), que põe a espera de novo no fim da fila com prazo novo; o processo continua esperando o marco: ganha exatamente o que o plano pede, sem tocar no workflow; perde uma rota nova (o plano dizia "nenhuma") e a execução parada até alguém agir ou cancelar. 2) no vencimento, o `board` responde `refused` com motivo `capacity_timeout`: ganha o processo seguindo sozinho; perde a "ação de tentar de novo" (o processo já passou do marco). 3) o workflow mede o prazo: perde: versão nova do workflow só para isso e o `board` sem saber da desistência.
- **Escolhida**: 1. O prazo fica na configuração do serviço, e não no vínculo, porque o plano só lista a opção do vínculo.
- **Por quê**: segue o plano; a intervenção definida na vencida é da 06, e cancelar a execução continua possível (o `run.closed.v1` desfaz a espera). Arquivar o cartão ou remover a coluna com espera aberta respondem `refused` (`card_archived`, `column_removed`), como o marco já faz.
- **Fonte**: plano 05 ("Retentativa", "Fora de escopo"); retorno do inventário de capacidade (seções 2.1, 2.2 e 5, item 7), lido às 10:43; `BoardPermission.java` (`MoveCard` exige `boards:update`), conferido às ~10:48.

### 05.1 (12/12 ~10:48): a espera do marco não pode travar o workflow

- **Questão**: `awaitAnswer` espera a resposta do marco dentro do laço principal do workflow; com uma espera por vaga, que pode durar horas, os outros ramos ficam sem decisão, pausa e vencimento.
- **Opções**: 1) o workflow estaciona o resto do passo (o segmento depois do marco) e volta ao laço; a resposta entra na fila do laço como os demais acontecimentos e projeta o segmento estacionado; o código novo fica atrás de `Workflow.getVersion`, e um histórico com marco é gravado para o replay: ganha ramos livres durante a espera; perde uma mudança no workflow com versão nova do worker. 2) manter o bloqueio: perde o "os dois ramos rodam" do roteiro da entrega 2 e os vencimentos da 04 enquanto houver espera.
- **Escolhida**: 1, com a resposta casada pelo marco, na ordem das esperas (dois ramos no mesmo marco recebem as respostas na ordem), sem mudar os contratos.
- **Por quê**: o roteiro da entrega 2 exige ramos paralelos com uma coluna cheia; o versionamento segue o precedente da 04 (`deadline-timers`).
- **Fonte**: `InterpreterWorkflow.java`, linhas 117 a 146 e 353 a 545, lido às 10:50; retorno do inventário de capacidade (seção 2.2 e item 16 da seção 5).

### 05.1 (12/12 ~10:48): retentativa na liberação e reconciliador

- **Questão**: por onde o `board` sabe que uma vaga abriu e como recupera o aviso perdido.
- **Opções**: 1) pela função `stream` do `board-consumer`, que já lê o stream da tabela (`card.moved.v1` com origem diferente do destino, `card.archived.v1`, inclusive dos descendentes, e `column.wip-limit-set.v1` e `column.wip-limit-removed.v1`), tentando a espera mais antiga da coluna, uma por vaga, com a condição de revisão da coluna; falha por disputa não trava o lote (fica para o reconciliador); reconciliador agendado (`rate(1 minute)`, como a `sweep`) que tenta as esperas com vaga e vence as de prazo passado: ganha nenhum recurso novo de Terraform; perde nada. 2) pela fila de eventos: perde: `card.moved.v1` não tem regra no barramento e precisaria de Terraform L2.
- **Escolhida**: 1.
- **Por quê**: o plano pede "sem recurso novo de Terraform", e a P12 (aplicação separada para gatilhos que não são HTTP) já está aplicada no `board-consumer`.
- **Fonte**: retorno do inventário de capacidade (seções 1.4, 1.5 e 5, itens 6 e 11), lido às 10:43.

### 05.1 (12/12 ~10:48): ordem dos passos

- **Questão**: como ordenar as três frentes (espera por vaga, lista e "para cada", laço).
- **Opções**: 1) um recurso por vez, de ponta a ponta (serviços, BFF e tela), na ordem espera por vaga, lista, laço, "para cada", com o e2e e a conferência pela tela no fim: ganha cada recurso operável ao fim do bloco dele (rule `frontend-delivery`, "um recurso por vez"); perde o paralelo entre frentes. 2) todos os serviços primeiro, as telas depois: proibido pela rule `frontend-delivery`.
- **Escolhida**: 1; dentro de um recurso, agentes em paralelo só em projetos diferentes (rule `agent-orchestration`).
- **Por quê**: as rules citadas; o "para cada" depende do tipo lista, por isso vem depois dele.
- **Fonte**: `.agents/rules/frontend-delivery.md` ("Construção"), `.agents/rules/agent-orchestration.md`.

### 05.2 a 05.5 (12/12 10:52): como executar a espera por vaga no backend

- **Questão**: os passos 05.2 a 05.4 mexem só no `board` (núcleo, persistência, API e consumidor) e o 05.5 só no `run-worker`; os dois blocos não dividem arquivo.
- **Opções**: 1) dois agentes em paralelo, um com `apps/backend/board/**` e `packages/board-persistence/**`, outro com `apps/backend/run/worker/**`, cada um rodando uma vez, no fim, só os testes dos projetos que mudou, pela trava única (`flock` no scratchpad) e pelo `heavy-run`; o ADR 0042 escrito antes, pelo orquestrador, como contrato do desenho: ganha tempo sem disputa de arquivo nem de memória; perde: o orquestrador confere dois retornos. 2) um agente só, em sequência: perde o paralelo sem ganho, porque os arquivos não se cruzam. 3) tudo no contexto principal: perde contexto para os passos seguintes.
- **Escolhida**: 1, com 2 agentes (abaixo do teto de 3).
- **Por quê**: rule `agent-orchestration` (listas exclusivas de arquivos, validação única por agente, trava única); a 04 usou o mesmo arranjo.
- **Fonte**: `.agents/rules/agent-orchestration.md`; plano 05, passos 05.2 a 05.5; ADR 0042.

### 05.5: escolhas do agente do `run-worker`, lidas às 11:14

Origem: retorno do agente do 05.5 (espera do marco sem travar o workflow), em `/tmp/claude-1000/s/461880456410/scratchpad/05-5-retorno.md`, com o texto completo de cada escolha (D1 a D15). As escolhas foram adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **D1. Onde chamar o `Workflow.getVersion("milestone-parking")`**: opções: 1) uma vez no começo da execução (marcador em toda execução, mesmo sem marco); 2) no ponto do marco, como o precedente `deadline-timers`, guardando o modo num campo que o sinal lê; 3) também no sinal (marcador no lugar errado se uma resposta chegar antes de qualquer marco). Escolhida: 2. Por quê: marcador só onde o comando muda, mesmo padrão do precedente. Fonte: `InterpreterWorkflow.java` (`DEADLINE_TIMERS`); javadoc do `getVersion` pelo Context7.
- **D2. Gravar também um histórico do código antigo (bloqueante)**: opções: 1) gravar só o histórico novo (o ramo `DEFAULT_VERSION` fica sem prova de replay); 2) gravar `milestone-blocking.json` com o código intacto e depois `milestone-parking.json`. Escolhida: 2. Por quê: é a prova executável de que, sem a versão nova, o caminho antigo continua idêntico. Fonte: `scratchpad/record-old.log`.
- **D3. Onde mora o cenário que grava o histórico de marco**: opções: 1) estender a equivalência (não cobre decisão durante a espera); 2) um teste do `InterpreterWorkflowTest` que funciona nos dois modos, com o `recordHistory` movido para o `WorkflowRig`. Escolhida: 2. Por quê: o mesmo cenário grava o histórico antigo e o novo. Fonte: `SimulationEquivalenceTest.java`, `WorkflowRig.java`.
- **D4. Resposta que chega com a execução pausada**: opções: 1) aplicar na hora, como o código bloqueante já fazia (uma tarefa pode nascer durante a pausa, com a decisão recusada até a retomada); 2) segurar até a retomada (antecipa a "pausa em ponto seguro" da 06). Escolhida: 1. Por quê: a pausa hoje só bloqueia decisões, e a resposta confirma um fato que já aconteceu no `board`. Fonte: teste `anAnswerThatArrivesWhilePausedIsAppliedRightAway`.
- **D5. Execução cancelada com resto estacionado**: opções: 1) descartar o resto (o encerramento zera as ativações, e o `run.closed.v1` desfaz a espera no `board`); 2) projetar um "marco cancelado" (efeito novo no `run-core`). Escolhida: 1. Fonte: `ProcessRun.java` (`close`); teste `cancellingWhileTheMilestoneWaitsDropsTheParkedRest`.
- **D6. O que a consulta `view` mostra durante a espera**: opções: 1) nada muda; 2) campo novo com as esperas. Escolhida: 1. Por quê: o único consumidor lê só `paused()`; a espera já está na projeção (`waiting = milestone`). Fonte: `TemporalExecutionEngine.java` (`stateOf`).
- **D7. Resposta sem espera estacionada daquele marco**: opções: 1) descartar com aviso no log; 2) guardar para uma espera futura (resolveria a próxima volta do marco com dado velho). Escolhida: 1. Fonte: teste `aRepeatedOrUnmatchedAnswerDoesNotProject`.
- **D8. Marco no Fim**: opções: 1) o laço continua enquanto o encerramento está estacionado (`closingParked`); 2) projetar o encerramento sem esperar (muda a ordem dos fatos no cartão). Escolhida: 1. Fonte: `RunFlow.java` (`ProcessFinished` é o último efeito); teste `aMilestoneOnTheEndHoldsTheClosingUntilTheAnswer`.
- **D9. Execução encerrada por outro caminho com resto estacionado**: opções: 1) abandonar o resto com aviso no log; 2) segurar o encerramento até todas as respostas. Escolhida: 1. Por quê: o encerramento avisa o `board`, que desfaz a espera. Fonte: teste `aRunThatEndsByAnotherPathLeavesTheParkedRestUnprojected`.
- **D10. Teste que usava a trava do marco para segurar o laço**: opções: 1) segurar o laço pela atividade de estado do motor (`holdResults`), sem mudar o que o teste afirma; 2) apagar o teste. Escolhida: 1. Fonte: `InterpreterWorkflowTest` (`aDecisionThatArrivesAfterAnotherResolvedTheStepIsRejected`).
- **D11. Decisão para etapa estacionada (aberta, não despachada)**: opções: 1) validador inalterado; 2) recusar. Escolhida: 1. Por quê: a etapa não despachada não tem tarefa, e nenhuma decisão legítima a alcança. Fonte: `validateDecide`.
- **D12. O que fica estacionado**: opções: 1) todo o resto do passo depois do marco, inclusive efeitos de outro ramo aberto no mesmo passo, como diz o ADR 0042; 2) separar por ramo (o interpretador não diz a que ramo cada efeito pertence). Escolhida: 1. Fonte: ADR 0042; `RunFlow.java` (chegadas em fila).
- **D13. Prazo da etapa despachada do resto estacionado**: opções: 1) calculado no despacho real; 2) contado desde o passo do marco. Escolhida: 1. Por quê: o prazo é da tarefa, que só existe a partir do despacho, como antes. Fonte: `InterpreterWorkflow.dispatch`.
- **D14. Gravar o histórico novo sem regravar os antigos**: opções: 1) rodar todo o teste com `RECORD_HISTORIES` (regravaria os 3 antigos); 2) só o cenário de marco, com `--tests`. Escolhida: 2. Fonte: README do worker.
- **D15. Correção do teste reescrito depois da falha na validação**: opções: 1) grafo com uma etapa a mais, para a execução seguir aberta como no teste original; 2) mudar o laço para recusar a decisão que sobra na fila depois do encerramento (comportamento novo). Escolhida: 1; o teste rodou de novo e passou. Fonte: `scratchpad/validate-05-5.log` e `validate-05-5-rerun.log`.

### 05.5 (11:14): o limite da D12, aceito e documentado

- **Questão**: com a D12, num passo que abre dois ramos ao mesmo tempo (abertura paralela), se o primeiro ramo chega a um marco cuja coluna está cheia, a etapa do segundo ramo, aberta no mesmo passo, só é despachada depois da vaga. O critério de aceite diz que um ramo esperando vaga não impede o outro.
- **Opções**: 1) aceitar o limite e documentá-lo no ADR 0042 e no plano: o outro ramo segue livre quando já foi despachado num passo anterior (o caso do exemplo, com o marco na revisão depois da junção); o marco num ramo paralelo é raro, porque o cartão fica numa coluna só; ganha um workflow simples no ponto mais sensível ao replay; perde o caso do marco logo depois da abertura paralela. 2) separar o resto por alcance no grafo (estacionar só o que o marco alcança): ganha o caso raro; perde: regra de alcance entre níveis de subprocesso no workflow, mais um ponto de não determinismo a provar. 3) marcar no interpretador a que ramo cada efeito pertence: perde: mudança no `process-graph` e nos efeitos, que a 05.10 e a 05.11 também mudam.
- **Escolhida**: 1. O critério de aceite do plano passa a dizer "um ramo esperando vaga não impede o outro ramo já despachado".
- **Por quê**: o roteiro da entrega 2 põe o marco na revisão, depois da junção; código chato no workflow, que precisa ser reproduzível.
- **Fonte**: retorno do 05.5 (D12); `RunFlow.java` (`arrive`, `nextArrival`, fila de chegadas), lido às 11:14.

### 05.2 (11:14): ordem das respostas e cartão que já espera vaga

- **Questão**: o retorno do 05.5 avisa que o workflow casa as respostas do mesmo marco na ordem dos pedidos; e o `board` pode receber um pedido de marco para um cartão que já tem espera aberta (outro marco ou o mesmo marco de outro ramo).
- **Opções**: 1) o pedido novo fica atrás da espera existente e é respondido depois dela, na ordem de chegada: ganha a ordem que o workflow espera e o cartão nunca pula um marco pedido antes; perde: um marco que caberia agora espera o anterior. 2) o pedido novo é aplicado na hora se a coluna dele tem vaga: ganha rapidez; perde a ordem das respostas do mesmo marco e pode levar o cartão para a coluna de um marco posterior antes do anterior. 3) recusar o pedido novo: perde o marco sem motivo para quem desenhou.
- **Escolhida**: 1, como recomendação mandada ao agente do `board` (que registra a implementação no retorno dele).
- **Por quê**: a ordem dos marcos é a ordem do processo; a FIFO do workflow (D1 a D12 do 05.5) depende dela.
- **Fonte**: retorno do 05.5, "Pendências e avisos" (contrato com o `board`), lido às 11:14.

### 05.2 a 05.4: escolhas do agente do `board`, lidas às 11:37

Origem: retorno do agente dos passos 05.2 a 05.4, em `/tmp/claude-1000/s/461880456410/scratchpad/05-2-4-retorno.md`, com o texto completo de cada escolha (D1 a D21). As escolhas foram adotadas pelo orquestrador no momento da leitura, com a D8 e a D17 tratadas nas entradas seguintes; a recomendação de cada uma é do agente.

- **D1. Causa da resposta dada na admissão**: opções: 1) `CommandContext` ganha `causationId`, a admissão usa chave própria (`capacity-admission:<cartão>:<chegada>`) e causa igual ao `eventId` do pedido; 2) reusar o `eventId` como chave (o recibo existente barraria a gravação); 3) causa igual à chave da admissão (quebra o contrato). Escolhida: 1; o vencimento usa `capacity-expiry:...`. Fonte: `CommandRecords.java`, esquema `card.milestone-applied.v1`.
- **D2. Quadro dos fatos de limite**: opções: 1) `boardId` no corpo de `column.wip-limit-set.v1` e `column.wip-limit-removed.v1` (fatos internos, sem esquema); 2) ler a coluna pelo id (não há índice); 3) reagir ao `MODIFY` da coluna. Escolhida: 1. Fonte: `ColumnFact.java`, `packages/contracts/schemas/`.
- **D3. Consulta de todas as esperas sem Terraform**: opções: 1) o item da espera no `gsi2` sob `WS#<ws>#CAPACITYWAITS`, com `Scan` filtrado por `WAIT#`; 2) `gsi3` (a `sweep` republicaria os itens); 3) `Scan` da tabela; 4) `gsi1` (todos os cartões). Escolhida: 1. Fonte: `BoardItem.java`, `DynamoBoards.java`, `OutboxSweep.java`.
- **D4. Chave da fila**: opções: 1) `WAIT#<coluna>#<chegada em largura fixa>#<cartão>` na partição do quadro, `Query` forte ascendente com limite 1; 2) chegada em atributo, ordenada em memória. Escolhida: 1. Fonte: ADR 0042, `BoardTable.java`.
- **D5. Gravações que mexem na fila**: opções: 1) porta nova `CapacityWaits` (`oldest`, `all`, `save`, `move`, `drop`) junto da mudança do cartão, com o resumo no próprio item do cartão; 2) estender a porta `Cards`. Escolhida: 1. Fonte: `Cards.java`, `RunJson.java`.
- **D6. A mais antiga primeiro também na chegada**: opções: 1) com `wait` e limite rígido, a fila não vazia também faz esperar, mesmo com vaga; 2) só a coluna cheia faz esperar (o pedido novo passaria na frente na janela entre a saída e a admissão). Escolhida: 1. Fonte: ADR 0042, `WriteAttempts.java`.
- **D7. Coluna travada, barreiras da conclusão e coluna cheia**: opções: 1) a coluna travada recusa antes, e a coluna cheia cria a espera sem conferir as barreiras da conclusão, que são conferidas na admissão (`card_blocked` lá); 2) conferir as barreiras antes de esperar (o bloqueador pode sair durante a espera). Escolhida: 1. Fonte: `CardMove.java`, `CardMoving.java`.
- **D8. Pedido de outro marco com espera aberta**: opções: 1) o pedido novo substitui a espera, e a antiga responde `refused` com `milestone_superseded`; 2) recusar o pedido novo (`capacity_wait_pending`); 3) o mesmo pedido repetido não muda nada. Escolhida: 1 (e 3 para a repetição). Fonte: ADR 0042, `ConfirmMilestone.java`.
- **D9. Quantas esperas uma admissão leva**: opções: 1) uma transação por espera, até encher a coluna, acabar a fila ou 10 por execução; 2) uma por fato (o limite que sobe 3 vagas levaria 3 minutos). Escolhida: 1. Fonte: `StreamHandler.java` (`RECORD_TIMEOUT`).
- **D10. Arquivar e remover a coluna com espera**: opções: 1) arquivar já é barrado (`409 card_has_active_run`), e a admissão que acha a coluna removida tira a espera e responde `column_removed` (até 1 minuto, pelo reconciliador); 2) apagar as esperas na transação da remoção (até 100 ações por transação). Escolhida: 1. Fonte: `apps/backend/board/README.md`, `Column.remove`.
- **D11. A nova tentativa abre a admissão pelo stream**: opções: 1) a `stream` lê `card.capacity-wait-retried.v1`; 2) esperar o reconciliador. Escolhida: 1. Fonte: `OutboxFacts.java`.
- **D12. O que muda na nova tentativa**: opções: 1) `since` vira o instante da volta e o prazo conta dali; 2) guardar os dois instantes. Escolhida: 1. Fonte: ADR 0042.
- **D13. A rota de tentar de novo**: opções: 1) `200` com o cartão, `If-Match` opcional, `Idempotency-Key` obrigatório, `404 not_found` (o código que o serviço já usa), `409 capacity_wait_not_expired`, `412`; 2) `202` ou `201`. Escolhida: 1; o plano é corrigido de `card_not_found` para `not_found`. Fonte: `CardArchivalResource.java`, `BoardError.java`.
- **D14. Prazo na configuração**: opções: 1) `board.capacity-wait-timeout` (padrão `PT24H`, variável `CAPACITY_WAIT_TIMEOUT`) nas duas aplicações; 2) parâmetro SSM (o plano proíbe). Escolhida: 1.
- **D15. Falha da admissão no stream**: opções: 1) `conflict` e `precondition_failed` viram log e o registro segue; outra falha sobe; 2) engolir toda falha (esconderia a tabela fora do ar). Escolhida: 1. Fonte: `StreamHandler.java`.
- **D16. Item da fila sem espera no cartão**: opções: 1) a admissão apaga o item órfão com condição e segue; 2) ignorar (a fila pararia). Escolhida: 1.
- **D17. Pacote do handler agendado**: opções: 1) `adapters/in/stream`, provisório; 2) `adapters/in/schedule` (camada nova que a rule `services-java` não lista). Escolhida pelo agente: 1, provisória (entrada seguinte).
- **D18. O OpenAPI**: opções: 1) `:board:quarkusBuild` no comando de validação, para o arquivo sair do gerador; 2) editar à mão (o build reescreveria). Escolhida: 1. Fonte: `apps/backend/board/README.md`.
- **D19. Resultado do `ApplyMilestone` quando a espera começa**: opções: 1) `APPLIED` com o detalhe "waiting for a slot in the column"; 2) `Kind.WAITING` novo. Escolhida: 1. Fonte: `Handling.java`.
- **D20. Pedido repetido com espera aberta e recibo vencido**: opções: 1) conferir se o cartão já espera aquele `eventId` e responder `ignored`; 2) confiar só no recibo de 24 horas (a espera pode durar mais). Escolhida: 1. Fonte: `CommandRecords.RECEIPT_LIFETIME`.
- **D21. Repetir a validação depois da falha de compilação**: opções: 1) o mesmo comando, com `--continue`; 2) projeto a projeto. Escolhida: 1. Fonte: `validate-05-2-4.log`.

### 05.2 (11:37): a D8 no lugar da recomendação mandada ao agente

- **Questão**: às 11:16 o orquestrador recomendou que o pedido novo ficasse atrás da espera aberta; o agente terminou antes de ler a mensagem e implementou a substituição (D8).
- **Opções**: 1) adotar a D8: o pedido de outro marco substitui a espera, e a antiga responde `refused` (`milestone_superseded`) antes da nova, na mesma transação: ganha as respostas na ordem dos pedidos (o que a FIFO do workflow exige) e o cartão no marco mais recente, com um só resumo de espera por cartão; perde o marco antigo (o ramo dele segue sem mover o cartão, como em qualquer recusa). 2) refazer como fila de pedidos por cartão: ganha o marco antigo aplicado; perde: estado novo no cartão (lista de pedidos), mais escrita e mais casos, para um cenário raro (dois marcos no mesmo cartão ao mesmo tempo).
- **Escolhida**: 1; a entrada das 11:16 fica substituída por esta.
- **Por quê**: cumpre a ordem das respostas e mantém o modelo de uma espera por cartão; a recusa já é o desfecho conhecido do marco que não move.
- **Fonte**: retorno do agente do `board` (D8); retorno do 05.5 ("contrato com o `board`").

### 05.4 (11:37): pacote do handler agendado (lacuna da rule `services-java`)

- **Questão**: a rule `services-java` lista os pacotes de adaptador e não tem lugar para o handler de agenda; ela manda levar a lacuna ao mantenedor.
- **Opções**: 1) manter em `adapters/in/stream`, ao lado do `StreamHandler`, porque o reconciliador é a rede de segurança do stream: ganha nenhuma camada nova; perde a precisão do nome. 2) criar `adapters/in/schedule`: ganha o nome exato; perde: camada nova que a rule só aceita por decisão.
- **Escolhida**: 1, pela delegação do mantenedor (caminho recomendado); a lacuna vai no relato de fechamento como proposta de registro na rule (rule global `conventions-first`, "Depois da decisão").
- **Por quê**: não cria estrutura fora da convenção; mover depois é só trocar o pacote.
- **Fonte**: `apps/backend/.agents/rules/services-java.md` (Pacotes); retorno do agente (D17).

### 05.6 a 05.8 (11:38): como dividir o teste com o Floci, o BFF e a tela

- **Questão**: depois do backend da espera, faltam o teste de integração com o Floci e o smoke (05.6), a rota no BFF (05.7) e a tela (05.8); a implantação e os smokes são de quem orquestra (rule `agent-orchestration`).
- **Opções**: 1) o agente do `board`, que já tem o contexto, escreve o teste com o Floci da disputa (no `board-consumer`) e o cenário de coluna cheia no `smoke-journey.sh` do `run` (o agente do `run-worker` já encerrou, sem disputa de arquivo); um agente novo faz a tela, os fakes do painel e do e2e e o spec do e2e da espera (o e2e roda só no fim, pelo orquestrador); o orquestrador faz o BFF, implanta e roda os smokes: ganha três frentes sem arquivo comum; perde: o e2e da espera fica escrito antes de rodar. 2) tudo em sequência pelo orquestrador: perde tempo e contexto.
- **Escolhida**: 1; o spec do e2e da espera nasce no 05.8 e conta para o 05.14.
- **Por quê**: listas de arquivos exclusivas (`apps/backend/board/**` e `apps/backend/run/scripts/smoke-journey.sh`; `apps/frontend/**`; `apps/backend/backoffice-bff/**`), no teto de 3 agentes.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `apps/backend/run/project.json` (`smoke:journey`).

### 05.9 (11:40): começar os serviços do tipo lista durante a tela da espera

- **Questão**: a rule `frontend-delivery` pede um recurso por vez, de ponta a ponta; a espera por vaga está com a tela em construção (05.8), e o tipo lista (05.9) mexe nos serviços e no painel.
- **Opções**: 1) abrir agora um agente só com os serviços e as libs do tipo lista (`packages/process-graph`, `process-cel`, `process-document`, `contracts`, `apps/backend/process`, `apps/backend/run/core`, `apps/backend/run/worker`, `apps/backend/task`) e fazer a parte do painel do 05.9 quando o agente da tela da espera terminar: ganha tempo sem agente em arquivo comum, e a espera por vaga já tem API, BFF e tela em andamento (nenhum recurso fica só na API); perde: o tipo lista fica algumas horas sem tela, dentro da mesma entrega. 2) esperar o 05.8 terminar: perde o paralelo sem ganho, já que a tela da espera está sendo feita.
- **Escolhida**: 1, com o terceiro agente (o teto da rule `agent-orchestration`).
- **Por quê**: o espírito da rule é não deixar recurso sem tela; o tipo lista ganha a tela no próprio 05.9, antes de o passo ser marcado.
- **Fonte**: `.agents/rules/frontend-delivery.md` ("Construção"); `.agents/rules/agent-orchestration.md`; ADR 0041.

### 05.2 (11:45): D22 no lugar da D8, depois que o agente leu a recomendação

- **Fato**: o agente do `board` leu a recomendação das 11:16 depois de terminar e trocou a D8 pela D22: o pedido de marco que chega com espera aberta (ou com outros retidos, ou com a espera da frente vencida) fica retido no cartão (`heldMilestones`, fato `card.milestone-held.v1`) e é respondido depois, na ordem; quando a espera da frente acaba com resposta, a mesma transação solta o primeiro retido (responde `applied` se o cartão já está na coluna dele, ou vira a espera da frente no fim da fila da coluna dele); o `run.closed.v1` encerra a espera e os retidos sem resposta. O código da D8 foi desfeito; a validação dos quatro projetos passou de novo (`board-core` 885 testes, 99,67% e 97,82%; `board-persistence` 198, 98,82% e 97,56%; `board` 314, 99,44% e 94,74%; `board-consumer` 42, 96,25% e 94,74%; `validate-05-2-4-held.log`).
- **Questão**: manter a D22 ou voltar à D8, que o orquestrador tinha adotado às 11:37.
- **Opções**: 1) manter a D22: ganha todo marco pedido aplicado, na ordem, que era a recomendação original; já implementada e validada; perde: um estado a mais no cartão (lista de retidos) e, como implementada, a resposta do retido que sai na transação da admissão leva a causa do pedido da frente, e não a do próprio pedido (o contrato pede a do próprio). 2) voltar à D8: ganha o modelo mais simples; perde uma rodada de mudança e validação e o marco antigo recusado.
- **Escolhida**: 1, com a correção da causa pedida ao agente (cada resposta leva o `eventId` do próprio pedido) e coberta por teste; a entrada das 11:37 sobre a D8 fica substituída por esta. A troca entra no ADR 0042.
- **Por quê**: muda de posição por evidência nova (a D22 pronta e validada, e é a recomendação original); voltar custaria uma rodada sem ganho de comportamento.
- **Fonte**: mensagem do agente do `board` às 11:44; `05-2-4-retorno.md` (D22); esquema `card.milestone-applied.v1` (`causationId`).

### 05.6 (11:59): estado final da espera de outro marco, D8 (correção de orquestração)

- **Fato**: as mensagens ao agente do `board` chegaram na ordem, cada uma no fim de um turno dele: a recomendação das 11:16 (retenção) levou à D22; a mensagem do 05.6, das 11:38 ("a D8 já cumpre"), levou-o a desfazer a D22 e voltar à D8 (D23 dele, `HeldMilestone` para a lixeira); a mensagem das 11:45 ("mantenha a D22") ainda estava na fila. O orquestrador encerrou o agente às 11:59, antes de ele ler a terceira mensagem, para não haver outra troca.
- **Questão**: qual comportamento fica.
- **Opções**: 1) a D8, que é o código atual, validado nos quatro projetos (873, 196, 314 e 41 testes, os mesmos números da primeira validação) e provado no Floci pelo `FlociCapacityTest`: ganha nenhuma rodada a mais e o modelo de uma espera por cartão; perde o marco antigo, recusado com `milestone_superseded`, que a 11:45 queria preservar. 2) voltar à D22 por um agente novo: ganha o marco antigo aplicado; perde mais uma rodada de mudança e validação no núcleo, na persistência e no consumidor, e o teste com o Floci refeito, para um caso raro (dois marcos ao mesmo tempo no mesmo cartão).
- **Escolhida**: 1. As entradas das 11:16 e das 11:45 ficam substituídas por esta; a de 11:37 (D8) volta a valer. O ADR 0042 volta ao texto da D8, com a retenção entre as alternativas.
- **Por quê**: custo e risco de mais uma troca sem ganho proporcional; a D8 cumpre a ordem das respostas que o workflow exige.
- **Correção de processo**: mensagem a agente ocupado só chega no fim do turno dele, e as que se seguem chegam em ordem (rule `agent-orchestration`); daqui em diante, nenhuma mensagem que muda uma decisão vai a um agente com outra mensagem ainda na fila, e a mudança de decisão espera o retorno do agente.
- **Fonte**: mensagens do agente às 11:44 e 11:58; `05-6-retorno.md` (D23); `rg` sem `HeldMilestone` no `board` e com `milestone_superseded` em `CardMilestones.java`, às 11:59.

### 05.6: escolhas do agente do `board` no 05.6, lidas às 11:59

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-6-retorno.md` (D23 a D28), adotadas no momento da leitura; a D23 está na entrada anterior.

- **D24. Como provar a disputa no Floci**: opções: 1) JUnit `FlociCapacityTest` no `board-consumer`, gravando pelos comandos do núcleo na tabela do Floci, com os dois ocupantes saindo ao mesmo tempo e os dois registros do stream entregues ao `OutboxFacts` em paralelo (disputa real na condição de revisão da coluna; não passa pelo `StreamHandler`, já provado pelo `FlociFollowChildrenTest`); 2) ler os registros do stream implantado. Escolhida: 1. Fonte: `FlociCommandsTest.java`.
- **D25. Coluna cheia no `smoke-journey.sh`**: opções: 1) no mesmo percurso: ocupante na coluna `Concluído` com limite rígido 1, vínculo com `wait`, espera conferida com a execução ativa, ocupante movido para fora, uma entrada e uma resposta `applied` só; 2) um percurso separado (duplicaria o smoke). Escolhida: 1. Pendente: o `apps/backend/run/README.md` descreve o `smoke:journey` sem esse trecho (do orquestrador).
- **D26. A recusa no smoke do `board`**: opções: 1) cartão sem execução responde `capacityWait` nulo e `409 capacity_wait_not_expired`; 2) também a espera vencida (exigiria execução e prazo curto). Escolhida: 1.
- **D27. O que validar depois da volta à D8**: opções: 1) os testes dos quatro projetos com cobertura do `board-core` e o `flociTest` filtrado ao teste novo; 2) só o teste novo (a volta ficaria sem teste). Escolhida: 1; `bash -n` nos dois scripts.
- **D28. A execução de verdade soltava a espera no meio do teste**: opções: 1) reservar a execução no cartão pela regra `CardRunning.reserve`, sem gravar o pedido de início; 2) correr contra o `run` implantado (teste instável). Escolhida: 1. Fonte: `validate-05-6.log` (`NoSuchElementException`), `CardRunning.java`.

### 05.6 (12:18): smoke do `board` com tempo esgotado e a espera da trava

- **Fato**: o primeiro `pnpm nx smoke board` (12:01) falhou em "criar o cartão filho" com `500`; o log da função mostra `ApiCallTimeoutException` (5 s) no DynamoDB do Floci, com a carga em 5,3 e um agente compilando; as falhas seguintes são consequência (o filho não existia).
- **Opções**: 1) rodar o smoke de novo uma vez, com a trava de validação livre e a carga baixa, e relatar a carga: ganha a separação entre disputa de carga e defeito; perde alguns minutos. 2) investigar o código: sem indício de defeito (tempo esgotado no cliente do DynamoDB).
- **Escolhida**: 1 (rule global `resource-safety`: teste que estourou o tempo roda de novo uma vez, sozinho, com a carga relatada).
- **Correção de processo**: a primeira espera pela trava usou `pgrep -f` num laço (12:08 a 12:18), que a rule `agent-orchestration` proíbe, porque o laço acha a própria linha de comando; ele tinha limite de 10 minutos e terminou sozinho. Daqui em diante, a conferência da trava é `flock -n` sobre o arquivo dela.
- **Fonte**: `scratchpad/smoke-board.log`; log de `/aws/lambda/board-local-handler` no Floci (`request_failed requestId=cff6d15f...`); `uptime` às 12:00 e 12:18 (carga 0,42).

### 05.6 (12:24): quando implantar a imagem nova do `run-worker`

- **Questão**: o 05.5 pede imagem nova do worker e o `promote`; o agente do tipo lista (05.9) está mexendo no `run-worker` e no `run-core` agora.
- **Opções**: 1) implantar o worker depois do retorno do 05.9, junto das coleções (05.12), e fechar o 05.6 com o `board` e o `board-consumer` implantados e os smokes passando com o worker atual (o marco no Fim do percurso não depende da espera sem trava): ganha uma imagem só, sem código pela metade; perde: o 05.5 só roda no Floci no 05.12. 2) construir a imagem agora: levaria as mudanças do 05.9 ainda em curso.
- **Escolhida**: 1; a imagem, o `apply` do `infra-local-services` e o `promote` entram no 05.12, com o smoke do percurso de novo.
- **Por quê**: a imagem tem de sair de uma árvore estável; o comportamento do 05.5 já está coberto pelos testes do worker e pelo replay.
- **Fonte**: `git status` (mudanças do agente do 05.9 em `apps/backend/run/core` e `run/worker`); `smoke-journey.log` às 12:24.

### 05.2 a 05.6 (12:25): revisão independente da espera por vaga antes da tela e do e2e

- **Questão**: o código do `board` (05.2 a 05.4, 05.6) e do `run-worker` (05.5) passou nos testes dos próprios agentes; falta um olhar que não seja de quem escreveu, antes do e2e e do PR.
- **Opções**: 1) agora, um revisor somente leitura (terceiro agente, sem edição), sobre o diff desses projetos, procurando defeito de correção (transação, idempotência, ordem, versão do workflow), com as correções feitas depois por quem orquestra ou por um agente, uma vez: ganha os defeitos achados cedo, no tempo em que os outros agentes trabalham; perde tokens de um agente a mais. 2) só no fim, antes do PR: ganha uma revisão só; perde: defeito achado tarde muda o que a tela e o e2e já consomem.
- **Escolhida**: 1.
- **Por quê**: regra global de subagentes ("para julgar um resultado, use outro revisor"); a revisão não disputa arquivo nem memória de validação.
- **Fonte**: `~/.claude/rules/ferramentas.md` (Subagentes); `.agents/rules/agent-orchestration.md`.

### 05.8: escolhas do agente da tela da espera, lidas às 12:26

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-8-retorno.md` (D1 a D19, texto completo de cada uma), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **D1. Onde mora o "Tentar de novo"**: opções: 1) componente próprio na seção "Processo", no padrão do `RunControls` (enviando, erro, sucesso relendo o cartão); 2) dentro da situação. Escolhida: 1.
- **D2. Permissão do botão**: opções: 1) campo `updateBoard` em `ProcessPermissions` (`card-process-scope.tsx`); 2) `sessionAllows` direto no botão. Escolhida: 1 (as ações da seção leem a permissão num lugar só).
- **D3. Ordem da situação**: opções: 1) pausa e cancelamento, depois a espera por vaga, depois a etapa esperando pessoa, depois "em andamento"; 2) pessoa antes da vaga; 3) vaga antes de tudo. Escolhida: 1.
- **D4. Coluna, ocupação e limite**: opções: 1) das colunas que a tela já tem (`laneCardCount`, `wipLimit`), passadas pelo `CardDetails`; 2) ler a coluna de novo. Escolhida: 1 (ADR 0042).
- **D5. Desde quando e prazo**: opções: 1) campos na `RunSituation`, mostrados pelo `ProcessMoment`; 2) formatados no texto. Escolhida: 1.
- **D6. Leitura dos campos novos**: opções: 1) vínculo sem o campo vale `exceed` e valor desconhecido deixa o vínculo fora do contrato; espera ausente ou fora do formato vale "sem espera" sem invalidar o cartão; 2) desconhecido vira `exceed` (o `PUT` seguinte trocaria a opção sem aviso); 3) espera fora do formato invalida o cartão. Escolhida: 1.
- **D7. `409 capacity_wait_not_expired`**: opções: 1) texto dizendo que a tela já mostra a situação atual, com releitura do cartão; 2) pedir para a pessoa ler de novo. Escolhida: 1.
- **D8. Lugar do controle no vínculo**: opções: 1) `BindingCapacityFields` depois dos destinos dos marcos, sempre visível; 2) dentro dos marcos, só com marcos; 3) ao lado do movimento manual. Escolhida: 1 (o `PUT` substitui o vínculo inteiro, então o valor fica sempre editável).
- **D9. Textos**: opções: 1) "Esperar uma vaga" e "Passar do limite", com a frase do vínculo depois da linha dos marcos; 2) a frase no fim. Escolhida: 1.
- **D10. Motivos da recusa do marco**: opções: 1) mapa único em `src/shared/process/milestone-refusals.ts` para o histórico e a linha do tempo; 2) só `milestone_superseded` na linha do tempo; 3) um mapa por tela. Escolhida: 1 (efeito aceito: a linha do tempo passa a mostrar em palavras `card_archived`, `column_removed`, `column_locked` e `card_blocked`).
- **D11 e D19. Fatos do histórico**: a D11 escreveu também o texto de `card.milestone-held.v1`; a D19, depois da mensagem final do orquestrador, tirou esse texto e manteve `superseded` e `milestone_superseded` (conferido no `board`). Escolhida: a D19.
- **D12. Admissão no `board` simulado do e2e**: opções: 1) depois de todo comando aceito, um passo que admite a espera da frente de cada fila com vaga; 2) em cada handler que abre vaga; 3) só no movimento. Escolhida: 1 (`withCapacityAdmission`, como o reconciliador).
- **D13. Ordem da fila no fake**: opções: 1) contador de chegada em memória; 2) `since` com desempate pelo id. Escolhida: 1.
- **D14. O `run` simulado espera o marco**: opções: 1) a etapa do marco fica em curso (`waiting: milestone`) até o `board` chamar `settleMilestone` na entrada; 2) o `run` segue na hora. Escolhida: 1 (ADR 0042).
- **D15. Fim da execução com espera aberta, no fake**: opções: 1) o `closeCardRun` encerra a espera (`run_closed`); 2) não tratar. Escolhida: 1; ficam fora do fake, sem teste que dependa, a recusa por arquivamento ou remoção da coluna e a admissão depois de movimento do lado do `run`.
- **D16. Padrão no `seedBinding` e na cópia de cartão**: opções: (a) `exceed` ou `wait`; (b) a cópia sem espera ou com tudo. Escolhida: `exceed` (vínculo já gravado) e cópia sem espera.
- **D17. Cenários do spec do e2e**: opções: 1) os três do pedido e o prazo vencido com "Tentar de novo"; 2) só os três. Escolhida: 1.
- **D18. Prazo da nova tentativa nos fakes**: opções: 1) 24 horas a partir da tentativa; 2) o mesmo intervalo de antes. Escolhida: 1.

### 05.9: escolhas do agente dos serviços do tipo lista, lidas às 12:26

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-9-backend-retorno.md` (D1 a D21), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **D1. `size()` comparado com número escrito**: `size(x) > 2` falhava, porque o `size` devolve inteiro e o número escrito vira decimal. Opções: 1) não mudar (contar listas fica impossível); 2) `enableHeterogeneousNumericComparisons` (`==` continua falhando); 3) tratar o `size` como decimal (`DecimalSizes`, como o `DecimalLiterals`). Escolhida: 3. Fonte: `Probe.java` no scratchpad; ADR 0019 (todo número é decimal).
- **D2. Acesso por posição**: opções: 1) "comparação de elemento" dentro das macros, e um caso fixa que `itens[0]` não faz parte do dialeto; 2) poupar o índice no `DecimalLiterals`. Escolhida: 1 (o ADR 0041 não cita índice).
- **D3. Onde a expressão pode devolver lista**: opções: 1) só no valor inicial de campo de lista (`RunExpressions.items`); 2) em todo dado calculado, inclusive entradas e saídas do subprocesso (sem tipo para conferir). Escolhida: 1.
- **D4. Valor inicial de uma lista**: opções: 1) lista de textos, como o campo simples mostra; 2) números e textos. Escolhida: 1 (convenção do `initialValues`).
- **D5. Item em branco**: opções: 1) recusa a lista inteira; 2) descarta o item. Escolhida: 1.
- **D6. Texto da lista na trilha**: opções: 1) itens juntos, separados por ", "; 2) um item por entrada. Escolhida: 1.
- **D7. Número escrito como texto**: opções: 1) aceitar número ou texto decimal, como o campo número; 2) só número JSON. Escolhida: 1.
- **D8. Limite do texto dos itens**: opções: 1) sem limite novo (o campo de texto não tem limite hoje); 2) inventar um. Escolhida: 1; o ADR 0041 é corrigido (falava em "limite do campo de texto").
- **D9. `itemType` no `StepField`**: opções: 1) componente novo com o construtor antigo; 2) mudar todas as chamadas. Escolhida: 1.
- **D10. Lista sem tipo de item conhecido na execução**: opções: 1) o `RunCompiler` descarta o campo, como faz com o tipo desconhecido; 2) tratar como texto. Escolhida: 1.
- **D11. Dados de lista na conformidade**: opções: 1) etapa nova `compras` com as listas; 2) dentro de `pedido`. Escolhida: 1.
- **D12. Exemplo `values-as-list.json`**: opções: 1) mantê-lo (é o mapa inteiro mandado como lista, ainda inválido) e acrescentar lista aninhada, mais de 100 itens e item booleano; 2) trocá-lo. Escolhida: 1.
- **D13. Forma dos esquemas**: opções: 1) quinto ramo `array` (`maxItems: 100`, itens `string` ou `number`), `itemType` obrigatório por `if`/`then` quando `type` é `list`; 2) `type: [..., "array"]` sem limite. Escolhida: 1.
- **D14 e D18. Testes que fixavam a recusa da lista**: opções: 1) trocar o valor recusado por um que continua fora do contrato e acrescentar o caso aceito; 2) apagar. Escolhida: 1.
- **D15. O que a rota de decisão do `task` confere**: opções: 1) só a forma que o `task.decided.v1` recusa, e a lista vazia conta como sem valor; o tipo de cada item fica com o interpretador, como nos campos simples; 2) conferir também o `itemType` no `task` (duplica a regra). Escolhida: 1.
- **D16. `itemType` nos `TaskForm`**: opções: 1) enum `ItemType` opcional, obrigatório só na lista; 2) `String` solta. Escolhida: 1.
- **D17. `itemType` no `FieldView` do worker**: opções: 1) `@JsonInclude(NON_NULL)`; 2) sem anotação (`"itemType": null` em todo campo, muda o payload das atividades). Escolhida: 1.
- **D19. Textos novos**: `invalid-list-item-type` ("a lista \"<campo>\" precisa do tipo dos itens: texto, número ou data"), as recusas da rota do `task` e a da expressão de lista. Pendente para o painel: o nome do tipo na tela combinar com "a lista".
- **D20. Determinismo com o `size` decimal**: opções: 1) contar com o Worker Versioning `PINNED` e com os históricos gravados (nenhum usa `size(`); 2) `Workflow.getVersion`. Escolhida: 1.
- **D21. Forma da validação**: opções: 1) duas chamadas do Gradle no mesmo comando (`spotlessApply`, depois testes, cobertura e o `quarkusBuild` do `process` e do `task`); 2) uma chamada só. Escolhida: 1.

### 05.9 e 05.10 (12:26): quem faz a tela do tipo lista e os serviços do Laço

- **Questão**: falta a parte do painel do 05.9 (campo de lista no editor, no formulário da tarefa e nos dados da execução) e começa o 05.10 (Laço); os dois agentes que terminaram têm o contexto do painel e do `process-graph`.
- **Opções**: 1) reaproveitar os dois agentes por mensagem: o da tela da espera faz a tela do tipo lista (`apps/frontend/**`), e o dos serviços do tipo lista faz os serviços do Laço (`packages/process-*`, `apps/backend/process/**`, `apps/backend/run/worker/**`); a tela do Laço vem depois, pelo agente do painel: ganha o contexto já carregado, sem arquivo comum, com o revisor como terceiro agente; perde: os dois contextos ficam mais longos. 2) agentes novos: perdem a leitura já feita das convenções.
- **Escolhida**: 1; o Laço fica de ponta a ponta antes do "para cada" (um recurso por vez).
- **Por quê**: rules `agent-orchestration` (teto de 3, listas exclusivas) e `frontend-delivery`.
- **Fonte**: retornos do 05.8 e dos serviços do 05.9, lidos às 12:26.

### 05.2 a 05.6 (12:38): achados da revisão independente e o que fazer com cada um

Origem: revisão somente leitura em `/tmp/claude-1000/s/461880456410/scratchpad/05-review-capacity.md`, lida às 12:38: 0 bloqueantes, 3 importantes, 3 menores, 2 suspeitas; o workflow (05.5) sem defeito. Todo achado é corrigido na causa, antes do PR, no espírito da rule `github-tracking`, com uma exceção explicada.

- **A1 (importante). A recusa `milestone_superseded` sai com a causa e a correlação do pedido novo** (`ApplyMilestone.java`, `CommandRecords.java`: um contexto por transação). Opções: 1) causa e correlação por fato, cada resposta com as do próprio pedido; 2) documentar o desvio. Escolhida: 1 (o contrato `card.milestone-applied.v1` pede a causa do pedido), com teste que confere o envelope.
- **A2 (importante). Cartão que já entrou na coluna do marco por outro caminho fica parado** (`CapacityAdmission.java`: a vaga é conferida antes de `card.isIn`). Opções: 1) conferir primeiro se o cartão já está na coluna e, se está, encerrar a espera com `applied` sem mover; 2) proibir o movimento manual com espera aberta (muda a regra do `manualColumnChangesDuringRun`). Escolhida: 1, com teste da coluna cheia ocupada pelo próprio cartão.
- **A3 (importante). O reconciliador vê só as primeiras 100 esperas** (`DynamoCapacityWaits.java`, `ReconcileCapacityWaits.java`). Opções: 1) varrer todas as páginas do `gsi2` e limitar o trabalho por execução, retomando no início a cada minuto; 2) cursor guardado entre execuções (estado a mais). Escolhida: 1, com teste de mais de uma página.
- **A4 (menor). A espera substituída na mesma coluna perde o lugar e o ramo antigo recebe "recusado"** para um marco que ainda vai ser aplicado. Opções: 1) pedido para a MESMA coluna com espera aberta não substitui: a espera guarda os pedidos daquela coluna e, na admissão, responde `applied` a cada um, em ordem, cada um com a própria causa; a substituição (D8) fica só para outra coluna; 2) manter. Escolhida: 1. Isso também resolve a suspeita S1 (duas respostas do mesmo marco na mesma transação chegando trocadas): as duas passam a ser `applied`, e a troca não muda o resultado de nenhum ramo.
- **A5 (menor). `aRepeatedOpeningDoesNotMoveTheCardTwice` passa pela coluna cheia, e não pela proteção** (`AdmitCapacityWaitsTest.java`). Opções: 1) refazer o teste com vaga sobrando, para provar a proteção; 2) manter. Escolhida: 1.
- **A6 (menor, custo). Toda saída de coluna faz 3 leituras fortes no stream**, mesmo sem espera. Opções: 1) ler primeiro a fila da coluna e parar se ela está vazia; 2) manter. Escolhida: 1.
- **S2 (suspeita). Pedido antigo reentregue depois do recibo de 24 horas substitui a espera atual.** Opções: 1) registrar como limite existente: é a janela do recibo de idempotência de todo comando do `board` (ADR 0032), e o mesmo pedido reentregue depois de 24 horas já movia o cartão de novo antes desta entrega; levar ao mantenedor no fechamento; 2) guardar para sempre os pedidos respondidos por cartão (muda o modelo de idempotência do serviço, fora do escopo). Escolhida: 1.
- **Quem corrige**: um agente novo com `apps/backend/board/**` e `packages/board-persistence/**` (o agente anterior do `board` foi encerrado), validando os quatro projetos e o `FlociCapacityTest` uma vez no fim; o ADR 0042 é atualizado pelo orquestrador.

### 05.9: escolhas do agente da tela do tipo lista, lidas às 12:46

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-9-panel-retorno.md` (L1 a L11), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **L1. Nome do tipo na tela**: opções: 1) "Lista de valores", com o seletor "Tipo dos itens"; 2) "Lista"; 3) "Vários valores". Escolhida: 1 (não se confunde com "Lista de opções", o `choice`).
- **L2. Leitura de item e lista**: opções: 1) módulo novo `shared/process/item-values.ts`, usado também pelo campo simples; 2) tudo em `fields.ts`; 3) um módulo que repete a leitura do número e da data. Escolhida: 1.
- **L3. Lista sem tipo dos itens**: opções: 1) no editor o campo fica, com o erro; nos campos lidos do desenho ele sai (como o `run` descarta); na tarefa, o leitor estrito recusa a tarefa (como já faz com tipo desconhecido); 2) ler como lista de texto. Escolhida: 1.
- **L4. Entrada da lista**: opções: 1) `ListFieldInput` compartilhado, uma linha por item no tipo dele, com acrescentar e tirar, até 100; 2) área de texto com um item por linha. Escolhida: 1.
- **L5. Linha em branco e lista vazia**: opções: 1) a linha em branco não vai; sem linha preenchida, o campo fica sem valor; item fora do tipo ou mais de 100 pede conferência; 2) enviar como está. Escolhida: 1.
- **L6. Tipo inicial e condição simples**: opções: (a) "Texto" já escolhido ou sem tipo até a pessoa escolher; (b) a lista fora da condição simples (só na expressão escrita) ou com "é igual a". Escolhida: "Texto" e fora da condição simples.
- **L7. Onde aparece o `invalid-list-item-type`**: opções: 1) também no seletor do campo, procurando pela chave `<código>:<campo>:<bloco>`; 2) só no bloco; 3) ampliar o `ProcessIssue` com `code`, `itemId` e `field`. Escolhida: 1.
- **L8. Testes que fixavam a recusa da lista**: opções: 1) trocar o caso recusado por um formato ainda inválido e acrescentar o aceito; 2) apagar. Escolhida: 1.
- **L9. Leitura dos dados com lista**: opções: 1) na seção "Processo" do cartão (itens separados por ", ", data em `DD/MM/AAAA`); a simulação já vem com o texto pronto do `process`; 2) ler também o `data` da simulação. Escolhida: 1.
- **L10. Fakes**: opções: 1) no painel nada muda; no e2e, `FieldType`, `ListItemType` e o `itemType` só na lista; 2) mudar os fakes do painel. Escolhida: 1.
- **L11. Seletor num arquivo próprio**: opções: 1) `properties/item-type-select.tsx`; 2) deixar no editor. Escolhida: 1.
- **Correção na validação do agente**: uma rodada do Vitest falhou ao montar o grafo do Nx por falta de memória do `@nx/gradle`, porque o agente chamou o `nx` sem `GRADLE_OPTS=-Dorg.gradle.daemon=false`; repetida uma vez com a variável, passou.

### 05.10: escolhas do agente dos serviços do Laço, lidas às 12:51

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-10-backend-retorno.md` (D1 a D12), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **D1. Modo de saída e portas no catálogo**: opções: 1) `OutputMode.PASSES` novo, `next` com o significado `NEXT` e `exhausted` com `EXHAUSTED` novo; 2) reaproveitar `verdicts` ou `events` (portas erradas). Escolhida: 1.
- **D2. Tipo do `maxPasses`**: opções: 1) `FieldType.NUMBER` novo, com a regra para o que não for inteiro de 1 a 100; 2) texto. Escolhida: 1.
- **D3. Laço sem máximo válido no rascunho simulado**: opções: 1) máximo zero (a primeira chegada sai pelo limite); 2) sem limite (volta a depender do teto de 1.000); 3) descartar o nó. Escolhida: 1.
- **D4. "Laços dentro do ciclo"**: opções: 1) laço natural, como em compiladores (o externo contém o interno, e não o contrário); 2) componente fortemente conexo (os dois se zerariam para sempre); 3) contenção declarada pela pessoa (campo novo). Escolhida: 1, calculada no `RunCompiler` (`RunLoops`).
- **D5. Forma do `invalid-max-passes`**: opções: 1) uma regra no nó, com o campo; 2) duas regras. Escolhida: 1.
- **D6. Critério do `undeclared-loop`**: opções: 1) tirar os Laços do fluxo e buscar em profundidade a partir do Início, na ordem do desenho; cada ligação que chega a um nó do caminho aberto é a volta e recebe o erro, com a sugestão quando o destino é Convergência; a ligação já inválida fica de fora; 2) apontar os nós do ciclo; 3) apontar todas as ligações do ciclo. Escolhida: 1, regra só do Java.
- **D7. Efeito na trilha**: opções: 1) `RunEffect.LoopPassed` e a variante `loop-passed` na trilha da simulação; 2) sem efeito. Escolhida: 1.
- **D8. Andamento**: opções: 1) `progress: {<endereço>: {done, total}}` na execução, na persistência e na simulação, calculado num lugar só (`RunProgress.of`); 2) só na execução. Escolhida: 1.
- **D9. Fixtures com ciclo**: opções: 1) no `demo-4`, a Convergência vira Laço (máximo 3) e o limite vai a um Fim novo, "Correções esgotadas"; as 3 fixtures em que o ciclo é o objeto do teste ficam, com teste próprio do que a regra aponta nelas; 2) Laço também nelas (mudaria o que testam). Escolhida: 1.
- **D10. Andamento na execução encerrada e na persistência**: opções: 1) some no encerramento e sai do JSON quando vazio (item sem Laço igual ao de antes); 2) mantido depois do encerramento. Escolhida: 1.
- **D11. Cenário de equivalência e histórico**: opções: 1) cenário `loops` com Laço dentro de Laço, comparando também o andamento, e histórico gravado só dele (`loops.json`); 2) levar até o fim com o esgotamento do externo. Escolhida: 1; o esgotamento do externo fica no `InterpreterLoopTest` e no `SimulationResourceTest`.
- **D12. Correção depois da primeira rodada**: opções: 1) manter a D6 e trocar o teste (a volta sem Convergência chega a uma junção; teste novo fixa que a ligação inválida fica de fora); 2) contar também a ligação inválida (dois erros na mesma ligação). Escolhida: 1.

### 05.10 e 05.11 (12:51): a tela do Laço e os serviços do "para cada" em paralelo

- **Questão**: depois dos serviços do Laço, faltam a tela do Laço (05.10) e todo o "para cada" (05.11), que mexe nos mesmos projetos dos serviços do Laço, já terminados.
- **Opções**: 1) o agente do painel faz a tela do Laço (`apps/frontend/**`) enquanto o agente dos serviços faz os serviços do "para cada" (`packages/process-*`, `contracts`, `process`, `run`, `task`), sem arquivo comum; o 05.10 é marcado quando a tela do Laço passar; ganha tempo; perde: o "para cada" começa antes de o Laço ter a tela, dentro da mesma entrega. 2) esperar a tela do Laço: perde o paralelo sem ganho, porque nenhum recurso fica sem tela no fim de cada passo.
- **Escolhida**: 1.
- **Por quê**: listas exclusivas (rule `agent-orchestration`); cada recurso só é marcado pronto com a tela (rule `frontend-delivery`).
- **Fonte**: retornos do 05.10 (serviços), lido às 12:51.

### 05.10: escolhas do agente da tela do Laço, lidas às 13:03

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-10-panel-retorno.md` (C1 a C8), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **C1. O Laço no editor**: opções: 1) no grupo "Desvios", losango com ↻, entrada múltipla, saídas fixas "Repetir" e "Limite atingido" (a de repetir primeiro) e cor própria; 2) outro grupo ou desenho. Escolhida: 1.
- **C2. Máximo de passagens**: opções: 1) nasce com 3; o rascunho guarda qualquer número (a validação aponta) e tira o texto (o `process` recusaria o documento); campo numérico de 1 a 100 com aviso local; 2) recusar no painel. Escolhida: 1.
- **C3. Catálogo com `passes` e `number`**: opções: 1) só acrescentar `passes` aos modos conhecidos (o leitor já aceita texto livre); 2) mudar o leitor. Escolhida: 1.
- **C4. Onde aparecem as regras**: opções: 1) pelo caminho existente (bloco e ligação com `process-edge--invalid`), com o aviso local do C2; 2) marcador novo no rótulo da ligação. Escolhida: 1.
- **C5. Texto da passagem**: opções: 1) "<nome>: passagem 2 de 3, segue por Repetir." e "limite atingido depois de 3 passagens"; 2) prefixo "Laço" (repetiria "Laço Laço"). Escolhida: 1.
- **C6. Andamento no diagrama**: opções: 1) leitor único opcional (`loop-progress-contract.ts`) e "2 de 3 passagens" sob o bloco; 2) no texto do selo; 3) só no painel do bloco. Escolhida: 1.
- **C7. `progress` opcional nos tipos**: opções: 1) opcional; 2) obrigatório, mudando fakes e specs. Escolhida: 1.
- **C8. Esqueleto do catálogo no e2e**: opções: 1) no formato dos outros 18 (portas e campos vazios); 2) com portas e campos reais. Escolhida: 1.

### 05.14 (13:03): adiantar os specs de e2e do tipo lista e do Laço

- **Questão**: o agente do painel ficou livre enquanto os serviços do "para cada" não terminam; o 05.14 pede e2e da espera (já escrito no 05.8) e de um processo com lista, "para cada" e Laço.
- **Opções**: 1) escrever agora os specs do tipo lista e do Laço, com os fakes atuais, e o do "para cada" depois da tela dele; rodar o e2e só no fim, com nenhum agente editando: ganha o tempo ocioso; perde: um spec a mais se a tela do "para cada" mudar algo comum. 2) esperar o "para cada" e escrever tudo junto: perde o tempo ocioso.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` ("o e2e roda só no fim de todos os lotes, com nenhum agente editando"); escrever o spec não é rodar.
- **Fonte**: plano 05, passo 05.14.

### 05.11: escolhas do agente dos serviços do "para cada", lidas às 13:10

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-11-backend-retorno.md` (D1 a D10), adotadas pelo orquestrador no momento da leitura, com a D3 tratada na entrada seguinte; a recomendação de cada uma é do agente.

- **D1. Forma no catálogo**: saída única `out` (como todo nó de saída única), e não `next` (a porta "Repetir" do Laço); `source` como `text` com o caminho `etapas.<bloco>.<campo>`, porque nenhum tipo de campo de configuração é referência a dado (`data-key` é a chave do próprio nó); grupo das atividades, sem responsável nem prazo, como a tarefa automatizada. Alternativas: porta própria `next` (modo de saída novo só para renomear) e tipo de campo novo `data-reference` (mais contrato).
- **D2. Teto inválido no rascunho simulado**: opções: 1) teto 1; 2) abrir todos (contra o ADR); 3) sair direto (esconde os itens). Escolhida: 1; a publicação recusa com `invalid-max-concurrency`.
- **D3. Campo de lista no resultado**: opções: 1) o `RunCompiler` o deixa de fora (some na execução); 2) uma quarta regra de validação. Escolhida pelo agente: 1, com a regra como pendência.
- **D4. As três regras**: `missing-for-each-source` e `for-each-source-not-list` nas regras de dado (`DataRules`), `invalid-max-concurrency` nas de formato, todas no nó, com o campo.
- **D5. Estado**: opções: 1) `RunState.collections` pelo endereço do bloco (lista, próximo item, fichas abertas com o índice, valores dos itens concluídos), com a ficha comum; 2) o item dentro da `RunToken` (muda a ficha de todas as etapas). Escolhida: 1; índice a partir de zero; reentrar num subprocesso esquece os de dentro.
- **D6. Resultado**: o campo que nenhum item preencheu fica ausente; lista de origem vazia, ausente ou que não é lista sai direto; sem efeito novo na trilha (a abertura e a conclusão de cada item já aparecem).
- **D7. Onde o item viaja**: opções: 1) dentro do formulário da tarefa (`TaskForm.item` no `run-core` e no `task-core`), com o mesmo item na ativação; no JSON, `item` no corpo do `task.dispatched.v1` e no topo da tarefa; 2) campos novos na `HumanTask` e no `TaskDispatch` (19 componentes e 18 construções nos testes). Escolhida: 1.
- **D8. Tipo do nó na tarefa**: opções: 1) `nodeKind` `for-each` novo no contrato e na tarefa, esperando atividade como a tarefa automatizada; 2) reaproveitar `automated-task` (o painel não saberia que é um item). Escolhida: 1.
- **D9. Equivalência com várias etapas no mesmo endereço**: opções: 1) guardar pela ativação, na ordem de abertura, e decidir a mais antiga do endereço, como a simulação; 2) índice do item na resposta da simulação. Escolhida: 1; cenário `for-each` (3 itens, teto 2, um item sem valor) e histórico `for-each.json`, 7 históricos no replay.
- **D10. Dados do resultado no `run-core`**: opções: 1) a lista aceita também verdadeiro, falso e `null`, e continua recusando objeto e lista dentro de lista; 2) recusar caixa de marcação no resultado. Escolhida: 1.

### 05.11 (13:10): campo de lista no resultado do "para cada" (D3)

- **Questão**: com a D3, um campo de lista nos resultados do "para cada" é aceito no desenho e some na execução, sem aviso.
- **Opções**: 1) regra de validação nova, `for-each-list-field` (erro, no nó, no campo), e o editor sem "Lista de valores" nos resultados do "para cada": ganha a pessoa vendo o problema antes de publicar, sem dado sumindo; perde: uma regra a mais. 2) manter a D3: perde dado em silêncio.
- **Escolhida**: 1, pedida ao agente dos serviços; o editor fica com o agente do painel.
- **Por quê**: o ADR 0041 proíbe lista de listas; recusar na publicação segue o padrão das outras regras de campo.
- **Fonte**: retorno do 05.11 (D3).

### 05.14: escolhas do agente nos specs de e2e da lista e do Laço, lidas às 13:10

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-14a-retorno.md` (E1 a E6), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente. Validação do agente: `pnpm nx typecheck backoffice-e2e` passou e Biome nos 8 arquivos; o e2e roda no fim.

- **E1. Onde ficam os specs**: opções: 1) `process-list-values.spec.ts` e `process-loop.spec.ts`, no padrão `process-*`; 2) um `process-collections.spec.ts`. Escolhida: 1.
- **E2. Andamento do Laço numa execução simulada**: opções: 1) o roteiro diz o andamento (`ScriptStep.loopProgress`, como `initialValues`), e o `runView` devolve `stepStates` só com o `progress` quando há andamento; 2) o `run` simulado contar passagens (reescrever o fake). Escolhida: 1, e a simulação num teste à parte; efeito aceito: nesse teste só a etapa atual tem marca no diagrama.
- **E3. Regra do ciclo na validação simulada**: opções: 1) resposta `undeclaredLoop({ edgeId, message })`; 2) procurar ciclos no fake. Escolhida: 1.
- **E4. Passagem pelo Laço na simulação**: opções: 1) resposta `loopPassSimulation` reutilizável; 2) escrita no spec. Escolhida: 1.
- **E5. O que cada teste da lista cobre**: opções: 1) o editor publica o campo de lista com itens de número; e a execução decide a tarefa com valor inicial em lista, uma linha acrescentada e uma em branco, conferindo o envio e os dados no cartão; 2) um teste só. Escolhida: 1.
- **E6. O que ficou de fora**: a recusa de item fora do tipo pelo `run` (o `run` simulado não confere tipos; coberta nos testes de unidade e do `process-graph`), o `invalid-max-passes` vindo da validação (coberto em unidade) e a saída pelo limite numa execução simulada (o fake não conta passagens; coberta no `InterpreterLoopTest` e no `SimulationResourceTest`).

### 05.11: D11 do agente dos serviços, lida às 13:11

- **D11. Recusa de campo de lista no resultado do "para cada"** (pedida pelo orquestrador na entrada das 13:10; o retorno do agente atribui o pedido ao mantenedor, por engano): opções: 1) a regra `for-each-list-field` no `StepFieldRules`, junto das regras de campo, erro no nó com o campo `fields` e o item igual ao id do campo, e o `RunCompiler` descartando o campo no rascunho simulado; 2) nas regras de dado (a regra é sobre o tipo do campo). Escolhida: 1. Validação: `:process-core:test :process-core:jacocoTestCoverageVerification` com 239 testes, 99,7% e 97,4%. Fonte: `StepFieldRules.java`, `FieldRulesTest.refusesAListFieldInTheResultOfAForEach`.

### 05.12 (13:11): implantação das coleções e o teste do teto no Floci

- **Questão**: os serviços do tipo lista, do Laço e do "para cada" estão prontos; o 05.12 pede o teto do "para cada" contado no Floci e os smokes do `process`, do `run` e do `task`, e o worker do 05.5 ainda não foi implantado.
- **Opções**: 1) o orquestrador implanta agora `process`, `run`, `run-consumer`, `task`, `task-consumer` e a imagem do `run-worker` (com o `apply` do `infra-local-services` e o `promote`), uma implantação por vez, e o agente dos serviços escreve e roda um teste de integração com o Floci no `run-worker` que conta as tarefas abertas no `task` (5 itens, teto 2); o `board` é implantado de novo depois das correções da revisão: ganha a imagem do worker saindo de uma árvore estável e o teste contra o código novo; perde: o `board` implantado fica um passo atrás até as correções. 2) esperar as correções do `board` para implantar tudo junto: perde tempo, sem ganho para o "para cada".
- **Escolhida**: 1.
- **Por quê**: o `run-worker` e os serviços das coleções não mudam mais (os agentes dos serviços terminaram); as correções mexem só no `board`.
- **Fonte**: retornos do 05.11; `apps/backend/run/worker/README.md` (ordem da implantação do worker).

### 05.11: escolhas do agente da tela do "para cada", lidas às 18:07

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-11-panel-retorno.md` (P1 a P12, E1 a E3, V1 e V2), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente. Os nomes E1 a E3 desta entrada são do retorno do 05.11, e não os do 05.14a.

- **P1. Escolha da fonte no editor**: opções: 1) seletor com os campos de lista dos blocos anteriores, gravando o caminho e fixando as chaves do bloco e do campo, com o caminho que saiu das opções mantido como opção própria; 2) texto livre. Escolhida: 1, num componente próprio (`for-each-fields.tsx`).
- **P2. Quais listas o seletor oferece**: opções: 1) só os campos "Lista de valores" dos blocos anteriores que não são "para cada"; 2) também o resultado de um "para cada" anterior. Escolhida: 1.
- **P3. O que o "para cada" oferece às etapas seguintes**: opções: 1) os campos do resultado com o tipo `list` no catálogo de dados; 2) com o tipo do campo (o construtor ofereceria "maior que" sobre uma lista). Escolhida: 1.
- **P4. Teto do bloco novo**: opções: 1) 1; 2) 3; 3) sem valor. Escolhida: 1.
- **P5. Resultado sem "Lista de valores"**: opções: 1) o tipo não é oferecido, e o campo de lista que já existe no documento mostra o erro `for-each-list-field`; 2) esconder também o que já existe. Escolhida: 1.
- **P6. Como a tarefa diz qual item é**: opções: 1) "Item N: <valor>"; 2) "Item N de T: <valor>" (a tarefa não traz o total); 3) só o valor (dois itens iguais se confundiriam). Escolhida: 1, na caixa, no diálogo, no cartão e na simulação.
- **P7. Item fora do formato**: opções: 1) o item vira ausente e a tarefa continua legível; 2) a tarefa inteira ilegível. Escolhida: 1.
- **P8. Chave das etapas em curso no cartão**: opções: 1) o `taskId` e, sem ele (o marco), o endereço; 2) endereço e índice. Escolhida: 1.
- **P9. Andamento para o Laço e o "para cada"**: opções: 1) renomear `LoopProgress` para `StepProgress` (criado no 05.10, sem commit) e o texto pela unidade do bloco ("itens" ou "passagens"); 2) manter o nome. Escolhida: 1.
- **P10. Dados do resultado no cartão**: opções: 1) tipo próprio `StepValue` no leitor dos dados da execução, aceitando marcação e `null` na lista, mostrado como "—", "Sim" e "Não"; 2) mudar o `DataValue` do campo. Escolhida: 1.
- **P11. Itens no painel do bloco**: opções: 1) seção "Itens em curso" num componente próprio (`run-step-items.tsx`); 2) um registro por item. Escolhida: 1.
- **P12. O item nos tipos do painel**: opções: 1) `item?` opcional; 2) `item: ... | null` obrigatório (mudaria cerca de 15 fakes). Escolhida: 1.
- **E1. O "para cada" no `run` simulado do e2e**: opções: 1) o roteiro traz os `items`, e o fake lê o teto do desenho, abre até ele e grava o resultado; a abertura de tarefa sai para `execution/task-opening.ts` para não formar ciclo de imports; 2) o fake ler a fonte dos dados. Escolhida: 1.
- **E2. O que o `process-for-each.spec.ts` cobre**: dois itens abertos e o terceiro ausente; ao decidir o 1º, o 3º abre; no fim, "Peso" como "10, —, 7"; e o bloco no editor.
- **E3. O que ficou fora do e2e**: a simulação do editor com itens, o andamento no diagrama e o erro de lista no resultado, cobertos em unidade.
- **V1 e V2. Correções na validação do agente**: um teste novo da caixa de tarefas falhou por não esperar a contagem e rodou de novo só ele (10/10); o typecheck do `backoffice-e2e` falhou por um import tirado e passou depois. Validação final: Vitest de 108 arquivos (949 testes), typecheck do `backoffice-e2e` e Biome nos 73 arquivos.

### 05.12 (18:16): o smoke do `process` esperava 18 tipos de nó

- **Fato**: `pnpm nx smoke process` passou em 113 conferências e falhou em uma: "o catálogo traz os 18 tipos de nó: esperado 18, veio 20" (`scripts/smoke-local.sh`, `expected_node_types=18`); o `pnpm nx smoke task` passou (18 conferências).
- **Opções**: 1) atualizar o número esperado para 20 (Laço e "para cada") e rodar de novo o smoke do `process`: ganha o smoke fiel ao catálogo versão 3; perde nada. 2) tirar a conferência do número: perde a rede contra tipo perdido.
- **Escolhida**: 1, feita pelo orquestrador (o agente dos serviços está no teste do teto no `run-worker`).
- **Fonte**: `scratchpad/smoke-process.log`; `apps/backend/process/scripts/smoke-local.sh:19`.

### Documentação (18:19): onde registrar o que a entrega mudou

- **Questão**: a rule `process-enforcement` manda atualizar na mesma entrega a documentação e os ADRs que citam o que mudou; os agentes deixaram de fora o que não estava na lista deles (`docs/`, `AGENTS.md`).
- **Opções**: 1) o orquestrador atualiza os trechos que citam o que mudou: o `AGENTS.md` do e2e (roteiro com `loopProgress` e `items`, vínculo semeado com `exceed` e a espera simulada), o README do painel (situação "Aguardando vaga" e "Item N"), os ADRs 0017 (`progress`), 0037 (rota de tentar de novo), 0039 (sem o número de tipos), 0040 (`item` no `task.dispatched.v1` e a resposta do marco segurada) e 0041/0042 (forma final): ganha a documentação em dia no mesmo PR; perde nada. 2) deixar para outra entrega: contra a rule.
- **Escolhida**: 1. O `AGENTS.md` do e2e é documentação do escopo do projeto, coberta pela delegação do mantenedor e pela rule `process-enforcement`.
- **Por quê**: rule `process-enforcement` ("Mudança que cruza fronteira").
- **Fonte**: `rg` dos contratos alterados em `docs/`, nos READMEs e nos `AGENTS.md`, às 18:19.

### Revisão da espera: escolhas do agente das correções, lidas às 18:19

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-review-fixes-retorno.md` (R1 a R14), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente. Validação: `validate-review-fixes-2.log` (`board-core` 895 testes, 99,65% e 97,84%; `board-persistence` 200, 98,91% e 97,27%; `board` 314, 99,44% e 94,74%; `board-consumer` 42, 96,94% e 94,83%) e `validate-review-fixes-floci.log` (`FlociCapacityTest`, 2 testes); a primeira rodada parou na compilação por um componente de record chamado `wait` (R14), corrigido a pedido do orquestrador.

- **R1. Onde mora a causa por fato (A1)**: opções: 1) `Occurrence` ganha uma `Causation` opcional, usada pelo `CommandRecords` na outbox e no histórico, com o recibo na chave do comando; 2) um invólucro em volta do fato. Escolhida: 1.
- **R2. Quais respostas levam a causa explícita**: opções: 1) toda resposta de marco; 2) só as que diferem do contexto. Escolhida: 1.
- **R3. O `Optional` no corpo JSON**: opções: 1) mix-in `@JsonIgnoreType` para `Occurrence` no mapeador do corpo; 2) `jackson-datatype-jdk8` (dependência nova); 3) causa anulável. Escolhida: 1.
- **R4. Espera com vários pedidos (A4)**: opções: 1) `CapacityWait` com a lista de pedidos (`CardMilestones.Request`), o primeiro é o que abriu e dá o `milestone` da API; 2) um item por pedido. Escolhida: 1.
- **R5. Fato do pedido que entra na espera**: opções: 1) fato interno `card.capacity-wait-joined.v1`; 2) sem fato (quebra a convenção da `Change`). Escolhida: 1; o texto no painel fica pendente (entrada seguinte).
- **R6. Onde o pedido da mesma coluna entra**: opções: 1) logo depois do cartão arquivado, antes de ler as colunas: o cartão já na coluna encerra a espera com todos `applied`; senão o pedido entra (na espera aberta ou vencida); 2) seguir o fluxo normal. Escolhida: 1.
- **R7. Identidade do item da fila**: opções: 1) a entrada por coluna, chegada e cartão, com o item regravado no lugar (`Put` com `attribute_exists`) quando um pedido entra; 2) comparar sem regravar. Escolhida: 1.
- **R8. Onde o cartão já na coluna encerra a espera (A2)**: na frente da fila antes da vaga, no fato do próprio cartão lido pelo stream, no vencimento e no pedido seguinte; fica de fora o gancho em todo movimento (invasivo, e o stream cobre em segundos).
- **R9. O que a admissão do stream lê primeiro (A6)**: opções: 1) nos fatos de coluna, a fila; nos de cartão, o cartão (o quadro vem dele), depois a fila, e o quadro só com fila não vazia; 2) a fila sempre primeiro (o quadro vem do cartão). Escolhida: 1.
- **R10. Limite do reconciliador (A3)**: opções: 1) lê todas as páginas, admite em até 100 colunas e vence até 100 esperas por execução, o resto em `deferred` com `WARN`; 2) cursor entre execuções. Escolhida: 1.
- **R11. Prova da proteção contra admissão dupla (A5)**: opções: 1) a mesma abertura em corrida, com vaga sobrando (limite 3), barrada pela condição da fila; 2) só a coluna cheia. Escolhida: 1.
- **R12. O que o encerramento fora da vez não encerra**: opções: 1) o arquivamento e a execução que soltou o cartão ficam para a admissão da frente da fila, que já os trata; 2) duplicar as regras. Escolhida: 1.
- **R13. Pedido juntado no Floci**: opções: 1) segundo caso no `FlociCapacityTest` (dois pedidos, uma espera, uma entrada, duas respostas com a própria causa); 2) só com o fake. Escolhida: 1.
- **R14. Falha de compilação da primeira rodada**: opções: 1) renomear o componente e repetir a validação uma vez; 2) rodar só o `board-core`. Escolhida: 1.

### Revisão da espera (18:19): texto do fato novo no painel e ADR 0042

- **Questão**: o fato `card.capacity-wait-joined.v1` (R5) aparece no histórico como "Mudança registrada." até ter texto; o ADR 0042 precisa da forma final (pedidos da mesma coluna, causa por resposta, cartão já na coluna, reconciliador).
- **Opções**: 1) o agente do painel dá o texto ao fato (`fact-text.ts` e o caso de teste) e o orquestrador atualiza o ADR 0042 agora; 2) deixar o texto neutro: perde o histórico legível.
- **Escolhida**: 1.
- **Fonte**: retorno das correções, "O que o ADR 0042 precisa dizer".

### 05.12: escolhas do agente do teste do teto, lidas às 18:33

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-12-retorno.md` (D1 a D3), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente. Validação: `PROVE_TESTS='*FlociForEachTest' bash apps/backend/run/worker/scripts/prove-start.sh`, 1 teste, 0 falhas, 64 s (`scratchpad/05-12.log`).

- **D1. Caminho das decisões na prova**: opções: 1) o início direto na rota, como o `board` publicaria, e cada decisão pela API implantada do `task` (passando pelo barramento e pelo worker implantado); 2) decisões direto na rota do teste e a contagem pela projeção do `run` (a tabela do `task` não serviria para contar as abertas). Escolhida: 1.
- **D2. Onde ler as tarefas abertas**: opções: 1) a tabela do `task` pelo prefixo das tarefas da execução, com leitura consistente; 2) a caixa `/me/tasks` (paginada e filtrada pela pessoa). Escolhida: 1.
- **D3. Como rodar só o teste novo**: opções: 1) o `prove-start.sh` ganha `PROVE_TESTS`, publica o processo do "para cada" e limpa as tarefas do workspace na saída; 2) rodar o `flociTest` à mão (sem a pessoa, o workspace e as versões do script). Escolhida: 1.

### Revisão da espera: texto do fato `card.capacity-wait-joined.v1`, lido às 18:33

- Origem: fim de `/tmp/claude-1000/s/461880456410/scratchpad/05-11-panel-retorno.md`. Opções: 1) "O marco "<marco>" entrou na espera por vaga já aberta em <coluna>.", com a coluna pelo mesmo `waitLane` dos outros fatos da espera; 2) texto sem o marco. Escolhida: 1. Validação: `quadro/model/fact-text.spec` (64 testes) e Biome nos dois arquivos.

### Validação de fechamento (18:33): ordem e base

- **Questão**: como rodar a validação de fechamento da entrega.
- **Opções**: 1) com nenhum agente editando, um alvo por vez pela trava e pelo `heavy-run`, com `GRADLE_OPTS=-Dorg.gradle.daemon=false` e o cache do Nx: `nx affected -t lint`, `-t test`, `-t typecheck`, `-t build`, `spotlessCheck` dos projetos Java, `pnpm format:check`, `nx sync:check`, `nx validate contracts`, `node tools/ai/check-instructions.mjs` (houve mudança em `AGENTS.md`) e, por último, o e2e; cada falha corrigida na causa e só o alvo que falhou rodado de novo; 2) os atalhos `pnpm check` ou `check:full` (juntam alvos numa chamada, o que a rule proíbe ao agente).
- **Escolhida**: 1, com a base do `affected` na `main`.
- **Fonte**: `AGENTS.md` da raiz ("Comandos de validação"), rules `process-enforcement` e `agent-orchestration`.

### Validação de fechamento (18:41): `contracts:test` com o número de exemplos fixo

- **Fato**: `nx affected -t test` (7 min 19 s) falhou só no `contracts:test`: `check-contracts.spec.ts` fixa 153 exemplos, e a entrega acrescentou 12 (lista no `task.decided.v1`, lista e item no `task.dispatched.v1`), num total de 165, todos conferidos sem problema (`report.problems` vazio).
- **Opções**: 1) atualizar o número esperado para 165 nos dois pontos do teste: o teste conta o que existe, e os exemplos novos são da mudança de contrato desta entrega (mesmo caso da 04, de 146 para 153); 2) tirar a contagem: perde a rede contra exemplo que some.
- **Escolhida**: 1; roda de novo só o `contracts:test`.
- **Por quê**: o teste estava certo para o contrato antigo; a mudança de contrato é intencional (ADR 0041).
- **Fonte**: `scratchpad/close-test.log` (`expected 165 to be 153`); `packages/contracts/src/check-contracts.spec.ts:112` e `:326`.

### Validação de fechamento (18:43): erro de tipo no build do painel

- **Fato**: `nx affected -t build` falhou só no `backoffice:build` (o `next build` confere os tipos): `use-task-decision.ts:96` e `:106` passam `check.data` (tipo `StepValues`, que desde a P10 do 05.11 aceita `null` e marcação dentro da lista) ao corpo da decisão, que espera `TaskValue`. O `typecheck` afetado não pegou porque o painel saiu do cache.
- **Opções**: 1) causa: o `validateValues` monta valores de formulário (`DataValue`), mas o tipo declarado do resultado era o mais largo, `StepValues`; declarar o tipo certo (`DataValues`) no `AcceptedValues.data`, que continua cabendo onde se espera `StepValues`; 2) converter no `use-task-decision.ts` (esconde o tipo errado).
- **Escolhida**: 1; roda de novo só o `backoffice:build` e o `backoffice:typecheck`.
- **Fonte**: `scratchpad/close-build.log` (linhas 532 a 548); `apps/frontend/backoffice/src/shared/process/fields.ts`.

### Validação de fechamento (18:45): `format:check` com 8 arquivos fora do formato

- **Fato**: `nx affected -t spotlessCheck` passou nos 17 projetos Java; `pnpm format:check` achou 8 arquivos fora do formato do Biome: os 4 históricos novos do `run-worker` (`milestone-blocking`, `milestone-parking`, `loops`, `for-each`, só espaçamento do JSON gravado), os READMEs do `run` e do painel e os ADRs 0040 e `README` (tabelas que editei à mão).
- **Opções**: 1) `biome check --write` nesses 8 arquivos (os históricos antigos já estão no formato do Biome) e rodar de novo o `format:check` e o replay dos históricos (`RecordedHistoriesReplayTest`), para provar que o espaçamento não muda o conteúdo; 2) ignorar os históricos no Biome (os antigos já seguem o formato).
- **Escolhida**: 1.
- **Fonte**: `scratchpad/close-format.log`.

### Validação de fechamento (18:46): o restante dos alvos e o e2e

- **Fato**: `nx affected -t spotlessCheck` (17 projetos), `pnpm format:check` (depois da formatação), `nx sync:check`, `nx validate contracts`, `node tools/ai/check-instructions.mjs` ("ok (13 escopos, 20 rules, 20 skills, 3 agentes)") e o `RecordedHistoriesReplayTest` depois da formatação dos históricos passaram.
- **Questão**: como rodar o e2e.
- **Opções**: 1) encerrar os agentes que ficaram ociosos (os retornos finais já foram conferidos), para nenhum editar durante o e2e, e rodar `pnpm nx e2e backoffice-e2e` (Chromium) pela trava e pelo `heavy-run`, em segundo plano; 2) `pnpm e2e:full` (todos os browsers): é o nível do release, e a política do repositório é "rápida por padrão, completa só no release".
- **Escolhida**: 1.
- **Fonte**: `AGENTS.md` da raiz ("Comandos de validação" e a política), rule `agent-orchestration`.

### Validação de fechamento (18:51): uma falha no e2e

- **Fato**: `pnpm nx e2e backoffice-e2e` passou em 171 de 172 testes (5,1 min). Falhou `process-loop.spec.ts:121` ("aponta a conexão que fecha um ciclo sem Laço"): o teste procura a conexão pelo nome exato "Conexão de Ficou bom? para Corrigir, Não", mas o painel acrescenta o problema ao nome da conexão com erro ("... Não. Problema: <mensagem>", comportamento existente, `process-graph.spec.ts:238`); o agente tinha avisado do risco nessa asserção.
- **Opções**: 1) corrigir o teste para o nome com o problema (o erro é do teste, e a tela mostra o que deve); 2) mudar o nome da conexão no painel: mudaria um comportamento existente e testado.
- **Escolhida**: 1; roda de novo só esse arquivo de spec.
- **Fonte**: `scratchpad/close-e2e.log`, linhas 250 a 271; `error-context.md` do teste (o nome real da conexão).

### 05.15 (18:52): quem faz a conferência pela tela e com qual roteiro

- **Questão**: a conferência no navegador (roteiro da entrega 2 e um processo com lista, "para cada" e Laço) é longa e lê muitas páginas; o painel tem de rodar na porta 3000 e o BFF local na 4020, contra o Floci implantado.
- **Opções**: 1) um agente com o Playwright do MCP compartilhado, que sobe o BFF e o painel, faz o roteiro com a `ana@example.com` (administra a plataforma), guarda capturas no scratchpad e para os servidores no fim, como na 04: ganha o contexto principal livre para o fechamento; perde a leitura direta das telas, que fica nas capturas e no retorno. 2) no contexto principal: gasta o contexto restante com as leituras das páginas.
- **Escolhida**: 1. Roteiro: (a) quadro com as colunas "Entrada", "Em revisão" (limite rígido 1) e "Concluído", processo com abertura paralela ("Cotar" e "Reservar"), junção, "Revisão" com o marco na coluna "Em revisão" e Fim; vínculo com "Esperar uma vaga"; um cartão ocupando "Em revisão"; os dois ramos rodam, a revisão não abre, o cartão mostra "Aguardando vaga" com coluna, ocupação, limite, desde quando e prazo; tirar o ocupante faz o cartão entrar uma vez e a revisão abrir uma vez; (b) disputa: dois cartões esperando a mesma coluna cheia, uma vaga aberta, só um entra; (c) processo com etapa de lista, "Para cada" de teto 2 e um Laço de retrabalho com máximo 2: no máximo dois itens abertos, "Item N: valor", o andamento no diagrama, o resultado nos dados do cartão, e o Laço saindo pelo limite.
- **Por quê**: rule `frontend-delivery` (o recurso só está pronto conferido pela tela, no navegador); regra global de subagentes (delegar o que lê muito).
- **Fonte**: plano 05 (05.15 e critérios de aceite); relatório da 04 (04.17).

### 05.15: escolhas do agente da conferência pela tela, lidas às 19:29

Origem: `/tmp/claude-1000/s/461880456410/scratchpad/05-15-retorno.md` (V1 a V10; capturas e logs em `/tmp/claude-1000/s/461880456410/scratchpad/05/tela/`), adotadas pelo orquestrador no momento da leitura; a recomendação de cada uma é do agente.

- **V1. Workspace**: opções: 1) criar "Conferência 05" pela tela; 2) reusar o da 04 (mistura os ids). Escolhida: 1 (`70018a92-0ebe-42a6-b850-0ee4cf9ce43d`).
- **V2. Onde gravar as capturas**: opções: 1) `.playwright-mcp/05-tela/` (ignorado pelo git) copiado para o scratchpad; 2) mudar a configuração do serviço do Playwright; 3) só snapshots de texto. Escolhida: 1.
- **V3. Nomes**: opções: 1) nomes de domínio ("Pedidos", "Revisão paralela 05", "Itens com laço 05"); 2) nomes técnicos. Escolhida: 1.
- **V4. Quem decide as etapas humanas**: opções: 1) Ana com o papel "Administrador" e as etapas atribuídas a ele; 2) papel "Revisores" novo; 3) outra pessoa. Escolhida: 1.
- **V5. Movimento recusado com 500 por tempo esgotado do BFF (carga até 4,4)**: opções: 1) "Tentar de novo" da tela (repete o mesmo pedido); 2) recarregar e mover de novo (risco de mover duas vezes); 3) conferir no DynamoDB antes. Escolhida: 1.
- **V6. Uma vaga só na disputa**: opções: 1) decidir a "Revisão" do "Pedido A" e movê-lo à mão para "Concluído"; 2) movê-lo com a "Revisão" aberta. Escolhida: 1.
- **V7. Cartão criado duas vezes por engano do agente**: opções: 1) cancelar o processo do duplicado e arquivá-lo; 2) deixá-lo como terceira espera; 3) arquivar sem cancelar. Escolhida: 1.
- **V8. Desenho do processo das coleções**: decisão "Ficou bom?" pelas condições, lendo a caixa de uma tarefa "Conferir", e o Laço "Retrabalho" (máximo 2) com o limite num Fim próprio; o ramo "Não" ligado primeiro direto, para mostrar o erro de ciclo sem Laço.
- **V9. Onde executar as coleções**: opções: 1) quadro novo "Coleções", sem marco; 2) segundo vínculo no "Pedidos". Escolhida: 1.
- **V10. A decisão parou para uma pessoa** (a condição sem `has()` não pôde ser calculada, como manda o ADR 0019): opções: 1) seguir escolhendo "Não" pela tarefa da decisão; 2) corrigir a condição e recomeçar. Escolhida: 1.

### 05.15 (19:29): o que fazer com os achados da conferência pela tela

- **D-texto do diálogo "Limite da coluna"** (defeito desta entrega): diz que "processos continuam movendo, e o histórico registra a entrada acima do limite", o que contradiz o ADR 0042. Opções: 1) reescrever: quem arrasta ou cria vê o aviso e o card fica, as regras do quadro também param no limite, e o processo segue a opção do vínculo (espera a vaga ou entra acima do limite); 2) manter. Escolhida: 1.
- **Causa com vários itens abertos repete o nome** ("A etapa "Processar itens", "Processar itens" espera...", desta entrega; o mesmo padrão com duas etapas diferentes já existia): opções: 1) nomes sem repetição e concordância ("A etapa X espera" e "As etapas X e Y esperam"), com o spec de e2e do subprocesso atualizado ao texto novo; 2) só tirar a repetição. Escolhida: 1.
- **Frase do vínculo cita a coluna cheia sem marcos** (desta entrega): opções: 1) a linha só aparece quando a versão tem marcos; 2) manter. Escolhida: 1.
- **`run.start-requested.v1` e `card.milestone-applied.v1` como "Mudança registrada." no histórico**: já era assim na `main`; fica de fora, para o relato do fechamento (Regra do Escoteiro).
- **A linha do tempo da execução não registra o Laço**: é a decisão D7 do 05.10 (o efeito `loop-passed` vale para a trilha da simulação; a linha do tempo do `run` não ganhou evento); fica como está, registrado.

### 05.15 (19:31): teste do vínculo novo depois da frase só com marcos

- **Fato**: com a linha da coluna cheia só para vínculo com marco, o teste "propõe esperar a vaga no vínculo novo e ativa a opção de passar do limite" (`process-bindings-field.spec.tsx`) falhou: ele ativava um vínculo sem marco e procurava a linha.
- **Opções**: 1) o teste escolhe a coluna do marco antes de ativar (como os vizinhos fazem), mantendo o que ele confere (padrão `wait`, `exceed` gravado e a linha na lista); 2) tirar a conferência da linha. Escolhida: 1; o comportamento novo (sem marco, sem linha) ganhou teste próprio em `binding-text.spec.ts`.
- **Fonte**: `scratchpad/fix-0515.log`.

## Conferência do relatório antes de concluir (19:33)

Conferido contra as decisões da sessão e os retornos de todos os agentes, cada um com entrada própria acima: inventários do 05.1 (sem decisões, só fatos); 05.5 (D1 a D15); 05.2 a 05.4 (D1 a D21, D22 e a volta à D8); 05.6 (D23 a D28); 05.8 (D1 a D19); 05.9 serviços (D1 a D21) e painel (L1 a L11); 05.10 serviços (D1 a D12) e painel (C1 a C8); 05.14a (E1 a E6); 05.11 serviços (D1 a D11) e painel (P1 a P13, E1 a E3, V1 e V2); revisão da espera (A1 a A6, S1 e S2) e correções (R1 a R14); 05.12 (D1 a D3); 05.15 (V1 a V10); e as escolhas do orquestrador na validação de fechamento e na documentação.

Pendências para o mantenedor:

- **Lacuna da rule `services-java`**: pacote de handler agendado (`ReconcilerHandler` ficou em `adapters/in/stream`); a recomendação é registrar na rule que o handler agendado da aplicação de gatilhos não HTTP mora em `adapters/in/stream`, ou criar `adapters/in/schedule`.
- **S2**: pedido de marco reentregue depois das 24 horas do recibo de idempotência substitui a espera atual (limite do recibo de todo comando do `board`, ADR 0032).
- **Limite da D12 do 05.5**: a etapa de outro ramo aberta no mesmo passo de um marco espera a vaga junto (ADR 0042).
- **Commit, push e PR** da entrega.

### Fechamento (12/12 21:35): como agrupar os commits

- **Questão**: 421 arquivos alterados em 19 projetos, mais ADRs e planos; o PR tem no máximo 100 commits (rule `github-tracking`).
- **Opções**: 1) um commit por projeto Nx, na ordem das dependências (contratos, bibliotecas do processo, serviços, BFF, painel, e2e, ADRs e planos), como no PR #34 da 04: ganha o histórico que se lê por parte do sistema e cada commit compilando sobre os anteriores; perde a separação por recurso dentro de um projeto (espera por vaga e coleções juntas no `board-core`, por exemplo). 2) um commit por recurso (espera, lista, Laço, "para cada"): ganha a leitura por recurso; perde, porque vários arquivos têm mudanças de mais de um recurso e exigiriam dividir trechos à mão, com risco de commits intermediários sem compilar. 3) um commit só: perde a leitura e a reversão por parte.
- **Escolhida**: 1, com as duas correções do SonarCloud do PR #34 num commit `fix(backoffice)` próprio (o trecho de `draft-fields.ts` separado do resto do arquivo), e o relatório da 04 no commit dos planos, como o mantenedor decidiu às 10:28.
- **Por quê**: segue o formato da entrega anterior (`git log` de `b317869d` para trás) e o `scope-enum` do `commitlint.config.mjs` (nome do projeto Nx).
- **Fonte**: `git status --short` às 21:35; `project.json` de cada pasta.

### Fechamento (12/12 21:36): rodapé de sessão no primeiro commit

- **Fato**: o primeiro commit (`fix(backoffice)`) saiu com um rodapé de atribuição da sessão, que a instrução global do mantenedor proíbe em commits.
- **Opções**: 1) corrigir a mensagem com `--amend` antes de qualquer push: ganha o histórico sem atribuição; perde nada, porque nada foi enviado. 2) reescrever depois: perde, porque exigiria force push.
- **Escolhida**: 1; os commits seguintes saíram sem o rodapé.

### Fechamento (12/12 21:40): análise do SonarCloud antes do push, a pedido do mantenedor

- **Pedido do mantenedor** (21:37): "rodar analise do sonar aqui para não perder tempo no CI".
- **Opções**: 1) `sonar analyze --base main` da CLI do SonarQube, já autenticada na organização `mateusmacedo`, com o projeto `mateusmacedo_process-platform`: ganha os achados das regras do projeto nos arquivos alterados contra a `main`, em minutos e sem enviar análise ao SonarCloud; perde a cobertura e a duplicação do código novo, que só a análise completa mede (a cobertura de cada projeto já passou de 90% na validação da entrega). 2) o `sonar-scanner` com os mesmos parâmetros do `sonar.yml` (testes com cobertura de todos os projetos afetados, bytecode do Java): ganha o quality gate igual ao do CI; perde de 20 a 30 minutos de testes na máquina, repetindo o que o CI faz, e envia uma análise da branch ao SonarCloud. 3) as duas.
- **Escolhida**: 1.
- **Por quê**: os achados do PR #34 eram de regra (issues), e não de cobertura ou duplicação; a opção 1 atende ao pedido (não esperar o CI para ver os achados) sem repetir a suíte inteira, que a rule `resource-safety` manda rodar uma vez só.
- **Fonte**: `sonar analyze --help`; `sonar auth status` (conectado ao `sonarcloud.io`, organização `mateusmacedo`); `sonar-project.properties`.

### Fechamento (12/12 21:44): a CLI do Sonar não analisa código nesta conexão

- **Fato**: o `sonar analyze --base main` pulou os 421 arquivos, e a análise de um arquivo só devolveu "Vortex analysis is not available on this connection": a CLI só conferiu segredos (nenhum achado).
- **Opções**: 1) o `sonar-scanner` instalado (`~/.local/bin`, 8.2) com o `sonar-project.properties` e os parâmetros do `sonar.yml`, sobre o bytecode compilado de agora (`./gradlew --no-daemon classes testClasses`), sem rodar de novo a suíte com cobertura e sem os relatórios de cobertura antigos, como análise da branch no SonarCloud, com o token da conexão da CLI passado só no ambiente do comando: ganha os achados de regra do código novo antes do push, em poucos minutos; perde a cobertura (a do PR sai do CI) e cria a análise da branch no SonarCloud. 2) a mesma análise com a suíte completa com cobertura: perde de 20 a 30 minutos repetindo o CI. 3) desistir da análise local e esperar o CI: perde o pedido do mantenedor.
- **Escolhida**: 1.
- **Por quê**: os achados de regra são o que o pedido quer adiantar; a cobertura de cada projeto já passou de 90% e o gate do PR a mede de novo no CI.
- **Fonte**: `scratchpad/sonar-analyze.json` (`skipped`: 421); saída do `sonar analyze --file`.

### Fechamento (12/12 21:51): o `sonar-scanner` morto por memória

- **Fato**: a análise local foi encerrada pelo OOM do `heavy-run` (teto de 4 GB, pico de 4 GB), na análise de TypeScript: o analisador achou 106 `tsconfig.json`, inclusive os da worktree da #33 (`.claude/worktrees/`) e de `tmp/`, que só existem nesta máquina, e o Node subiu com 2.240 MB ao lado da JVM do scanner. Nada foi enviado ao SonarCloud.
- **Opções**: 1) rodar de novo com `sonar.typescript.tsconfigPaths` limitado aos `tsconfig` de `apps`, `packages`, `tools` e da raiz, com `sonar.javascript.node.maxspace=1536` e a JVM do scanner em 1 GB: ganha a análise dentro do teto, com os mesmos arquivos do CI; perde nada. 2) aumentar o limite do `heavy-run`: proibido (rule `agent-orchestration`). 3) desistir da análise local: perde o pedido.
- **Escolhida**: 1.
- **Fonte**: `scratchpad/sonar-local.log`; `journalctl --user` ("oom-kill", "4G memory peak").

### Fechamento (12/12 21:58): os achados da análise da branch não podem ser lidos

- **Fato**: a análise local terminou (`ANALYSIS SUCCESSFUL`, tarefa `AaJs5jiMBpExaGCPUaYw` processada como branch curta), mas a API do SonarCloud responde 403 "Organization is not allowed to access data from non main branches" (plano da organização); e o scanner deixou a pasta `.scannerwork`, fora do `.gitignore`, na raiz do repositório, sem o relatório.
- **Opções**: 1) rodar de novo com `sonar.scanner.keepReport=true` e a pasta de trabalho no scratchpad (`sonar.working.directory`), e ler os achados do relatório do scanner (`issues-<ref>.pb`), filtrados pelas linhas alteradas contra a `main` (`git diff -U0`): ganha os achados das regras do perfil do projeto sem depender da API; perde o que o servidor decide depois (achados já existentes que o rastreamento reconhece, filtros do servidor), que pode deixar um falso alarme ou outro. 2) abrir o PR e ler a análise do PR no CI: perde o pedido (não esperar o CI). 3) parar a análise local.
- **Escolhida**: 1; a `.scannerwork` da raiz foi para a lixeira.
- **Fonte**: `sonar api get /api/ce/task` e `/api/issues/search` (403); `git check-ignore -v .scannerwork` sem regra.

### Fechamento (12/12 22:02): a terceira rodada também estourou a memória

- **Fato**: com o relatório guardado, a análise morreu de novo pelo OOM do `heavy-run` (pico de 4 GB), ao começar o TypeScript; a segunda rodada tinha passado no limite.
- **Opções**: 1) dividir em duas análises, uma de Java, Go e YAML e outra de TypeScript, JavaScript e estilos (`sonar.inclusions` e `sonar.test.inclusions` de cada lado), cada uma com o relatório guardado num diretório próprio: ganha o pico de memória de uma linguagem por vez, dentro do teto; perde uns 5 minutos a mais e duas análises da branch no SonarCloud (a segunda substitui a primeira, o que não importa, porque a leitura é local). 2) baixar o Node para 1 GB: arrisca o OOM do próprio Node na análise do painel. 3) parar e esperar o CI.
- **Escolhida**: 1.
- **Fonte**: `journalctl --user` ("oom-kill", "4G memory peak", às 22:01); `scratchpad/sonar-local.log`.

### Fechamento (12/12 22:12): os achados da análise local

- **Resultado** (relatórios do scanner em `scratchpad/scannerwork-java` e `scannerwork-ts`, lidos por `scratchpad/sonar-report-issues.py`): 19 achados nas linhas alteradas e 2 em linhas antigas de arquivos alterados.
  - `java:S5778` (9, nos testes): lambda do `assertThrows` com mais de uma chamada que pode lançar, em `CapacityWaitTest` (6), `AdmitCapacityWaitsTest`, `OutboxFactsTest`, `RunValuesTest` e `TaskFormTest`.
  - `java:S1845` (2): os métodos `admitted` e `superseded` de `CardCapacityWaits` com o nome das constantes `ADMITTED` e `SUPERSEDED`.
  - `java:S1135` (2): a palavra "todo" do português ("todo ciclo", "todo número") lida como `TODO` em `UndeclaredLoopRule` e `DecimalSizes`.
  - `java:S6880`: cadeia de `if`/`else` com `instanceof` em `EventBodies.initials`.
  - `java:S1168` (2): `RunOpenSteps.listValue` devolvendo `null` como lista.
  - `java:S1192`: o texto "a etapa" três vezes em `StepStates` (a terceira veio do `progress` desta entrega; a linha apontada é antiga).
  - `typescript:S7776`: `keys.includes` em `for-each-fields.tsx`.
  - `typescript:S6582`: `wait !== undefined && wait.runId` em `card-run-situation.ts`.
  - `typescript:S7503` em `process-section-test-kit.tsx`: já aberto na `main` desde 11/12 (não desta entrega), num arquivo que a branch altera.
- **Opções**: 1) corrigir os 21 na causa antes do push, no padrão dos vizinhos: métodos `admit` e `supersede` (os outros da classe já são verbos: `start`, `join`, `expire`, `retry`, `end`); "cada" no lugar de "todo"; `switch` com padrões (com `case null, default`, que mantém o valor nulo como antes); lista vazia no lugar de `null`, com o chamador devolvendo `null` como já fazia para o campo de fora; constante `STEP`; os argumentos do lambda em variáveis antes do `assertThrows`; `Set` com `has`; encadeamento opcional; o `act` com o callback que devolve `Promise.resolve()`, como na correção do PR #34. Ganha o PR sem achado novo e a `main` sem o achado antigo do arquivo alterado; perde nada. 2) corrigir só os 19 novos: deixa o `S7503`, que a rule `ci-quality` manda corrigir na causa, num arquivo que esta branch já altera. 3) esperar o CI: perde o pedido.
- **Escolhida**: 1; as correções entram como `fixup` nos commits de cada projeto, porque nada foi enviado ainda (o do `S7503` vai no commit do painel, o último que altera o arquivo, para o `rebase` não conflitar).
- **Por quê**: rules `ci-quality` e `github-tracking` (achado corrigido na causa, antes do merge).

### Fechamento (12/12 22:21): validação das correções e a análise de novo

- **Validação das correções**: `./gradlew --no-daemon --max-workers=2` com `spotlessApply` e `test` de `board-core` (895 testes), `board-consumer` (42), `board-persistence` (200), `run-core` (130), `task-core` (159), `process-core` (239), `process-cel` (102), `process-graph` (205) e `run-persistence` (70), sem falha (a primeira chamada não começou: o zsh leu `:$p:s` como modificador e montou nomes de tarefa errados); `pnpm nx test backoffice` com os 7 specs afetados (61 testes) e `tsc --noEmit` do painel, sem erro; `biome check` dos 3 arquivos de TypeScript, sem mudança.
- **Commits**: as correções entraram por `fixup` e `rebase --autosquash` nos commits de cada projeto; a árvore final é a mesma de antes do `rebase` (23 commits, nenhum `fixup` sobrando).
- **Análise de novo**, nas duas partes: 0 achados no Java, Go e YAML e 0 no TypeScript, inclusive o `S7503` antigo.

### Fechamento (12/12 22:30): o push caiu com o `pre-push` passando

- **Fato**: o `pre-push` passou (218 tarefas, 67 do cache, 6 min 58 s, o `backoffice:test` com 3 min 41 s), mas o GitHub fechou a conexão SSH, aberta antes do hook e ociosa durante ele ("Connection to github.com closed by remote host", saída 141); a branch não chegou ao remoto.
- **Opções**: 1) repetir o push: o hook roda de novo, agora do cache do Nx, em segundos, e a conexão não fica ociosa; ganha o push sem pular o hook; perde nada. 2) `--no-verify`: proibido.
- **Escolhida**: 1.
- **Fonte**: `scratchpad/push.log`; `git rev-parse origin/feat/GH-8-parallelism-capacity-collections` sem a referência.

### Fechamento (12/12 23:04): PR #35 e o merge

- **PR** [#35](https://github.com/mateusmacedo/process-platform/pull/35), aberto pelo `pr-create.mjs` (dry-run antes), com a milestone 05, as labels da issue e o Project em "In Progress".
- **Checks**: os 12 passaram ("Análise" em 10 min, "Checks" em 10 min, "E2E" em 5 min, CodeQL, "PR rules", "Format", labels e actionlint); quality gate do SonarCloud `OK` no PR (cobertura do código novo 98,4%, duplicação 1,3%, hotspots revisados 100%), 0 achados e 0 hotspots. O monitor dos checks não emitiu nada em 30 minutos porque esta versão do `gh pr checks` não aceita `--json` e o laço engolia o erro; o estado foi lido direto.
- **Merge**: por rebase, como o mantenedor pediu ("com merge na main") e o repositório exige; `mergeStateStatus` `CLEAN`, 24 commits, `main` ainda em `b317869d`.

### Fechamento (12/12 23:05): a #33 aberta na milestone 05

- **Questão**: depois do merge, a milestone "05 Paralelismo, capacidade e coleções" tem a #8 e o PR #35 fechados e a [#33](https://github.com/mateusmacedo/process-platform/issues/33) aberta (achados do SonarCloud do PR #32, trabalho transversal que veio da 04).
- **Opções**: 1) levar a #33 para a milestone "06 Sinais, pausa, intervenções e subprocessos" e fechar a 05: ganha a 05 fechada com tudo dela fechado, e a #33 na entrega seguinte, como no fechamento da 04; perde nada. 2) fechar a 05 com a #33 aberta: perde a milestone coerente. 3) deixar a 05 aberta: perde a regra "a milestone fecha quando a issue da entrega fecha".
- **Escolhida**: 1.
- **Por quê**: rule `github-tracking`; o mesmo caminho do fechamento da 04 (relatório da 04, "a #33 aberta na milestone 04").
- **Fonte**: `gh issue list --milestone '05 Paralelismo, capacidade e coleções' --state all` às 23:05.

### Fechamento (12/12 23:05): status update, cronograma e o que fica sem commit

- **Questão**: a 05 fechou em 12/12, quatro dias antes do fim previsto (16/12); a rule pede um status update a cada entrega fechada; os registros depois do merge (este relatório e o README do programa) não estão no PR.
- **Opções**: 1) `ON_TRACK`, de 2026-12-01 a 2026-12-31, sem mudar o cronograma, e os registros sem commit, para a branch da 06, como o mantenedor decidiu no fechamento da 04: ganha o mesmo critério das entregas anteriores e nenhum PR só de registro; perde os registros fora da `main` até a próxima branch. 2) antecipar a 06 e as seguintes: perde, porque mudar o cronograma é decisão do mantenedor. 3) um PR só com os registros: perde mais uma rodada de CI sem código.
- **Escolhida**: 1.
- **Fonte**: `plans/backend/README.md` (cronograma); relatório da 04 ("status update e cronograma"); corpo em `scratchpad/status-update-05.md`.

### Fechamento (12/12 23:08): resultado

- PR #35 integrado por rebase às 23:02 (`20ed51ef` na `main`, 24 commits; `git cherry` só com `-`); #8 fechada pelo `Closes #8`, e a #8 e o PR #35 em "Done" no Project 6.
- Milestone "05 Paralelismo, capacidade e coleções" fechada (2 fechados, 0 abertos), depois de a #33 passar para a 06.
- Status update publicado no Project 6: `ON_TRACK`, de 2026-12-01 a 2026-12-31.
- Branch local `feat/GH-8-parallelism-capacity-collections` apagada (era `10f1c469`; a árvore da `main` é a mesma); a branch remota saiu no merge; `main` local em `20ed51ef`.
- `plans/backend/README.md`: "12/12 (concluída)" no cronograma e a linha de 12/12 no Registro.
- Sem commit, para a branch da 06 (o mesmo caminho da 04): este relatório e o README do programa.
- Continuam com o mantenedor: a lacuna da rule `services-java` (pacote do handler agendado), a S2 (pedido reentregue depois do recibo de 24 horas) e o limite da D12 do 05.5, como na conferência das 19:33.
