# Entrega 08: relatório de decisões

Relatório pedido pelo mantenedor em 15/12/2026, às 10:47: a entrega 08 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo fica no [plano da entrega](./08-consultas-tempo-real-operacao.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                             | Escolha                                                                                                                                                                                                                                                                                                                    |
| ----------- | ----------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 15/12 10:19 | O que fazer nesta sessão            | Executar a entrega 08 a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no plano, e trazer antes as decisões pendentes que a bloqueiam, uma por vez, com a recomendação                                                                                                           |
| 15/12 10:19 | Ordem das entregas                  | A 08 agora, antes da 09, da 11 e da 10 do cronograma de 07/12 (o índice já previa a 08 antes como escolha do mantenedor: a 10 e a 11 trazem a própria matriz de permissões, 10.18 e 11.14)                                                                                                                                 |
| 15/12 10:47 | P34: transporte de tempo real       | "SSE pelo BFF (Recommended)", entre três opções: SSE servido pelo BFF na mesma origem, com o cookie e o `net/http` do Go; WebSocket do API Gateway, com bilhete de uso único (P16), authorizer, tabela de conexões e repasse do upgrade; consulta periódica pelo BFF, tudo em Lambda, sem tempo real. Com o SSE, a P16 cai |
| 15/12 10:47 | Como conduzir a entrega 08          | "Seguir até finalizar a entrega na main adotando os caminhos recomendados, registrando tudo como manda a regra do projeto; acompanhando e corrigindo até a promoção de todo código para a main", o que inclui commits, PR, verificação do CI e todas as correções no caminho                                               |
| 15/12 10:47 | Pendências que ainda bloqueiam a 08 | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                                                                                                                                                     |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                                    | Escolha                                                                                               |
| ----- | -------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| 08.1  | P16: autenticação do WebSocket com cookie    | Cai, porque a P34 ficou com SSE pelo BFF (entrada "formato das métricas (P31) e P16")                 |
| 08.1  | P31: formato das métricas                    | EMF em linhas JSON no stdout, sem painéis nem alarmes em Terraform até o gatilho do ADR 0011          |
| 08.1  | Dono do registro de mudanças (realinhamento) | Um por dono (`board`, `run`, `task`), como índice sobre a outbox, composto pelo BFF (entrada própria) |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (15/12 10:20): como levantar as pendências antes de apresentá-las

- **Questão**: o mantenedor pediu as pendências que bloqueiam a 08 antes do primeiro passo; o índice lista P16, P31 e P34 como bloqueios da 08, e o plano foi escrito para o serviço único `workflow`.
- **Opções**: 1) ler direto o índice, o plano, o resultado da prova 00.8b e os ADRs 0023, 0025 e 0040: ganha a conclusão no contexto principal, onde a recomendação é escrita; perde contexto com a leitura. 2) agente de inventário: ganha contexto limpo; perde tempo antes da primeira pergunta, num levantamento de poucos arquivos conhecidos.
- **Escolhida**: 1.
- **Por quê**: eram poucos arquivos conhecidos (rule global `ferramentas.md`: leitura de 1 a 3 arquivos conhecidos se faz direto), como no início da 07; o inventário do código fica para o 08.1.
- **Fonte**: `plans/backend/README.md` ("Entregas", "Cronograma" e "Decisões pendentes do mantenedor"), o plano da 08, `plans/backend/00-fundacao.md` (registros do 00.8 e do 00.8b) e os ADRs 0023, 0025 e 0040, lidos de 10:20 a 10:40.

### Início (15/12 10:40): quais decisões apresentar e em que ordem

- **Questão**: além de P16, P31 e P34, o plano supõe um `workflow` que não existe (P01 e P02: `board`, `process`, `run` e `task`), e o registro de mudanças, as projeções e a timeline não têm dono entre os quatro serviços.
- **Opções**: 1) apresentar só P34, P16 e P31, como no índice: ganha fidelidade à lista; perde a lacuna do dono, que mudaria o desenho depois de aprovado. 2) P34 primeiro, depois o dono do registro de mudanças (lacuna do realinhamento) e a P31, com a P16 só se a P34 incluir WebSocket: ganha a ordem de dependência (o dono e a P16 dependem do transporte); perde uma pergunta a mais.
- **Escolhida**: 2. A P34 foi apresentada como decisão importante, com SSE pelo BFF recomendado; as outras duas passaram à delegação de 10:47 antes de serem apresentadas.
- **Por quê**: a rule global `conventions-first.md` manda levar lacuna ao mantenedor em vez de preenchê-la; a ordem segue a dependência registrada no plano ("P16 ... depende da P34").
- **Fonte**: plano da 08 ("Decisões pendentes"), `plans/backend/README.md` ("Nomes e fronteira") e os 29 arquivos com `Revision` no `board-core`, contra 2 no `run` e 2 no `task` (busca de 10:44).

### Início (15/12 10:47): onde trabalhar e nome da branch

- **Questão**: o checkout principal está na `main` atualizada (`e68de42b`, igual à `origin/main` depois do `git fetch --prune`) com 4 alterações sem commit: o relatório e o plano da 07 e o índice do programa (registros do merge da 07, que o handoff manda levar para a branch seguinte, como na 05, na 06 e na 07) e o `.vscode/settings.json` (do mantenedor, fora das entregas).
- **Opções**: 1) branch nova a partir da `main` no checkout principal, levando as alterações: ganha `node_modules`, caches do Gradle, `.env` e Floci prontos, como da 04 à 07; perde nada. 2) worktree nova: ganha isolamento; perde a instalação de dependências e os caches.
- **Escolhida**: 1, com a branch `feat/GH-11-queries-realtime-and-operations`. O `.vscode/settings.json` fica fora dos commits da entrega.
- **Por quê**: mesmo critério da 07 (relatório da 07, "Início: onde trabalhar e nome da branch"); nome no padrão `tipo/GH-<n>-descricao-curta` do `AGENTS.md` da raiz, em inglês como as anteriores.
- **Fonte**: `git status`, `git rev-parse HEAD origin/main` e o handoff do remember, às 10:47.

### Início (15/12 10:47): estado no Project e cronograma

- **Questão**: o Project 6 tem a #11 em `Todo`, P2, estimativa 13, de 26/12 a 28/12 (a 08 era a última da fila); o trabalho começa em 15/12, antes da 09 (21/12), da 11 (22/12) e da 10 (24/12).
- **Opções**: 1) `In Progress` agora e as datas revistas no fechamento, como nas entregas anteriores: ganha o registro do começo sem mexer no cronograma das outras; perde, até o fechamento, as datas da 08 fora do real. 2) reescrever agora as datas de todas as entregas restantes: ganha o Project em dia já; perde tempo com uma previsão que o fechamento da 08 refaz.
- **Escolhida**: 1. A #11 passou a `In Progress` às 10:47.
- **Por quê**: a rule `github-tracking` manda o `Status` acompanhar o trabalho e rever o cronograma quando uma entrega fecha; a 07 fez o mesmo ao começar seis dias antes.
- **Fonte**: `gh project item-list 6` (#11: `Todo`, P2, 13, 2026-12-26 a 2026-12-28) e `gh project item-edit`, às 10:47.

### 08.1 (15/12 10:50): como levantar o estado real antes de realinhar o plano

- **Questão**: o plano foi escrito para o `workflow` e antes das entregas 01 a 07; para decidir o dono do registro de mudanças, as projeções, a timeline, a P31 e o desenho do SSE, é preciso o estado real de mensagens, revisões, leituras, logs, BFF, infraestrutura e telas, espalhado por dezenas de arquivos.
- **Opções**: 1) ler tudo no contexto principal: ganha a visão direta; perde a maior parte do contexto da sessão antes do primeiro passo de código. 2) três inventários somente leitura em paralelo (serviços Java e worker; BFF e infraestrutura; painel e e2e), cada um com o relatório completo num arquivo do scratchpad e um resumo curto: ganha contexto limpo e o mesmo formato da 07 (três inventários no 07.1); perde a leitura em primeira mão, compensada conferindo no código os fatos que decidem. 3) um único inventário: ganha uma visão só; perde tempo, porque os três recortes são independentes.
- **Escolhida**: 2, com agentes de uso geral no modelo Sonnet (julgamento com padrão no código), sem edição no repositório, listas de leitura disjuntas e no máximo 3 ao mesmo tempo (rule `agent-orchestration`).
- **Por quê**: a rule global `ferramentas.md` manda delegar exploração de mais de 3 arquivos; os recortes não se cruzam, e nenhum roda validação.
- **Fonte**: relatório da 07 ("07.1: inventário") e o plano da 08 ("Escopo").

### 08.1 (15/12 10:53): escolhas do inventário do painel e do e2e

Origem: retorno do agente de inventário do painel (relatório completo em `/tmp/claude-1000/s/467485562343/scratchpad/inv-08-painel.md`), lido às 10:53.

- **Questão 1**: qual fonte descreve a releitura ao voltar para a aba.
  - **Opções**: 1) o ADR 0018, citado no plano: ganha a fonte da decisão; perde a atualidade (o ADR está substituído e descreve um mock que não existe mais). 2) o guia `docs/guides/backoffice-api.md` ("Releitura ao voltar para a aba", linhas 58 a 73): ganha o texto em vigor.
  - **Escolhida**: 2. O mesmo texto aparece no `README.md` do backoffice e nos ADRs 0017 e 0043, que entram na lista do que muda com o tempo real.
  - **Por quê**: o guia é o que descreve o comportamento atual; o ADR substituído não se edita.
- **Questão 2**: barreira por rota.
  - **Opções**: 1) propor um guarda novo; 2) levantar as lacunas do mecanismo existente (`allowsRoute` em `layout/nav.ts:215` com o `SessionGate` em `layout/default-layout.tsx`, que já cobre o grupo `(painel)` e manda para `/sem-acesso`).
  - **Escolhida**: 2.
  - **Por quê**: o mecanismo já existe e cobre todas as rotas do grupo; a lacuna é de dado (2 dos 8 itens sem `permission`: "Início" e "Espaços de trabalho"), e não de mecanismo.
- **Questão 3**: logs de atividade da entrega 07 no painel.
  - **Opções**: registrar como timeline existente ou como ausente.
  - **Escolhida**: ausente: o painel não tem tela nem contrato para eles, só o tipo de etapa `activity` e `activityTitle` em `run-contract.ts`.
  - **Por quê**: fato conferido pelo agente no código.
- **Fatos que pesam no realinhamento** (do mesmo retorno): sem TanStack nem SWR (camada própria `PanelApi` e `usePanelApi`); `useReloadOnFocus` em 7 pontos; `RevisionBook` guarda a revisão lida e nunca a compara; nada de `EventSource` no repositório; histórico e linha do tempo do cartão já paginados por cursor; a execução lê até 10 páginas de uma vez, sem "mais antigos"; ações sem permissão ficam ocultas (o plano admite "ocultas ou desabilitadas com o motivo", então ocultar continua valendo); e2e com 53 specs, um único workspace (`ws-e2e`) nos falsos e nada que simule SSE.

### 08.1 (15/12 10:54): escolhas do inventário do BFF e da infraestrutura

Origem: retorno do agente de inventário do BFF e da infraestrutura (relatório completo em `/tmp/claude-1000/s/467485562343/scratchpad/inv-08-bff-infra.md`), lido às 10:54.

- **Questão 1**: inventariar o container do BFF inteiro ou só do canal de tempo real.
  - **Opções**: 1) só o BFF inteiro; 2) só o canal; 3) as duas visões, sem desenhar.
  - **Escolhida**: 3.
  - **Por quê**: as duas mudam os itens 2, 3 e 6 do ADR 0025 e o roteamento por caminho; a escolha é do realinhamento, e não do inventário.
- **Questão 2**: validade do token durante a conexão.
  - **Opções**: relatar como fato ou propor desenho.
  - **Escolhida**: relatar: access token de 60 min e refresh de 30 dias no Cognito; o BFF trata o token como opaco e não lê o `exp`; durante o stream não se regrava cookie, e a renovação acontece na reconexão.
  - **Por quê**: o desenho é do passo do SSE.
- **Questão 3**: precisão das citações de linha.
  - **Escolhida**: o agente avisou que algumas linhas (`access_routes.go`, `board_routes.go:94`) podem ter deslocamento de 1 a 2; os fatos que decidem são conferidos no código antes de cada passo.
- **Fatos que pesam no realinhamento** (do mesmo retorno): o BFF não tem container (só Lambda e o modo HTTP `serve`, porta 4020); o `WriteTimeout` de 30 s (`runtime.go`) corta o SSE e pede `http.NewResponseController(w).SetWriteDeadline` por requisição; o repasse (`relay.go`) lê o corpo inteiro, tem prazo de 10 s e não repassa `Last-Event-ID`, então o SSE é um handler novo; o `serverless.yml` do BFF só cobre `/auth/*` e `/panel-api/v1/workspaces/{proxy+}`; o teste de contrato do BFF compara as rotas com os OpenAPI dos serviços; o `activity-worker` mostra o caminho de container (Dockerfile distroless, `docker:push-floci`, ECR em L1, módulo `service-ecs` em L4), e nenhum serviço usa o ALB hoje; streams DynamoDB só em `board`, `run` e `task`, e TTL `expiresAt` em `board`, `process`, `run`, `task` e `activity-worker`; não existe registro de mudanças; a seção "Hoje" do ADR 0008 está desatualizada (os dois workers já têm imagem); `docs/runbooks/` tem só o modelo e `release-recuperacao.md`.

### 08.1 (15/12 11:00): o que do BFF roda em container no destino, e quando

- **Questão**: com o SSE pelo BFF (P34), a conexão longa não cabe na Lambda (00.8b); o BFF hoje só tem Lambda e o modo HTTP local, nenhum serviço usa o ALB e a borda (L5) não existe. No ambiente local, todo `/panel-api` já chega ao BFF pelo modo HTTP, pelo rewrite do Next (ADR 0023).
- **Opções**: 1) o BFF inteiro em container no destino: ganha um só modo de execução; perde mais do que o tempo real pede (a exceção cobre também sessão e repasse, que cabem na Lambda) e aumenta o custo fixo. 2) só o canal de tempo real em container, o mesmo artefato do BFF (ADR 0008), roteado pela borda por caminho, e o resto na Lambda; a imagem e o serviço nascem junto com a borda: ganha a menor exceção e nada construído sem uso; perde a prova do streaming pelo ALB do Floci, que fica para o gatilho. 3) a mesma opção 2, já com imagem, ECR e serviço ECS no Floci nesta entrega: ganha a prova do ALB agora; perde tempo num container que nenhum caminho do painel usa enquanto a borda não existe ("Roadmap não é realidade", `AGENTS.md` da raiz).
- **Escolhida**: 2, registrada no ADR 0045 com os seis itens do ADR 0025.
- **Por quê**: a exceção do ADR 0025 vale só para o que precisa dela ("a de um componente não vale para o seguinte"); o ambiente local não depende do container; construir a imagem antes da borda é decisão adiada sem custo de voltar atrás (skill `skill-evolutionary-architecture`, Last Responsible Moment).
- **Fonte**: inventário do BFF e da infraestrutura (itens 1, 4, 8, 9 e 5.4), `docs/adr/0025`, `docs/adr/0023` ("Consequências") e o registro do 00.8b.

### 08.1 (15/12 11:02): escolhas do inventário dos serviços Java e do worker

Origem: retorno do agente de inventário dos serviços (relatório completo em `/tmp/claude-1000/s/467485562343/scratchpad/inv-08-servicos.md`), lido às 10:57.

- **Questão 1**: decidir o dono ou só levantar o estado. **Escolhida**: só levantar, porque o pedido era inventário.
- **Questão 2**: como contar os tipos de evento. **Escolhida**: pelos `return "x.y.v1"` dos `*Fact.java` (pode divergir em 1 ou 2 por constantes), conferido por mim às 11:03 (29 tipos no `run`, 11 no `task`, 36 de cartão no `board`).
- **Questão 3**: como contar as operações. **Escolhida**: pelo `openapi.json` gerado, e não pelo YAML: 125 operações (board 72, process 24, run 11, task 7, access 11).
- **Lacunas declaradas pelo agente**: não leu os README de serviço, os ADRs 0037 e 0043 nem o plano; não conferiu o Floci em execução; não conferiu revisão própria de comentário, anexo e vínculo.
- **Fatos que pesam no realinhamento**: toda mudança de `board`, `run` e `task` grava um fato na outbox na mesma `TransactWriteItems`, com `workspaceId`, `aggregateId`, `aggregateVersion` (a revisão depois da mudança), `type`, `occurredAt` e `eventId`, e o item fica 7 dias (TTL), publicado ou não; só 14 tipos com esquema e 5 comandos do `run` vão ao barramento; `process` e `access` não têm outbox; as leituras previstas como projeções já existem como consulta na tabela do dono (contagem por coluna, "Minhas tarefas", lista de execuções, incidentes), menos "atividade recente do workspace"; a timeline do cartão e a da execução já existem, paginadas, sem expiração, e a tarefa não tem histórico; o consumidor deduplica pelo `eventId` com recibo de 24 h, e a DLQ guarda 14 dias; nenhuma métrica; nenhum reprocessamento de DLQ; as listas de chaves seguras do log em Go não têm `workspaceId`, `cardId`, `activationId` nem `operationId`.

### 08.1 (15/12 11:04): a proposta citada no plano não está no repositório

- **Questão**: o plano liga o escopo às seções 5, 7, 8 e 9 de `docs/proposals/proposta-backend-kanban-processos-v0.md`, que não existe no disco nem no histórico do git (`git log --all -- 'docs/proposals/*'` vazio).
- **Opções**: 1) parar e pedir o arquivo ao mantenedor: ganha a fonte; perde a sessão, contra a delegação de 10:47. 2) seguir pelo texto do plano e do índice, que já resumem o que a proposta pede em cada item, e registrar a lacuna.
- **Escolhida**: 2.
- **Por quê**: o plano da 08 traz o conteúdo de cada citação (projeções por consumidor, timeline com três tipos de fato, cinco identificadores de log, lista de métricas); a rule `decision-report` pede "opções não registradas na fonte" quando faltar fonte, e não a invenção de seção.
- **Fonte**: `ls docs/proposals` (vazio) e `git log`, às 11:04.

### 08.1 (15/12 11:05): de onde vem o registro de mudanças

- **Questão**: o plano põe o registro de mudanças (feed) no `workflow`, que não existe. Os recursos que as telas mostram têm três donos: `board` (quadro, coluna, cartão), `run` (execução) e `task` (tarefa).
- **Opções**: 1) um registro por dono, como índice esparso sobre os itens da outbox que já existem (mesma transação da mudança, 7 dias de TTL), lido por uma rota `GET /v1/workspaces/{workspaceId}/changes` em cada dono, e o BFF compõe os três: ganha nenhuma escrita nova e nenhuma mudança perdida (a outbox é atômica com a mudança), um dono por recurso e a composição que a rule `services-bff` já prevê; perde três consultas por ciclo em cada conexão e um índice novo em cada tabela. 2) item próprio de registro gravado pela função `stream` de cada dono: ganha o mesmo dono; perde uma escrita a mais, atraso do Streams e um terceiro uso do mesmo stream. 3) um serviço central que consome todos os fatos pelo barramento: ganha uma rota só; perde, porque só 14 tipos vão ao barramento (todos os outros teriam de ganhar esquema e regra) e porque cria um serviço e uma fila novos. 4) o registro num dos donos, alimentado pelos outros por mensagem: ganha uma rota só; perde a fronteira (um dono guardaria dado de outro, contra o ADR 0030).
- **Escolhida**: 1.
- **Por quê**: reaproveita o que o repositório já tem (rule global `reuse-before-build.md`: a outbox já carrega recurso, revisão e espaço); a gravação na mesma transação é a única que não perde mudança sem reconciliação; a composição de três leituras é papel do BFF ("junta respostas de mais de uma API numa só", rule `services-bff`).
- **Fonte**: inventário dos serviços (itens 1, 2, 4 e 9), `docs/adr/0030`, `docs/adr/0032` e a rule `services-bff`.

### 08.1 (15/12 11:06): projeções alimentadas por eventos

- **Questão**: o plano prevê quatro projeções com fila própria (resumo do quadro por coluna, caixa de tarefas, atividade recente do workspace, lista de execuções); três já existem como consulta na tabela do dono, e "atividade recente do workspace" não tem tela que a peça.
- **Opções**: 1) construir as quatro, com fila e DLQ por consumidor: ganha a letra do plano; perde, porque duplicaria leituras que o dono já serve na mesma transação e criaria infraestrutura sem consumidor de tela. 2) nenhuma projeção nova; o 08.3 passa a conferir os consumidores que já existem (`board-inbox`, `task-inbox`, `run-inbox`) contra mensagem repetida, atrasada, fora de ordem e com lacuna: ganha o requisito de fundo (deduplicação, ordem por revisão e releitura na lacuna) onde ele de fato vale; perde a "atividade recente", que fica sem tela e fora. 3) só a "atividade recente": ganha uma tela nova; perde, porque ninguém a pediu e a rule `frontend-delivery` exigiria tela e permissão próprias.
- **Escolhida**: 2.
- **Por quê**: as leituras do dono já são consistentes com a escrita (contadores na mesma transação), o que uma projeção por evento não seria; a rule global `reuse-before-build.md` e o "faça o que foi pedido" do `AGENTS.md` da raiz desaconselham infraestrutura sem consumidor.
- **Fonte**: inventário dos serviços (item 3 e "Consumo e dedup").

### 08.1 (15/12 11:07): timeline do cartão e da execução

- **Questão**: o plano pede `GET /v1/cards/{id}/timeline` e `GET /v1/runs/{id}/timeline` "combinando fatos de cartão, execução e tarefa". Hoje a do cartão (`/cards/{cardId}/activity`, `board`) já mistura fatos do cartão com os do processo no cartão (`card.step-delegated`, `card.step-ended`, `card.run-released`); a da execução (`/runs/{runId}/timeline`, `run`) já mistura fatos da execução com as decisões de etapa (`run.step-decided`) e as atividades da 07; os fatos da tarefa (atribuída, assumida, devolvida, vencida, reaberta) só existem na outbox, por 7 dias.
- **Opções**: 1) uma timeline mesclada pelo BFF, juntando execução e tarefas por instante com cursor composto: ganha uma lista só; perde, porque os cursores do DynamoDB são opacos e a mescla paginada exigiria cursor por item nos dois donos e um contrato próprio no BFF. 2) o `run` receber os fatos da tarefa por mensagem e gravá-los na própria timeline: ganha a lista única no dono da execução; perde, porque exigiria esquema e regra para cerca de 9 tipos e quebraria a chave `TIMELINE#<revisão>#<posição>`, que supõe a revisão da execução. 3) histórico próprio da tarefa no `task`, na mesma transação do fato e sem expiração (o padrão do histórico do cartão, ADR 0037), com rota paginada, mostrado na tela da tarefa e da execução, e as duas timelines existentes completadas no painel (falha do "carregar mais", páginas mantidas na releitura, "mais antigos" na execução): ganha todo tipo de fato com histórico durável no próprio dono e na tela; perde a lista única entre donos. 4) não fazer nada: perde os fatos da tarefa depois de 7 dias.
- **Escolhida**: 3. A lista única entre donos fica registrada como gatilho no ADR 0045.
- **Por quê**: mantém um dono por dado (ADR 0030) sem composição paginada frágil; o histórico da tarefa repete um padrão que o repositório já usa no cartão.
- **Fonte**: inventário dos serviços (item 4), inventário do painel (item c) e os tipos de fato de `run-core`, `task-core` e `board-core` (busca de 11:03).

### 08.1 (15/12 11:08): formato das métricas (P31) e P16

- **Questão**: P31, formato das métricas; P16, autenticação do WebSocket.
- **Opções da P31**: 1) EMF (formato de métricas embutidas da CloudWatch) como linhas JSON no stdout, sem painéis nem alarmes em Terraform até o gatilho do ADR 0011: ganha nenhuma dependência nova (os serviços já logam JSON) e a métrica extraída pela CloudWatch na AWS; perde a visualização no Floci, onde a medida se lê no log. 2) OpenTelemetry: ganha padrão aberto; perde dependência nova nos três runtimes e um coletor, e o Floci não foi conferido para isso.
- **Escolhida**: P31 = 1 (a recomendação do índice). A P16 cai, porque a P34 ficou com SSE.
- **Por quê**: nenhuma lib de métrica existe hoje (inventário, item 5), e a opção 1 não acrescenta nenhuma; o ADR 0011 adia painéis e alarmes.
- **Fonte**: `plans/backend/README.md` ("Decisões pendentes", P16 e P31) e inventário dos serviços (item 5).
