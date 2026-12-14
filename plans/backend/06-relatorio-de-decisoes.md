# Entrega 06: relatório de decisões

Relatório pedido pelo mantenedor em 12/12/2026, às 23:51: a entrega 06 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo fica no [plano da entrega](./06-sinais-pausa-intervencoes-subprocessos.md). Os horários com "~" foram corrigidos às 00:23 de 13/12: as entradas tinham horários estimados à frente do relógio; a ordem das entradas é a ordem real das escolhas.

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                             | Escolha                                                                                                                                                                                             |
| ----------- | ----------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 12/12 23:50 | O que fazer nesta sessão            | Executar a entrega 06 a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no plano, e trazer antes as decisões pendentes que a bloqueiam, com a recomendação |
| 12/12 23:51 | Como conduzir a entrega 06          | "Seguir até finalizar a entrega adotando os caminhos recomendados, registrando tudo como manda a regra do projeto"                                                                                  |
| 12/12 23:51 | Pendências que bloqueiam a 06       | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                              |
| 13/12 10:56 | Commit, push, PR e merge da entrega | "Segue até fechar a entrega, com merge na main"                                                                                                                                                     |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                              | Escolha                                                                                                               |
| ----- | -------------------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| 06.1  | P27: semântica nova em versões antigas | Vale só para versões publicadas depois, com o atributo `semantics` na versão publicada (ausente = 1) (entrada abaixo) |
| 06.1  | Propagação padrão do cancelamento      | Cancelar a filha junto; o autor pode escolher "deixar terminar" no bloco (entrada abaixo)                             |
| 06.1  | P48: motor de execução                 | Já decidida (Temporal); o plano foi realinhado a ela e aos quatro serviços (entradas abaixo)                          |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (12/12 23:52): onde trabalhar e nome da branch

- **Questão**: o checkout principal está na `main` atualizada (`20ed51ef`) com 3 alterações sem commit: o relatório da 05 e o índice do programa (fechamento da 05, que o handoff manda levar para a branch da 06, como na 04 e na 05) e o `.vscode/settings.json` (troca do formatador do editor, feita pelo mantenedor fora das entregas).
- **Opções**: 1) branch nova a partir da `main` no checkout principal, levando as alterações: ganha `node_modules`, caches do Gradle, `.env` e Floci prontos, como na 04 e na 05; perde nada. 2) worktree nova: ganha isolamento; perde a instalação de dependências e os caches.
- **Escolhida**: 1, com a branch `feat/GH-9-signals-pause-interventions-subprocesses`. O `.vscode/settings.json` fica como está, fora dos commits da entrega, porque não é trabalho dela.
- **Por quê**: mesmo critério da 04 e da 05 (relatório da 05, "Início: onde trabalhar e nome da branch"); nome no padrão `tipo/GH-<n>-descricao-curta` do `AGENTS.md` da raiz, em inglês como as anteriores.
- **Fonte**: `git status --short`, `git diff .vscode/settings.json` e `git worktree list` às 23:52; handoff da sessão anterior.

### Início (12/12 23:52): datas da #9 no Project com o começo cinco dias antes

- **Questão**: o Project 6 tem a #9 com início em 17/12 e fim previsto em 18/12; o trabalho começa em 12/12, às 23:52. A #9 passou a `In Progress`, como manda a rule `github-tracking`.
- **Opções**: 1) manter as datas e anotar o começo real no Registro: ganha o cronograma aprovado pelo mantenedor; perde a data de início real no Project. 2) mudar o início para 12/12: ganha o Project fiel; perde: antecipar é mudança de cronograma, que foi decisão do mantenedor nas outras entregas.
- **Escolhida**: 1.
- **Por quê**: mesmo critério da 03, da 04 e da 05 (relatório da 05, "datas da #8 no Project"); se a 06 fechar antes, o status update de fechamento diz isso.
- **Fonte**: `gh project item-list 6` às 23:52 (#9: `Todo`, P2, estimativa 8, de 17/12 a 18/12).

### 06.1 (12/12 23:55): como levantar o estado real para realinhar o plano

- **Questão**: o plano foi escrito para o serviço único `workflow` e para o Step Functions (`states:startExecution.sync:2`, `Wait`, `Catch`, Lambda do portão de pausa, `workflow-core`); a reescrita para os serviços `board`, `process`, `run` e `task` e para o Temporal precisa do estado real do código em três frentes: execução (o workflow interpretador, a API e o núcleo do `run`, as expirações da 04 e da 05), modelagem (catálogo, campos e validação de temporizador, espera por evento, subprocesso e exceção, e como a versão publicada guarda a semântica, para a P27) e telas (painel e e2e).
- **Opções**: 1) três agentes de inventário somente leitura em paralelo, um por frente, cada um gravando o inventário no scratchpad: ganha tempo e deixa o contexto principal limpo para os 18 passos; perde: o resumo de cada agente pode omitir detalhe, conferido depois no arquivo dele. 2) levantar tudo no contexto principal: ganha leitura direta; perde contexto e tempo.
- **Escolhida**: 1, com 3 agentes (o teto da rule `agent-orchestration`), sem edição nem validação.
- **Por quê**: a 04 e a 05 fizeram o mesmo no primeiro passo (relatório da 05, "05.1: como levantar o estado real"); leitura não disputa arquivo nem memória de validação, e a máquina está folgada (carga 0,83, 3,8 GB disponíveis).
- **Fonte**: rule `agent-orchestration`; `uptime` e `free -m` às 23:52.

### 06.1: escolhas do agente do inventário das telas, lidas em 13/12 às 00:04

Retorno em `scratchpad/06/inventario-telas.md` (seção 9). Escolhas internas do inventário, sem efeito no código:

- **T1. Como medir o tamanho de cada item de tela**: opções: 1) horas; 2) contar arquivos por item; 3) escala P, M e G ancorada numa entrega real. Escolhida: 3, ancorada no commit `591e8471` da caixa "Minhas tarefas" (68 arquivos). Por quê: horas dependem de quem executa, e a contagem sem âncora não diz se é muito ou pouco.
- **T2. Onde ancorar "o que existe hoje"**: opções: 1) a descrição do `AGENTS.md` e dos ADRs; 2) o código da branch. Escolhida: 2, com ADR e `AGENTS.md` só como contexto. Por quê: o plano já divergia deles (o "sem e2e" do subprocesso embutido, que tem `process-subprocess.spec.ts`).
- **T3. O que é o "botão de concluir etapa automática por pessoa"**: opções: 1) procurar um botão próprio do temporizador e da espera; 2) tratar o "Decidir a etapa" da tarefa como esse botão. Escolhida: 2, depois de o `rg` não achar componente próprio (só `task-decision-dialog.tsx`). Por quê: temporizador e espera por evento são tarefas humanas hoje (`TaskForm` com `TIMER` e `WAIT_EVENT` no `run` e no `task`).

### 06.1: escolhas do agente do inventário da execução, lidas em 13/12 às ~00:15

Retorno em `scratchpad/06/inventario-execucao.md` (seção 11). Escolhas internas do inventário:

- **X1. Fonte da API do SDK do Temporal**: opções: 1) só o Context7; 2) as fontes do `temporal-sdk-1.42.0-sources.jar` do cache do Gradle e o `javap`; 3) a web. Escolhida: 2, com o Context7 consultado 3 vezes. Por quê: o Context7 não indexa a 1.42.0, e duas buscas voltaram truncadas; o jar é a versão em uso.
- **X2. Escopo**: opções: 1) só a execução; 2) incluir BFF e painel. Escolhida: 1, como pedia o briefing (as telas eram de outro agente).
- **X3, X4 e X5**: o nome da colisão `Intervention`, o sinal por update ou por `signal` e o fuso do `until` ficaram como recomendação, sem decisão do agente; viram as entradas próprias abaixo.

### 06.1: escolhas do agente do inventário da modelagem, lidas em 13/12 às ~00:15

Retorno em `scratchpad/06/inventario-modelagem.md` (seção 9):

- **M1. Nomes do plano** (`workflow`, `workflow-core`, `smoke workflow`, `states:*`): opções: 1) citar o nome do plano; 2) citar o nome real. Escolhida: 2 (`run`, `run-core`, `run-worker`, `process-graph`, `run:smoke:journey`). Por quê: o plano pede comandos exatos do repositório, e os do plano não existem.
- **M2. Fonte da proposta**: opções: 1) declarar "não verificado"; 2) ler a v1.1 em `~/.cache/claude-work/playground/proposta-v1.1.md`, fora do repositório. Escolhida: 2, dizendo que ela está fora do repositório (`docs/proposals/` está vazia).
- **M3. A 04 já mudou versões antigas**: registrado como inferência de leitura de código, sem teste rodado.

### 06.1 (13/12 ~00:17): P27, semântica nova em versões publicadas antes

- **Questão**: temporizador real, sinal e execução filha mudam o que nós que já existem fazem, com os mesmos campos. Hoje nada diz com qual semântica uma versão foi publicada: `NodeTypes.VERSION` só é lida por um teste, a versão publicada não guarda marca, e o `Workflow.getVersion` decide por execução, e não por versão publicada.
- **Opções**: 1) (recomendada no índice) vale só para versões publicadas depois, com um atributo opcional `semantics` na versão publicada (ausente = 1, a época antiga; publicações novas gravam 2), lido pelo worker na carga da versão e passado ao interpretador e à simulação: ganha a imutabilidade e o hash intactos e serve a temporizador, sinal e filha; perde: duas semânticas vivas no interpretador enquanto houver versão antiga. 2) gravar `NodeTypes.VERSION` como `catalogVersion`: ganha um número que já existe; perde: a constante sobe por mudança de forma, e atrelar comportamento a ela confunde. 3) marca dentro do documento: perde: entra no hash e a semântica passa a ser do autor, e não da publicação. 4) republicar tudo: ganha uma semântica só; perde a regra de imutabilidade (ADR 0039) e muda execuções abertas no meio.
- **Escolhida**: 1, com o atributo `semantics` (inteiro) gravado pelo `PublishVersion`, devolvido no resumo da versão e no OpenAPI do `process`, e levado ao histórico do workflow pela atividade que carrega a versão (o replay continua determinístico). Na semântica 1 nada muda; na 2, o temporizador espera sozinho, a espera por evento espera um sinal e o subprocesso que chama versão publicada vira execução filha. O subprocesso desenhado no próprio bloco continua embutido nas duas.
- **Por quê**: é a recomendação do índice e do plano e a única opção que mantém a imutabilidade sem depender de campo novo no desenho; o ramo duplo fica em poucos pontos (`RunStep`, `RunSignals`, a entrada do subprocesso e o despacho do workflow). O achado de que a 04 já muda versões antigas (o `dueIn` vence tarefa de qualquer versão) vai para as pendências do fechamento, sem mudança nesta entrega.
- **Fonte**: inventário da modelagem, seção 3 (tabela 3.4); inventário da execução, 8.6; `plans/backend/README.md`, linha da P27.

### 06.1 (13/12 ~00:17): propagação padrão do cancelamento da mãe para a filha

- **Questão**: quando a execução mãe é cancelada, o que acontece com a filha em curso.
- **Opções**: 1) (recomendada no índice) cancelar a filha junto, e o autor pode escolher "deixar terminar" no bloco: ganha nenhuma execução órfã por padrão e o histórico da mãe fecha com a filha; perde: a filha perde o trabalho em curso. 2) deixar terminar por padrão: ganha o trabalho da filha; perde: a filha segue com tarefas abertas depois de a mãe fechar e liberar o cartão.
- **Escolhida**: 1. No Temporal, "cancelar junto" é `ParentClosePolicy.REQUEST_CANCEL` com `ChildWorkflowCancellationType.WAIT_CANCELLATION_COMPLETED` (a mãe espera a filha fechar e só então grava o cancelamento); "deixar terminar" é `ABANDON` nas duas. Campo novo `cancelPropagation` no subprocesso: `cancel` (padrão) ou `let-finish`.
- **Por quê**: é a recomendação do índice e do plano, e casa com o critério de aceite "consulta do histórico após cancelamento, com mãe, filha e compensação". O `run.closed.v1` da filha não libera o cartão da mãe, porque o `board` só libera quando o `runId` é o do cartão (ADR 0040).
- **Fonte**: inventário da execução, 8.7; plano 06, "Decisões pendentes".

### 06.1 (13/12 ~00:18): nome da falha que espera uma pessoa (colisão com `Intervention`)

- **Questão**: no `run`, `Intervention` já é o pedido de cancelar, pausar ou retomar (`run-core`, `InterventionBody` no OpenAPI, `pending`), e o painel tem `RunIntervention` com o mesmo sentido. A "intervenção" do plano é outra coisa: a etapa que parou e espera uma pessoa resolver.
- **Opções**: 1) manter `Intervention` como pedido de controle e chamar a nova de `Incident` no código e na API (`incidents`), com "Intervenções" como nome da tela: ganha nenhum contrato publicado mexido; o termo é o de mercado para isso (o "incident" do Camunda e do Operaton); perde: o nome da tela não é tradução literal do código. 2) renomear o pedido de controle para `ControlRequest` e usar `Intervention` na nova: ganha o vocabulário do plano em todo lugar; perde: renomeia classes, OpenAPI, testes, o painel e o e2e da 03. 3) outro nome.
- **Escolhida**: 1. Código e API: `Incident`, `incidents`, `incidentId`; tela e textos: "Intervenções". O glossário fica no ADR novo.
- **Por quê**: recomendação do inventário da execução (5.6); o repositório já tem nomes de código que não traduzem a tela ao pé da letra (`run` e "Execuções", `capacity wait` e "Aguardando vaga"), e a opção 2 mexe em contrato da 03 sem ganho de comportamento.
- **Fonte**: inventário da execução, 5.6; inventário da modelagem, 8.1.

### 06.1 (13/12 ~00:18): rotas novas no formato do repositório

- **Questão**: o plano escreve `/v1/runs/{id}/...` e `/v1/workspaces/{ws}/interventions`, e lista `pauses` e `resumptions` como novas.
- **Opções**: 1) tudo sob `/v1/workspaces/{workspaceId}/runs/{runId}/...` (`signals`, `children`, `incidents/{incidentId}/resolutions`) e a lista do espaço em `/v1/workspaces/{workspaceId}/incidents?state=open`: ganha o padrão do ADR 0033 e da P04; perde: a lista pede uma expressão nova no roteador do e2e (senão cai no `board`). 2) a lista sob `runs/`: ganha o roteador do e2e sem mudança; perde: `runs/incidents` disputa com `runs/{runId}`.
- **Escolhida**: 1. `pauses`, `resumptions` e `cancellations` já existem e ficam; muda o que a pausa faz (entrada da pausa abaixo).
- **Por quê**: toda rota é `/v1/workspaces/{workspaceId}/...` (ADR 0033); incidente é recurso do espaço, listado por estado, e o custo no e2e é uma expressão.
- **Fonte**: inventário das telas, 4 e 8.3; inventário da modelagem, 6 e 8.2.

### 06.1 (13/12 ~00:18): como o sinal chega e é deduplicado

- **Questão**: o sinal precisa ser deduplicado por identificador, validado contra a ativação e ter entrega registrada; no Temporal, `signal` não tem identificador, e `update` tem (`updateId`) e validador.
- **Opções**: 1) update `signal` com `updateId` igual ao identificador do sinal e validador (o molde do `decide`), e o identificador é o `Idempotency-Key` da rota: ganha três barreiras (recibo de idempotência da API, `updateId` no workflow, validador que recusa a ativação que já não espera); perde nada. 2) `signal` com um conjunto em código (como o marco): ganha simplicidade; perde a recusa síncrona e a deduplicação depois do replay depende de código nosso.
- **Escolhida**: 1. Rota `POST .../runs/{runId}/signals` com `Idempotency-Key` (o identificador do sinal), corpo com `activationId` e `eventName`; `202` com o recibo (a mesma chave devolve o mesmo recibo), `409 activation_not_waiting` conferido na projeção quando a ativação não espera aquele evento; comando interno `run.signal-requested.v1`, sem esquema, como os de controle; fatos de entrega e recusa na linha do tempo. O sinal endereça execução e ativação; a correlação por chave de negócio fica para a 07, junto do sinal enviado por sistema com credencial própria (fora do escopo), porque só quem não conhece a execução precisa dela; o editor não ganha campo de correlação nesta entrega.
- **Por quê**: o repositório já deduplica decisões assim (ADR 0032, "sinais repetidos com o mesmo id de update"); recomendação do inventário da execução (8.1).
- **Fonte**: inventário da execução, 8.1; ADR 0032; plano 06, "Fora de escopo".

### 06.1 (13/12 ~00:18): fuso do temporizador por data

- **Questão**: o `until` do temporizador é "data e hora locais" sem fuso (`CalendarText`, editor); o temporizador real precisa de um instante, e não há fuso de espaço, processo ou serviço.
- **Opções**: 1) o editor grava o deslocamento do navegador junto da data (`AAAA-MM-DDTHH:MM±HH:MM`), a validação aceita as duas formas e avisa quando falta o deslocamento, e o `run` lê o valor sem deslocamento como UTC: ganha o instante que a pessoa escolheu; perde: rascunho antigo sem deslocamento vence em UTC até ser salvo de novo (o aviso diz isso). 2) UTC sempre: perde: a pessoa escolhe 10:00 e o temporizador vence às 07:00 de Brasília. 3) fuso fixo `America/Sao_Paulo`: ganha simplicidade; perde: fuso escrito no código, errado para quem está em outro fuso. 4) fuso por espaço: perde: conceito novo no `access`, fora do escopo.
- **Escolhida**: 1.
- **Por quê**: guarda o que a pessoa viu na tela, sem conceito novo; o aviso cobre o rascunho antigo, num ambiente de dados descartáveis.
- **Fonte**: inventário da modelagem, 1.2 e 3.4; inventário das telas, 2.1 e 8.5.

### 06.1 (13/12 ~00:19): pausa em ponto seguro no workflow do Temporal

- **Questão**: no Step Functions, "ponto seguro" eram os ramos em curso; no workflow de hoje a pausa é imediata (não há trabalho automático em curso), as decisões param de valer já no pedido, a resposta do marco é aplicada mesmo pausada e nenhum prazo vence durante a pausa. A proposta (v1.1, seção 7) pede que os prazos sigam a política publicada inclusive durante a pausa.
- **Opções**: 1) pausa em duas fases: no pedido, as decisões passam a ser recusadas (como hoje); o trabalho em curso (resposta de marco pedida antes, execução filha, vencimento de prazo) continua e o que ele abriria fica retido num portão antes de cada novo despacho; a execução fica "pausa solicitada" até não haver marco esperando resposta e as filhas estarem pausadas, e só então vira "pausada" e emite `run.paused.v1`; a retomada solta o portão; prazos vencem durante a pausa (a tarefa sai como vencida) e o caminho de vencimento fica no portão: ganha a semântica da proposta e um portão único; perde: muda comandos do workflow (marcador `getVersion("pause-gates")`) e o `run.paused.v1` passa a sair no ponto seguro. 2) manter a pausa imediata e só mostrar "pausa solicitada": ganha nada a mudar no workflow; perde o ponto seguro com filha e a política de prazo da proposta.
- **Escolhida**: 1. A pausa da mãe vai às filhas; numa filha, pausar e retomar são recusados (`409 run_is_child`, controlados pela mãe), e cancelar a filha vale (vira incidente na mãe).
- **Por quê**: é o comportamento que o plano e a proposta pedem, com o mecanismo de estacionar que o marco já usa (ADR 0042); a pausa da filha controlada pela mãe evita duas fontes de retomada para a mesma execução.
- **Fonte**: inventário da execução, 8.3; inventário da modelagem, 7.1 (proposta v1.1); `InterpreterWorkflow.java`, notas de pausa e vencimento.

### 06.1 (13/12 ~00:19): forma do ciclo de vida de duas dimensões

- **Questão**: o plano pede seis estados de execução (início pendente, ativa, pausa solicitada, pausada, em cancelamento, encerrada) e um estado por ativação (executando, aguardando pessoa, sinal, capacidade, intervenção). Hoje: `lifecycle` com 4 valores mais `pending` (`cancel|pause|resume`), e `waiting` só `person|milestone`; o leitor do painel recusa a página inteira com valor desconhecido, e o `lifecycle` está na chave do `gsi1`.
- **Opções**: 1) manter `lifecycle` e `pending` (a pausa solicitada é `active` com `pending.kind = pause`, e o início pendente é o `404` de hoje) e ampliar só o `waiting` da ativação (`person`, `milestone`, `time`, `signal`, `incident`, `child`), com os leitores do painel e o falso atualizados na mesma entrega: ganha nenhuma chave ou valor persistido mudado; perde: o estado "pausa solicitada" é um par, e não um valor. 2) `lifecycle` com 6 valores: ganha o valor explícito; perde: muda a chave do `gsi1` e o filtro da lista.
- **Escolhida**: 1. "Aguardando vaga" continua vindo do `board` (a ativação é `milestone`, e o cartão já mostra a espera).
- **Por quê**: recomendação do inventário da execução (8.5) e do das telas (7.3); os seis estados já são expressos sem mudar dado gravado.
- **Fonte**: inventário da execução, 5.3 e 8.5; inventário das telas, 4 e 7.2.

### 06.1 (13/12 ~00:19): origens e resoluções dos incidentes nesta entrega

- **Questão**: o plano liga o incidente ao `Catch` de uma atividade, mas as tarefas automatizadas ainda são concluídas por pessoa (P07) e o `activity-worker` é da 07; "verificar efeito incerto" depende de atividade real.
- **Opções**: 1) incidente com três origens reais na 06: tarefa humana ou aprovação vencida com a política "abrir intervenção", espera por vaga vencida (`board`) e execução filha que falha ou é cancelada; resoluções `retry` (repetir), `skip` (pular, com a saída quando a etapa tem escolhas), `confirm` (confirmar resultado, com os valores) e `reassign` (reatribuir), com as permitidas devolvidas pelo `run` (`allowedResolutions`) para a tela não repetir a regra; a política de falha da tarefa automatizada e "verificar efeito incerto" vão para a 07: ganha só o que tem origem e teste; perde: duas resoluções do plano mudam de entrega. 2) implementar todas as resoluções e o `Catch` sem origem real: perde: código sem caminho de uso nem teste de ponta a ponta.
- **Escolhida**: 1.
- **Por quê**: o plano da 07 já diz que "resultado incerto vira intervenção" e depende da 06; o inventário da execução recomenda declarar as origens que existem (8.4).
- **Fonte**: inventário da execução, 8.4; plano 07; `plans/backend/README.md`, ordem das entregas.

### 06.1 (13/12 ~00:19): como a etapa vencida volta a abrir (repetir, reatribuir)

- **Questão**: o `task` recusa decisão desde o `dueAt` (`task_expired`) e não muda o `dueAt`; o inventário propôs uma mensagem nova `run` -> `task` para limpar ou trocar o prazo e o responsável.
- **Opções**: 1) a etapa vencida sai como vencida (`task.withdrawn.v1`, que já existe) e, ao repetir ou reatribuir, o interpretador reabre a etapa como ativação nova (evento novo de reabertura), que gera `task.dispatched.v1` com tarefa nova, prazo novo e o responsável escolhido: ganha nenhuma mensagem nova entre `run` e `task` e o histórico da tarefa vencida fica intacto; perde: a tarefa reaberta tem outro `taskId`. 2) mensagem nova que troca `dueAt` e responsável da mesma tarefa: perde: esquema, destino e método novos no `task` para um caso que a opção 1 cobre.
- **Escolhida**: 1. A política "reatribuir" no vencimento faz o mesmo sem incidente: sai a vencida e abre a nova com o responsável da política e o mesmo prazo relativo. Campo novo `onExpiry` na tarefa humana e na aprovação: `expired-path` (padrão, o de hoje), `open-incident` e `reassign` (com o responsável no modelo do `assignee`).
- **Por quê**: reaproveita as mensagens que existem (ADR 0040) e mantém o `task` sem regra nova.
- **Fonte**: inventário da execução, 6.1 e 6.3.

### 06.1 (13/12 ~00:19): vencimento da espera por vaga abrindo incidente

- **Questão**: o `board` vence a espera e grava `card.capacity-wait-expired.v1`, mas o fato não tem esquema, destino nem rota, e o `run` não sabe do vencimento (ADR 0042: "a intervenção aberta pelo vencimento fica para depois").
- **Opções**: 1) esquema `card.capacity-wait-expired.v1` em `packages/contracts`, destino `board` -> `run-inbox` no Terraform e rota no worker; o vencimento sempre abre incidente no marco; resoluções `retry` (o `run` pede o marco de novo com `card.milestone-requested.v1`, que põe o cartão no fim da fila, como o "Tentar de novo" do `board`) e `skip` (o `run` segue sem o marco): ganha nenhuma mensagem nova além do fato que já existe; perde: no `skip`, o cartão segue mostrando "Vaga não abriu no prazo" até o próximo marco ou o fim da execução (limite registrado). 2) opção nova no vínculo para escolher a política: perde: campo e tela a mais sem pedido.
- **Escolhida**: 1.
- **Por quê**: sem o incidente, o processo espera para sempre em silêncio; o pedido de marco repetido já é tratado pelo `board` (decisão D8 da 05).
- **Fonte**: inventário da execução, 6.2 e 6.3; ADR 0042; relatório da 05, D8.

### 06.1 (13/12 ~00:20): modelo da execução filha

- **Questão**: hoje o subprocesso roda dentro do mesmo workflow, com a cópia do desenho no nó; a execução filha precisa de `runId` próprio, mas `ProcessRun` e `run.start-requested.v1` exigem cartão, quadro e vínculo, e o `board` reserva o cartão para uma execução.
- **Opções**: 1) na semântica 2, o subprocesso que chama versão publicada (`called`) inicia um workflow filho com a versão chamada lida do `process` (imutável), `workflowId` determinístico a partir da mãe e da ativação; a filha é gravada pelo worker como execução própria com `parentRunId` e a ativação de origem, herda cartão, quadro e vínculo da mãe só para leitura e delegação, sem reservar o cartão e sem passar pelo `board`; a mãe espera numa ativação `child` e aplica as saídas (CEL) com os dados da filha; a filha usa a semântica da própria versão; o subprocesso desenhado no bloco continua embutido; limite de 5 níveis também na execução (a filha além dele falha e abre incidente na mãe): ganha a filha listável, navegável e cancelável; perde: uma variante de início sem `run.start-requested.v1`. 2) a filha como execução nova pedida ao `board`: perde: o `board` teria de reservar o cartão para duas execuções.
- **Escolhida**: 1. No diagrama, o bloco de subprocesso da mãe mostra o estado do bloco e leva à filha (opção (a) do inventário das telas); a lista de execuções mostra "filha de". A cópia do desenho continua no nó para o editor e o diagrama; na semântica 2, a execução usa a versão chamada.
- **Por quê**: recomendação do inventário da execução (8.6) e do das telas (7.6, menor mudança no diagrama); o `board` só libera o cartão quando o `runId` é o do cartão, então o fim da filha não mexe nele.
- **Fonte**: inventário da execução, 3 e 8.6; inventário da modelagem, 2.2 e 5.3; inventário das telas, 7.6.

### 06.1 (13/12 ~00:20): compensação sem atividade automática real

- **Questão**: a compensação do plano é do desenho ("atividade compensatória" registrada na execução original), mas efeito externo de verdade só existe com as atividades da 07.
- **Opções**: 1) campo `compensation` nas etapas de atividade e de pessoa (o que desfazer e quem faz, no modelo do `assignee`); a execução guarda as etapas concluídas que têm compensação e, no cancelamento, abre as tarefas de compensação em ordem inversa na própria execução, que fica "em cancelamento" até elas terminarem; na 07, a compensação de uma atividade automática vira atividade: ganha o critério de aceite (histórico com mãe, filha e compensação) e o modelo que a 07 completa; perde: na 06, compensar é tarefa de pessoa. 2) deixar a compensação toda para a 07: perde um critério de aceite da 06.
- **Escolhida**: 1, no padrão `Saga` (ordem inversa) dentro do workflow, atrás de um marcador `getVersion`.
- **Por quê**: o inventário da execução descreve esse caminho mínimo (8.8); manter a compensação na execução original é o que o plano pede.
- **Fonte**: inventário da execução, 8.8; plano 06, "Critérios de aceite".

### 06.1 (13/12 ~00:20): atualização da tela sem tempo real

- **Questão**: o painel só relê a execução ao voltar para a aba e depois de cada pedido; "pausa solicitada" que vira "pausada", sinal, temporizador vencido e incidente aberto ficam velhos até lá.
- **Opções**: 1) aceitar até a 08 (tempo real), como o ADR 0017 já registra: ganha nada novo a manter; perde: a pessoa vê o estado novo ao voltar à aba ou ao agir. 2) reler a cada poucos segundos enquanto há pedido pendente ou espera por tempo: ganha a tela viva; perde: polling que a 08 substitui.
- **Escolhida**: 1.
- **Por quê**: a notificação em tempo real é escopo da 08 ("Fora de escopo" do plano), e o custo já está aceito no ADR 0017.
- **Fonte**: inventário das telas, 3 e 8.7; ADR 0017.

### 06.1 (13/12 ~00:20): estrutura do plano reescrito

- **Questão**: como reorganizar os 18 passos escritos para o Step Functions.
- **Opções**: 1) um recurso por vez, de ponta a ponta (serviço, BFF, tela e falso do e2e no mesmo passo), na ordem das dependências: semântica por versão, temporizador, sinal, pausa, incidentes com os vencimentos, execução filha com cancelamento, compensação; depois implantação e smokes, retirada, e2e, documentação e conferência pela tela: ganha a regra `frontend-delivery` (construção) e passos testáveis; perde: passos maiores, feitos por um agente do serviço e outro da tela, com listas de arquivos separadas. 2) todo o backend antes das telas: perde: contraria a regra `frontend-delivery`.
- **Escolhida**: 1, com 13 passos; a infra do Step Functions (`states:*` na L1, Lambda do portão) sai, porque não existe; entram o índice de incidentes na tabela do `run` (L2) e o destino do `card.capacity-wait-expired.v1`. Os comandos de validação passam aos projetos reais (`run`, `run-core`, `run-worker`, `process`, `process-core`, `process-graph`, `task`, `board`, `contracts`, `backoffice-bff`, `backoffice`, `backoffice-e2e`).
- **Por quê**: mesmo critério da 05 (relatório da 05, reescrita do plano no 05.1); a ordem segue as dependências (o temporizador, o sinal e a filha dependem da semântica por versão; a filha depende dos portões da pausa e dos incidentes).
- **Fonte**: os três inventários; rules `frontend-delivery` e `agent-orchestration`.

### 06.1 (13/12 ~00:20): onde registrar as decisões duráveis

- **Questão**: semântica por versão, sinal, pausa em duas fases, incidentes, execução filha e compensação não têm ADR (o próximo número livre é 0043).
- **Opções**: 1) um ADR 0043 com todo o controle da execução, e os ADRs 0017, 0040 e 0042 revistos no passo de documentação: ganha uma fonte única para as decisões que se cruzam; perde: um ADR longo. 2) um ADR por capacidade: perde: decisões que dependem umas das outras (portão da pausa e filha, incidente e vencimento) espalhadas.
- **Escolhida**: 1, escrito agora, com o estado "Aceito" pela delegação do mantenedor, como o 0041 e o 0042.
- **Por quê**: rule `process-enforcement` (decisão de arquitetura vai para ADR junto da mudança); mesmo critério da 05 com o 0041.
- **Fonte**: inventário da modelagem, 7; `docs/adr/README.md`.

### 06.2 e 06.3 (13/12 ~00:22): como conduzir a semântica por versão e o temporizador

- **Questão**: o 06.2 (semântica por versão) e o 06.3 (temporizador) mexem nos mesmos arquivos do serviço (`process-graph`, `process-core`, `run-worker`), e a tela do 06.3 depende só do contrato do `run`.
- **Opções**: 1) um agente do serviço faz o 06.2 e depois o 06.3, em sequência, e um agente da tela faz o 06.3 do painel ao mesmo tempo, contra o contrato combinado no briefing (ativação `time` com `dueAt`); o leitor do painel passa a aceitar de uma vez todos os estados novos da ativação (`time`, `signal`, `incident`, `child`): ganha tempo e listas de arquivos que não se cruzam (`apps/backend` e `packages` de um lado, `apps/frontend` do outro); perde: o falso do e2e só é conferido contra o OpenAPI novo no 06.11. 2) um passo por vez, serviço e depois tela: perde o paralelismo sem ganho de segurança.
- **Escolhida**: 1, com 2 agentes (abaixo do teto de 3), validação de cada um só nos testes do que mudou, uma vez no fim, pela trava única e pelo `heavy-run`.
- **Por quê**: mesmo arranjo da 05 (agente do serviço e agente da tela no mesmo passo); o painel aceitar valores que o serviço ainda não manda não quebra nada, e evita mexer no leitor a cada passo.
- **Fonte**: rule `agent-orchestration`; inventário das telas, 4 e 7.2; `uptime` e `free -m` às 00:22.

### 06.2 (13/12 ~00:22): o que o painel faz com a semântica da versão

- **Questão**: o plano pedia o campo `semantics` no leitor e no falso do painel e do e2e.
- **Opções**: 1) nada no painel: o campo é opcional no OpenAPI do `process`, o leitor ignora campo que não conhece e o falso do e2e continua válido sem ele: ganha um passo menor; perde: a tela não mostra a semântica. 2) mostrar a semântica na lista de versões: perde: informação técnica sem uso para quem opera.
- **Escolhida**: 1; o texto do passo 06.2 no plano foi ajustado.
- **Por quê**: quem opera vê o comportamento (temporizador, sinal, filha), e não o número.
- **Fonte**: inventário das telas, 4 (leitores campo a campo).

### 06.3 (13/12 ~00:22): onde fica a prova no Floci de cada mudança do workflow

- **Questão**: o 06.3 pedia um teste de integração no Floci com o temporizador; cada prova no Floci exige imagem nova do `run-worker`, `apply` e `promote`, e os passos 06.4 a 06.8 mudam o mesmo workflow.
- **Opções**: 1) provas do workflow por passo no ambiente de teste do Temporal (com o tempo saltado) e no replay, e as provas no Floci juntas no 06.9, com uma imagem só: ganha uma construção de imagem em vez de cinco, numa máquina de 14 GB; perde: um defeito que só aparece no Floci é visto mais tarde. 2) imagem e prova no Floci em cada passo: perde tempo e memória sem informação nova a cada vez.
- **Escolhida**: 1; o "Pronto" do 06.3 no plano passa a ser os testes de unidade e do workflow, e o temporizador de 1 minuto no Floci entra no 06.9.
- **Por quê**: a 05 fez o mesmo (a imagem nova do `run-worker` ficou para o 05.12); rule global de recursos (validação pesada uma vez por lote).
- **Fonte**: plano 05, Registro do 05.5 e do 05.12; `~/.claude/rules/resource-safety.md`.

### 06.2 e 06.3: escolhas do agente do serviço, lidas em 13/12 às 01:20

Retorno em `scratchpad/06/06-2-3-servico-retorno.md` (os horários do agente estavam à frente do relógio; vale a ordem). Validação do agente: um comando pela trava e pelo `heavy-run`, 7 projetos com cobertura acima de 90% (ramos de 94,00% a 99,31%), replay de 8 históricos e os dois `openapi.yaml` regerados.

- **D1. Forma da semântica**: opções: 1) value object `Semantics` no `process-graph` (`FIRST` = 1, `CURRENT` = 2, ausente lida como 1), usado pelo `process-core` e pelo worker; 2) `int` com constantes repetidas em três projetos; 3) `enum`. Escolhida: 1, recusando só número menor que 1 (versão de semântica mais nova roda com o comportamento mais novo que o worker conhece). Por quê: o interpretador é o dono da semântica, e os dois consumidores já dependem da lib.
- **D2. Quem grava a semântica**: opções: 1) `ProcessVersion.publish` grava `Semantics.CURRENT` (regra no domínio); 2) o caso de uso a passa. Escolhida: 1. Por quê: rule `services-java` (regra no `domain/model`).
- **D3. Como o interpretador recebe a semântica**: opções: 1) componente do `RunLevel` (`RunLevel.of(graph, published, semantics)`), herdado pelo canvas interno do subprocesso; 2) parâmetro em cada chamada do `Interpreter`. Escolhida: 1, sem a sobrecarga antiga. Por quê: o plano é imutável por execução, como a semântica; o embutido herda a da mãe por construção.
- **D4. O que o interpretador muda no temporizador**: opções: 1) nada; o workflow decide o despacho (tarefa na 1, espera por tempo na 2); 2) recusar a conclusão por pessoa na 2. Escolhida: 1. Por quê: o interpretador já trata o temporizador como espera por tempo nas duas; nenhum caminho cria decisão sem tarefa.
- **D5. Simulação de versão publicada**: opções: 1) `Simulation.run` recebe a semântica e o rascunho usa a corrente, sem rota nova; 2) campo novo no pedido de simulação. Escolhida: 1. Por quê: o `process` só simula o desenho do pedido, e o passo não muda o painel.
- **D6. Leitura do `until`**: opções: 1) `CalendarText` com `hasOffset`, `isMoment` e `momentOf` (`java.time`, deslocamento `±HH:MM` até 18 h, sem `Z`), a mesma leitura na validação e no workflow; 2) `OffsetDateTime.parse` no worker. Escolhida: 1. Por quê: leitura pura e igual nos dois lados; o ADR 0043 fixa a forma `±HH:MM`.
- **D7. Aviso novo e paridade**: opções: 1) `until-without-offset` (aviso, campo `until`) em `JAVA_ONLY`, com teste próprio; 2) editar a fixture do painel à mão. Escolhida: 1. Por quê: o painel nunca teve a regra; a nota do teste separa as regras só do Java.
- **D8. Teste que muda com a regra**: opções: 1) `FieldRulesTest` passa a usar a data com deslocamento no caso sem issue, e o aviso ganha teste próprio; 2) não emitir o aviso. Escolhida: 1. Por quê: a regra mudou de propósito (ADR 0043), e não para o teste passar.
- **D9. Fatos da linha do tempo**: opções: 1) `run.timer-started.v1` e `run.timer-withdrawn.v1`, só na execução (sem esquema), e o vencimento como `run.step-decided.v1` sem saídas; 2) um par genérico de espera; 3) três fatos próprios. Escolhida: 1. Por quê: o mínimo, no padrão de `RunFact`; o painel mostra o tipo desconhecido pelo nome até ganhar texto.
- **D10. `dueAt` só na ativação de tempo**: opções: 1) presente só em `time` (invariante na `Activation`), `null` nas outras no REST e fora do JSON gravado; 2) também na tarefa de pessoa. Escolhida: 1. Por quê: o contrato combinado; o prazo da tarefa já aparece pelo `task`.
- **D11. Como o workflow distingue e fecha o temporizador**: opções: 1) `Dispatched` com a marca `timer`, vencimento por `nearestDue`/`expire`, fechamento como `DecisionTaken` sem saídas, e o temporizador sem vencimento calculável abre como tarefa (caso que a publicação já recusa); 2) ativação que nunca vence; 3) laço separado. Escolhida: 1; a pausa segue como hoje neste passo. Por quê: reaproveita o mecanismo do prazo (ADR 0043).
- **D12. Gravação do histórico novo**: opções: 1) gravar só o cenário novo (`RECORD_HISTORIES` com `--tests`) no mesmo comando da validação; 2) gravar na suíte inteira (regravaria os 7 antigos); 3) escrever o JSON à mão. Escolhida: 1; o README do worker ganhou o comando. Por quê: preserva os históricos que provam o comportamento de antes.
- **D13. Falha da primeira rodada**: a gravação falhou com `ExceptionInInitializerError` (o construtor de `Semantics` lia `FIRST` durante a criação de `FIRST`); opções: 1) constantes de compilação no construtor; 2) tirar a recusa de número menor que 1. Escolhida: 1, e a mesma rodada de novo, que passou.

### 06.4 (13/12 01:21): começar o serviço do sinal antes de a tela do 06.3 terminar

- **Questão**: o agente do serviço terminou o 06.2 e o 06.3; o da tela do 06.3 ainda trabalha nos arquivos do painel que a tela do sinal também usa (`process-steps.tsx`, `run-step-panel.tsx`).
- **Opções**: 1) abrir já o agente do serviço do 06.4 (arquivos do serviço, livres), com o contrato do sinal fixado no briefing, e abrir a tela do 06.4 quando a do 06.3 terminar: ganha tempo sem cruzar arquivos; perde nada. 2) esperar a tela do 06.3 para abrir os dois juntos: perde tempo.
- **Escolhida**: 1. A lista do agente do serviço inclui, além dos serviços, a linha do comando interno em `message_destinations` (`infra/terraform/envs/local/data/main.tf`) e a allowlist do BFF (`run_routes.go`), que nenhum outro agente toca.
- **Por quê**: rule `agent-orchestration` (listas exclusivas, até 3 agentes); o ADR 0043 fixa o contrato do sinal.
- **Fonte**: `git status --short` às 01:20; retorno do agente do serviço do 06.2 e 06.3.

### 06.3: escolhas do agente da tela, lidas em 13/12 às 02:03

Retorno em `scratchpad/06/06-3-painel-retorno.md`. O agente terminou o turno sem gravar o retorno e só o gravou depois de duas mensagens do orquestrador (01:31 e 02:01). Validação do agente: um comando pela trava e pelo `heavy-run` com Biome nos 30 arquivos, Vitest de 21 arquivos (308 testes) e `tsc` do painel, sem erro.

- **T1. `dueAt` ilegível ou nulo**: opções: 1) recusar a execução inteira; 2) descartar só o `dueAt`. Escolhida: 2 (nulo e ausente valem o mesmo). Por quê: campo informativo; recusar derrubaria a página inteira de execuções.
- **T2. Situação do temporizador**: opções: 1) reaproveitar `running`; 2) tipo novo `waiting-timer` ("Aguardando o temporizador", com "Vence em"). Escolhida: 2. Por quê: título e bloco de prazo próprios, como a espera por vaga.
- **T3. Prioridade entre esperas no cartão**: pessoa, depois temporizador, depois marco e as demais; pausa e cancelamento acima de tudo. Por quê: a etapa de pessoa é a única com ação para quem olha.
- **T4. Vários temporizadores**: o mais próximo na situação, cada vencimento na lista de etapas e todos no painel do bloco. Por quê: a situação cabe em quatro linhas.
- **T5. `signal`, `incident` e `child` agora**: opções: 1) um tipo de situação por valor; 2) texto neutro ("está em espera"). Escolhida: 2. Por quê: as telas desses valores chegam no 06.4, no 06.6 e no 06.7.
- **T6. Onde mora o `ProcessMoment`**: opções: 1) importar de `quadro/details` em `processos` (as áreas não se importam); 2) copiar mais um formatador; 3) promover para `shared/process`. Escolhida: 3. Por quê: rule `file-organization` (dois consumidores em pastas diferentes).
- **T7. Arquivo acima de 300 linhas**: `card-run-situation.ts` chegou a 388; o texto e o cálculo das esperas foram para `step-waiting-text.ts` (ficou com 301). Por quê: rule de tamanho de arquivo, um conceito por arquivo.
- **T8. Chave React das ativações sem tarefa**: `taskId` ou `etapa#índice do item`. Por quê: temporizador dentro de "para cada" repetiria a chave.
- **T9. Vencimento no painel do bloco**: componente novo `run-step-timers.tsx`, em vez de crescer `run-step-panel.tsx` (375 linhas).
- **T10. Como o `until` aparece**: opções para valor com deslocamento: 1) mostrar a hora gravada; 2) converter o instante para o fuso do navegador. Escolhida: 2; valor sem deslocamento é mostrado como local e ganha o deslocamento só quando alterado. Por quê: mantém o instante certo para quem abre o rascunho em outro fuso.
- **T11. O que o editor lê no `until`**: aceita `±HH:MM` e também `Z` na leitura, e grava sempre `±HH:MM`. Por quê: o leitor descarta o que não reconhece; perder uma data seria pior. Divergência registrada: o `process` não aceita `Z` (D6 do serviço); como o editor nunca grava `Z`, não há caminho real que a exponha.
- **T12. Teste independente do fuso**: deslocamento simulado por `getTimezoneOffset`, em vez de `TZ` no worker do Vitest. Por quê: a máquina está em -03 e o CI em UTC.
- **T13. Resumo do bloco no desenho**: passa a mostrar o horário no fuso do navegador, para bater com o campo.
- **T14. Texto dos fatos do temporizador**: "Temporizador iniciado, vence em ..." e "Temporizador retirado", como pedido; o corpo do `run.timer-withdrawn.v1` não traz o nome da etapa.
- **T15. Falso do `run`**: `fakeTimerActivation()` e `FAKE_TIMER_DUE_AT`, porque quatro specs montam a mesma ativação.
- **T16. Validação com `tsc`**: acrescentado ao mesmo comando, porque o painel não tem `typecheck` e o Vitest não confere tipos.
- **T17. `run-texts.ts` sem mudança**: o resumo da execução não lista ativações; o vencimento aparece no cartão e no painel do bloco.
- **T18. Marca do temporizador no diagrama**: fica "em curso", como toda ativação; trocar por "em espera" muda o vocabulário do diagrama e fica como possível ajuste.

### 06.3 (13/12 02:03): quando rodar a validação do lote

- **Questão**: o 06.2 e o 06.3 estão prontos nos dois lados, e o agente do serviço do 06.4 edita o `run` agora; os alvos do CI (`lint`, `test`, `typecheck`, `build`) são do orquestrador, uma vez por lote, sem ninguém editando.
- **Opções**: 1) rodar a validação do lote quando o serviço do 06.4 terminar, antes de abrir os próximos agentes, cobrindo 06.2 a 06.4: ganha uma rodada sem disputa de arquivo; perde: um defeito do 06.3 aparece mais tarde. 2) rodar agora: perde: o `affected` pegaria arquivos do `run` no meio da edição.
- **Escolhida**: 1. O 06.3 fica marcado como pronto pelos testes dos agentes, e o Registro anota que a rodada do lote vem depois do 06.4.
- **Por quê**: rule `agent-orchestration` e regra global de carga (não editar durante uma rodada de testes).
- **Fonte**: `ListAgents` às 02:01 (`svc-06-4` rodando).

### 06.4 (13/12 02:03): quem faz a tela do sinal

- **Questão**: a tela do sinal mexe nos mesmos arquivos do painel que o agente da tela do 06.3 acabou de mexer (`process-steps.tsx`, `card-run-situation.ts`, `run-step-panel.tsx`, `run-contract.ts`).
- **Opções**: 1) continuar o mesmo agente, que já leu esses arquivos: ganha a leitura feita e o padrão que ele criou (`step-waiting-text.ts`, `run-step-timers.tsx`); perde: o contexto dele já é grande, e ele encerrou o turno sem gravar o retorno no 06.3. 2) agente novo: ganha contexto limpo; perde a releitura dos arquivos.
- **Escolhida**: 1, com o pedido explícito de gravar o retorno antes de encerrar o turno.
- **Por quê**: os arquivos e o vocabulário são os mesmos do passo anterior; o atraso do retorno foi de formato, e não de trabalho.
- **Fonte**: retorno da tela do 06.3; contrato do sinal no retorno do serviço do 06.4 (seção "Contrato final").

### 06.4: escolhas do agente do serviço, lidas em 13/12 às 02:07

Retorno em `scratchpad/06/06-4-servico-retorno.md` (horários do agente à frente do relógio; vale a ordem). Validação do agente: um comando pela trava e pelo `heavy-run`, 7 projetos com cobertura acima de 90% (ramos de 93,79% a 99,37%), replay de 9 históricos com o JSON das projeções igual ao gravado, `:run:quarkusBuild` e `pnpm nx test backoffice-bff`.

- **D1. De onde o workflow tira o evento aguardado**: opções: 1) `RunStep.eventName()` e um componente `eventName` no `RunOpenStep`, mantendo o construtor antigo; 2) procurar a etapa no plano pelo endereço; 3) guardar o evento em `RunOpenStep.Times`. Escolhida: 1. Por quê: menor mudança, que serve também ao subprocesso embutido; o contrato do `process` não muda.
- **D2. Forma da ativação de sinal**: opções: 1) `Waiting.SIGNAL` com `eventName` opcional e `dueAt` obrigatório em `TIME`, opcional em `SIGNAL`; 2) subtipos de ativação. Escolhida: 1. Por quê: o record é usado em 15 lugares e a persistência lê uma forma só.
- **D3. O mesmo `receivedAt` no recibo repetido**: opções: 1) a ativação guarda o instante do último sinal registrado (`signalReceivedAt`) e o recibo sai de uma função pura sobre a execução; 2) procurar o fato na linha do tempo; 3) lista de sinais na ativação; 4) mudar o recibo da lib `outbox`. Escolhida: 1, com o campo fora do `RunActivation`. Por quê: repetição sem I/O e determinística.
- **D4. Fatos novos**: opções: 1) `run.signal-requested.v1`, `run.signal-wait-started.v1`, `run.signal-wait-withdrawn.v1` e `run.signal-rejected.v1`, com entrega e vencimento como `run.step-decided.v1` (saída `received` ou `expired`); 2) um `run.signal-delivered.v1` próprio; 3) reaproveitar os fatos do temporizador. Escolhida: 1. Por quê: linha do tempo da semântica 2 igual à da 1 na entrega e no vencimento, no molde do temporizador.
- **D5. `updateId`**: opções: 1) a chave do sinal, literal, como diz o ADR 0043; 2) pessoa e chave. Escolhida: 1, com o risco registrado: duas pessoas com a mesma chave forjada na mesma execução fariam o segundo sinal contar como entregue (o painel gera UUID).
- **D6 e D8. Causa da projeção da entrega**: a D6 escolheu `<runId>/signal-<chave>` para a chave do cliente não colidir com as causas do workflow; antes de qualquer código, a D8 trocou pela `eventId` do comando interno, que vai no update (`deliveryId`), como a decisão usa a do `task.decided.v1`. Opções da D8: 1) `eventId` do comando; 2) manter a D6 e buscar as duas causas. Escolhida: 1; a busca "a entrega já deixou fato" saiu do `DeliverDecision` para `HandledDeliveries`, sem mudar a decisão. Por quê: a causa não vem do cliente (cobre a segurança da D6) e a mensagem reentregue da fila de falhas é reconhecida.
- **D7. Id da ativação no contrato**: opções: 1) campo `activationId` em toda ativação do `RunActivation`; 2) a tela tirar o id de outro lugar (não existe). Escolhida: 1. Por quê: sem o id, a rota não serve à tela (rule `frontend-delivery`).
- **D9. Sinal com a execução pausada**: opções: 1) o laço retém o sinal tirado da fila durante a pausa e o reaplica depois do `Resumed`; 2) reter no handler; 3) recusar. Escolhida: 1 (revista na entrada seguinte, para o portão do 06.5).
- **D10. O que mais o validador recusa**: opções: 1) também a ativação que já tem um sinal a caminho (`activation_not_waiting`); 2) deixar os dois passarem e recusar o segundo na aplicação. Escolhida: 1; a execução que não começou recusa com `activation_not_waiting` e a encerrada com `run_closed`. Por quê: recusa síncrona, fora do histórico, no duplo clique com chaves diferentes.
- **D11. Sinal a caminho no encerramento**: opções: 1) cada sinal na fila ou retido sai como `run.signal-rejected.v1` (`run_closed`) pela atividade, no fim e no cancelamento; 2) só log. Escolhida: 1. Por quê: todo sinal termina em entrega ou recusa (ADR 0043).
- **D12. Falha da primeira rodada**: o componente `wait` do record `Dispatched` colide com `Object.wait()`; renomeado para `kind` e a rodada inteira de novo, que passou.

### 06.5 (13/12 02:07): sinal recebido durante a pausa, com o portão

- **Questão**: no 06.4, o sinal recebido na pausa espera a retomada para ser aplicado (D9 do serviço); o ADR 0043 diz que o trabalho em curso continua na pausa (resposta de marco, filha, vencimento) e que o que ele abriria fica no portão, mas não cita o sinal.
- **Opções**: 1) o sinal recebido na pausa é aplicado na hora (a etapa sai como resolvida, com o fato), e o que ela abriria fica no portão, como o vencimento: ganha uma regra só para todo acontecimento externo durante a pausa; perde: muda a D9 do 06.4 (o código do sinal ainda não saiu da branch). 2) manter o sinal retido até a retomada: perde: duas regras para acontecimentos externos (o vencimento aplica e retém o efeito; o sinal espera).
- **Escolhida**: 1, implementada pelo agente do serviço do 06.5 atrás do marcador da pausa (`pause-gates`); o ADR 0043 ganha o sinal na lista do trabalho em curso no passo de documentação.
- **Por quê**: coerência com a regra do vencimento na pausa, que vem da proposta (v1.1, seção 7: "prazos de tarefas e sinais seguem a política publicada, inclusive durante a pausa").
- **Fonte**: retorno do serviço do 06.4 (D9 e observações); ADR 0043, "Pausa em duas fases"; inventário da modelagem, 7.1.

### 06.4: escolhas do agente da tela, lidas em 13/12 às 02:24

Retorno em `scratchpad/06/06-4-painel-retorno.md`. Validação do agente: um comando pela trava e pelo `heavy-run` com Biome em 48 arquivos, Vitest de 25 arquivos (280 testes) e `tsc` do painel, sem erro.

- **U1. `activationId` no leitor**: opções: 1) obrigatório, e a ativação sem ele recusa a execução inteira; 2) opcional no tipo; 3) obrigatório no tipo, lido como texto vazio quando falta, e o botão só aparece com identificador. Escolhida: 3. Por quê: o contrato diz "em toda ativação", e recusar derrubaria a lista por um campo que só o botão usa.
- **U2. `eventName` nulo**: guardado como ausente (`eventName?: string`), como os outros opcionais.
- **U3. Situação do cartão**: opções: 1) texto neutro; 2) tipo próprio `waiting-signal`. Escolhida: 2, com a prioridade pessoa, sinal, temporizador, marco. Por quê: o sinal pede ação de quem tem `executions:manage`.
- **U4. Rótulo do prazo**: "Prazo do sinal:" na situação do cartão (a tela já tem "Prazo da espera:" e "Vence em:") e "Prazo:" na etapa e no painel do bloco.
- **U5. Quando oferecer o registro**: opções: 1) só com a execução ativa; 2) ativa e pausada. Escolhida: 2. Por quê: o serviço aceita o sinal na pausa; em cancelamento e encerrada, a recusa é certa.
- **U6. Chave de idempotência**: vale para um pedido (etapa e evento); corrigir o evento depois de uma recusa gera outra chave. Por quê: a mesma chave com outro corpo é `409 idempotency_key_reused`.
- **U7. Onde moram a janela e o hook**: `shared/process` (`signal-wait.tsx`, `use-signal.ts`, `signal-dialog.tsx`, `signal-registration.tsx`), no molde de `use-reassignment.ts`. Por quê: `quadro` e `processos` não se importam.
- **U8. Como o painel do bloco chega à janela**: opções: 1) prop passada por quatro níveis; 2) provedor `SignalRegistration` com o estado fora do diagrama. Escolhida: 2. Por quê: abrir a janela não renderiza de novo o diagrama (provado em `signal-registration.spec.tsx`); o agente registra que a troca nasceu de uma hipótese errada para uma falha de teste e ficou pelo mérito próprio.
- **U9. Falha de teste no jsdom**: a árvore do diagrama cai ("Maximum update depth exceeded" no `MiniMap` do React Flow) de 60 a 100 ms depois de selecionar um bloco pelo índice do painel, também com etapa de pessoa e sem o sinal; opções: 1) selecionar pelo clique no bloco no spec novo; 2) mexer no `mockReactFlow` ou no painel; 3) esperas e relógio falso. Escolhida: 1. Por quê: não mexe em infraestrutura de teste compartilhada nem em produto por um sintoma medido só no jsdom. Fica como achado para o fechamento (não é desta entrega).
- **U10. Textos da linha do tempo**: os exemplos pedidos, com o motivo na espera retirada e na recusa e o nome da etapa e o prazo no início da espera; a etapa resolvida continua "Etapa ... resolvida".
- **U11. Falso**: guarda toda tentativa de sinal, também a recusada, e aplica as regras do serviço (evento diferente vira `activation_not_waiting`).
- **U12. Tipos dos specs**: os literais de ativação dos specs passaram a ter `activationId`, sem mudar asserção.

### 06.4 (13/12 02:24): arquivos do painel acima de 300 linhas

- **Questão**: `card-run-situation.ts` passou de 301 para 328 linhas e `run-api-fake.ts` chegou a 330; o agente não dividiu porque a rule de tamanho pede alinhar antes.
- **Opções**: 1) dividir `card-run-situation.ts` no próximo passo da tela (a pausa solicitada mexe no mesmo arquivo), levando os construtores das situações de espera para um arquivo vizinho, e deixar os arquivos que já passavam do limite antes da entrega (`run-contract.ts`, `run-step-panel.tsx`, `process-run-viewer.tsx`) para o achado do fechamento: ganha a divisão coesa junto da mudança seguinte; perde nada. 2) dividir tudo agora: perde: mexe em arquivos fora do que a entrega precisa.
- **Escolhida**: 1, com `run-api-fake.ts` dividido do mesmo jeito se crescer no próximo passo.
- **Por quê**: a divisão acompanha quem mexe no arquivo; o que já passava do limite é melhoria fora do escopo (Regra do Escoteiro).
- **Fonte**: retorno da tela do 06.4 (pendências).

### 06.5: escolhas do agente do serviço, lidas em 13/12 às 02:34

Retorno em `scratchpad/06/06-5-servico-retorno.md`. Validação do agente: uma rodada pela trava e pelo `heavy-run`, sem falha, com `run-core` (99,37% de ramos) e `run-worker` (181 testes, 93,67% de ramos), replay de 10 históricos com o JSON das projeções igual ao gravado; o REST não mudou.

- **D1. Onde fica o portão**: opções: 1) no `projectEffects`, projetar as etapas fechadas e guardar os efeitos do passo, na ordem, num record `Gated`, soltos na retomada pelo mesmo `projectEffects`; 2) reaproveitar o `Parked` com campos nulos; 3) reter só os despachos. Escolhida: 1. Por quê: o mecanismo do marco sem campos nulos, e o fim na pausa não encerra a execução pausada.
- **D2. Causa da projeção que solta o portão**: opções: 1) `<runId>/released-<n>`; 2) `<causa original>/released` (estouraria o limite de 128 caracteres); 3) a chave do estado do motor. Escolhida: 1.
- **D3. Portão fechado enquanto guardar algo**: opções: 1) o portão retém também enquanto não estiver vazio, e o que chega entre o pedido de retomada e a soltura entra atrás; 2) só a pausa fecha o portão. Escolhida: 1. Por quê: a ordem de projeção não depende do instante do sinal.
- **D4. Ponto seguro e aviso da pausa**: opções: 1) `atSafePoint()` (hoje, nenhum marco esperando resposta) e `reportPauseAtSafePoint()` no pedido e depois de cada resposta de marco, uma vez só; 2) conferir a cada volta do laço. Escolhida: 1. Por quê: a regra num método, pronta para "filhas pausadas" no 06.7.
- **D5. Ordem da retomada**: opções: 1) `run.resumed.v1` primeiro e soltar depois; 2) soltar antes. Escolhida: 1. Por quê: a tarefa solta nasce com a execução já ativa no `task`.
- **D6. Prazo e estado das etapas retidas**: opções: 1) o prazo começa na soltura e o estado das etapas segue o do interpretador (a retida aparece aberta no diagrama, sem ativação); 2) prazo calculado na retenção (tarefa nasceria vencida); 3) esconder a retida do estado. Escolhida: 1.
- **D7. Fato novo**: opções: 1) nenhum: o ponto seguro é o `run.paused.v1`, que passa a sair nele; 2) `run.effect-held.v1` por item. Escolhida: 1. Por quê: nenhum tipo novo sem consumidor.
- **D8. Onde o marcador `pause-gates` é consultado**: opções: 1) só no laço e só com a pausa pedida; 2) no handler do sinal `pause` (comando fora do laço). Escolhida: 1. Por quê: o marcador só entra nas execuções que pausaram.
- **D9. Como manter provado o comportamento antigo**: opções: 1) `pauseGatesOn()` como método de pacote e uma subclasse de teste que responde falso (`WorkflowRig.beforePauseGates`), usada pelos 5 testes da pausa antiga sem mudar o que conferem; 2) reescrever os testes antigos; 3) gravar antes um histórico de pausa com o código de antes. Escolhida: 1. Por quê: nenhum histórico gravado tem pausa, e reescrever deixaria o ramo antigo sem prova.
- **D10. `view().paused` e o `describe`**: opções: 1) manter (o único uso é o reconciliador, que não corrige pausa); 2) a consulta dizer pausada só no ponto seguro. Escolhida: 1.
- **D11. Projeção e REST**: nada muda; pausa solicitada já é `active` com `pending.kind` `pause` (ADR 0043).
- **D12. Retomada com o fim no portão**: opções: 1) o handler aceita a pausa pedida com algo no portão; 2) `isRunning() || closingParked()` (mudaria o histórico antigo). Escolhida: 1. Por quê: sem isso, a retomada de uma execução cujo fim venceu na pausa seria ignorada para sempre.
- **D13. Onde ficam os testes novos**: classe nova `InterpreterWorkflowPauseTest` com o registro em ordem das chamadas (`FakeActivities.calls()`), em vez de crescer o `InterpreterWorkflowTest` (1.162 linhas).
- **D14. O que entra na validação**: só `run-core` e `run-worker`, sem `:run:test` nem `quarkusBuild`, porque o REST não mudou e o `run-core` só teve Javadoc.

### 06.5: escolhas do agente da tela, lidas em 13/12 às 02:34

Retorno em `scratchpad/06/06-5-painel-retorno.md`. Validação do agente: uma rodada pela trava e pelo `heavy-run` com Biome em 56 arquivos, Vitest de 24 arquivos (240 testes) e `tsc`, sem erro.

- **Q1. Prioridade das situações**: opções: 1) a pausa solicitada abaixo das esperas; 2) acima delas. Escolhida: 2 (cancelamento, retomada solicitada, pausada, pausa solicitada, e só então as esperas). Por quê: quem pediu a pausa precisa saber primeiro que o pedido está de pé e por que não completou.
- **Q2. Causa da pausa solicitada**: a frase do ponto seguro mais, quando há, o marco que falta o quadro responder.
- **Q3. Retomada solicitada**: decidida pelo `pending.kind` `resume`, sem exigir `lifecycle` `paused`.
- **Q4. O que trava Decidir e Delegar**: opções: 1) só a pausa pendente; 2) qualquer pedido pendente. Escolhida: 2 (`blocked = lifecycle !== 'active' || pending !== null`). Por quê: o serviço recusa decisão nos três casos; "Registrar sinal" segue oferecido.
- **Q5. Status da execução**: `runStatusText` usa o `pending` para pausa e retomada; o filtro da lista continua por `lifecycle`, então a pausa solicitada aparece em "Em andamento", com o texto novo.
- **Q6. Aviso do aceite da pausa**: "Pausa pedida. A execução fica pausada quando as etapas em curso chegarem a um ponto seguro; até lá, as etapas não aceitam decisão." O spec `process-run-pause.spec.ts` do e2e afirma o texto antigo e muda no 06.11.
- **Q7. Divisão de `card-run-situation.ts`**: opções: 1) mover só as situações de espera; 2) mover também os tipos. Escolhida: 2, em `run-situation-model.ts`, `wait-situations.ts` e `card-run-situation.ts` (201 linhas). Por quê: os tipos no arquivo principal criariam ciclo de importação, que o Biome proíbe.
- **Q8. Divisão do falso do `run`**: opções: 1) mover os construtores (dezenas de imports); 2) mover as regras para `run-api-fake-rules.ts`, no molde do `task`. Escolhida: 2 (256 e 106 linhas).
- **Q9. O que não mudou**: o botão "Pausar processo" mantém o nome, desabilitado na pausa solicitada; o diagrama e o painel do bloco não mostram a pausa solicitada.

### 06.5 (13/12 02:34): validação do primeiro lote (06.2 a 06.5)

- **Questão**: nenhum agente edita agora; os agentes rodaram os testes e a cobertura dos projetos Java que tocaram e o Vitest, o Biome e o `tsc` dos arquivos do painel que mexeram, mas os alvos do CI (`nx affected`) são do orquestrador, por lote.
- **Opções**: 1) rodar agora `nx affected -t lint` e depois `-t test`, um por vez, e deixar `typecheck`, `build`, `spotlessCheck`, `format:check` e `sync:check` para a validação de fechamento (06.11): ganha a prova da suíte inteira dos projetos afetados (inclusive os testes do painel que nenhum agente rodou) num ponto sem edição; perde: os outros alvos esperam o fim. 2) rodar todos os alvos agora: perde: build e typecheck se repetem no fechamento sem informação nova (os agentes rodaram `tsc` e `quarkusBuild`). 3) nada até o fechamento: perde: uma falha cruzada entre passos aparece só no fim.
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (alvos do CI por lote, pelo orquestrador); a suíte completa uma vez por lote, e não por arquivo.
- **Fonte**: `ListAgents` (agentes ociosos); retornos dos agentes do 06.2 ao 06.5.

### 06.6 (13/12 02:42): contrato do incidente combinado entre serviço e tela

- **Questão**: o serviço e a tela do 06.6 trabalham ao mesmo tempo, e a tela precisa do formato do incidente, das resoluções e da política de vencimento antes de o serviço gerar o OpenAPI.
- **Opções**: 1) fixar o contrato no briefing dos dois: `GET /v1/workspaces/{ws}/incidents?state=open` no formato de página da lista de execuções; incidente com `incidentId`, `runId`, `activationId`, `step`, `stepName`, `cause` (`task-expired`, `capacity-expired`, `child-failed`), `state`, `openedAt`, `allowedResolutions`, as saídas para o `skip` quando a etapa tem escolhas, os campos para o `confirm` no formato do formulário da tarefa, e o cartão e o processo de origem; a ativação `incident` com `incidentId`; `POST .../runs/{runId}/incidents/{incidentId}/resolutions` com `kind`, `exit`, `values`, `assignee` (no formato do responsável da reatribuição de tarefa) e `note`, `202`, `409 incident_resolved`, `422 resolution_not_allowed`; fatos `run.incident-opened.v1` e `run.incident-resolved.v1`: ganha os dois lados em paralelo; perde: um ajuste fino de nome volta para a tela. 2) serviço antes, tela depois: perde o paralelismo.
- **Escolhida**: 1, com três regras fixadas junto: resolver um incidente é decisão de pessoa e é recusado na pausa (`409 run_paused`), como as decisões; a saída "Prazo expirado" da tarefa humana e da aprovação só existe com `dueIn` e `onExpiry` ausente ou `expired-path` (com `open-incident` ou `reassign`, a saída não aparece, e a validação não a exige); `onExpiry` ausente vale `expired-path`, então as versões publicadas antes não mudam (opção por conteúdo, sem depender da semântica).
- **Por quê**: mesmo arranjo do 06.3 e do 06.4; as três regras evitam que serviço e tela escolham lados diferentes.
- **Fonte**: ADR 0043, "Incidentes" e "Vencimento da tarefa"; inventário das telas, 7.1 e 7.7.

### 06.6 (13/12 02:42): três agentes ao mesmo tempo, com o falso do e2e começando agora

- **Questão**: o falso do `run` no e2e precisa de muito trabalho (ativação com `activationId`, `time`, `signal`, `dueAt`, `eventName`, a rota do sinal, o passo manual do ponto seguro, o texto novo do aviso da pausa, e depois incidentes, filha e compensação); deixar tudo para o 06.11 concentra o maior bloco no fim.
- **Opções**: 1) três agentes: serviço do 06.6, tela do 06.6 (agente novo, porque o da tela usado do 06.3 ao 06.5 já carrega três passos de contexto) e um agente do e2e que adapta agora o suporte ao que o 06.2 a 06.5 entregaram, sem rodar o Playwright (só o `tsc` do projeto do e2e), com listas de arquivos que não se cruzam (`apps/backend`, `packages` e `infra` / `apps/frontend/backoffice` / `apps/frontend/backoffice-e2e`): ganha o maior bloco do fim adiantado; perde: o falso é conferido contra o OpenAPI de um contrato que ainda cresce (as partes do 06.6 ao 06.8 entram depois). 2) e2e só no 06.11: perde tempo no fim.
- **Escolhida**: 1, no teto de 3 agentes; o e2e de verdade continua só no fim, com ninguém editando.
- **Por quê**: rule `agent-orchestration` (até 3 agentes, listas exclusivas, e2e no fim); o contrato do 06.2 ao 06.5 já está estável.
- **Fonte**: inventário das telas, 5 e 8.8; retornos das telas do 06.4 e do 06.5 (pendências do e2e).

### 06.11 adiantado: escolhas do agente do e2e (até o 06.5), lidas em 13/12 às 02:56

Retorno em `scratchpad/06/06-e2e-a-retorno.md`. Validação do agente: Biome em 16 arquivos e `pnpm nx typecheck backoffice-e2e`, sem erro na segunda rodada (a primeira achou um erro de tipo do próprio agente, `window` sem a lib DOM, corrigido como o `process-editor.spec.ts` faz). O Playwright não rodou (só no fim). Specs: `process-run-pause.spec.ts` (texto novo e o caso da pausa solicitada), `process-run-access.spec.ts` (sinal sem `executions:manage`), `process-run-timer.spec.ts` e `process-run-signals.spec.ts` (novos).

- **E1. Quando a pausa fica solicitada no falso**: opções: 1) sempre em duas fases, com os 3 testes de antes chamando o ponto seguro; 2) aplicada na hora por padrão, e o teste que quer o estado intermediário segura com `runs.holdPauses()` e solta com `runs.reachSafePoint(runId)`. Escolhida: 2. Por quê: é o que o motor faz quando nada atrasa o ponto seguro; molde do `holdStarts`.
- **E2. Como o teste vê o que o motor simulado fez sozinho**: opções: 1) esperar a tela (não há releitura sozinha); 2) o helper `returnToTab` (dispara `blur` e `focus`, que a tela usa para reler); 3) recarregar a página. Escolhida: 2.
- **E3. A espera sem pessoa no roteiro**: opções: 1) `ScriptStep.wait` como união (`time` com `dueAt`, `signal` com `dueAt` opcional); 2) campos soltos; 3) tipo novo derivado do bloco. Escolhida: 1.
- **E4. Sinal com a execução pausada no falso**: opções: 1) aplicar na hora; 2) reter até a retomada; 3) reter o efeito no portão. Escolhida: 1. Por quê: nenhum spec mistura pausa e sinal, e o portão não tem tela própria; fica como lacuna conhecida do falso.
- **E5. `semantics` no falso do `process`**: não emitido (opcional, sem leitor no painel).
- **E6. Amostra com as esperas**: montada com `process-drafts.ts` em `support/process-waits.ts`, em vez de JSON novo.
- **E7. Recusas do sinal no falso**: só as que a tela provoca (`run_closed`, `activation_not_waiting`); a chave repetida fica com o motor genérico.
- **E8. Arquivos novos**: `wait-opening.ts` e `waits.ts` ao lado do `run-flow.ts`, que já passava de 300 linhas.
- **E9. Rodada repetida**: só a do erro de tipo do próprio agente.

### 06.6: escolhas do agente da tela, lidas em 13/12 às 03:07

Retorno em `scratchpad/06/06-6-painel-retorno.md`. Validação do agente: Biome em 97 arquivos, Vitest de 156 arquivos (1.642 testes) e `tsc`, sem erro na segunda rodada; a primeira teve um erro de lint do próprio agente (componente criado dentro de função num spec) e o grafo do `@nx/gradle` estourando 120 s por disputa com outro agente (falha de ambiente), e a segunda rodou com o daemon do Gradle desligado e o tempo do grafo maior.

- **I0. Nomes que o contrato não fixava**: `exits` (no formato `{ id, name }` das escolhas da tarefa) e `fields` (campos da tarefa) no incidente; `incidentId` opcional na ativação (sem ele, casa pelo `activationId`); recibo `{ incidentId?, receivedAt? }`; `onExpiry` e `expiryAssignee` no documento (o agente avisou o do serviço por mensagem). Conferidos contra o OpenAPI do serviço na entrada seguinte.
- **I1. Causa do incidente no cartão e no painel do bloco**: opções: 1) esperar a causa na ativação; 2) ler a lista de incidentes abertos do espaço e filtrar pela execução, só quando há etapa em incidente; 3) leitura por incidente (não existe). Escolhida: 2. Por quê: o contrato só tem a lista do espaço; custo de uma leitura a mais por execução parada.
- **I2. Prioridade no cartão**: opções: 1) a espera por vaga vencida acima do incidente; 2) o incidente acima das esperas, abaixo só do ciclo de vida e dos pedidos. Escolhida: 2; com incidente aberto, o "Tentar de novo" do quadro some. Por quê: dois caminhos para a mesma coisa deixariam o incidente aberto.
- **I3. Como a pessoa resolve**: opções: 1) um botão por resolução; 2) "Resolver" abre uma janela com as resoluções permitidas. Escolhida: 2. Por quê: formulários diferentes e lista que muda por incidente.
- **I4. Resolução desconhecida**: opções: 1) recusar a página; 2) tirar a resolução desconhecida da lista. Escolhida: 2 (a 07 traz "verificar efeito incerto"); causa desconhecida continua recusando.
- **I5. Seletor de responsável**: extraído para `shared/process/assignee-fields.tsx` e usado pelo `ReassignDialog` e pela resolução, em vez de copiar.
- **I6. Texto de `run_paused` ao resolver**: troca só para quem resolve ("retome a execução para resolver a intervenção").
- **I7. Padrão do `onExpiry`**: escolher a saída padrão apaga o campo (ausente vale `expired-path`); tirar o prazo apaga `onExpiry` e `expiryAssignee`; trocar para intervenção ou reatribuição remove a conexão da saída "Prazo expirado", com aviso antes.
- **I8. Status da execução**: "Precisa de intervenção" quando há etapa em incidente, abaixo dos pedidos e dos outros ciclos de vida.
- **I9. Painel do bloco**: opções: 1) resolver por ali; 2) mostrar e levar à tela "Intervenções". Escolhida: 2. Por quê: uma tela só para resolver.
- **I10. Specs mudados**: três afirmavam o texto neutro para `incident`, que o passo manda tirar; passaram a afirmar só para `child`.
- **I11. Falha do grafo do Gradle**: repetida uma vez com o daemon desligado e o tempo maior, como a rule pede.

### 06.7 (13/12 03:17): adiantar a tela da execução filha com o contrato fixado

- **Questão**: o serviço do 06.6 ainda trabalha nos arquivos do `run`; o agente da tela do 06.6 terminou e os arquivos do painel estão livres.
- **Opções**: 1) abrir já a tela do 06.7 com o contrato fixado agora: `RunResponse` e os itens da lista com `parentRunId` e `parentActivationId` (ou `null`); ativação `waiting: 'child'` com `childRunId`; `GET /v1/workspaces/{ws}/runs/{runId}/children` no formato de página da lista de execuções (`executions:read`); pausar e retomar numa filha recusados com `409 run_is_child`, e cancelar vale; fatos `run.child-started.v1` (`activationId`, `step`, `stepName`, `childRunId`, `processId`, `processVersion`) e `run.child-closed.v1` (`activationId`, `childRunId`, `cause`: `completed`, `cancelled`, `failed`); `cancelPropagation` no subprocesso (`cancel` padrão, ausente; `let-finish`), só com versão chamada: ganha a tela pronta quando o serviço chegar; perde: um nome pode mudar e voltar à tela. 2) esperar o serviço do 06.7: perde tempo, com dois agentes ociosos.
- **Escolhida**: 1, com o agente da tela do 06.6 (contexto do painel recente); o serviço do 06.7 recebe o mesmo contrato no briefing.
- **Por quê**: mesmo arranjo do 06.3 e do 06.6; listas de arquivos que não se cruzam.
- **Fonte**: ADR 0043, "Execução filha" e "Cancelamento"; inventário das telas, 7.6 (opção (a) escolhida no 06.1).

### 06.6: escolhas do agente do serviço, lidas em 13/12 às 03:56

Retorno em `scratchpad/06/06-6-servico-retorno.md`. Validação do agente, pela trava e pelo `heavy-run`, em seis rodadas (correções abaixo): 11 projetos Java com cobertura acima de 90% (ramos de 92,40% a 100%), replay de 11 históricos com o JSON das projeções igual ao gravado, `:run:quarkusBuild`, `nx test backoffice-bff`, `nx validate contracts` e `nx test contracts`. Conferido pelo orquestrador às 03:56: o leitor do painel já usa os nomes finais (`choices`, `initialValues`, `requestedAt`, o estado `closed`) e o `ResolutionAssignee` do OpenAPI aceita `id` nulo, que o painel manda em "qualquer membro".

- **S1. Campo do responsável da reatribuição**: opções: 1) `expiryAssignee`, do tipo `assignee` do catálogo; 2) `reassignTo`; 3) reaproveitar `assignee`. Escolhida: 1, avisada à tela na hora.
- **S2. Regra da saída `expired`**: opções: 1) `ExpiryPolicy` no domínio, lida pelo compilador, pela validação e pelo interpretador; 2) duas condições no `PortSpec`. Escolhida: 1; o `GET /node-types` não muda de forma.
- **S3. Reabrir e pular a etapa**: opções: 1) `RunEvent.Reopen` e `RunEvent.Skip`, só para a etapa de pessoa pendente fora de "para cada", e o `confirm` pelo `Complete`/`Choose`; 2) outras formas. Escolhida: 1.
- **S4. Como o workflow lê a política**: opções: 1) `RunLevel.stepAt(ref)`; 2) mais um componente no `RunOpenStep` (11 construções em 5 arquivos). Escolhida: 1.
- **S5. Estados do incidente**: opções: 1) a API grava a resolução e marca `resolved` na mesma transação do comando (a segunda, com outra chave, recebe `409 incident_resolved` na hora), e a recusa do worker o devolve a `open` com `run.incident-resolution-rejected.v1`; 2) só o worker decide. Escolhida: 1.
- **S6. Onde mora o incidente na tabela**: no agregado da execução e num item próprio (`INCIDENT#<id>`) com a origem, gravado na mesma transação; o aberto leva as chaves do índice esparso `gsi4`.
- **S7. Id do incidente**: `incident-<n>`, numerado pelo workflow (UUID seria aleatório no workflow).
- **S8. Versão do catálogo**: 3 -> 4, e os campos do 06.7 e da compensação entram na mesma 4 enquanto a entrega não fecha; o ADR 0041 (que cita a 3) muda no 06.12.
- **S9. Simulação com as políticas novas**: o prazo de atendimento só vence na política `expired-path`; nas outras, o `deadline` segue a regra da etapa sem prazo próprio (exceção por tempo ou recusa `no_deadline`). Por quê: incidente e reatribuição são do workflow.
- **S10. A ativação que vira incidente**: mantém o id e passa a `incident`; no marco, a resposta atrasada do `board` deixa de ser entregue (limite registrado: o "Tentar de novo" do cartão no `board` não solta o processo depois do vencimento; a resolução `retry` é o caminho).
- **S11. Espera por vaga vencida no workflow**: sinal `capacityWaitExpired` (deduplicado pelo `eventId`) que abre um incidente por espera daquele marco; a espera em incidente deixa de contar para o ponto seguro; `retry` pede o marco de novo com ativação nova e `skip` projeta o resto estacionado.
- **S12. `updateId` da resolução**: o `eventId` do comando interno, gerado pelo serviço, em vez da `Idempotency-Key` (sem o risco aceito na D5 do 06.4).
- **S13. Forma do `assignee` da resolução**: a do corpo da reatribuição do `task` (`{kind: person|role|anyone, id?}`).
- **S14. Campos do `confirm` e saídas do `skip`**: os nomes do `TaskResponse` (`resolution`, `choices`, `fields`, `initialValues`), avisados à tela.
- **S15. O que a API confere além do contrato**: `400 invalid_input` para saída, valores e responsável que não cabem na resolução; os valores contra os campos ficam com o interpretador; a pausa pedida também recusa.
- **S16. Etapa do incidente que sai por outro caminho**: fato `run.incident-withdrawn.v1` e o incidente `closed`; o encerramento fecha os abertos sem fato por incidente.
- **S17. Filtro `state`**: só `open` (o índice só guarda os abertos); outro valor é `400`.
- **S18. Número nos valores**: lido como `double`, a forma que o worker já dá aos valores da decisão.
- **S19. O que entrou na validação**: os projetos tocados e os que dependem das libs mudadas (`process-cel`, `run-consumer`), o `quarkusBuild`, o BFF e os contratos.
- **S20. Falha da primeira rodada**: o falso `InMemoryRuns` e o `RunSamples.revised` perdiam os incidentes; corrigidos no falso (o teste estava certo).
- **S21. Cobertura de ramos do `run-worker` em 89,94%**: opções: 1) tirar as defesas de casos impossíveis e testar os caminhos reais; 2) só escrever testes. Escolhida: 1; o `run-worker` ficou com 92,76%.
- **S22. Grafo do Nx estourou o tempo**: os três alvos do `nx` repetidos com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=300`, a variável que a mensagem do Nx indica (não é limite do `heavy-run`).
- **S23. Outras contagens fixas do teste dos contratos**: atualizadas para o esquema novo.
- **S24. Campo opcional com enumeração no OpenAPI**: `resolution` e `itemType` saem do JSON quando faltam e `options` quando vazia, como no `task`; muda o combinado com a tela num ponto (`resolution` ausente, e não `null`, no incidente de marco), avisado.

### 06.7: escolhas do agente da tela, lidas em 13/12 às 03:57

Retorno em `scratchpad/06/06-7-painel-retorno.md`, feito contra o contrato da entrada "06.7 (13/12 03:17)" antes do serviço; os nomes são conferidos contra o OpenAPI quando o serviço do 06.7 terminar. Validação do agente: uma rodada pela trava e pelo `heavy-run` com Biome em 115 arquivos, Vitest de 161 arquivos (1.692 testes) e `tsc`, sem erro.

- **F1. Link "Execução mãe"**: opções: 1) dentro do cabeçalho da `RunSituation`; 2) uma segunda leitura da execução; 3) `RunDiagram` aceita `renderHeader(parentRunId)` e a página monta o cabeçalho com a execução lida. Escolhida: 3. Por quê: fica ao lado de "Todas as execuções", como pedido, sem ler duas vezes.
- **F2. Posição de "Aguardando a execução filha"**: depois de pessoa, sinal e temporizador e antes de "Processo em andamento" (marco pedido). Por quê: a filha é espera durável; as de ação ou vencimento dizem mais.
- **F3. Estado da filha no painel do bloco**: opções: 1) uma leitura por filha; 2) uma leitura `listChildren` da mãe, filtrada; 3) sem estado. Escolhida: 2 (`useRunChildren`, só quando há etapa esperando filha, até 4 páginas). Por quê: uma leitura serve a todas as filhas de um "para cada".
- **F4. Diagrama da mãe**: o bloco mostra a espera e leva à filha, sem ler os `stepStates` da filha (opção (a) do 06.1).
- **F5. Controles da filha**: opções: 1) pausar e retomar desabilitados com explicação; 2) sem os botões, com uma frase. Escolhida: 2; cancelar a filha ganha o aviso de que vira intervenção na mãe.
- **F6. "Filha de ..." na lista**: opções: 1) o nome do processo da mãe quando estiver na página; 2) texto fixo "Filha da execução mãe" com link. Escolhida: 2. Por quê: o nome dependeria da página.
- **F7. Campo do editor**: dentro do `SubprocessCallField`, só com `called`; o padrão `cancel` não grava nada; apaga ao voltar para "Desenhado aqui" e ao editar o desenho de dentro.
- **F8. Limite de 5 níveis**: `MAX_CALL_DEPTH` e `nestingDepth` saíram (retirada D2); o problema passa a vir da validação do `process` (`call-too-deep`), a conferir no e2e.
- **F9. Testes antigos mudados**: os specs do 06.6 que afirmavam o texto neutro para `child` passaram a afirmar a situação nova; `subprocess-call.spec.ts` passou da recusa por profundidade para a aceitação, pela retirada.
- **F10. "Etapa em espera."**: fica só para o sinal que o serviço não identificou.

### 06.8 (13/12 03:58): contrato da compensação, para adiantar a tela

- **Questão**: o ADR 0043 fixa a compensação como tarefa de pessoa aberta em ordem inversa no cancelamento, com a execução em `cancelling` até as tarefas terminarem, mas não os nomes; a tela pode começar antes do serviço se o contrato for fixado.
- **Opções**: 1) fixar agora: campos `compensation` (texto, até 500 caracteres: o que desfazer) e `compensationAssignee` (modelo do `assignee`; ausente vale o responsável do cartão) na tarefa humana, na aprovação, na tarefa automatizada e no envio de mensagem; no cancelamento, cada etapa concluída que tem `compensation` abre, da última para a primeira, uma ativação `person` com `compensationOf` (o endereço da etapa original) e uma tarefa (`task.dispatched.v1` com `nodeKind` `compensation`, nome "Desfazer: <etapa>", conclusão sem campos, com o texto como descrição); a decisão dessa tarefa vale com a execução em `cancelling`; fatos `run.compensation-started.v1` (`activationId`, `compensationOf`, `stepName`) e `run.compensation-completed.v1` (`activationId`, `compensationOf`); a execução só fecha como cancelada quando a última termina; a filha cancelada junto compensa na própria execução: ganha a tela em paralelo; perde: um nome pode voltar à tela. 2) esperar o serviço: perde tempo, com o agente da tela ocioso.
- **Escolhida**: 1, com o campo opcional (ausente, a etapa não compensa), sem depender da semântica.
- **Por quê**: mesmo arranjo do 06.6 e do 06.7; o `nodeKind` `compensation` deixa a caixa "Minhas tarefas" rotular a tarefa sem regra nova no painel.
- **Fonte**: ADR 0043, "Compensação"; entrada "06.1: compensação sem atividade automática real".

### 06.11 adiantado: escolhas do agente do e2e (incidentes), lidas em 13/12 às 04:13

Retorno em `scratchpad/06/06-e2e-b-retorno.md`. Validação do agente: Biome em 25 arquivos e `nx typecheck backoffice-e2e`, sem erro na segunda rodada (a primeira teve um erro de tipo do próprio agente). Spec novo `process-incidents.spec.ts` (tela, cada origem, cada resolução permitida, a repetida, a não permitida, o vazio) e o caso de acesso. O Playwright não rodou.

- **G1. `node-types.json` do e2e**: opções: 1) cópia do golden byte a byte; 2) manter a cópia reduzida e só acrescentar os campos; 3) não mexer. Escolhida: 1. Por quê: o pedido diz "igual ao golden"; `kind`, `inputLimit` e `outputMode` conferidos iguais aos da cópia antiga.
- **G2. Quando a resolução é aplicada no falso**: opções: 1) na hora, no mesmo `POST`; 2) pendente até um passo manual. Escolhida: 1. Por quê: nenhum spec precisa do estado intermediário, e o `incident_resolved` da API não depende do motor.
- **G3. Ordem das recusas**: a do `ProcessRun.requestResolution` do serviço, com as mesmas mensagens.
- **G4. `resolution_not_allowed` e os `400`**: opções: 1) gancho que estreita as permitidas; 2) `fetch` do teste pela origem do painel, conferido pelo mesmo `page.route` e pelo Ajv; 3) deixar para o teste de unidade. Escolhida: 2.
- **G5. Lista numa página só** (`nextCursor: null`), como o `runsPage`.
- **G6. Política `reassign` no falso**: simulada também (com o `reopenTask`), em vez de cair no caminho de vencimento em silêncio.
- **G7. `confirm` com campos fora dos specs**: o OpenAPI declara `ResolutionBody.values` como objeto em cada campo (`additionalProperties` com `JsonObject`, gerado de `Map<String, JsonNode>`), e o painel manda texto, número ou lista; o Ajv recusaria. O agente não relaxou a conferência e cobriu só a etapa sem campos (achado tratado na entrada seguinte).
- **G8. Onde mora cada coisa**: `task-expiry.ts` e `incident-resolution.ts` próprios; `run-flow.ts` só com a linha do `closeRun`.
- **G9. Rodada repetida**: só a do erro de tipo do próprio agente.

### 06.6 (13/12 04:13): esquema de `values` da resolução no OpenAPI do `run`

- **Questão**: o OpenAPI gerado declara cada valor de `ResolutionBody.values` como objeto, mas o serviço aceita texto, número, booleano, nulo ou lista (a regra da própria classe), e o painel manda esses tipos; o contrato está errado, e o e2e o recusaria.
- **Opções**: 1) corrigir o esquema na causa (anotação do OpenAPI no `ResolutionBody`, no molde de como o `task` declara os valores da decisão), com o próximo agente do serviço, que vai regerar o OpenAPI do `run` no 06.8, e acrescentar no e2e o `confirm` com campo: ganha o contrato verdadeiro e o caso coberto ponta a ponta; perde: o caso espera o 06.8. 2) relaxar a conferência do Ajv no e2e: perde: esconde o erro do contrato (rule `github-tracking`: achado corrigido na causa). 3) corrigir agora no `run`: perde: o agente do 06.7 edita esses arquivos agora.
- **Escolhida**: 1.
- **Por quê**: correção na causa, sem disputar arquivo com o agente em curso.
- **Fonte**: retorno do e2e (D7); `ResolutionBody.java` (citado no retorno).

### 06.8: escolhas do agente da tela, lidas em 13/12 às 04:13

Retorno em `scratchpad/06/06-8-painel-retorno.md`, feito contra o contrato da entrada "06.8 (13/12 03:58)". Validação do agente: Biome em 134 arquivos, Vitest de 165 arquivos (1.747 testes) e `tsc`, sem erro.

- **K1. Onde a compensação aparece no diagrama**: opções: 1) marcar a etapa da ativação como em curso; 2) não marcar, e mostrar a compensação numa seção do painel da etapa original (`compensationOf`). Escolhida: 2. Por quê: o contrato não diz qual é o `step` da ativação de compensação; a conferir contra o serviço.
- **K2. "Quem desfaz"**: o campo do responsável generalizado para `compensationAssignee`, em que ausente é "O responsável do cartão", sem "Qualquer membro".
- **K3. O que a compensação libera**: só decidir a ativação com `compensationOf`, com a execução em `cancelling`; delegar continua travado.
- **K4. Texto da situação**: "A desfazer agora" (o painel só vê as compensações abertas e não promete o total).
- **K5. Status da lista**: "Desfazendo etapas" em `cancelling` com compensação aberta; o filtro não muda.
- **K6. Diálogo da compensação**: título só com o nome da tarefa e botão "Concluir compensação", só para `nodeKind` `compensation`.
- **K7. Aviso do aceite do cancelamento**: não mudou ("O processo encerra em instantes"), porque o e2e o afirma; fica impreciso com compensação e muda junto com o e2e no 06.11.
- **K8. Spec antigo mudado**: `conversion.spec.ts` ganhou os dois campos na lista da Aprovação, que é a entrega pedida.

### 06.12 adiantado (13/12 04:33): documentação do que já está pronto

- **Questão**: o serviço do 06.7 ainda trabalha; a documentação durável do 06.2 ao 06.6 (ADRs 0040, 0041, 0042 e 0043, READMEs do `run` e do `process`, `docs/guides/backoffice-api.md`, `AGENTS.md` do e2e) já tem os fatos nos retornos dos agentes, e os agentes da tela e do e2e estão ociosos.
- **Opções**: 1) um agente de documentação novo para os ADRs, os READMEs dos serviços e o guia, e o agente do e2e para o `AGENTS.md` do e2e, só em arquivos de documentação (o ADR 0017, a filha e a compensação entram depois do serviço do 06.7 e do 06.8): ganha o 06.12 adiantado sem cruzar com o código em curso; perde: uma segunda passada nos mesmos ADRs depois do 06.8. 2) tudo no 06.12: perde: o bloco de documentação inteiro no fim.
- **Escolhida**: 1, no teto de 3 agentes (serviço do 06.7, documentação e e2e).
- **Por quê**: rule `process-enforcement` (ADR descreve a decisão em vigor, atualizado na mesma entrega); listas que não se cruzam.
- **Fonte**: retornos dos agentes do 06.2 ao 06.6 (seções "Observações" e "Documentação durável").

### 06.12 adiantado: escolhas do agente da documentação, lidas em 13/12 às 04:42

Retorno em `scratchpad/06/06-12-docs-a-retorno.md`. Validação do agente: Biome (`check --write` e `ci`) nos sete arquivos, sem erro. Atualizados: ADRs 0040, 0041, 0042 e 0043, READMEs do `run` e do `process` e `docs/guides/backoffice-api.md`; filha e compensação ficam para depois do 06.7 e do 06.8.

- **W1. Frase da simulação no ADR 0043**: opções: 1) manter "a de uma versão, a dela" (afirma rota que não existe); 2) dizer o que existe (a rota simula o desenho do pedido na semântica corrente) e manter a intenção; 3) tirar a frase. Escolhida: 2. Por quê: o ADR descreve o estado atual.
- **W2. Gatilho de revisão do ADR 0042**: o item "a intervenção definida para a espera vencida" saiu, porque o gatilho já ocorreu (ADR 0043).
- **W3. Redação do `retry` da espera por vaga**: só o que o `run` faz (pede o marco de novo), sem prometer que o cartão volta à fila (achado tratado na entrada seguinte).
- **W4. Catálogo 4 no ADR 0043**: `onExpiry` e `expiryAssignee` como existentes; `cancelPropagation` e `compensation` "na mesma versão".
- **W5. README do `run`**: seção nova "Controle da execução", além das linhas da tabela de rotas.
- **W6 e W7. Fora por ora**: o que é do 06.7 (`child`, `run_is_child`, `children`) e a execução filha no README do `process`.
- Achados fora do escopo registrados para o fechamento: `docs/guides/backoffice-api.md` ainda diz que o BFF só leva rotas ao `board` e ao `process`; o README do `process` não descreve os códigos novos do vencimento nem o catálogo 4.

### 06.6 (13/12 04:42): o `retry` da espera por vaga vencida não recoloca o cartão na fila

- **Questão**: o agente da documentação achou, e o orquestrador confirmou no código, que o pedido de marco repetido pelo `retry` do incidente entra na espera da mesma coluna pelo `CapacityWait.joined`, que mantém o estado `EXPIRED`; a espera só volta à fila pelo "Tentar de novo" do cartão. A resolução `retry` do ADR 0043 ("o `run` pede o marco de novo, que põe o cartão no fim da fila") não acontece.
- **Opções**: 1) no `board`, o pedido novo da mesma execução para uma espera vencida a recoloca no fim da fila com prazo novo, como o `RetryCapacityWait` já faz: ganha a resolução do ADR sem mensagem nova; perde: uma regra a mais no `ApplyMilestone`. 2) mensagem nova `run` -> `board` pedindo o "Tentar de novo": perde: esquema, destino e consumidor para o que o pedido de marco já carrega. 3) registrar como limite: perde: a resolução `retry` do marco não funciona.
- **Escolhida**: 1, por um agente só do `board` (arquivos que o agente do 06.7 não toca), com teste no `board-core` e o ADR 0042 corrigido no passo de documentação.
- **Por quê**: corrige na causa, no molde que o `board` já tem (`requeued`).
- **Fonte**: retorno da documentação (observação 1); `CapacityWait.java` (`joined`, `requeued`); `ApplyMilestone.java` (`waitsInTheSameColumn`, `joined`).

### 06.12 adiantado: escolhas do agente do e2e no `AGENTS.md` do e2e, lidas em 13/12 às 04:52

Retorno em `scratchpad/06/06-12-e2e-agents-retorno.md`; só `apps/frontend/backoffice-e2e/AGENTS.md` mudou (Biome e `check-instructions` no fim).

- **H1. Onde pôr o conteúdo novo**: opções: 1) alongar o item do `run` e do `task` (já com 2.200 caracteres numa linha); 2) dois itens novos (esperas, sinais e pausa; incidentes). Escolhida: 2.
- **H2. O defeito do `values` no OpenAPI**: fora do `AGENTS.md` (ficaria velho quando corrigido); a correção está decidida (entrada "06.6: esquema de `values`").
- **H3. Detalhe do falso**: os nomes dos passos manuais e o que cada um faz no estado do `run`, no nível que o arquivo já usa.

### 06.7: escolhas do agente do serviço, lidas em 13/12 às 04:57

Retorno em `scratchpad/06/06-7-servico-retorno.md`. Validação do agente, pela trava e pelo `heavy-run`, em quatro rodadas (correções abaixo): 8 projetos Java com cobertura acima de 90%, replay com o histórico novo `child-runs`, `:run:quarkusBuild` e `nx test backoffice-bff`. Conferido pelo orquestrador: o contrato ficou como o combinado com a tela (`parentRunId`, `parentActivationId`, `childRunId`, `waiting: child`, `children`, `409 run_is_child`, os dois fatos), mais o fato `run.child-withdrawn.v1` (R8), que a tela mostra pelo nome até ganhar texto.

- **R1. Id da filha**: opções: 1) `<runId da mãe>.<ativação>` (`RunId.childOf`); 2) UUID ou outro formato. Escolhida: 1. Por quê: curto, determinístico e no separador do `TaskId`; o `retry` abre ficha nova, logo filha com outro id.
- **R2. Quem grava a filha**: a mãe, antes de iniciar o workflow filho, por uma atividade nova idempotente (`RecordChildRun`); depois projeta a ativação `child` e inicia a filha.
- **R3. O que a filha herda**: cartão, quadro, vínculo, responsável do cartão e gatilho da mãe, com a lista de marcos vazia (nenhum marco da filha pede movimento ao `board`) e autor `system`.
- **R4. Onde a etapa vira espera de filha**: opção de compilação ligada só pelo workflow (`RunLevel.withChildRuns`); a simulação do `process` segue embutida, sem mudar o OpenAPI do `process` nem a simulação da tela (a registrar no ADR 0043).
- **R5. Marcador `child-runs`**: consultado uma vez, no início, só na semântica 2 e quando o desenho chama versão publicada.
- **R6. Saídas da filha**: a filha devolve na visão o que as expressões dela leem (`offered`), e a mãe calcula as saídas com esse escopo pelo acontecimento novo `RunEvent.ChildFinished`.
- **R7. Resoluções do `child-failed`**: `retry` abre ficha nova (filha nova), `skip` segue, `confirm` conclui com os valores das saídas; o formulário traz um campo de texto por saída.
- **R8. Exceção presa à etapa da filha**: o interpretador a recusa (`not_actionable`); quando a ficha da filha sai por outro caminho, a filha é cancelada pela política e sai o fato novo `run.child-withdrawn.v1`.
- **R9. Profundidade na execução**: `RunInput.depth`; a filha acima de 5 níveis falha no início e abre incidente na mãe.
- **R10. Pausa da mãe nas filhas**: a mãe manda `pause` a cada filha aberta; a filha no ponto seguro avisa a mãe pelo sinal novo `childPaused`; o `atSafePoint` exige todas as filhas pausadas.
- **R11 e R24. Pausa antes da carga da versão**: aceita só na filha (`getParentWorkflowId` presente); a raiz segue ignorando, como o teste de antes fixa.
- **R12. Cancelamento da mãe**: cada filha no próprio `CancellationScope` com as opções da política; no cancelamento, o escopo desacoplado espera as filhas da política `cancel` antes de gravar.
- **R13. A filha que fecha**: concluída, a mãe aplica `ChildFinished` e projeta `run.child-closed.v1`; falha ou cancelamento abre o incidente `child-failed`.
- **R14. Lista das filhas sem índice novo**: um item por filha na partição da mãe (`CHILD#<iniciadaEm>#<filha>`), lido por `Query` com `begins_with`; a role já tem `Query`.
- **R15. Pausar e retomar numa filha**: recusa no domínio (`run_is_child`), para qualquer cliente; cancelar vale.
- **R16. `cancelPropagation` e profundidade**: campo na versão 4 do catálogo; `invalid-cancel-propagation` e `call-too-deep` também no desenho principal (regras só do Java).
- **R17. `serverless.yml` do `run`**: opções: 1) declarar só a rota das filhas e relatar que faltam as do sinal e dos incidentes (06.4 e 06.6); 2) declarar as quatro. Escolhida: 1 (tratado na entrada seguinte).
- **R18, R22 e R23. Formas compatíveis da entrada e da visão**: os campos novos (`depth`, `offered`) entram opcionais no fim; os construtores de compatibilidade saíram durante uma falha cujo diagnóstico estava errado (R22); a causa real era o dado do teste (R23), corrigido; os records ficaram com um construtor só, porque dois construtores num record serializado trazem ambiguidade ao Jackson. Desfeito do que nasceu da premissa errada: só o teste de diagnóstico.
- **R19. Falsos de teste**: passam a levar a mãe e a lista das filhas.
- **R20. Testes novos**: classes próprias nos quatro projetos, com o cenário gravado `child-runs.json`.
- **R21. O que entrou na validação**: os projetos tocados e os dependentes das libs, o `quarkusBuild` e o BFF.
- **R25. Outro teste da terceira rodada**: corrigido para encerrar a filha com falha e motivo, que é o que ele prova; o `run_is_child` ficou documentado nos `409` da pausa e da retomada.

### 06.8 (13/12 04:57): rotas do sinal e dos incidentes no `serverless.yml` do `run`

- **Questão**: o agente do 06.7 achou que o `serverless.yml` do `run` não declara os eventos `httpApi` das rotas do 06.4 (`signals`) e do 06.6 (`incidents` e `incidents/{incidentId}/resolutions`); o deploy no Floci (06.9) sairia sem elas, e os agentes desses passos não as viram.
- **Opções**: 1) o agente do serviço do 06.8 declara as três rotas junto da compensação (o arquivo é do `run`, que ele já edita) e confere as permissões que a lista dos incidentes pede no índice `gsi4`; 2) o orquestrador edita agora: perde: o 06.8 começa no mesmo projeto em seguida.
- **Escolhida**: 1; no 06.9, o smoke de cada rota prova o deploy.
- **Por quê**: o arquivo fica com quem edita o projeto; a falha é de ponta a ponta e só o Floci a mostraria.
- **Fonte**: retorno do serviço do 06.7 (R17 e observações).

### 06.7: ajustes da tela, lidos em 13/12 às 04:59

Retorno em `scratchpad/06/06-7-painel-ajustes-retorno.md`. Texto do fato `run.child-withdrawn.v1` ("Espera da execução filha retirada", com o motivo); aviso do aceite do cancelamento trocado para "Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem." (decisão K7 resolvida; o e2e `board-process.spec.ts`, linha 281, muda com o agente do e2e); nomes do 06.7 conferidos contra o OpenAPI do `run`, sem divergência. Validação do agente: Biome, 6 specs (59 testes) e `tsc`, sem erro, numa rodada. Sem decisões novas além das listadas.

### 06.11 adiantado: escolhas do agente do e2e (execução filha), lidas em 13/12 às 05:09

Retorno em `scratchpad/06/06-e2e-c-retorno.md`. Validação do agente: Biome e `nx typecheck backoffice-e2e`, sem erro na terceira rodada (um erro de tipo do próprio agente e uma linha que faltava no teste de roteamento). Spec novo `process-subprocess-run.spec.ts` (a lacuna de e2e do subprocesso por versão publicada) e o texto novo do aceite do cancelamento em `board-process.spec.ts`. O Playwright não rodou.

- **N1. Abrir e fechar a filha sem ciclo de importação**: opções: 1) importação de ida e volta com o `run-flow.ts`; 2) injetar o `enterStop`; 3) ouvinte no mundo. Escolhida: 2. Por quê: o Biome trata o ciclo como erro.
- **N2. De onde a filha lê o processo e a política**: do bloco publicado (`called` e `cancelPropagation`), como o resto do falso; o roteiro só diz onde parar.
- **N3. Pausa em cascata**: a mãe pausa as filhas em andamento, e o `reachSafePoint` leva as filhas junto, como o serviço.
- **N4. Filha cancelada pela mãe**: não abre incidente quando a mãe está cancelando ou encerrando (como no serviço); a filha cancelada ou que falha sozinha abre.
- **N5. `confirm` e `skip` do `child-failed`**: seguem pela saída sem dados (o falso não avalia CEL, e o `confirm` com campo esbarra no esquema de `values`, em correção no 06.8).
- **N6. `completeChild` e `failChild`**: fecham a filha direto, como o `elapse` fecha o temporizador; a decisão de tarefa já tem spec próprio.
- **N7. Filhas numa página só** (`nextCursor: null`).
- **N8. Arquivos acima de 300 linhas**: `run-flow.ts` (349), `process-runs.ts` (340), `incident-resolution.ts` (358) e o spec novo (370); a divisão do `incident-resolution.ts` fica como achado, sem mexer agora.
- **N9. Rodadas repetidas**: duas, só do que o próprio agente errou.

### 06.6: escolhas do agente da correção do `board`, lidas em 13/12 às 05:11

Retorno em `scratchpad/06/06-6-board-retorno.md` (gravado só depois de uma mensagem do orquestrador). O pedido de marco da mesma execução para a coluna em que a espera dela venceu recoloca a espera no fim da fila com chegada e prazo novos (o cálculo do `RetryCapacityWait`) e junta o pedido; a espera em `WAITING` junta como antes; pedido de outra execução não muda. A persistência não mudou. Validação do agente: `board-core` com 901 testes, 99,66% de linhas e 97,85% de ramos, `spotlessApply` sem mudança fora dos arquivos dele.

- **B1. Onde mora a regra**: opções: 1) no agregado (`CardCapacityWaits.requeueWith` com a guarda `CapacityWait.isExpiredOf`), escolhida no `ApplyMilestone.joined`; 2) o `join` recolocar sozinho; 3) compor no caso de uso. Escolhida: 1. Por quê: regra do agregado reaproveitando o `retry`, sem efeito escondido num verbo que só anexa.
- **B2. Fatos**: opções: 1) `card.capacity-wait-retried.v1` (ator `system`) e `card.capacity-wait-joined.v1`; 2) só o `joined`; 3) fato novo. Escolhida: 1. Por quê: o `retried` já dispara a admissão no `board-consumer` e conta no histórico do cartão.
- **B3. "Mesma execução"**: `wait.run()` igual à execução do pedido (o marco pode ser de outro ramo da mesma execução).
- **B4. Guarda da coluna ao regravar**: sem `guard`, como o `RetryCapacityWait`; a vaga perdida entre a leitura e a gravação fica coberta pela admissão disparada pelo fato.

### 06.9 adiantado (13/12 05:22): preparar os smokes antes da implantação

- **Questão**: a implantação no Floci (06.9) só pode começar quando o serviço do 06.8 terminar (a imagem do worker leva a compensação), mas os roteiros de smoke do `run` (`apps/backend/run/scripts/smoke-journey.sh` e `smoke-local.sh`) estão fora do que o agente do 06.8 edita e precisam cobrir sinal, temporizador de 1 minuto, pausa com ramos, intervenção, mãe e filha e compensação.
- **Opções**: 1) um agente do Floci prepara agora os roteiros (sem implantar nem rodar), grava um retorno parcial e, quando o 06.8 terminar, recebe a ordem de implantar e rodar, com o contexto já montado: ganha o 06.9 adiantado e uma implantação só; perde: o roteiro só é provado na implantação. 2) tudo depois do 06.8: perde tempo.
- **Escolhida**: 1, com a lista exclusiva dos roteiros de smoke de `run`, `process`, `task` e `board` (pastas `scripts/`) e o teste de integração do temporizador, se ficar fora do `run`.
- **Por quê**: listas que não se cruzam; a 05 provou o mesmo caminho (05.6 e 05.12) com um agente por implantação.
- **Fonte**: `apps/backend/run/project.json` (`smoke` e `smoke:journey`); plano 05, Registro do 05.12.

### 06.9 adiantado: escolhas do agente do Floci na preparação, lidas em 13/12 às 05:36

Retorno em `scratchpad/06/06-9-floci-fase1-retorno.md`. Nada foi implantado. Mudaram `run/scripts/smoke-local.sh` (as quatro rotas novas: 401, 403, lista vazia, `400` com estado inválido, `404` de execução inexistente, `400` sem chave), `run/scripts/smoke-journey.sh` (sete cenários da semântica 2 depois do percurso, que não mudou) e `process/scripts/smoke-local.sh` (três conferências do catálogo 4); `bash -n`, `shellcheck` (só avisos antigos) e as funções novas provadas contra um servidor falso local.

- **L1. Onde ficam os cenários novos**: opções: 1) no `smoke-journey.sh`, depois do percurso; 2) alvo novo `smoke:controls`; 3) ajudantes em `scripts/lib/` e dois roteiros. Escolhida: 1 (o arquivo vai a cerca de 1.000 linhas); gatilho para a 3: lentidão ou manutenção difícil na implantação.
- **L2. Prova do `409 activation_not_waiting`**: no cenário do sinal do `smoke-journey.sh`, porque exige uma execução que o `smoke-local.sh` não cria.
- **L3. Um processo mínimo por cenário** (`scenario_document`), para cada um falhar isolado.
- **L4. `human-task` com papel nos cenários de vencimento e compensação**, porque só ela e a aprovação têm `dueIn`, `onExpiry` e `compensation`.
- **L5. Entrega do sinal**: conta os `run.step-decided.v1` cujo corpo traz `received`, até a implantação mostrar o nome do campo.
- **L6. Cenário da compensação**: escrito e ligado com o contrato parcial, marcado `TODO(GH-9)`, para completar quando o 06.8 terminar (variável que liga e desliga cenário viraria um "modo").

### 06.8: escolhas do agente do serviço, lidas em 13/12 às 05:46

Retorno em `scratchpad/06/06-8-servico-retorno.md`. Validação do agente, pela trava e pelo `heavy-run`, em duas rodadas (a primeira com dois erros de compilação em testes do próprio agente): 14 projetos Java com cobertura acima de 90% (ramos de 92,02% a 100%), replay de 13 históricos com o novo `compensation.json`, `quarkusBuild` do `run` e do `task`, `nx test backoffice-bff`, `nx validate contracts` e `nx test contracts`. Também: as três rotas que faltavam no `serverless.yml` do `run` (sinal, lista de incidentes e resolução) e o esquema de `values` corrigido (`FieldValue`, como o `task`). O contrato ficou como o combinado com a tela; o que ele não fixava: a ativação de compensação tem `step` igual ao endereço da etapa original (o `compensationOf`), `activationId` `compensation-<n>` e `stepName` "Desfazer: <etapa>".

- **Z1. Uma compensação de cada vez ou todas**: opções: 1) uma de cada vez, da última concluída para a primeira; 2) todas juntas. Escolhida: 1. Por quê: a ordem inversa de verdade (o efeito mais novo antes do mais antigo).
- **Z2. A classe `Saga` do Temporal ou um laço no workflow**: opções: 1) `Saga` (cada compensação num workflow thread novo, e a lista ainda guardada à parte); 2) laço no próprio workflow. Escolhida: 2. Por quê: o mesmo padrão em ordem inversa sem threads novos nem estado duplicado.
- **Z3. O que conta como etapa concluída**: a decidida por pessoa (`complete` ou `choose`) e a confirmada por `confirm`; vencimento, exceção, `skip` e retirada não contam; cada conclusão conta uma vez (o Laço compensa duas vezes se passou duas).
- **Z4. Onde se guarda a etapa concluída**: lista em memória do workflow, refeita no replay, com os dados lidos do `RunStep` (`compensation()` e `compensationAssignee()` na lib); o interpretador puro e a simulação não mudam.
- **Z5. Marcador `compensation`**: consultado uma vez, no cancelamento, só com a execução em andamento e etapa concluída com compensação.
- **Z6. Ids e causas**: `compensation-<n>`, tarefa `<runId>.compensation-<n>`; a primeira com a causa `<runId>/compensating`, as seguintes com o `eventId` da decisão da anterior.
- **Z7. `step` e `stepName`**: o `step` da etapa original e "Desfazer: <etapa>" (regra do `run-core`); o fato leva o nome da etapa original.
- **Z8. Filha cancelada pela mãe**: passa a `cancelling` quando abre a primeira compensação (regra no domínio, para qualquer origem do cancelamento).
- **Z9. Outras decisões no cancelamento**: o validador aceita só a da compensação aberta; a de compensação já feita sai `step_already_resolved`, as demais `run_closed`. Retirar as tarefas abertas do fluxo original no início da compensação seria comportamento novo, fora do ADR: fica para o fechamento.
- **Z10. Filha concluída antes do cancelamento**: não é desfeita (só a cancelada junto compensa); limite para o ADR 0043.
- **Z11. Onde mora a descrição da tarefa**: `description` opcional no formulário da tarefa (`run-core` e `task-core`), no `task.dispatched.v1` e no `TaskResponse`.
- **Z12. `nodeKind` `compensation` e `description` na mesma `v1`**: o campo opcional é compatível (ADR 0031) e o valor novo segue o precedente do `for-each`; produtor e consumidor mudam juntos.
- **Z13. Validação**: `compensation-too-long` e `invalid-compensation-assignee`, só do Java; tipos `long-text` e `assignee`.
- **Z14. Esquema de `values`**: tipo `FieldValue` no adaptador REST, com o esquema e a descrição iguais aos do `task`.
- **Z15. Permissões das rotas no `serverless.yml`**: só os três eventos `httpApi` (a role já tem `Query` em `index/gsi4` e `PutItem`).
- **Z16. A descrição no JSON**: `NON_NULL` nas partes JSON da projeção e da persistência, sem construtor de compatibilidade nos records serializados.
- **Z17 e Z18. Validação**: os projetos tocados e os dependentes, os `quarkusBuild`, o BFF e os contratos; a segunda rodada repetiu só o que falhou.

### 06.8 (13/12 05:46): validação do segundo lote antes da implantação

- **Questão**: o código do 06.6 ao 06.8 está pronto nos serviços e na tela; faltam o falso do e2e da compensação, a documentação restante e a implantação, que editam ou constroem em paralelo.
- **Opções**: 1) rodar agora `nx affected -t lint` e `-t test`, sem ninguém editando, e só depois abrir o e2e, a documentação e a implantação: ganha a prova cruzada dos passos antes de construir a imagem do worker; perde: os agentes esperam alguns minutos. 2) implantar antes: perde: uma falha cruzada viraria uma segunda imagem.
- **Escolhida**: 1.
- **Por quê**: regra global de carga (não editar durante uma rodada de testes) e rule `agent-orchestration` (alvos do CI por lote).
- **Fonte**: `ListAgents` (só agentes ociosos).

### 06.9 a 06.12 (13/12 05:56): implantação, e2e da compensação e documentação ao mesmo tempo

- **Questão**: o segundo lote passou; faltam a implantação e os smokes no Floci (06.9), o falso do e2e da compensação com o `confirm` com campo (06.11) e a documentação da filha e da compensação (06.12).
- **Opções**: 1) três agentes ao mesmo tempo: o do Floci (fase 2: implantar e rodar os smokes, completando o cenário da compensação pelo contrato final; defeito de código achado vai ao orquestrador, que o despacha, e o agente só corrige os roteiros), o do e2e (lista `apps/frontend/backoffice-e2e`) e o da documentação (ADRs 0017, 0042 e 0043 e READMEs de `run`, `process` e `task`), com as construções pesadas pela trava e pelo `heavy-run`: ganha o fim adiantado; perde: um defeito achado na implantação pode pedir outra rodada de documentação. 2) um de cada vez: perde tempo sem ganho de segurança (as listas não se cruzam).
- **Escolhida**: 1.
- **Por quê**: rule `agent-orchestration` (até 3 agentes, listas exclusivas, uma validação pesada por vez pela trava).
- **Fonte**: lote 2 (`scratchpad/06/lote2-test.log`); retornos do 06.7 e do 06.8.

### 06.10 (13/12 05:57): retirada no painel

- **Questão**: conferir que a regra que o backend assumiu saiu do painel (D2): o limite de 5 níveis do subprocesso e a nota de que temporizador e espera por evento são resolvidos por pessoa.
- **Opções**: 1) conferir com `rg` e ajustar a nota de `shared/process/task-kind-text.ts` pelo orquestrador (uma frase num comentário, nenhum agente edita o painel agora): ganha o passo fechado sem abrir agente; perde nada. 2) mandar ao agente da tela: perde tempo, com o teto de 3 agentes ocupado.
- **Escolhida**: 1. `rg 'MAX_CALL_DEPTH|nestingDepth'` no painel não acha nada (retirado no 06.7); a nota passou a dizer que o temporizador e a espera por evento só viram tarefa nas versões publicadas antes da semântica 2. No serviço, o despacho do temporizador e da espera usa `Semantics.timerWaitsByItself()` e `eventWaitsForSignal()` (`InterpreterWorkflow`), com os testes "a semântica 1 ainda abre tarefa" do 06.3 e do 06.4.
- **Por quê**: correção de uma frase, sem lógica; a validação do arquivo entra no fechamento (Biome e testes do painel).
- **Fonte**: `rg` às 05:57; `task-kind-text.ts`; retornos do 06.3 e do 06.4.

### 06.12: escolhas do agente da documentação (segunda rodada), lidas em 13/12 às 06:02

Retorno em `scratchpad/06/06-12-docs-b-retorno.md`. Atualizados: ADRs 0017, 0042 e 0043 e os READMEs de `run`, `process`, `task` e `board`; Biome (`check --write` e `ci`) sem erro; nenhum documento cita planos nem o scratchpad.

- **W8. Limite do `retry` nos ADRs 0042 e 0043**: o recolocar na fila do `board` descrito como regra, com os fatos, e mantido o limite do "Tentar de novo" do cartão (a resposta à ativação que virou incidente não é entregue).
- **W9. README do `board`**: corrigida só a frase "o processo continua esperando o marco", que ficou falsa com o incidente.
- **W10. Filha e compensação no README do `run`**: na seção "Controle da execução" e nas células da tabela.
- **W11. Campos do catálogo no README do `process`**: tabela curta com campo, tipo de nó, efeito e códigos.
- **W12. ADR 0017**: revisto, com a data e o motivo no status, em vez de ADR novo (muda o que o diagrama mostra, não a escolha).

### 06.12 (13/12 06:02): terceira rodada da documentação

- **Questão**: o agente apontou o que ficou fora da lista: o ADR 0040 não cita a tarefa de compensação no `task.dispatched.v1`; o ADR 0031 não registra a regra de acrescentar valor de enum na mesma `v1`, que o `for-each` e a compensação seguiram; o `docs/guides/backoffice-api.md` não cita filha nem compensação.
- **Opções**: 1) uma terceira rodada curta com esses três pontos: ganha a documentação inteira da entrega; perde nada. 2) deixar para outra entrega: perde: ADR desatualizado na mesma entrega (rule `process-enforcement`).
- **Escolhida**: 1. A omissão anterior do guia (o BFF só citando `board` e `process`) entra junto, porque o mesmo parágrafo muda para citar `run` e `task`.
- **Por quê**: ADR descreve o estado atual e muda na mesma entrega.
- **Fonte**: retorno da segunda rodada (observações 1 a 3).

### 06.11 adiantado: escolhas do agente do e2e (compensação), lidas em 13/12 às 06:04

Retorno em `scratchpad/06/06-e2e-d-retorno.md`. Validação do agente: Biome e `nx typecheck backoffice-e2e`, sem erro numa rodada. Spec novo `process-compensation.spec.ts` (ordem inversa, uma de cada vez, "Desfazendo etapas", "Concluir compensação", a caixa "Minhas tarefas" com o rótulo e a descrição, a execução fechando só no fim), o `confirm` com campo nos incidentes e o catálogo do e2e igual ao golden. O Playwright não rodou.

- **J1. Onde mora a lógica do cancelamento no falso**: um arquivo `cancellation.ts` com as etapas concluídas, a compensação e o cancelamento das filhas, porque os três dependem uns dos outros.
- **J2. Cancelamento como passo idempotente**: um `proceedCancellation` que olha o estado e faz uma coisa por vez, chamado nos três pontos, em vez da ordem escrita à mão em cada um.
- **J3. Lista das etapas concluídas**: guardada na execução do falso (`RunRecord.compensable`), como o workflow guarda em memória.
- **J4. Quem desfaz**: o responsável do bloco, depois o do cartão, depois qualquer membro, como o contrato.
- **J5. Outra decisão em `cancelling`**: recusada na hora com `409 run_closed` (o falso é síncrono), com o código e a mensagem do serviço.
- **J6. O que conta como concluída**: `skip` e vencimento não contam; `confirm` conta (Z3 do serviço).
- **J7. Spec só com tarefas humanas**: a aprovação pediria o caminho na decisão sem acrescentar ao que se confere.
- **J8. Rodada única**.

### 06.12: terceira rodada da documentação, lida em 13/12 às 06:04

Retorno em `scratchpad/06/06-12-docs-c-retorno.md`. ADR 0040 (tarefa de compensação no `task.dispatched.v1`), ADR 0031 (valor novo de enum na mesma `v1` só quando produtor e consumidor mudam juntos, sem implantação com versões misturadas) e `docs/guides/backoffice-api.md` (repasse ao `run` e ao `task`, filhas e compensação); Biome sem erro.

- **W13. Onde vai a regra do enum no ADR 0031**: sub-item em "Mensagens", ao lado das regras de compatibilidade, em vez de parágrafo em "Consequências".
- **W14. O limite da regra**: o ADR cita que ela se apoia em não haver implantação com versões misturadas (um `task` antigo recusaria a tarefa de compensação).
- **W15. Releitura das filhas**: o guia não afirma que a lista das filhas é relida ao voltar para a aba, porque o hook dela não relê sozinho.

### 06.12 (13/12 06:04): linha do `run` no README do BFF

- **Questão**: o agente apontou que `apps/backend/backoffice-bff/README.md` lista só as rotas antigas do `run`, embora a `runRoutePatterns` tenha as quatro novas.
- **Opções**: 1) o orquestrador corrige a linha (uma linha de documentação, sem agente editando o arquivo); 2) outra rodada do agente. Escolhida: 1, com a lista conferida contra `run_routes.go`.
- **Por quê**: mudança de uma linha; a validação do Markdown entra no `format:check` do fechamento.
- **Fonte**: `run_routes.go` (linhas 10 a 20).

### 06.9: implantação e smokes, escolhas do agente do Floci, lidas em 13/12 às 09:01

Retorno em `scratchpad/06/06-9-floci-fase2-retorno.md`. Implantados no Floci, na ordem do README do `run`: `infra-local-data` (índice `gsi4` e as 3 regras do barramento), `process`, `run`, `run-consumer`, imagem do `run-worker` (publicada, aplicada pelo `infra-local-services` e promovida), `task`, `task-consumer`, `board`, `board-consumer` e `backoffice-bff`. Passaram: `smoke run` (24), `run:smoke:journey` (49 conferências, 22 min: temporizador de 1 minuto vencendo sozinho, sinal com recibo e as recusas, pausa com marco e tarefa chegando a "pausada" só no ponto seguro, vencimento com incidente e `retry`, mãe e filha com a saída lida e o cancelamento propagado, compensação), `smoke process` (117), `smoke task` (18) e `smoke backoffice-bff` (65). O cenário opcional da espera por vaga vencida com `retry` passou numa execução isolada (o cartão voltou à fila e a execução concluiu). O `smoke board` falhou nas duas tentativas (achado D1 abaixo). Só os roteiros de smoke mudaram (`run`, `process` e `backoffice-bff`).

- **L7. `expect_facts` espera a linha do tempo**, com o prazo das outras esperas (o fato chega cerca de 3 s depois da projeção, pela outbox).
- **L8. Cenário da pausa**: uma etapa antes do marco no ramo A, decidida depois de a tarefa do ramo B abrir, porque o marco estaciona o resto do passo (comportamento da 05, não defeito).
- **L9. Repetir uma vez o 5xx no `call_as`**, só para leitura ou escrita com `Idempotency-Key`, com linha `aviso` no log (o contrato manda o cliente repetir com a mesma chave).
- **L10. Espera vencida opcional**: ligada por `JOURNEY_CAPACITY_WAIT_EXPIRES=1`, com o prazo do `board-consumer` trocado pela CLI só durante a rodada e restaurado (o `serverless.yml` não repassa `CAPACITY_WAIT_TIMEOUT`).
- **L11. Smoke do BFF**: o número esperado de tipos passou de 18 para 20 (defeito do roteiro, anterior a esta entrega).
- **L12. `heavy-run` sem a trava para o smoke de 22 min**, porque a trava é de construção e teste e barraria os outros agentes.
- **L13. Não repetir o `smoke board` uma terceira vez**: a causa é o estado do Floci, e repetir só aumentaria o diário do PITR; os cenários do `board` que importam para a entrega passaram no `smoke:journey`.

### 06.9 (13/12 09:01): o que fazer com os achados da implantação

- **Questão**: o agente relatou cinco achados: D1, escrita lenta no Floci (`TransactWriteItems` de 8 puts leva 5 s, porque o diário do PITR `dynamodb-point-in-time.json` tem 54 MB e só cresce; todas as tabelas locais têm PITR ligado pelo padrão do módulo `dynamodb-table`), que dá `500` por `ApiCallTimeoutException` e derruba o `smoke board`; D2, `POST moves` repetido com a mesma chave depois de um estouro de tempo dá `500` (`IllegalStateException` em `Column.release`), no código do movimento, que esta entrega não tocou; D3, um `404` na resolução de um incidente que a lista mostrava, uma vez, sem reproduzir nas três execuções seguintes; D4, o id `incident-<n>` se repete entre execuções, e o painel usa só o `incidentId` como chave das linhas e da janela; D5, workflows deixados no Temporal pelos cenários que falharam no meio (o agente encerrou os 17 dele).
- **Opções e escolhas**: D1: 1) zerar o Floci (`pnpm nx reset infra-local`, apaga o estado local) e desligar o PITR no ambiente local; 2) registrar como limite do ambiente e levar ao mantenedor. Escolhida: 2. Por quê: zerar apaga volumes e dados, e operação destrutiva não entra na delegação; desligar o PITR é mudança de infraestrutura fora do escopo desta entrega (achado para o fechamento, com a recomendação). D2: registrar como defeito anterior à entrega (o código do movimento não mudou), para issue própria, e não corrigir em silêncio. D3: registrar como suspeita ligada à lentidão do D1, sem mudança. D4: corrigir agora na tela (chave por execução e incidente), pelo agente da tela, e alinhar o falso do e2e para numerar os incidentes por execução, como o serviço. D5: nada a fazer.
- **Por quê**: corrige o que é desta entrega, registra o que não é e não executa operação destrutiva sem o mantenedor.
- **Fonte**: retorno da fase 2 (seção "Defeitos candidatos"); `incident-table.tsx` (`key={incident.incidentId}`) e `incident-resolution-dialog.tsx` conferidos às 09:01.

### 06.9: ajustes depois da implantação, lidos em 13/12 às 09:05

- **Tela** (`scratchpad/06/06-9-painel-chave-retorno.md`): `incidentKeyOf` (`<runId>/<incidentId>`) em `run-incident-contract.ts`, usada na chave da linha, na chave da janela de resolver e onde o incidente era achado só pelo `incidentId`; teste com dois incidentes de execuções diferentes e o mesmo id. Biome, 9 specs (97 testes) e `tsc`, sem erro.
- **e2e** (`scratchpad/06/06-9-e2e-chave-retorno.md`): o falso numerava os incidentes pelo contador do mundo inteiro, o que escondia o caso; passou a numerar por execução (`nextIncidentId`), e o spec das duas origens tem agora o mesmo `incidentId` nas duas execuções, cada um resolvido pelo próprio botão. Biome e `typecheck`, sem erro.
- **Documentação** (`scratchpad/06/06-12-docs-d-retorno.md`): a descrição do `smoke:journey` no README do `run`, com os cenários, a variável opcional e a troca do prazo no `board-consumer` (o `serverless.yml` não repassa `CAPACITY_WAIT_TIMEOUT`, dito no texto para quem procurar a variável no `deploy`) e o aviso do resíduo de workflows no Temporal quando um cenário falha no meio.

### 06.11 (13/12 09:05): ordem da validação de fechamento

- **Questão**: a validação de fechamento roda os alvos do CI e o e2e, um por vez, com ninguém editando.
- **Opções**: 1) a ordem do `AGENTS.md` da raiz e do plano: `nx affected -t lint`, `-t test`, `-t typecheck`, `-t build`, `spotlessCheck` dos projetos Java, `nx validate contracts`, `nx sync:check`, `pnpm format:check`, `node tools/ai/check-instructions.mjs` (houve `AGENTS.md` mudado) e, por último, `pnpm nx e2e backoffice-e2e`; falha causada pela entrega é corrigida e só o alvo que falhou roda de novo: ganha o caminho que a 05 seguiu; perde nada. 2) os atalhos `pnpm check:full`: perde: juntam alvos numa chamada, o que o `AGENTS.md` reserva a pessoas e à esteira.
- **Escolhida**: 1, tudo pelo `heavy-run` com a trava; `tools/lint-actions.sh` e `nx validate infra-local` ficam de fora, porque nada mudou em `.github/` nem em `infra/local`.
- **Por quê**: `AGENTS.md` da raiz (validação obrigatória, um alvo por chamada) e rule `process-enforcement`.
- **Fonte**: `AGENTS.md` da raiz; relatório da 05 (validação de fechamento); `git status` (nada em `.github/` nem `infra/local`).

### 06.11 (13/12 09:13): `format:check` com os históricos gravados fora do formato

- **Questão**: na validação de fechamento, `lint`, `test` (22 projetos), `typecheck`, `build` (22 projetos), `spotlessCheck` (14 projetos), `validate contracts` (14 esquemas e 175 exemplos) e `sync:check` passaram; o `pnpm format:check` acusou 6 arquivos: os históricos gravados nesta entrega (`real-timers`, `signals`, `pause-gates`, `incidents`, `child-runs` e `compensation`), que o gravador escreve sem a formatação do Biome.
- **Opções**: 1) formatar os 6 com o Biome e rodar de novo o `RecordedHistoriesReplayTest`, para provar que o histórico formatado reproduz igual: ganha o que a 05 fez com os dela; perde nada. 2) ignorar os históricos no Biome: perde: muda a configuração do repositório por conveniência.
- **Escolhida**: 1.
- **Por quê**: relatório da 05 (validação de fechamento, `format:check` com 8 arquivos e o replay de novo).
- **Fonte**: `scratchpad/06/fech-format.log`.

### 06.11 (13/12 09:21): três falhas no e2e

- **Questão**: depois de toda a validação de fechamento passar (com `format:check` e `check-instructions` limpos), `pnpm nx e2e backoffice-e2e` deu 215 de 218. Falharam três testes novos desta entrega: `process-incidents.spec.ts:224` (o passo `runs.incidentById` procura o incidente pelo número e não acha, depois da numeração por execução), `process-incidents.spec.ts:292` (dois links "Abrir as intervenções" na seção "Processo" do cartão: o da situação e o da etapa; o seletor do teste é ambíguo) e `process-subprocess-run.spec.ts:293` (depois da pausa da mãe com a filha, "Retomar processo" existe, mas não fica visível).
- **Opções**: 1) o agente do e2e investiga os três, com permissão para rodar só esses dois specs pela trava e pelo `heavy-run` e para mexer no painel quando o defeito for do painel (com os specs de unidade, o Biome e o `tsc` dos arquivos mexidos), e o orquestrador roda o e2e inteiro de novo no fim, com ninguém editando: ganha a correção na causa, seja do teste, do falso ou da tela; perde: uma rodada a mais do e2e inteiro. 2) relaxar os testes: perde: esconde um defeito possível da tela (o botão invisível).
- **Escolhida**: 1. Para o link duplicado, a regra é a do painel: se dois links iguais na mesma região confundem o leitor de tela, a tela muda; se não, o teste mira o da situação.
- **Por quê**: rule `agent-orchestration` (o e2e só com ninguém editando; o teste que falhou roda sozinho) e regra global de carga (rodar só o arquivo que falhou).
- **Fonte**: `scratchpad/06/fech-e2e.log`.

### 06.11: correção das três falhas do e2e, lida em 13/12 às 09:32

Retorno em `scratchpad/06/06-11-e2e-falhas-retorno.md`. Os dois arquivos fecharam com 22 de 22 na segunda rodada.

- **Falha 1 (falso do e2e)**: `ExecutionWorld.saveIncident` trocava todo incidente com o mesmo `incidentId`, e a numeração por execução fez dois incidentes terem o mesmo; passou a casar pelo par `runId` e `incidentId`. Opções: 1) voltar à numeração global; 2) gravar pelo par. Escolhida: 2, porque o serviço numera por execução.
- **Falha 2 (teste)**: os dois links "Abrir as intervenções" têm o mesmo nome e o mesmo destino (cumpre a regra de links iguais), e a situação e a nota da etapa têm papéis diferentes; o teste passou a mirar o link da etapa. Opções: 1) tirar um link da tela; 2) mirar o da etapa; 3) `.first()`. Escolhida: 2.
- **Falha 3 (defeito da tela, anterior à entrega)**: ao voltar para a aba com um cartão aberto, o `refresh` do quadro esvaziava as colunas antes de reler os cartões, o painel de detalhes perdia o cartão por um instante e fechava de vez. Opções: 1) o teste reabrir o cartão (esconde o defeito); 2) o painel não fechar quando o cartão some por um instante; 3) o `refresh` reler sem esvaziar, como a releitura da recusa já faz (`readLayout` e `rereadColumns`). Escolhida: 3, com o teste de regressão `command-board-store-reread.spec.ts`, conferido falhando com o código antigo. Por quê: a causa é o quadro piscar vazio; o painel fechando é a consequência. Validação: Biome, 14 arquivos de Vitest do quadro (101 testes), `tsc` do painel e `typecheck` do e2e.
- **Achado fora do escopo**: `intent-runner.ts:45` relê com o quadro vazio depois de um `412` e pode fechar o cartão pelo mesmo caminho; fica para o fechamento (Regra do Escoteiro).
- A chave das linhas de incidente, que o agente ainda cita, já foi corrigida (`incidentKeyOf`), conferida às 09:32.

### 06.11 (13/12 09:43): nova rodada depois da correção do painel e um teste que falhou por tempo

- **Questão**: a correção do `refresh` do quadro mudou o painel depois da validação de fechamento; a nova rodada deu `lint` (5 projetos), `build` (22) e `format:check` passando, e `test` com 1 falha em 229 do `run-worker`: `TemporalExecutionEngineTest.confirmsTheMilestoneOnceAndIgnoresAClosedWorkflow`, `ACTIVITY_UNKNOWN` no servidor de teste do Temporal. O código do worker não mudou desde a rodada anterior, em que o teste passou; ele rodou de novo só porque os históricos (recursos de teste) foram formatados.
- **Opções**: 1) rodar só aquela classe, uma vez, e anotar a carga e o tempo (regra global de carga); 2) repetir a suíte inteira: perde: a regra proíbe repetir tudo por um teste que estourou o tempo com a máquina carregada.
- **Escolhida**: 1: a classe passou sozinha (11 testes, 31 s, carga de 2,97 a 4,01). Fica como achado para o fechamento: o teste depende de tempo de atividade e pode falhar com a máquina carregada.
- **Por quê**: `~/.claude/rules/resource-safety.md` (teste que estourou o tempo: rodar só aquele, uma vez, e relatar a carga).
- **Fonte**: `scratchpad/06/fech2-test.log` e `fech2-engine-test.log`.

### 06.13 (13/12 09:50): quem faz a conferência pela tela e com qual roteiro

- **Questão**: a conferência no navegador é longa (temporizador, sinal, pausa com ramos, intervenções, mãe e filha com cancelamento e compensação) e lê muitas páginas; o painel roda na 3000 e o BFF local na 4020, contra o Floci implantado no 06.9, que está com a escrita lenta (D1).
- **Opções**: 1) um agente com o Playwright do MCP compartilhado, como na 04 e na 05: sobe o BFF e o painel, prepara os processos e os quadros pela API quando for só preparação (os documentos do `smoke-journey.sh` servem), opera tudo pela tela com a `ana@example.com`, guarda capturas no scratchpad, repete uma vez o `500` de escrita lenta e para os servidores no fim; a origem "espera por vaga vencida" fica opcional, porque exige trocar o prazo do `board-consumer` (provada no smoke isolado): ganha o contexto principal livre; perde a leitura direta das telas, que fica nas capturas e no retorno. 2) no contexto principal: gasta o contexto com as páginas.
- **Escolhida**: 1.
- **Por quê**: rule `frontend-delivery` (o recurso só está pronto conferido pela tela); mesmo caminho da 05.15.
- **Fonte**: relatório da 05 (05.15); retorno da implantação (06.9).

### 06.13: escolhas do agente da conferência pela tela, lidas em 13/12 às 10:42

Retorno em `scratchpad/06/06-13-tela-retorno.md` (capturas em `scratchpad/06/tela/`), com o painel na 3000 e o BFF local na 4020 contra o Floci, como `ana@example.com`, no workspace "Conferência 06". Passaram os seis itens: temporizador ("Aguardando o temporizador" com "Vence em" e a etapa seguinte sem tarefa do temporizador), sinal ("Registrar sinal" no cartão e no painel do bloco, o aviso e a recusa da etapa que já recebeu), pausa com ramos ("Pausa solicitada" até o quadro responder ao marco, "Processo pausado" com a etapa retida e a abertura dela na retomada; "Retomada solicitada"), intervenções (campo "Quando o prazo vencer" no editor, "Precisa de intervenção", a tela "Intervenções" com "Repetir a etapa", "Reatribuir a tarefa", o vazio e a origem da filha cancelada), mãe e filha (seletor da versão e "Se a execução mãe for cancelada" no editor, "Aguardando a execução filha", "Execução mãe", a filha sem pausar, "Filha da execução mãe", o cancelamento propagado e a filha cancelada abrindo intervenção na mãe) e compensação (campos no editor, "Desfazendo etapas", "Compensação" com a descrição em "Minhas tarefas", "Concluir compensação" e a execução cancelada no fim). Não conferidos pela tela: a origem "espera por vaga vencida" (provada no smoke), "Deixar a filha terminar" operado, a pausa da mãe com filha em curso e o temporizador por data.

- **V1. Preparação**: pela API (workspace, papéis, quadro, colunas, processos de temporizador, sinal, pausa e filha), e a operação pela tela.
- **V2. O que ficou para o editor**: "Quando o prazo vencer", o subprocesso com a política e "Como desfazer esta etapa", configurados e publicados pelo editor, para conferir os campos.
- **V3. Segunda pessoa**: o Bruno, criado no Cognito local, para a reatribuição provar a troca.
- **V4. Quem desfaz**: o papel Administrador, porque os cartões do quadro não têm responsável.
- **V5. `500` do Floci**: repetido uma vez por "Tentar de novo", com cada um anotado (78 em 1.645 pedidos, todos de cerca de 5 s).
- **V6. Tela larga** (2.600 px), depois de um arrasto para fora da janela não fazer nada.
- **V7 e V8. Cartão travado (A1) e controle**: esperou o reconciliador, tentou mover à mão e refez a pausa com cartões novos (QD-6 e QD-7), que funcionaram, inclusive com a pausa pedida e o marco esperando vaga.
- **V9 e V10. O que ficou aberto**: as execuções e o workspace da conferência ficaram no Floci (apagar é destrutivo e fora do pedido).

### 06.13 (13/12 10:42): o que fazer com os achados da conferência pela tela

- **Questão**: o agente relatou A1 (uma espera por vaga ficou sem o item da fila e nunca foi admitida; hipótese: a transação lenta do Floci deixou o stream ler o item antes do cartão e descartá-lo como órfão; esperas novas no mesmo ambiente funcionaram), A2 (`500` de 5 s do Floci, o D1 da implantação), A3 (o painel do cartão diz "outra pessoa ou papel" quando a leitura da tarefa falha), A4 ("Minhas tarefas" sem tarefas recentes depois de um `500`), A5 (o diálogo de cancelar a mãe não diz o que acontece com a filha), A6 (a filha cancelada mostrou "Última mudança" antiga) e A7 e A8 (observações: a tela não relê sozinha nos estados intermediários, já aceito até a 08; aviso do Next em desenvolvimento).
- **Opções e escolhas**: A1: registrar como achado para o mantenedor, com a recomendação de o reconciliador também ler os cartões com espera aberta (em DynamoDB a transação é atômica; o caso nasce do Floci lento) e não mudar o código agora, porque a espera por vaga é da 05 e o caso não se reproduziu em esperas novas. A2: o mesmo do D1. A3 e A4: registrar como achados das telas da 04 sob falha de leitura, para issue própria. A5: registrar como melhoria de texto (o diálogo pode citar a política da filha), sem abrir outra rodada de validação por um texto. A6: não é defeito: a linha do tempo chega pela outbox segundos depois da projeção (medido no 06.9, L7), e a captura foi tirada nesse intervalo. A7 e A8: nada a fazer.
- **Por quê**: nenhum achado é defeito do código desta entrega; os de ambiente e os das entregas anteriores vão ao mantenedor com a evidência (Regra do Escoteiro).
- **Fonte**: retorno da conferência pela tela (seção "Achados"); retorno da implantação (D1, L7).

## Conferência do relatório antes de concluir (10:42)

Conferido contra as decisões da sessão e os retornos de todos os agentes, cada um com entrada própria acima: inventários do 06.1 (T1 a T3, X1 a X5, M1 a M3); serviço do 06.2 e 06.3 (D1 a D13); tela do 06.3 (T1 a T18); serviço do 06.4 (D1 a D12); tela do 06.4 (U1 a U12); serviço do 06.5 (D1 a D14); tela do 06.5 (Q1 a Q9); serviço do 06.6 (S1 a S24); tela do 06.6 (I0 a I11); correção do `board` (B1 a B4); tela do 06.7 (F1 a F10) e os ajustes; serviço do 06.7 (R1 a R25); tela do 06.8 (K1 a K8); serviço do 06.8 (Z1 a Z18); e2e em quatro lotes e as correções (E1 a E9, G1 a G9, N1 a N9, J1 a J8, H1 a H3 e as três falhas); documentação em quatro rodadas (W1 a W15); Floci na preparação e na implantação (L1 a L13); conferência pela tela (V1 a V10); e as escolhas do orquestrador (condução de cada passo, contratos fixados antes do serviço, lotes de validação, achados de cada fase, retirada, ordem do fechamento e a falha por tempo).

Pendências para o mantenedor:

- **Floci com a escrita lenta** (D1 do 06.9): zerar o estado local (`pnpm nx reset infra-local`, destrutivo) e desligar o PITR das tabelas no ambiente local (`infra/terraform/modules/dynamodb-table`, padrão `true`), para o `smoke board` voltar a passar.
- **Defeitos anteriores à entrega, para issues próprias**: `POST moves` repetido com a mesma chave depois de um estouro de tempo dá `500` (`Column.release`, D2 do 06.9); o painel do cartão diz "outra pessoa ou papel" quando a leitura da tarefa falha, e "Minhas tarefas" pode vir sem tarefas recentes depois de um `500` (A3 e A4 do 06.13); `intent-runner.ts:45` relê o quadro vazio depois de um `412` e pode fechar o cartão aberto.
- **Robustez a decidir**: o reconciliador da espera por vaga não recupera um cartão em espera sem o item da fila (A1 do 06.13); o `404` esporádico da resolução de incidente (D3 do 06.9).
- **Comportamento a decidir**: retirar as tarefas abertas do fluxo original no começo da compensação (Z9 do 06.8); o diálogo de cancelar a mãe citar a política da filha (A5 do 06.13).
- **Achados de código fora do escopo**: `InterpreterWorkflow.java` passou de 1.800 linhas; arquivos do painel e do e2e acima de 300 linhas (`run-contract.ts`, `run-step-panel.tsx`, `process-run-viewer.tsx`, `draft-fields.ts`, `incident-resolution.ts` e `run-flow.ts` do e2e); `TemporalExecutionEngineTest` sensível a carga; o `MiniMap` do React Flow cai no jsdom ao selecionar um bloco pelo índice do painel; a 04 já muda versões antigas (`dueIn` vence tarefa de qualquer versão); a proposta citada pelos planos está fora do repositório (`docs/proposals/` vazia); o `serverless.yml` do `board-consumer` não repassa `CAPACITY_WAIT_TIMEOUT`.
- **Da 05, ainda abertas**: a lacuna da rule `services-java` (pacote do handler agendado), a S2 e o limite da D12 do 05.5.
- **Commit, push e PR** da entrega.

### Complemento (13/12 10:45): decisões dos agentes gravadas depois da primeira leitura

Os avisos atrasados dos agentes, entregues depois da conferência das 10:42, apontaram decisões acrescentadas aos retornos depois de o orquestrador lê-los. Conferidas nos arquivos e registradas aqui:

- **Serviço do 06.2 e 06.3, D14 (hash da projeção)**: a restrição repassada pelo orquestrador foi conferida: nenhum record que entra na `Projection` ganhou campo, e o `dueAt`, o `TIME` e o `semantics` ficam fora do hash. Opções para provar: 1) teste novo `theProjectionsOfTheRecordedHistoriesKeepTheirJson` no `RecordedHistoriesReplayTest`, que relê os pedidos da atividade `Project` dos históricos gravados e confere o JSON reescrito igual ao gravado; 2) só conferir à mão. Escolhida: 1 (os históricos gravados antes de `steps`, `assignee`, `dueAt` e `initialValues` ficam de fora, com nota `WHY:`). Os agentes seguintes passaram a incluir os históricos novos nesse teste.
- **Serviço do 06.4, D13 (validação)**: incluir `process-core` e `process` no mesmo comando, porque o `RunOpenStep` da lib ganhou um componente que os dois usam.
- **Serviço do 06.4, D14 (ajustes)**: a constante da `Semantics` passou a `SECOND_NUMBER` e o teste `RunValuesTest` passou a `onlyTheTimeWaitAndTheSignalWaitWithADeadlineHaveADueDate`, porque a regra do `dueAt` mudou de propósito.
- **Serviço do 06.4, D15 (forma da rota)**: `activationId` até 200 e `eventName` até 500 caracteres, não vazios, e o `202` só com o recibo, sem `Location` (o recibo não é recurso).

### Fechamento (13/12 10:57): como agrupar os commits

- **Questão**: 407 arquivos alterados ou novos em cerca de 20 projetos, mais o `.vscode/settings.json` do mantenedor; o fechamento da 05 levou o relatório e o índice que ficaram sem commit na `main`.
- **Opções**: 1) um commit por projeto do Nx, em Conventional Commits em inglês, na ordem das dependências (contratos, libs do processo, `process`, `run`, `board`, `task`, Terraform, BFF, painel, e2e), mais um de documentação e um dos planos (com o fechamento da 05): ganha o mesmo formato do PR #35 e o `scope` validado pelo `commitlint`; perde nada. 2) um commit por passo: perde: o mesmo arquivo mudou em vários passos, e separar exigiria reescrever a história à mão.
- **Escolhida**: 1, com `git add` por caminho, sem o `.vscode/settings.json` e sem rodapé de atribuição (instrução global do mantenedor, que vale acima do lembrete do ambiente).
- **Por quê**: relatório da 05 ("Fechamento: como agrupar os commits"); `AGENTS.md` da raiz (commits e `scope`).
- **Fonte**: `git status --porcelain` às 10:57; `gh pr view 35` (24 commits, um por projeto).

### Fechamento (13/12 11:01): commit de documentação recusado no `commit-msg`

- **Questão**: o commit da documentação, com "ADR 0043" em maiúsculas no assunto, foi recusado pelo hook `commit-msg` (assunto em minúsculas), e os arquivos de `docs/` entraram no commit seguinte, o dos planos.
- **Opções**: 1) desfazer só o último commit local (`git reset --soft`, nada enviado) e refazer os dois, com o assunto em minúsculas: ganha um commit por assunto, como os demais; perde nada. 2) manter docs e planos juntos: perde: dois assuntos num commit.
- **Escolhida**: 1: `docs(docs): add adr 0043 and update the execution adrs and guides for the run controls` e `docs(docs): record the plan, decisions and validation of delivery 06`; 22 commits na branch.
- **Por quê**: o hook é a regra do repositório (`commitlint.config.mjs`); a correção é local e reversível.
- **Fonte**: `git log --oneline 20ed51ef..HEAD` às 11:01.

### Fechamento (13/12 11:01): push e PR

- **Questão**: enviar a branch e abrir o PR.
- **Opções**: 1) `git push -u origin` com o hook `pre-push` (`nx affected -t lint typecheck test`, que deve vir quase todo do cache da validação de fechamento), repetindo o push se o SSH cair com o hook longo, como na 05; depois o PR pelo `node tools/ai/github/pr-create.mjs`, com `--dry-run` antes, título `feat(run): [GH-9] ...`, `Closes #9`, a milestone 06 e as labels da issue: ganha o caminho da rule `github-tracking`; perde nada. 2) `--no-verify`: proibido.
- **Escolhida**: 1.
- **Por quê**: rule `github-tracking` (PR só pelos scripts) e `AGENTS.md` da raiz (nunca `--no-verify`).
- **Fonte**: relatório da 05 (fechamento: push e PR #35).

### Fechamento (13/12 11:05): `pre-push` com dois testes do `run-worker` falhando por tempo

- **Questão**: o `pre-push` (`nx affected -t lint typecheck test`, com 50 tarefas do Gradle ao mesmo tempo) falhou em 1 de 220 tarefas: `run-worker:test`, com `InterpreterWorkflowCompensationTest` (`theChildCancelledWithTheMotherUndoesItsOwnStepsAndTheMotherWaits` e `theStepConfirmedByAnIncidentIsUndoneToo`) dando `ACTIVITY_UNKNOWN` no servidor de teste do Temporal, o mesmo sinal do `TemporalExecutionEngineTest` na validação de fechamento. O `run-worker` rodou de novo porque os históricos formatados mudaram as entradas, e a única rodada inteira dele com essas entradas foi a que teve a falha por tempo.
- **Opções**: 1) rodar só `nx run run-worker:test`, sozinho, pelo `heavy-run`, uma vez, e repetir o push (o hook usa o resultado do cache); 2) `--no-verify`: proibido; 3) mudar os testes: sem evidência de defeito no código (passaram nas rodadas sem disputa).
- **Escolhida**: 1, registrando como achado que os testes do worker com atividades do Temporal ficam sensíveis a carga (a esteira roda com o paralelismo limitado).
- **Por quê**: regra global de carga (rodar só o que falhou, uma vez, e relatar a carga); `AGENTS.md` da raiz (nunca `--no-verify`).
- **Fonte**: `scratchpad/06/push.log` e o log da tarefa no cache do Nx.

### Fechamento (13/12 11:09): PR #36 aberto

- **PR** [#36](https://github.com/mateusmacedo/process-platform/pull/36), aberto pelo `pr-create.mjs` (dry-run antes), com 22 commits, título `feat(run): [GH-9] add signals, the two-phase pause, interventions, child runs and compensation`, `Closes #9`, a milestone 06, as labels da issue e o Project em "In Progress". O push passou na segunda tentativa, com o `pre-push` verde (220 de 220 tarefas, 185 do cache).
- **Questão**: o que fazer enquanto as verificações rodam e com as entradas do relatório depois deste ponto.
- **Opções**: 1) acompanhar `gh pr checks` até não haver pendente, corrigir na causa qualquer achado do CI e do SonarCloud (rule `github-tracking`) e, com tudo verde, fazer o merge por rebase; as entradas do fechamento depois do push ficam sem commit na `main` e vão para a branch da próxima entrega, como na 05: ganha o PR sem commits só de registro; perde nada. 2) commitar cada entrada nova no PR: perde: cada push roda o `pre-push` e reinicia a CI.
- **Escolhida**: 1.
- **Por quê**: relatório da 05 (as entradas do fechamento ficaram sem commit na `main`); rule `github-tracking` (achado corrigido na causa antes do merge).
- **Fonte**: saída do `pr-create.mjs` às 11:09.

### Fechamento (13/12 11:23): o job `Checks` da CI falhou no `run-worker`

- **Questão**: no PR #36, tudo passou (CodeQL, regras do PR, labels, formatação, e2e e a análise do SonarCloud), menos o job `Checks`: `run-worker:test` com 5 falhas em 229 (`InterpreterWorkflowChildrenTest`: `aCancelledChildOpensAnIncidentInTheMother` e `aChildPausedAloneDoesNotPauseTheMother`; `InterpreterWorkflowCompensationTest.theStepConfirmedByAnIncidentIsUndoneToo`; `InterpreterWorkflowPauseTest`: `thePauseWaitsForEveryRequestedMilestoneBeforeTheSafePoint` e `whatArrivesBeforeTheReleaseWaitsBehindTheGate`), todas com `ACTIVITY_UNKNOWN` no servidor de teste do Temporal e asserção da ordem das projeções. É o mesmo sinal do `pre-push` e da validação de fechamento: só aparece com tarefas em paralelo. Logo, não é a carga desta máquina, e sim uma fragilidade dos testes do workflow (ou do workflow) sob disputa de CPU.
- **Opções**: 1) investigar e corrigir na causa (hipótese: o falso das atividades segura projeções com travas reais enquanto o ambiente de teste avança o relógio, e a atividade estoura o `StartToClose` e é repetida, mudando a ordem das projeções; o falso não é idempotente como a atividade real), provar com rodadas repetidas sob carga e mandar um commit novo ao PR; 2) rodar a CI de novo até passar: perde: esconde a fragilidade, contra a rule `github-tracking`; 3) marcar os testes como instáveis: proibido.
- **Escolhida**: 1, por um agente de depuração (o orquestrador confere a prova e a CI).
- **Por quê**: rule `github-tracking` (achado das verificações do PR corrigido na causa antes do merge).
- **Fonte**: `scratchpad/06/ci-failed.log` (run `49119560545`); `push.log`; `fech2-test.log`.

### Fechamento (13/12 11:24): achados do SonarCloud no PR #36

- **Questão**: a análise do SonarCloud do PR #36 passou no gate (`OK`, cobertura do código novo 96,8%, duplicação 0,1%, hotspots revistos), mas deixou 33 achados abertos no código novo (por exemplo `java:S1192` em `InterpreterWorkflow.java`, `typescript:S6819` em `run-situation.tsx`, `shell:S7679` no `smoke-journey.sh`, `java:S9395` em testes do worker).
- **Opções**: 1) corrigir os 33 na causa antes do merge, em dois agentes com listas separadas: um para os achados fora de `apps/backend/run/worker` agora, e o agente de depuração da CI para os do `run-worker` quando terminar, com um commit por projeto mandado ao PR: ganha o que a rule `github-tracking` pede; perde tempo. 2) fazer o merge com o gate verde: perde: a rule exige todo achado corrigido, e não só o gate. 3) marcar como aceito: proibido (rule `ci-quality`).
- **Escolhida**: 1.
- **Por quê**: rule `github-tracking` (todo achado do SonarCloud corrigido na causa antes do merge); a 05 corrigiu os 21 dela.
- **Fonte**: MCP do SonarQube (`get_project_quality_gate_status` e `search_sonar_issues_in_projects` do PR 36, total 33) às 11:24.

### Fechamento: achados do SonarCloud fora do `run-worker`, lidos em 13/12 às 11:32

Retorno em `scratchpad/06/06-sonar-retorno.md`. Dos 33 achados, 19 corrigidos fora do `run-worker`, todos de forma, sem mudança de comportamento: painel (`typescript:S6819`, `<p role="status">` virou `<output>` como nos vizinhos), roteiro `smoke-journey.sh` (`shell:S7679`, parâmetros posicionais guardados em locais, 4), `run-persistence` (`java:S6244` com o construtor por consumidor do SDK, 2; `java:S1192` com a constante `CAUSE`) e `run-core` (`java:S1192` com os auxiliares `requireDueAt` e `requireIncident`; `java:S6213`; `java:S3415`; `java:S5778` em 7 testes, com os argumentos fora do `assertThrows`, como na 05). Os 14 do `run-worker` foram mandados ao agente de depuração da CI, que edita essa pasta. Nenhum pediu decisão. Validação do agente: `run-core` e `run-persistence` com testes e cobertura, 5 specs do painel (22 testes), `tsc`, Biome, `bash -n` e `shellcheck` (só os 2 avisos `SC1010` que já existiam na `main`).

- **Decisões do agente**: em cada achado, a correção seguiu o padrão que o próprio código já usa ao lado (o `<output>` dos vizinhos, as locais nas funções do roteiro, o construtor por consumidor da `outbox`, os auxiliares `require...` da interface e a forma de `assertThrows` da 05); nenhuma supressão.

### Fechamento: causa e correção da instabilidade da CI, lidas em 13/12 às 11:58

Retorno em `scratchpad/06/06-ci-debug-retorno.md`. A hipótese do orquestrador (relógio saltado estourando o `StartToCloseTimeout`) foi descartada com evidência: o servidor de teste trava o salto do relógio enquanto há atividade agendada. As causas são duas corridas no falso das atividades, expostas pela disputa de CPU: 1) o `FakeActivities` entregava a projeção ao teste antes de a atividade concluir no servidor, e o cancelamento que o teste mandava em seguida chegava com a atividade aberta; o servidor em memória recusa essa conclusão com `ACTIVITY_UNKNOWN` (o servidor real aceita); 2) o falso gravava em `calls` depois de publicar o item na fila, e as asserções de ordem liam a lista sem o último item. Correção só no apoio dos testes (`FakeActivities`, `WorkflowRig`, `EngineWorkerTest`): grava em `calls` antes, conclui a atividade no servidor (`ActivityCompletionClient`) e só então entrega o item. Prova: linha de base com o código antigo sob carga, 4 rodadas e 7 falhas; com a correção, 10 rodadas (650 execuções) e 5 rodadas com carga dobrada (325), sem falha; rodada final do `run-worker` com 229 testes, o replay dos 13 históricos sem regravar e cobertura de 96,29% em linhas e 91,51% em ramos.

- **C1. Onde corrigir o cancelamento**: opções: 1) no workflow, `ActivityCancellationType.ABANDON` (muda comandos de produção por uma limitação do servidor de teste, com marcador e históricos); 2) no falso, concluir a atividade no servidor antes de entregar o item; 3) no falso, consultar a descrição do workflow em laço até a atividade sair. Escolhida: 2. Por quê: o workflow está certo para o servidor real; quem abria a janela era o falso; sem espera ativa.
- **C2. Corrida do `calls`**: gravar antes de publicar, porque a fila já dá a ordem entre quem publica e quem tira.
- **C3. Falso do `EngineWorkerTest`**: um `ActivityCompletionClient` falso do Mockito, em vez de um segundo construtor com ramo morto.
- **C4. Atividade que já não existe ao concluir**: captura com log e segue entregando o item, como antes, sem `catch` vazio.
- **C5 a C9. Prova**: reprodução determinística com atraso temporário (removido), lançador do JUnit no scratchpad para muitas rodadas na mesma JVM, carga de CPU dentro do mesmo grupo do `heavy-run` (sem mudar limite) e linha de base com o código antigo, para as rodadas verdes provarem a correção.
- **Achado fora do escopo**: o `awaitGate` do falso solta sozinho depois de 10 s sem falhar o teste; pode virar falha explícita.

### Fechamento: achados do SonarCloud no `run-worker`, lidos em 13/12 às 12:07

Retorno em `scratchpad/06/06-sonar-worker-retorno.md`. Os 14 corrigidos, sem mudar comportamento nem os comandos do workflow: `S6539` com a fachada nova `RunInterpreter` (o interpretador puro com a CEL), que leva o `InterpreterWorkflow` de 23 para 18 dependências; `S1845` (`incidents` virou `openIncidents`; o nome do marcador não muda); `S1192` (constantes `NOT_STARTED` e `ALREADY_CLOSED`); `S1117`; `S3776` (`closedSteps` dividido em `aliveTokens` e `closedView`, com a mesma ordem); `S6213` (4); `S9395` (tolerância conferida em `long`); `S5778`; `S8491`. Validação do agente: `run-worker` com 229 testes, o replay dos 13 históricos sem nenhum arquivo alterado, cobertura de 96,30% em linhas e 91,76% em ramos. Com os 19 de fora, os 33 achados do PR estão corrigidos.

- **Decisões do agente**: cada correção no padrão do código vizinho; a divisão do `InterpreterWorkflow` só de código (fachada no mesmo pacote), porque mudar comandos pediria marcador e históricos novos.

### Fechamento (13/12 12:07): como mandar as correções ao PR

- **Questão**: as correções da instabilidade e dos 33 achados estão em `run-worker`, `run-core`, `run-persistence`, no roteiro do `run` e no painel.
- **Opções**: 1) um commit `fix` por projeto, no fim da branch (27 commits no total, abaixo do teto de 100), depois do `format:check` e do `lint` dos afetados, com o `pre-push` rodando o resto; no `run-worker`, a correção da instabilidade e os achados num commit só, porque mexem no mesmo arquivo (`FakeActivities`) e separar pediria `git add -p` interativo; 2) reescrever os commits antigos: perde: força o push.
- **Escolhida**: 1.
- **Por quê**: rule `github-tracking` (teto de 100 commits; reescrita só com autorização de force push) e o que a 05 fez com os achados.
- **Fonte**: `git status` às 12:07.

### Fechamento (13/12 12:29): segunda rodada da CI e o `S6539` que ficou

- **Questão**: a segunda rodada das verificações do PR #36 passou inteira (`Checks`, e2e, análise do SonarCloud, CodeQL, regras do PR); o gate segue `OK` (cobertura do código novo 96,7%), mas o SonarCloud deixou 1 achado aberto: `java:S6539` no `InterpreterWorkflow`, que pela contagem dele depende de 24 classes (máximo 20); a fachada `RunInterpreter` reduziu a contagem do agente (só as classes do projeto), e não a do Sonar.
- **Opções**: 1) dividir mais a classe, só no código (colaboradores no mesmo pacote para as partes de filhas, incidentes ou compensação), conferindo a contagem pela definição da regra (`show_rule`) e o replay dos 13 históricos sem regravar, e mandar mais um commit ao PR: ganha o achado corrigido na causa; perde mais uma rodada da CI. 2) fazer o merge com o achado de severidade `INFO` aberto: perde: a rule `github-tracking` exige todo achado corrigido.
- **Escolhida**: 1, por um agente.
- **Por quê**: rule `github-tracking`.
- **Fonte**: MCP do SonarQube (PR 36: gate `OK`, 1 achado aberto) às 12:29.

### Fechamento: divisão do `InterpreterWorkflow` para o `S6539`, lida em 13/12 às 12:54

Retorno em `scratchpad/06/06-sonar-wf-retorno.md`. A definição da regra saiu do bytecode do analisador (`ClassImportCouplingCheck`): ela conta os tipos do mesmo pacote que a classe usa, e não os imports de outros pacotes, como a rodada anterior leu (a fachada `RunInterpreter` somou 1). Um emulador da regra deu 24 antes, o mesmo número do achado, e 20 depois. Colaboradores novos no mesmo pacote: `RunActivityCalls` (o stub das atividades com as opções de tentativa, a identidade da execução e os ids de entrega) e `Incidents` (o estado e as regras dos incidentes); o `Parked` virou record do pacote; o estado das etapas passou a ser calculado na projeção; a carga do plano foi para o `RunDocuments`. Nenhum comando do workflow mudou: 229 testes, o replay dos 13 históricos sem arquivo alterado, cobertura de 96,23% em linhas e 91,70% em ramos.

- **Y1. Como reduzir de 24 para 20**: opções: fachada das atividades, colaborador dos incidentes, estado das etapas calculado na projeção, carga do plano no `RunDocuments` (cada uma -1), colaboradores das filhas e da compensação (0 cada, mexendo em código de comando), trocar o padrão do `case` por desconstrução ou `var` (só cala a ferramenta, recusado). Escolhida: as quatro primeiras. Por quê: as únicas divisões coesas que tiram mais tipos do pacote do que acrescentam.
- **Y2 a Y7**: `Parked` em arquivo próprio (sem ciclo entre o workflow e o `Incidents`); a resolução aplicada pelo id, com o mesmo estado em cada ponto do replay; o stub nasce no colaborador, no começo do `run` (criar o stub não gera comando); `VERSION_MISSING` no `RunDocuments`, com 3 referências de teste trocadas; as regras da resolução junto do estado do incidente; o README do worker cita os colaboradores.
- **Sem margem**: qualquer tipo novo do pacote no workflow volta a disparar a regra; o próximo corte natural é o das filhas.

### Fechamento (13/12 13:11): terceira rodada da CI e o `S1845` trazido pela divisão

- **Questão**: a terceira rodada passou inteira (PR `MERGEABLE` e `CLEAN`, 28 commits, gate `OK` com cobertura de 96,8%), e o `S6539` saiu; mas a divisão trouxe um achado novo, `java:S1845` (bloqueador): o campo novo `incidents` (o colaborador `Incidents`) colide com a constante `INCIDENTS`, o nome do marcador `getVersion`.
- **Opções**: 1) renomear o campo para `openIncidents` (o nome que a rodada anterior já usava para os incidentes abertos), sem mexer no valor do marcador: ganha a correção mecânica num arquivo, sem mudar comandos; perde nada. 2) renomear a constante: perde: quebra o padrão dos outros marcadores (`DEADLINE_TIMERS`, `MILESTONE_PARKING`).
- **Escolhida**: 1, pelo orquestrador (troca mecânica de 22 ocorrências), com os testes do `run-worker` e o replay antes do commit.
- **Por quê**: rule `github-tracking` (achado corrigido antes do merge); mudança pequena e verificável, sem agente.
- **Fonte**: MCP do SonarQube (PR 36: 1 achado aberto, `AaJwKeL7Q14f6yqgxGPo`) às 13:11.

### Fechamento (13/12 13:22): o job `Análise` falhou no download de dependência

- **Questão**: na quarta rodada, todas as verificações passaram, menos o job `Análise` do SonarCloud, que parou na compilação Java antes da análise: "Repository MavenRepo is disabled due to earlier error" (falha de rede ao baixar do Maven Central no executor do GitHub, run `49132785853`).
- **Opções**: 1) rodar de novo só o job que falhou (`gh run rerun --failed`): ganha a análise do código atual; perde nada, porque a falha não é do código. 2) mexer no build para contornar: perde: não há defeito a corrigir no repositório.
- **Escolhida**: 1.
- **Por quê**: falha de infraestrutura externa, sem relação com a mudança; o `Checks` compilou o mesmo código na mesma rodada.
- **Fonte**: `gh run view 49132785853 --log-failed` às 13:22.

### Fechamento (13/12 13:42): merge do PR #36

- **Estado antes do merge**: as 12 verificações passaram (`Checks`, `E2E`, `Análise` depois da nova execução, CodeQL, regras do PR, labels, formatação e actionlint); gate do SonarCloud `OK` (cobertura do código novo 96,7%, duplicação 0,1%) e nenhum achado aberto; PR `MERGEABLE` e `CLEAN`, com 29 commits (abaixo do teto de 100).
- **Questão**: como integrar.
- **Opções**: 1) merge por rebase (`gh pr merge --rebase`), o único que o repositório aceita, com a branch remota apagada no merge; 2) outro modo: desativado no repositório.
- **Escolhida**: 1, a pedido do mantenedor ("com merge na main").
- **Fonte**: `gh pr checks 36`, `gh pr view 36` e o MCP do SonarQube às 13:42.

### Fechamento (13/12 13:43): depois do merge

- **Feito**: PR #36 integrado por rebase em `77b2168f` (29 commits); #9 fechada pelo `Closes #9`; o Project levou a #9 e o PR a `Done`; milestone 06 fechada; a [#33](https://github.com/mateusmacedo/process-platform/issues/33), aberta, passou para a milestone 07, como na 05; status update `ON_TRACK` publicado no Project 6 (de 2026-12-01 a 2026-12-31), com "Feito", "Próximos marcos" e "Riscos"; checkout em `main` atualizada, `git fetch --prune`, branch local apagada com `git branch -D` (era `8bc3259d`).
- **Questão**: datas do Project e o que fica sem commit.
- **Opções**: 1) manter as datas da #9 no Project (17/12 a 18/12) e das entregas seguintes, porque a 06 fechou cinco dias antes e o cronograma segue sem mudança (o status update diz isso), e deixar sem commit na `main` as entradas do fechamento do relatório, do plano e do índice, para a branch da próxima entrega, como na 04 e na 05; 2) antecipar as entregas seguintes: perde: mudança de cronograma é decisão do mantenedor.
- **Escolhida**: 1.
- **Por quê**: mesmo critério da 05 (fechamento: status update e o que fica sem commit).
- **Fonte**: `gh pr view 36`, `gh issue view 9`, `gh api .../milestones`, saída do `status-update.mjs` e `git branch -D` às 13:43.
