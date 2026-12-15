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

### 08.2 a 08.16 (15/12 11:20): como dividir o trabalho de código entre agentes

- **Questão**: os passos de código tocam três frentes independentes (serviços Java e a infraestrutura L2; o BFF em Go; o painel), e a rule `agent-orchestration` permite no máximo 3 agentes ao mesmo tempo, com listas de arquivos disjuntas.
- **Opções**: 1) um agente por passo, em série: ganha simplicidade; perde dias, porque as frentes não dependem umas das outras. 2) três agentes em paralelo, um por frente, com os contratos entre elas fixados antes (rota `changes`, histórico da tarefa e eventos do canal), cada um com a própria lista de arquivos: ganha tempo; perde a necessidade de conferir as bordas entre frentes no fim de cada lote. 3) dividir os serviços Java por dono (`board`, `run`, `task`) em agentes diferentes: ganha paralelismo no Java; perde, porque o código compartilhado (`packages/outbox`) e o padrão do índice cruzariam as listas.
- **Escolhida**: 2. Agente Java: 08.2 (só a edição do Terraform; `plan` e `apply` ficam comigo), 08.3 e 08.4, em `apps/backend/{board,run,task}/**`, `packages/outbox/**` e `infra/terraform/envs/local/data/**`. Agente Go: 08.6 em `apps/backend/backoffice-bff/**`. Agente do painel: 08.14, 08.15 e 08.16 em `apps/frontend/backoffice/**`. O 08.7 (allowlist) entra no agente Go depois que os OpenAPI dos donos estiverem prontos; 08.5, 08.9 a 08.11 vêm num segundo lote, depois deste; o e2e (08.17) no fim.
- **Por quê**: frentes disjuntas, sem arquivo em comum, e contratos fixados por escrito no plano e nos briefings; o 08.7 depende do OpenAPI do agente Java e por isso espera.
- **Fonte**: rule `agent-orchestration` e o plano realinhado.

### 08.3 e 08.6 (15/12 11:22): parâmetros do registro de mudanças e do canal

- **Questão**: o ADR 0045 fixa o desenho e deixa os valores para a implementação: margem da consulta, tamanho da página, ciclo do BFF, comentário de manutenção, prazo máximo da conexão, o primeiro evento e o tipo de recurso de cada dono.
- **Opções**: 1) deixar cada agente escolher: ganha autonomia; perde a garantia de que o BFF e os donos combinam. 2) fixar agora, nos briefings: margem de 1 s (a consistência do índice costuma ficar abaixo disso; a repetição é inofensiva), página de até 100 itens com `hasMore`, ciclo de 2 s por dono no BFF, comentário a cada 15 s, prazo máximo de 10 minutos, `retry: 3000`, um evento `ready` com o cursor inicial na abertura (para o `Last-Event-ID` existir mesmo sem mudança, e a reconexão não pular nada) e tipos de recurso `board`, `column` e `card` no `board`, `run` no `run` e `task` no `task`.
- **Escolhida**: 2, com os valores revistos pela medição do 08.19.
- **Por quê**: contrato combinado antes do paralelismo; o `ready` corrige uma falha do desenho original (reconexão sem evento recebido começaria do fim e perderia o que mudou na queda).
- **Fonte**: ADR 0045, registro do 00.8b (corte de 30 s do Next) e o inventário do BFF (ALB com 60 s de ociosidade padrão).

### 08.14 (15/12 11:26): permissão de "Início" e "Espaços de trabalho"

- **Questão**: a fitness function do 08.14 exige `permission` em todo item do menu, mas "Início" (página de boas-vindas) e "Espaços de trabalho" (lista dos espaços da própria pessoa; criar espaço é só do administrador da plataforma, `workspaces-screen.tsx:34`) servem a qualquer sessão, e nenhuma das 17 permissões do catálogo (`Permission.java`) corresponde a isso.
- **Opções**: 1) criar permissões novas no `access` (por exemplo, para a página inicial): ganha uma permissão real por item; perde, porque muda o catálogo, os papéis e o `access` por dois itens que não protegem dado nenhum. 2) um marcador explícito de "qualquer sessão" no lugar da permissão (constante exportada de `layout/nav.ts`), com `permission` obrigatória no tipo e o teste do `nav` aceitando só permissões do catálogo ou o marcador: ganha a intenção declarada em cada item e a fitness function sem exceção; perde nada. 3) dar a "Espaços de trabalho" a `workspace:manage`: perde, porque quem não administra deixaria de ver os próprios espaços.
- **Escolhida**: 2.
- **Por quê**: o objetivo do 08.14 é que nenhum item fique sem decisão de acesso; o marcador registra a decisão "livre para quem entrou" sem inventar permissão (rule global `conventions-first.md`: não criar estrutura de domínio por conveniência de tela).
- **Fonte**: `apps/frontend/backoffice/src/layout/nav.ts` (itens e `allowsRoute`), `app/(painel)/administracao/espacos/workspaces-screen.tsx` e o catálogo do `access`, lidos às 11:25.

### 08.14 a 08.16 (15/12 11:33): decisões do agente do painel

Origem: retorno do agente do painel (completo em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-painel.md`, seção "Decisões"), lido às 11:32.

- **Marcador de "qualquer sessão"**: opções: string exportada `ANY_SESSION = 'any-session'` (tipo único, o teste garante o conjunto); permissão nova no `access`; `permission` opcional. Escolhida: a string exportada. Por quê: segue a decisão de 11:26 sem mexer no contrato do `access`.
- **Onde mora a porta de tempo real**: opções: campo novo no `PanelApi` (quebraria todos os kits de teste que montam o objeto inteiro); contexto próprio (`RealtimeProvider`, `useRealtime`, `RealtimeNote`). Escolhida: contexto próprio. Por quê: a porta é um fluxo, e não uma requisição; perde duas fontes de injeção.
- **Revisão já vista**: opções: `RevisionBook` em todas as telas; `RevisionBook` só no quadro (com `store.revisionOf`, que evita reler a própria gravação) e um mapa local no hook para execução, cartão e tarefa, que não trazem revisão no contrato do painel. Escolhida: a segunda. Por quê: nenhum mecanismo novo; perde uma releitura na primeira mudança desses recursos.
- **Conexão fechada de vez**: opções: reler a sessão a cada fechamento (risco de laço de recarga se o fechamento não for `401`); reler a sessão no máximo uma vez por minuto, com o aviso "Atualização automática indisponível". Escolhida: a segunda.
- **Diagrama da execução com a timeline paginada**: opções: manter a leitura de até 10 páginas (contraria o 08.16); marcar o diagrama com as páginas lidas. Escolhida pelo agente: a segunda, com o risco de execuções sem `stepStates` perderem detalhe de etapas antigas, levado a mim para confirmar. **Minha decisão (11:33)**: aceito. O `stepStates` existe no contrato do `run` desde a criação do serviço (`f0cc42ba`, 11/12, conferido com `git log -S`), e o único dado antigo é o de teste no Floci local.
- **Onde fica a timeline na execução**: o `ProcessTimeline` foi para `shared/process` (dois consumidores), recolhido sob o diagrama, com "Ver registros mais antigos" (o rótulo que o cartão já usa).
- **Onde aparece o histórico da tarefa**: opções: painel de tarefa na execução (não existe); modal (exigiria handler novo); `details` por linha em "Minhas tarefas", lido sob demanda. Escolhida: `details` por linha. Perde páginas extras do histórico na releitura ao voltar para a aba (`usePagedList` relê só a primeira).
- **Rótulos de `task.released.v1` e `task.blocked.v1`**: "Tarefa liberada depois do bloqueio" e "Tarefa bloqueada", inferidos de `TaskFact.java`; tipo desconhecido vira "Registro da tarefa". Conferência: fica para a revisão das bordas, quando o histórico da tarefa do agente do Java estiver pronto.
- **Ator no histórico da tarefa**: `system` vira "Sistema"; pessoa usa o nome do diretório ("Você" para a própria).
- **Histórico do cartão**: já tinha erro com nova tentativa; só passou a reler as mesmas páginas.
- **Testes**: `EventSource` falso (`realtime-test-kit.ts`), sem rede.
- **Validação do agente**: typecheck passou; 3748 testes passaram e 6 falharam na primeira rodada, todos em specs novos ou num link sem `permission`; corrigidos, os três specs rodaram de novo e passaram. A suíte inteira roda de novo no lote, comigo.

### 08.6 (15/12 11:45): decisões do agente do BFF

Origem: retorno do agente do BFF (completo, com as opções de cada item, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-bff.md`, D1 a D26), lido às 11:42. Resumo de cada decisão: opções, escolhida e porquê.

- **D1 camadas**: tudo no entrypoint; hexagonal (porta `ChangeLog` e a lógica de uma conexão, `Watch`, no `internal/core`; adaptador HTTP dos donos em `internal/changes`; o SSE no entrypoint); reusar o `relay.Client`. Escolhida: hexagonal, pela tabela de camadas de `apps/backend/AGENTS.md` e o padrão do `internal/access`.
- **D2 sessão na abertura**: `Sessions.Current` (chamada extra ao `access`, confere o ID token); `Sessions.WithAccessToken` com a primeira rodada aos donos como chamada autorizada; função nova. Escolhida: `WithAccessToken`, o mesmo caminho do repasse, que confere o token que os donos validam.
- **D3 donos consultados na abertura**: só os sem cursor; todos, com `after` para os retomados. Escolhida: todos; com a outra, uma retomada não renovaria o token antes do primeiro byte e entraria em laço de reconexão.
- **D4 `id:` dos eventos**: cursor do fim da página em todos (perde itens na queda no meio da página); cursor por item (o contrato não tem); cursor de antes da página em todos e o do fim só no último. Escolhida: a última; retomada sem perda, repetição só da página interrompida, que o painel tolera.
- **D5 avanço sem evento**: nada (recurso parado faria cada reconexão reler desde longe); bloco só com `id:` (atualiza o último id do `EventSource` sem disparar evento, pela especificação do SSE); evento novo `progress`. Escolhida: bloco só com `id:`, descrito no OpenAPI.
- **D6 `hasMore`**: laço dentro da rodada; uma página por dono e a rodada seguinte imediata. Escolhida: a segunda, mais simples e com o mesmo tratamento de erro.
- **D7 prazo e ciclo**: o cliente de 10 s de cada serviço; um cliente próprio do canal com 1,5 s, e o ciclo como espera de 2 s depois do fim de cada rodada. Escolhida: a segunda, para nenhuma rodada lenta atrasar o canal nem se sobrepor.
- **D8 falhas seguidas**: 1, 3 ou 5. Escolhida: 5 por dono, zeradas no sucesso (cerca de 10 s), cobrindo a partida a frio de 5,5 s medida no Floci.
- **D9 todos os donos com `403`**: encerrar (laço de reconexão); erro antes do primeiro byte (contraria o contrato); manter só com o comentário de manutenção até o prazo. Escolhida: a última.
- **D10 provedor falhando ao renovar**: `401` (mandaria ao login com sessão talvez válida); `502 identity_unavailable`, como o `/auth/session`. Escolhida: `502`.
- **D11 falha comum de um dono na abertura**: `502` antes do primeiro byte (o `EventSource` não reconecta depois de status diferente de 200); abrir e contar a falha. Escolhida: abrir.
- **D12 cursor composto**: base64url do JSON por dono; o mesmo com versão e workspace. Escolhida: o primeiro; valor inválido ou grande demais vale como ausente.
- **D13 parâmetros**: qualquer texto imprimível (um `..` mudaria o caminho da consulta ao dono); caracteres não reservados da RFC 3986, de 1 a 128, sem `.` nem `..`, e de 1 a 20 `resource`. Escolhida: a segunda.
- **D14 router**: parâmetro novo em `newRouter` (muda todos os testes); o variádico vira a interface `routeGroup`. Escolhida: a interface.
- **D15 prazo de escrita**: prazo único na abertura (cliente parado prende a goroutine); prazo de 10 s renovado antes de cada escrita. Escolhida: o renovado.
- **D16 log**: só `request_completed`; uma linha `realtime_stream_ended` por conexão e uma por decisão rara, com as chaves `reason`, `owner` e `events` na lista segura. Escolhida: a segunda.
- **D17 `410`**: todo `410` vira `reset`; só o com `changes_cursor_expired`. Escolhida: o segundo, como o contrato.
- **D18 OpenAPI do BFF**: caminho completo; `servers: /panel-api` e `/v1/realtime/stream`, no formato que o `contractOperations` já lê. Escolhida: o segundo, em `apps/backend/backoffice-bff/openapi/openapi.yaml`.
- **D19 testes sem relógio real**: esperas reais; `testing/synctest` com gravador em memória e falsos da porta, mais um teste com `httptest.NewServer` para cabeçalhos e `Unwrap`. Escolhida: a segunda.
- **D20 concorrência**: sem limite; semáforo de 3 com `sync.WaitGroup.Go`, sem dependência nova. Escolhida: o semáforo.
- **D21 e D22 `retry`**: no bloco do `ready` ou em bloco próprio; depois, troca de abordagem nos testes do modo Lambda (sem `Flush`, o `ready` não sairia): o bloco do `retry` e o `ready` na mesma escrita. Escolhida: bloco próprio, na mesma escrita.
- **D23 arquivo de teste**: um de 700 linhas; auxiliares em `realtime_support_test.go` e testes em `realtime_stream_test.go`. Escolhida: a divisão, pela referência de cerca de 400 linhas da rule `services-go`.
- **D24 documentação**: só o OpenAPI; OpenAPI e README do BFF, com `docs/guides/backoffice-api.md` e o ADR 0023 deixados a mim. Escolhida: a segunda (ficam no 08.18).
- **D25 compilação antes da validação**: `go build` à parte (contraria a validação única); `gopls check` nos arquivos alterados. Escolhida: `gopls check`.
- **D26 validação**: o `pnpm nx test backoffice-bff` falhou antes dos testes porque o plugin `@nx/gradle` estourou 120 s montando o grafo dos projetos Java (o agente do Java mexia neles); repetido com `NX_GRADLE_DISABLE=true`, como a mensagem do Nx sugere, passou: `go test -race -cover` com `cmd/backoffice-bff` 94,8%, `internal/core` 99,5%, `internal/changes` 100%. **Minha conferência (11:45)**: aceito a troca, porque o BFF não depende de projeto Gradle; a validação do lote roda comigo sem desvio, depois que o agente do Java terminar.
- **Daemon do Gradle**: o agente avisou de um daemon ocioso de 1,6 GB (PID 2907312). Conferido com `top` às 11:43 (0% de CPU, nenhum cliente Gradle rodando) e encerrado com `kill -TERM`, como a rule `agent-orchestration` manda quem orquestra fazer.

### 08.2 a 08.4 (15/12 12:00): decisões do agente do Java

Origem: retorno do agente do Java (completo, com as opções de cada item, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-java.md`, D1 a D19), lido às 11:52. Resumo de cada decisão: opções, escolhida e porquê.

- **D1 onde fica a persistência**: as três libs `packages/{board,run,task}-persistence`, fora da lista literal do briefing, ou adaptadores dentro das aplicações Quarkus (a outbox do consumidor não ganharia o índice). Escolhida: as libs, porque o briefing incluía "persistence" e só elas gravam a outbox. **Conferência (11:55)**: aceito; nenhum outro agente estava nelas.
- **D2 nome do índice**: `gsi5` nas três tabelas (o `board` pula o `gsi4`) ou o próximo número de cada uma (a lib precisaria do nome por serviço). Escolhida: `gsi5`, com `gsi5pk = WS#<ws>#CHANGES` e `gsi5sk = <instante de largura fixa>#<eventId>`, no precedente do `gsi3` da pendência.
- **D3 projeção**: `ALL` (duplica o corpo de todo fato por 7 dias) ou `INCLUDE` com os atributos lidos, estendendo o módulo `dynamodb-table` com `projection_type` e `non_key_attributes` opcionais (padrão `ALL`) e três casos no `tftest`. Escolhida: `INCLUDE`. A aceitação pelo Floci fica para o `apply`.
- **D4 instante da chave**: `occurredAt` (o briefing) ou o instante da gravação. Escolhida pelo agente: `occurredAt`, por ser a letra do briefing, com a recomendação de trocar. **Minha decisão (11:56)**: troco para o instante da gravação (`recordedAt`). Opções: manter `occurredAt` (o fato carimbado antes de uma espera, como a consulta ao `access`, que leva até 5,5 s a frio no Floci, chegaria ao índice atrás de um cursor já entregue e a mudança não seria avisada); instante da gravação (a janela fica só a da escrita e da propagação do índice). O erro era do meu briefing. Feito em `ChangeLog.write` e `OutboxItem.of` (`packages/outbox`), com o teste da lib provando a diferença entre os dois instantes, e no ADR 0045.
- **D5 escopo no item**: atributos de texto (`resourceType`, `scopeBoardId`, `scopeCardId`, `scopeRunId`, `scopeTaskId`) ou um mapa `scope` (o `StreamImage` do publicador ignora mapas). Escolhida: texto.
- **D6 quadro dos fatos do `board`**: mudar o núcleo (cerca de 70 pontos), deduzir das imagens gravadas (some na exclusão) ou o `Written` ganhar o quadro de cada agregado. Escolhida: a última; o comentário fica só com o `cardId`.
- **D7 recursos fora de quadro, coluna e cartão**: tipo de cartão e vínculo como `board`, com o id do próprio agregado; comentário como `card`, com o id do comentário e só `scope.cardId`; etiqueta já é fato do quadro. Mantém `id = aggregateId` e `revision = aggregateVersion`. **Conferência (11:58)**: o BFF já filtra por `scope` (D1 e D4 do BFF), e o painel relê quando o recurso é desconhecido; nada a mudar.
- **D8 assinatura de `OutboxItem.of`**: exigir a entrada do registro (os testes da lib ganham o argumento, sem mudar asserção) ou manter a antiga ao lado. Escolhida: exigir, para nenhum caminho gravar outbox fora do registro.
- **D9 consulta**: `gsi5sk > :after` com `Limit` de 101 e o corte da margem em código, `BETWEEN` com descarte, ou `ExclusiveStartKey`. Escolhida: a primeira, exata e simples.
- **D10 onde moram as regras**: tudo no adaptador ou as regras no núcleo de cada serviço (`ListChanges`: 100 itens, margem de 1 s, retenção de 7 dias, `ChangeCursor`) e a mecânica do índice na lib (`ChangeLog`, `ChangeLogReader`). Escolhida: a segunda, pela rule `services-java`.
- **D11 cursor da primeira chamada**: `agora - margem` (pode reavisar algo já lido, sem efeito) ou `agora` (perderia o item ainda invisível). Escolhida: `agora - margem`; sem novidade, devolve o próprio `after`.
- **D12 escopo do `run` e do `task`**: ler a imagem gravada na transação ou acrescentar o agregado ao `Written`. Escolhida: a imagem; execução com `runId`, `cardId` e `boardId`; tarefa com `taskId`, `runId` e `cardId`.
- **D13 histórico da tarefa**: chave `ACTIVITY#<instante>#<eventId>` como o do cartão; na transação, todas as outboxes e depois os históricos (como a linha do tempo do `run`); visibilidade igual à da leitura da tarefa (`tasks:read` e responder pela tarefa ou ter `tasks:assign`), porque o histórico mostra o conteúdo; cada registro com `attribute_not_exists(pk)`.
- **D14 visibilidade do registro do `task`**: só `tasks:read` (uma consulta por página; revela id, revisão e escopo de tarefas que a pessoa não abre) ou filtrar item a item pela visibilidade (N leituras e o `access` por página). Escolhida pelo agente: `tasks:read`, com o risco levado a mim. **Minha decisão (11:57)**: aceito, documentado no ADR 0045. Opções conferidas: a visibilidade depende do responsável e dos papéis (`HumanTask.isVisibleTo`, `Callers.seeing`); filtrar pelo responsável gravado no item tiraria da pessoa o aviso de que perdeu uma tarefa, e a caixa dela ficaria velha; o registro não leva conteúdo, e o isolamento por workspace continua.
- **D15 rota do histórico**: método no `TasksResource` ou recurso próprio `TaskActivityResource`, como o `CardActivityResource`. Escolhida: o recurso próprio.
- **D16 OpenAPI**: editar à mão (é gerado) ou rodar `quarkusBuild` na validação. Escolhida: `quarkusBuild`.
- **D17 formatação**: corrigir o que o `spotlessCheck` acusar ou `spotlessApply` antes da validação única. Escolhida: `spotlessApply` antes, que só mudou arquivos do agente.
- **D18 README dos serviços**: coluna nova na tabela "Dados" ou item da lista abaixo dela. Escolhida: item da lista e, no `task`, uma linha para o histórico.
- **D19 `body` do histórico da tarefa** (troca depois da primeira validação): o OpenAPI do `task` saiu com `FieldValue`; opções: deixar, `Map<String, Object>` lido com `BigDecimal`, ou mudar o mapeamento global do `JsonNode`. Escolhida: `Map<String, Object>`, com teste de que `18500.50` volta igual.
- **Validação do agente**: 2.329 testes sem falha, cobertura acima de 94% em linhas e ramos em todos os projetos, `spotlessCheck` ok; segunda rodada só do `task` pelo D19. Não rodou `terraform plan/apply/test` (fica comigo, no 08.2) nem os testes de `board-consumer`, `run-consumer`, `task-consumer` e `run-worker` (rodam no lote, comigo).

### Lote 2 (15/12 12:20): como dividir 08.5, 08.7 e 08.9 a 08.12

- **Questão**: os passos restantes de código antes do deploy são de três naturezas: serviços Java (consumidores, reprocessamento da DLQ, correlação e métricas no Java), Go (allowlist do BFF, correlação e métricas no BFF e no `activity-worker`) e a matriz de permissões, que só acrescenta testes e um documento.
- **Opções**: 1) um agente por passo, em série: perde horas. 2) três agentes: Java (08.5, 08.9 e a parte Java de 08.10 e 08.11, em `apps/backend/{board,run,task}/**`, `packages/{outbox,board-persistence,run-persistence,task-persistence}/**` e `docs/runbooks/**`), Go (08.7 e a parte Go de 08.10 e 08.11, em `apps/backend/backoffice-bff/**` e `apps/backend/activity-worker/**`) e matriz (08.12: só arquivos de teste novos nos cinco serviços e um guia novo em `docs/guides/`, sem editar código de produção nem arquivo de teste existente, com falhas de permissão reportadas, e não corrigidas): ganha paralelismo com arquivos disjuntos; perde o risco de a matriz depender de uma assinatura que o agente Java mude, aceito porque a matriz entra pela camada REST e pelos suportes de teste que já existem. 3) a matriz depois do Java: ganha zero risco de cruzamento; perde algumas horas.
- **Escolhida**: 2. O e2e (08.17) fica para depois, sozinho, porque roda com ninguém editando (rule `agent-orchestration`).
- **Por quê**: listas disjuntas por arquivo; a matriz não edita produção, então não cruza com o Java.
- **Fonte**: plano realinhado e o estado do git às 12:18 (`2ecb01b0`, árvore limpa).

### 08.18 (15/12 12:40): o que muda na documentação viva e o que fica

- **Questão**: o tempo real e a permissão obrigatória tornam falsas frases do guia da API do painel ("A API não avisa o que foi gravado em outro lugar"), do guia de página nova (`permission?` opcional), do README do painel, do "Hoje" do ADR 0008 (dizia que nenhum serviço roda em container, e os dois workers rodam) e do ADR 0023 (não citava o canal); os ADRs 0017 e 0043 também mencionam a releitura ao voltar para a aba.
- **Opções**: 1) atualizar só os guias e o README, deixando os ADRs: perde o "Hoje" do ADR 0008, que é estado e não decisão, e fica falso. 2) atualizar os guias, o README e as linhas de estado ou de consequência dos ADRs 0008 e 0023, sem tocar nas decisões, e deixar os ADRs 0017 e 0043, que registram o que valia na data: ganha a documentação viva certa sem reescrever decisão aceita. 3) reescrever também os ADRs 0017 e 0043: perde, porque decisão aceita não se reescreve; o novo comportamento está no ADR 0045, que eles não contradizem (a releitura continua como reserva).
- **Escolhida**: 2. Feito agora: `docs/guides/backoffice-api.md` (seção "Tempo real", a releitura como reserva e o contrato do canal na tabela), `docs/guides/backoffice-nova-pagina.md` (`permission` obrigatória, `ANY_SESSION`, permissão nova no catálogo e `useRealtime` na checklist), `apps/frontend/backoffice/README.md`, `docs/adr/0008` ("Hoje") e `docs/adr/0023` (consequência do canal). O runbook, o guia da matriz e os READMEs dos serviços chegam com o lote 2.
- **Por quê**: o mesmo critério da 07.1 (ADRs ajustados só no que descreve o estado); a rule `process-enforcement` manda a documentação mudar junto.
- **Fonte**: inventário do painel (escolha 1) e do BFF (item 12), e as buscas de 12:30 a 12:38.
