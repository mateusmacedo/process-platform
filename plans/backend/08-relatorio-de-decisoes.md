# Entrega 08: relatório de decisões

Relatório pedido pelo mantenedor em 15/12/2026, às 10:47: a entrega 08 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo fica no [plano da entrega](./08-consultas-tempo-real-operacao.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                             | Escolha                                                                                                                                                                                                                                                                                                                        |
| ----------- | ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 15/12 10:19 | O que fazer nesta sessão            | Executar a entrega 08 a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no plano, e trazer antes as decisões pendentes que a bloqueiam, uma por vez, com a recomendação                                                                                                               |
| 15/12 10:19 | Ordem das entregas                  | A 08 agora, antes da 09, da 11 e da 10 do cronograma de 07/12 (o índice já previa a 08 antes como escolha do mantenedor: a 10 e a 11 trazem a própria matriz de permissões, 10.18 e 11.14)                                                                                                                                     |
| 15/12 10:47 | P34: transporte de tempo real       | "SSE pelo BFF (Recommended)", entre três opções: SSE servido pelo BFF na mesma origem, com o cookie e o `net/http` do Go; WebSocket do API Gateway, com bilhete de uso único (P16), authorizer, tabela de conexões e repasse do upgrade; consulta periódica pelo BFF, tudo em Lambda, sem tempo real. Com o SSE, a P16 cai     |
| 15/12 10:47 | Como conduzir a entrega 08          | "Seguir até finalizar a entrega na main adotando os caminhos recomendados, registrando tudo como manda a regra do projeto; acompanhando e corrigindo até a promoção de todo código para a main", o que inclui commits, PR, verificação do CI e todas as correções no caminho                                                   |
| 15/12 10:47 | Pendências que ainda bloqueiam a 08 | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                                                                                                                                                         |
| 15/12 16:40 | Servidor do Temporal fora do Floci  | "Issue própria após a 08 (Recommended)", entre três opções: mover o servidor para o ECS do Floci com Postgres no RDS do Floci numa issue própria depois do merge da 08; mover agora, dentro da 08; manter o container do docker-compose como o ADR 0029 decidiu. A pergunta veio do mantenedor, que notou o container separado |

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

### 08.7, 08.10 e 08.11 (15/12 12:45): decisões do agente do Go

Origem: retorno do agente do Go (completo, com as opções de cada item, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-go2.md`, D1 a D10), lido às 12:42. Resumo de cada decisão: opções, escolhida e porquê.

- **D1 `/changes` no repasse**: o mesmo caminho existe nos três donos, e o `ServeMux` não registra o mesmo padrão três vezes. Opções: deixar fora do repasse, com a exclusão declarada e testada; encaminhar a um dono só; uma rota composta. Escolhida: fora do repasse, porque o painel não a usa (o canal lê os donos direto) e o plano só a previa se o contrato exigisse. Um teste confere `404 not_found` sem chegar a nenhum dono. O histórico da tarefa entrou na lista do `task`.
- **D2 onde a exclusão fica declarada**: uma lista em produção lida só pelos testes; uma constante e um auxiliar no `contract_operations_test.go` (`changeLogOperation`, `relayedOperations`), com uma frase no `NOTE` de cada lista. Escolhida: no teste, onde a regra é cobrada.
- **D3 chaves de log do BFF**: `workspaceId`, `cardId` e `runId`; também `boardId` e `taskId`; quebrar o `taskId`. Escolhida: as três primeiras, na linha `request_completed`, pelos valores do caminho (`r.PathValue`; o canal grava o `workspaceId` da consulta com `r.SetPathValue`), em vez de um portador mutável no contexto.
- **D4 chaves de log do worker**: `workspaceId`, `runId` e `activationId` no logger da tentativa, sem `operationId`; também `operationId` com o valor da `effectKey` (duplicaria); extrair da `effectKey`. Escolhida: a primeira; a `effectKey`, já logada, é a chave da operação.
- **D5 linha EMF**: `json.Marshal` direto no stdout sob um `sync.Mutex`; pelo `slog` (passaria pela redação, que o briefing proíbe); lib da comunidade (dependência nova). Escolhida: a primeira. Lugar: um `metrics.go` no entrypoint de cada serviço (cerca de 60 linhas duplicadas); lib Go em `packages/` (exigiria `replace` ou `go.work`, decisão de estrutura); no núcleo. Escolhida: no entrypoint, com a duplicação anotada como melhoria.
- **D6 medidas do canal**: uma linha na abertura (`RealtimeConnectionsOpened`, `RealtimeOpenConnections`) e uma no fim (`RealtimeConnectionDuration`, `RealtimeOwnerQueries`, `RealtimeEventsSent`, `RealtimeOpenConnections`); só a linha do fim. Escolhida: as duas, com dimensão `Service` e o resto como propriedade, para medir o limite de conexões por tarefa (ADR 0045, itens 3 e 4) e o custo por tempo de conexão (08.19).
- **D7 contagem das consultas**: decorador da porta `ChangeLog` por conexão, com `atomic.Int64`; o `Watch` contar. Escolhida: o decorador, sem mexer no núcleo.
- **D8 medida dos conectores**: decorador do `ActivityHandler` montado no `connectors`; método novo no `Monitor`; medir a tentativa inteira. Escolhida: o decorador (`ConnectorCallDuration`, `ConnectorFailures`), com a dimensão `Connector` fixa na montagem (`http`, `email`), e não o tipo que vem no pedido.
- **D9 documentação**: READMEs do BFF e do worker dentro da lista; o que ficou fora (guia) para mim.
- **D10 compilação antes da validação**: `gofmt -l` e `gopls check`. Escolhida: os dois, sem diagnóstico.
- **Validação do agente**: `pnpm nx run-many -t test -p backoffice-bff activity-worker` passou na primeira rodada (cobertura do `cmd`: 95,2% no BFF, 93,4% no worker). **Conferência (12:44)**: os diagnósticos do `gopls` que chegaram ao meu contexto (`realtimeChannel` e `connectors` com número errado de argumentos) eram de um estado intermediário; o código atual está coerente (`main.go:128`, `engine.go:85` e `:105`).
- **Melhoria anotada, fora do escopo**: o escritor EMF igual nos dois serviços Go; uma lib compartilhada pede decisão de estrutura (`go.work` ou `replace`), que fica para o Escoteiro.

### 08.12 (15/12 12:55): decisões do agente da matriz e os achados

Origem: retorno do agente da matriz de permissões (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-matriz.md`, D1 a D15), lido às 12:48. Resumo de cada decisão: opções e escolhida.

- **D1 fonte do OpenAPI**: o `openapi.yaml` versionado (só muda com o `quarkusBuild`); o `openapi.json` gerado (ignorado pelo git); o documento vivo da aplicação em teste (`GET /q/openapi?format=json`). Escolhida: o vivo, o único que quebra no mesmo commit em que a rota nasce. A deriva entre o YAML e o código é outra checagem.
- **D2**: um `PermissionMatrixTest.java` por serviço, com o tipo da linha aninhado, ou dois arquivos. Escolhida: um.
- **D3 "sem a permissão"**: as 17 do catálogo menos a exigida, ou só as do serviço. Escolhida: as 17 menos a exigida.
- **D4 isolamento**: workspace próprio (`w-matrix`) ou o `w-1` limpando os falsos. Escolhida: o próprio.
- **D5 parâmetro dos testes**: o registro da linha ou a chave da operação. Escolhida: a chave.
- **D6 mais de uma permissão**: a mais restritiva, ou `allOf`/`anyOf` declarado na linha. Escolhida: `allOf`/`anyOf` (a delegação do `board` exige as duas; a leitura de conexões do `process` aceita qualquer uma).
- **D7 "passou da barreira"**: só `!= 403`, ou fora de `{401, 403, 500}`. Escolhida: a segunda.
- **D8 pedido mínimo**: corpo e cabeçalhos por linha, ou todo comando com `Idempotency-Key` nova e `If-Match: "1"` e corpo só onde declarado. Escolhida: a segunda.
- **D9 parâmetros de caminho**: um valor por linha ou por nome de parâmetro. Escolhida: por nome.
- **D10 status sem a permissão**: fixo no teste ou coluna da linha, `403` por padrão. Escolhida: coluna.
- **D11 tipo da linha nos quatro serviços de domínio**: o mesmo `Route` nos quatro ou um enxuto por serviço. Escolhida: o mesmo.
- **D12 modelo do `access`**: o mesmo `Route` com o `/me` falso, ou um modelo próprio com dados semeados de verdade (workspace novo, pessoa alvo, papel, administrador da plataforma). Escolhida: o próprio, porque as permissões vêm dos papéis gravados nele.
- **D13 formatação**: `spotlessCheck` direto ou `spotlessApply` só nos 5 arquivos novos antes, com `--continue` na validação. Escolhida: a segunda.
- **D14 guia**: caminhos completos ou relativos a `/v1/workspaces/{workspaceId}`, com o prefixo dito no início. Escolhida: relativos, gerados dos mesmos dados das matrizes.
- **D15** (correção depois da primeira validação): 13 comandos do `board` sem corpo recebiam `415`; opções: `Content-Type: application/json` em todo comando do `board`, como os testes existentes; `{}` como corpo; mudar em todos os serviços. Escolhida: a primeira, só no `board`.
- **Validação do agente**: board 147/147, process 49/49, run 25/25, task 19/19, access 30/30 nos testes de matriz; o `task` rodou de novo porque o `task-persistence` do agente Java não compilava na primeira rodada. O `spotlessCheck` do `board`, do `run` e do `task` falhava só nos `RequestCaptureLogContextTest.java` do agente Java (em andamento).
- **Achados** (nenhuma rota sem conferência de permissão; quatro desvios da ordem do ADR 0033, "todo comando e toda leitura conferem o workspace e a permissão antes de tocar no dado"):
  1. `access`, `PUT /workspaces/{id}/members/{personId}`: busca a pessoa antes de conferir `members:manage` (`AssignMember.java:40-47`): qualquer membro descobre se um id de pessoa existe na plataforma.
  2. `access`, `DELETE .../members/{personId}`: busca o membro antes da permissão (`RemoveMember.java:25-29`).
  3. `access`, `GET /workspaces/{id}` e sub-rotas: `404` para workspace inexistente antes de conferir a participação (`ResolveGrants.java:30-31`): quem não participa distingue workspace existente de inexistente.
  4. `board`, `run` e `task`: `Commands.run` devolve a resposta guardada de um pedido repetido (mesma `Idempotency-Key`) antes de conferir a permissão (`Commands.java:47-53`).
  - Regras a confirmar: criar cartão exige `boards:update` (`CreateCard.java:97`) e iniciar execução no cartão exige só `executions:start` (`StartCardRun.java:67`).
- **Minha decisão (12:55)**: as duas regras do `board` ficam: são contrato documentado (`apps/backend/board/README.md:37` e `:42`) e seguem a paridade com o painel (relatório da 01, opção 1 da entrada sobre `boards:update` nos comandos do cartão). Os quatro achados são corrigidos na causa, nesta entrega (rule `github-tracking`: achado de verificação corrigido antes do merge; ADR 0033). Opções: corrigir agora; registrar como pendência (proibido pela rule). O 1, o 2 e o 3 ficam no `access`; o 4 toca o `Commands` dos três serviços que o agente Java ainda edita, então os quatro vão para um agente de correção depois que ele terminar, com a matriz e os testes de cada caso.

### 08.12 (15/12 12:58): quem corrige os achados e quando

- **Questão**: os achados 1 a 3 estão só no `access`, que nenhum agente edita; o 4 está no `Commands` do `board`, do `run` e do `task`, que o agente Java do lote 2 ainda edita.
- **Opções**: 1) esperar o agente Java e corrigir os quatro num agente só: perde o tempo de espera do `access`, que não cruza com ninguém. 2) um agente de correção agora para o 1, o 2 e o 3, em `apps/backend/access/**` e na seção do `access` do guia de permissões, e o mesmo agente recebe o 4 por mensagem quando o agente Java terminar: ganha o paralelismo sem cruzar arquivos (3 agentes ao mesmo tempo, dentro do limite). 3) corrigir eu mesmo: perde contexto do orquestrador em código de outro serviço.
- **Escolhida**: 2.
- **Por quê**: listas disjuntas (rule `agent-orchestration`); o agente que corrige leva a matriz e o ADR 0033 como critério.
- **Fonte**: retorno do agente da matriz e `git status` às 12:57.

### 08.5, 08.9, 08.10 e 08.11 (15/12 13:05): decisões do agente Java do lote 2

Origem: retorno do agente Java do lote 2 (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-java2.md`, D1 a D21), lido às 13:00. Resumo de cada decisão: opções e escolhida.

- **D1 marco fora de ordem no `board`** (achado: só o `task` conferia o `aggregateVersion`; dois pedidos de marco da mesma execução fora de ordem levavam o cartão de volta à coluna anterior): guardar na reserva do cartão a revisão do último pedido respondido e responder `milestone_superseded` ao mais velho, sem mover; descartar sem resposta (a execução esperaria para sempre); só documentar. Escolhida: a primeira.
- **D2 comparação da revisão**: `>=` ou `>` estrito. Escolhida: `>` estrito; revisão zero nunca é atrasada (dois marcos de ramos paralelos podem sair na mesma gravação).
- **D3 abertura de tarefa depois da pausa ou do encerramento da execução** (achado): registro por execução no `task` (última pausa, retomada e encerramento, com a revisão), lido na abertura; manter a compensação de hoje (o workflow recusa a decisão; a tarefa aparece em "Minhas tarefas" até alguém tentar decidir). Escolhida pelo agente: a segunda, levando o caso a mim. **Minha decisão (13:04)**: a primeira, corrigida nesta entrega: é exatamente o caso "fora de ordem" que o 08.5 pede, e a rule `github-tracking` manda corrigir o achado na causa; a tarefa visível e indecidível é defeito de tela. Vai para um agente próprio, em `apps/backend/task/core`, `packages/task-persistence` e `apps/backend/task/consumer`.
- **D4 `run-inbox`**: testes novos ou citar os existentes. Escolhida: citar; o Temporal deduplica e os validadores do update recusam o que não casa.
- **D5 onde testar o `board`**: no caso de uso do `board-core` com os falsos em memória, mais o teste do consumidor que leva o `aggregateVersion` ao caso de uso; ou só no handler. Escolhida: a primeira.
- **D6 duração do recibo**: 21 dias; 30 dias; 30 dias para mensagens e 24 h para chaves HTTP. Escolhida: 30 dias para todos (cobre 4 dias na fila, 14 na DLQ e 4 depois do redrive, mesmo que o redrive renove a retenção, não conferido). Efeito: a `Idempotency-Key` HTTP também vale 30 dias. **Conferência (13:04)**: aceito; o painel gera chave nova por comando.
- **D7 teste de integração do reprocessamento**: caso novo no smoke, com deploy; `flociTest` do `board-consumer` com filas temporárias e o handler real; a fila real (disputaria a mensagem com a função implantada). Escolhida: o `flociTest` (`FlociCommandsTest.appliesTheMilestoneOnceWhenTheMessageComesBackFromTheDlq`, `pnpm nx run board-consumer:flociTest`), que roda no 08.13.
- **D8 fila nova**: mudar retenção, criar fila de redrive ou nada. Escolhida: nada; o redrive nativo usa as filas que existem.
- **D9 `operationId`**: a `Idempotency-Key` e o `eventId` (mudam a cada salto); o `correlationId` (o mesmo do pedido da API ao último consumidor); o `requestId` puro. Escolhida: o `correlationId`.
- **D10 forma das chaves no JSON**: aninhadas em `mdc` (padrão) ou na raiz (`quarkus.log.console.json.mdc.flat-fields`, como o Go). Escolhida pelo agente: aninhadas, com a recomendação de decidir a raiz para todos os serviços Java. **Minha decisão (13:04)**: aninhadas. Mudar a forma em todos os nove serviços Java e o `mdc.AWSRequestId` documentado no `AGENTS.md` de `apps/backend` está fora do pedido; a consulta é `mdc.workspaceId` no Java e `workspaceId` no Go, dito no guia de desempenho do 08.19.
- **D11 onde moram o contexto de log e o emissor EMF**: uma cópia por aplicação; na lib `outbox`, que as 7 aplicações já recebem; lib nova; `rest-errors`. Escolhida: a `outbox` (`LogContext`, `MetricLines`).
- **D12 MDC no assíncrono**: MDC na thread da entrada; propagar pelas continuações do Mutiny. Escolhida: a primeira; as linhas de resultado saem na thread do handler.
- **D13 chaves da rota do `task`**: decompor o `taskId` ou só o que o caminho tem. Escolhida: só o caminho.
- **D14 dimensões**: `[["Service"]]`, com `Service` e `Application`, ou por tipo de mensagem. Escolhida: `[["Service"]]` (baixa cardinalidade, cada combinação é métrica cobrada).
- **D15 onde medir a espera humana e as transições**: no adaptador de persistência, ao gravar o fato; nos recursos REST e no worker. Escolhida: na persistência, ponto único de todos os caminhos.
- **D16 idade da mensagem**: agora menos o `occurredAt` (o que o painel sente) ou menos o `SentTimestamp` (só a fila, que a AWS já mede). Escolhida: `occurredAt`.
- **D17 transições por execução**: revisões gravadas até o encerramento ou contar fatos da linha do tempo. Escolhida: revisões.
- **D18 pendências da outbox**: os vencidos que a varredura acha ou o total (leitura inteira). Escolhida: os vencidos.
- **D19 nível da categoria das medidas**: `INFO` fixo, para as medidas não sumirem se o `LOG_LEVEL` subir.
- **D20 compatibilidade da reserva**: campo sempre escrito ou só quando maior que zero, com leitura que ignora campo desconhecido. Escolhida: a segunda. **Ordem de implantação** (para o 08.13): a API do `board` antes do `board-consumer` ou junto.
- **D21**: o `spotlessApply` do agente formatou também os `PermissionMatrixTest.java` do agente da matriz (só formatação). Conferido: o agente da matriz já tinha terminado.
- **Validação do agente**: 12 projetos verdes; uma segunda rodada nos três consumidores por cobertura de ramos (0,9000 contra 0,9001) e no `board-persistence` por um teste novo.

### 08.12 (15/12 13:12): decisões do agente de correção, achados 1 a 3 do `access`

Origem: retorno do agente de correção (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-seg.md`, S1 a S10), lido às 13:02.

- **S1 status do workspace inexistente para quem não administra a plataforma**: `403 forbidden` para inexistente e para quem não participa, ou `404` para os dois. Escolhida: `403`, pela linha 20 do ADR 0033, pelo que os outros quatro serviços respondem e sem mudar o contrato; a administração da plataforma continua com `404` do inexistente.
- **S2 onde mora a regra "participação antes do workspace"**: no caso de uso (a regra de admissão ficaria em dois lugares) ou no domínio (`Grants.requireParticipation`, ao lado do `Grants.of`). Escolhida: no domínio.
- **S3 o que o `PUT .../members/{personId}` confere antes de ler a pessoa**: só `members:manage`, ou todas as regras que não dependem da pessoa (participação, `members:manage`, papel desconhecido, delegação). Escolhida: todas, para o resultado de quem não pode ser o mesmo com qualquer id.
- **S4 o `DELETE .../members/{personId}`**: `Grants.requireMemberManagement()` antes de ler o membro, com o `requireRemovable` depois; ou ler e conferir juntos (esconderia o `404` de quem tem a permissão). Escolhida: a primeira.
- **S5 como provar**: só testes do núcleo, ou também uma propriedade na matriz HTTP que troca cada id do caminho por um inexistente e exige o mesmo `403`. Escolhida: os dois (a matriz do `access` foi de 30 para 36 casos).
- **S6 a linha 23 do guia, fora da seção permitida**: editar ou entregar o texto. Escolhida: entregar. **Feito por mim (13:11)**: "no `access` também, e só a administração da plataforma recebe o `404` do workspace inexistente."
- **S7 descrições do OpenAPI**: mudar (regera o YAML que o painel e o e2e conferem, sem mudança real de contrato) ou manter. Escolhida: manter.
- **S8 alinhamento da tabela do guia**: formatar o arquivo inteiro (podia cruzar com outra seção) ou reescrever só a seção do `access` com as larguras do Biome. Escolhida: só a seção.
- **S9 testes que afirmavam o comportamento antigo**: nenhum; todos os `404` existentes eram de quem administra a plataforma ou tem a permissão.
- **S10 `Optional<Membership>` como parâmetro**: como o `Grants.of` já recebe, ou `Membership` anulável. Escolhida: `Optional`. **Conferência (13:10)**: o `Grants.of` com o mesmo parâmetro está na `main` sem achado no SonarCloud (`search_sonar_issues_in_projects` no arquivo: 0), então a regra java:S3553 não está ativa no perfil.
- **Validação do agente**: `access-core` 95 testes e `access` 121 testes, sem falha, com cobertura e `spotlessCheck`. O agente editou o `PermissionMatrixTest.java` do `access` sem o backup prévio da política global de arquivos não versionados; só acréscimos, listados no relatório.

### 08.12 (15/12 13:20): como corrigir o achado 4 (resposta guardada antes da permissão)

Origem: retorno do agente de correção (S11 em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-seg.md`), lido às 13:06. O agente recusou o único caminho que cabia na lista dele (uma tabela rota → permissão escondida no `Commands`, terceira cópia da regra, que as matrizes não pegariam) por ser contorno, e não correção.

- **Questão**: o `Commands` de `board`, `run` e `task` só chama `grants.in()` para saber quem pede e devolve a resposta guardada sem chegar ao caso de uso, que é quem confere a permissão; no `process`, o recibo é lido dentro do caso de uso, depois da permissão.
- **Opções**: 1) cada rota passa ao `Commands.run` a permissão que exige, e ele confere antes do recibo (29 recursos REST, sem tocar no núcleo): ganha a menor mudança; perde, porque a exigência fica escrita em dois lugares da produção (rota e caso de uso), e só o teste segura a divergência. 2) a mesma conferência no `Commands`, mas com a permissão vinda de uma constante pública de cada caso de uso de escrita (por exemplo `EditCard.REQUIRED`, um conjunto quando a regra exige mais de uma), que o próprio caso de uso usa no `require`: ganha a exigência num lugar só; perde a mudança em 37 casos de uso e nos 29 recursos. 3) seguir o `process` à risca, com uma porta `Receipts` em cada núcleo e o recibo lido dentro dos casos de uso: ganha o mesmo modelo nos quatro serviços; perde a maior mudança, cruzando com a persistência.
- **Escolhida**: 2. O `board` e o `run` começam agora; o `task` espera o agente que corrige a ordem das tarefas e edita o `task-core`. Teste por serviço (`CommandsPermission*Test`): a mesma chave repetida por quem perdeu a permissão recebe `403`, com a tabela da matriz para pegar rota que repasse a permissão errada.
- **Por quê**: fonte única da regra sem refazer a idempotência dos três serviços nesta entrega; o ADR 0033 pede a permissão antes de tocar no dado, e o recibo é dado.
- **Fonte**: S11 do agente de correção; `apps/backend/process/.../DuplicateProcess.java:61-67`.

### 08.12 (15/12 13:25): decisões do agente de correção, achado 4 no `board` e no `run`

Origem: retorno do agente de correção (seção "Achado 4" de `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-seg.md`, S11 a S17), lido às 13:21.

- **S11 corrigir dentro da lista ou parar**: tabela rota → permissão no `Commands` (terceira cópia da regra) ou parar e pedir decisão. Escolhida: parar (decisão de 13:20).
- **S12 tipo da constante**: sempre um conjunto, ou uma permissão quando a regra exige uma e um conjunto só no `DelegateTask`, com duas sobrecargas no `Commands.run`. Escolhida: a segunda.
- **S13 casos de uso cujo `require` está numa política compartilhada** (`BoardPolicy`, `CardPolicy`, `ColumnPolicy`, `AttachmentWrites`, `RunInterventions`): a política declara a constante e a usa no próprio `require`, e cada caso de uso declara `REQUIRED = <Política>.REQUIRED`; ou copiar a permissão em cada caso de uso. Escolhida: a primeira, para a regra continuar num lugar só.
- **S14 a conferência no `Commands`**: antes do `receipts.find`, como o `process`, com o caso de uso conferindo de novo; ou só no `Commands`. Escolhida: a primeira; o caso de uso continua se protegendo quando chamado por outro caminho, e o `access` segue consultado uma vez por pedido.
- **S15 ordem das duas permissões do `DelegateTask`**: `Set.of` (ordem não garantida) ou `EnumSet` imutável (ordem do enum, a mesma mensagem de hoje). Escolhida: `EnumSet`.
- **S16 testes**: só o cenário literal numa rota; o literal mais uma varredura das rotas de escrita da matriz, exigindo que o recibo nem seja lido (`InMemoryReceipts` como `@InjectSpy`). Escolhida: os dois; para a varredura ler a tabela, as duas `PermissionMatrixTest` passaram `WORKSPACE`, `CATALOG` e `MATRIX` de `private` para visibilidade de pacote, sem mudar asserção.
- **S17 formatação**: `spotlessApply` dos quatro projetos (reescreveria arquivos do agente Java) ou `-PspotlessIdeHook` só com os 107 arquivos do agente. Escolhida: a segunda.
- **Validação do agente**: `board-core` 919, `board` 539, `run-core` 222 e `run` 122 testes, sem falha; `CommandsPermissionTest` com 62 casos no `board` e 6 no `run`; cobertura e `spotlessCheck` nos quatro.
- **Fica para depois do agente da ordem das tarefas**: o mesmo no `task`.

### 08.5 (15/12 13:30): decisões do agente da ordem das tarefas

Origem: retorno do agente que corrigiu a abertura de tarefa depois da pausa ou do encerramento (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-task-ordem.md`, T1 a T8), lido às 13:25.

- **T1 onde mora o registro por execução**: métodos novos na porta `Tasks` (`runStatus`, `saveRunStatus`) e a guarda no `create`, ou porta nova (mudaria construtores, a composição e os testes). Escolhida: a porta `Tasks`, cujo adaptador já lê a partição da execução.
- **T2 modelo**: `RunStatus` com a última pausa ou retomada (o `RunPause` que a tarefa já usa), o encerramento com a revisão e a revisão do registro; ou um estado único com uma revisão só. Escolhida: o primeiro, item `WS#<ws>#RUN#<runId>` / `RUN` na tabela do `task`.
- **T3 a janela entre a leitura do registro e a criação da tarefa**: `ConditionCheck` do registro na transação da criação (exige `dynamodb:ConditionCheckItem` na role do `task/consumer/serverless.yml`, fora da lista, cujo comentário diz que o consumidor só grava com Put condicionado); regravar o registro lido sem mudança, condicionado à revisão lida, na mesma transação (uma gravação a mais por abertura); nenhuma guarda. Escolhida: a regravação condicionada. **Conferência (13:28)**: aceito; mantém a role do consumidor como está, e o custo é uma gravação por abertura de tarefa.
- **T4 recibo na gravação do registro**: só a revisão ou também o recibo do `eventId` na mesma transação, como o ADR 0032 pede. Escolhida: com recibo.
- **T5 posição da guarda na transação**: antes do recibo (mudaria um teste que confere a ordem) ou depois do recibo, da outbox e do histórico. Escolhida: depois.
- **T6 revisão no `CloseRunTasks.Command`**: acrescentar `runVersion` (como pausa e retomada já têm) ou gravar o encerramento sem revisão. Escolhida: acrescentar; três construções de teste ganham o argumento, sem mudar asserção.
- **T7 fatos da abertura tardia**: `task.opened.v1` seguido de `task.closed.v1` ou `task.blocked.v1` na mesma gravação, ou só o fato final (o histórico mostraria uma tarefa fechada que nunca abriu). Escolhida: os dois fatos.
- **T8 contagem no `InMemoryTasks`**: somar no `writes()` (mudaria testes existentes) ou contador próprio `statusWrites()`. Escolhida: o contador próprio.
- **Validação do agente**: `task-core` 191, `task-persistence` 110, `task-consumer` 51 e `task` 139 testes, sem falha; cobertura e `spotlessCheck`. Pendência a mim: o ADR 0040 (linhas 33 e 34) descreve só o efeito nas tarefas já abertas.

### 08.12 (15/12 13:32): achado 4 no `task`

Origem: retorno do agente de correção (seção "Achado 4 no task" de `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-seg.md`), lido às 13:28. Mesmas decisões S12 a S17, sem escolha nova: `ClaimTask`, `ReleaseTask` e `DecideTask` exigem `COMPLETE` e `AssignTask` exige `ASSIGN`, cada um com o `require` no próprio corpo (sem política compartilhada nem conjunto); o `Commands` confere antes do recibo; `CommandsPermissionTest` com 5 casos; `task-core` 191 e `task` 144 testes, sem falha, com cobertura e `spotlessCheck`. A linha 23 do guia já tinha sido corrigida por mim às 13:11. Os quatro achados do 08.12 estão corrigidos.

### 08.13 (15/12 13:52): ordem da implantação no Floci

- **Questão**: o `board-consumer` novo grava um campo novo na reserva do cartão, que a API antiga do `board` não lê (D20 do agente Java do lote 2); os workers em container pegam a imagem pela tag do commit; o `access` mudou (achados 1 a 3); o `process` só ganhou teste.
- **Opções**: 1) implantar tudo em paralelo: perde a ordem que o D20 exige e disputa a máquina. 2) em série, um comando por vez: as imagens do `run-worker` e do `activity-worker` (`docker:push-floci`) e o `apply` do `infra-local-services`; depois `access`, `board` (API antes do consumidor), `board-consumer`, `run`, `run-consumer`, `task`, `task-consumer` e `backoffice-bff`; o `process` fica como está (só teste mudou); por fim os smokes (`access`, `board`, `run`, `task`, `backoffice-bff`, `run-worker`) e o `flociTest` do `board-consumer`, que traz o teste do reprocessamento (08.9).
- **Escolhida**: 2, num script em segundo plano, cada comando pela trava e pelo `heavy-run`, parando no primeiro erro.
- **Por quê**: a ordem do D20 e a rule `resource-safety` (uma validação pesada por vez).
- **Fonte**: alvos de `pnpm nx show project` (deploy, smoke e `flociTest`) e `docs/guides/imagens-de-container.md` às 13:50.

### 08.17 (15/12 13:56): quando e como abrir o e2e

- **Questão**: a rule `agent-orchestration` manda o e2e rodar no fim, com ninguém editando; o código das frentes está commitado (`345d416e`) e a implantação no Floci não edita arquivo.
- **Opções**: 1) esperar a implantação terminar para abrir o agente: perde a hora da implantação. 2) abrir agora um único agente, só em `apps/frontend/backoffice-e2e/**`, com o e2e rodando uma vez no fim pela trava (que espera a implantação liberar): ganha o tempo, sem nenhum outro agente editando.
- **Escolhida**: 2, com o modelo que herda o do orquestrador, porque a fixture precisa simular o canal em todas as telas sem tornar os testes instáveis.
- **Por quê**: o único arquivo em edição é o do e2e, e a execução fica serializada pela trava.
- **Fonte**: `git status` limpo às 13:55 e o script do 08.13 em andamento.

### 08.13 (15/12 14:25): smoke do `board` falhando no cartão filho

- **Fato**: a implantação passou (imagens, `apply`, deploy de `access`, `board`, `board-consumer`, `run`, `run-consumer`, `task`, `task-consumer` e `backoffice-bff`) e o smoke do `access` passou; o do `board` falhou em "criar o cartão filho" (`500`: `ApiCallTimeoutException` do DynamoDB, 5 s, cada tentativa acima de 2 s), e o resto do smoke caiu em cascata. Repetido uma vez com a máquina parada (load 1,2): igual. O `FlociHierarchyTest` reproduz.
- **Investigação**: (1) uma transação com dois itens na mesma partição de um índice `INCLUDE` termina em 0,8 s no Floci (hipótese descartada); (2) o mesmo teste no commit da `main` (`e68de42b`, worktree temporária) falha igual; (3) com o `gsi5` retirado da tabela do `board`, o teste da `main` falha igual. Conclusão: o defeito não nasceu nesta entrega; é do Floci ou de código anterior. O `gsi5` foi devolvido pelo `apply` (14:24) e a worktree foi para a lixeira.
- **Pendente (próxima sessão)**: achar a operação que trava (log do Floci em `DEBUG` ou o corpo da transação), corrigir na causa ou registrar o contorno, e retomar o 08.13 a partir do smoke do `board` (`/tmp/claude-1000/s/467485562343/scratchpad/deploy-08.sh`, linhas dos smokes e do `flociTest`).

### 08.17 (15/12 16:05): as 4 falhas da primeira rodada do e2e

Origem: a rodada do e2e que o agente do e2e disparou antes de parar pelo limite de uso (`/tmp/claude-1000/s/467485562343/scratchpad/e2e-run.log`, 14:23): 252 passaram e 4 falharam.

- **Falhas 1, 2 e 4** (`process-run-access`, `process-subprocess`, `process-tasks`): o cabeçalho da linha em "Minhas tarefas" passou a ter o texto "Primeira etapaHistórico", porque o `TaskHistory` (08.16) ficou dentro do `<th scope="row">` (`task-table.tsx:202-214`). Opções: 1) mudar os três testes para aceitar o texto novo (proibido: o teste está certo, o cabeçalho da linha deve trazer só o nome da etapa); 2) tirar o `details` do cabeçalho da linha e pô-lo numa coluna própria "Histórico"; 3) esconder o rótulo do leitor de tela (o texto continuaria no cabeçalho). Escolhida: 2, defeito do painel corrigido na causa.
- **Falha 3** (`process-task-history`, spec novo desta entrega): o histórico foi lido duas vezes ao abrir. O e2e sobe o painel com `next dev` (`playwright.config.mts:24-29`), e ali o StrictMode do React roda o efeito duas vezes de propósito; em produção, a leitura é uma. Opções: 1) mudar a leitura do `usePagedList` compartilhado para fora do efeito (mexe no hook de todas as listas paginadas); 2) o teste provar o que importa (nada lido antes de abrir, e toda leitura depois de abrir é a da tarefa), sem supor um efeito por renderização. Escolhida: 2. O teste afirmava um detalhe do modo de desenvolvimento, e não do comportamento; ele é desta entrega e muda com esse motivo, num `WHY:` acima do teste.
- **Fonte**: o log da rodada, `apps/frontend/backoffice/src/app/(painel)/processos/tarefas/task-table.tsx` e `apps/frontend/backoffice/src/shared/hooks/use-paged-list.ts:94`.
- **Consequência (16:12)**: a coluna nova muda a lista de cabeçalhos que o `process-tasks.spec` confere; "Histórico" entra entre "Esperando desde" e "Ações". É a mudança intencional da tela, e não um ajuste para o teste passar. O `WHY:` do spec novo ficou acima de uma função do topo do arquivo (`expectReadsOnlyOf`), porque a regra do repositório não admite comentário dentro do corpo.

### 08.17 (15/12 16:20): decisões do agente do e2e

Origem: retorno do agente do e2e (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-e2e.md`, D1 a D10), lido às 16:15. O agente parou pelo limite de uso logo depois de disparar a rodada do e2e; as falhas dessa rodada estão na entrada de 16:05.

- **D1 simular o canal em todos os testes**: `page.route` com corpos `text/event-stream` finitos (cada lote fecharia a conexão: todo aviso viraria queda, reconexão em laço e leituras extras); `EventSource` falso por `addInitScript`, só no caminho do canal, com o BFF simulado no Node; servidor SSE de verdade por teste (desvio por `route.continue` sem prova de que não guarda em buffer). Escolhida: o falso, determinístico e controlável; o `EventSource` do navegador não é código do repositório, e o adaptador tem teste de unidade. O endereço, o `Last-Event-ID` e o `data` de cada evento passam pelo OpenAPI do BFF.
- **D2 código do navegador**: texto em constante; arquivo `.js`; função TypeScript passada ao `addInitScript`, como o `shell.spec.ts` já faz. Escolhida: a função, conferida pelo `tsc` e pelo Biome.
- **D3 estado do canal falso**: na página (some a cada navegação) ou no Node, com a página só como transporte. Escolhida: no Node; a retomada pelo `Last-Event-ID` reproduz o BFF.
- **D4 conferência do canal**: estender o `checkRequest` dos quatro serviços (poderia quebrar testes por desvio fora do passo) ou dois métodos novos no `OpenApiContract` só para o canal (`checkParameters`, `checkSchema`). Escolhida: os métodos novos; ligar a conferência dos padrões de parâmetro nos serviços fica como melhoria.
- **D5 recusa do workspace de quem não participa**: só os caminhos em que o painel nem pede; rota no spec com `403` sem contrato; participação por pessoa e workspace na fixture (`grants.revoke`), conferida pelos quatro serviços simulados antes do handler. Escolhida: a primeira e a terceira juntas.
- **D6 onde fica a participação**: parâmetro `admits` no motor e nos quatro instaladores, com a pessoa da sessão da fixture (por padrão, todos participam). Escolhida: essa, explícita e tipada.
- **D7 "a revisão repetida não relê"**: esperar um tempo fixo (frágil) ou mandar a repetida e logo depois um aviso válido, conferindo que só o segundo relê. Escolhida: a segunda, sem `waitForTimeout`.
- **D8 casos de "sem acesso"**: só a recusa do serviço, só o que o painel faz sozinho, ou os dois. Escolhida: três testes (o workspace guardado no navegador e o link de quadro de outro workspace; papéis diferentes em cada workspace; a recusa do serviço quando a sessão ainda lista o workspace perdido).
- **D9 rotas `/access/*` do segundo workspace**: estender a fixture para vários workspaces ou simular no próprio spec, como o `AGENTS.md` do e2e manda. Escolhida: no spec.
- **D10 histórico da tarefa no `task` simulado**: guardar cada fato no motor ou derivar do estado que a tarefa simulada guarda (abertura, tomada, decisão), com a regra de leitura da tarefa. Escolhida: derivar.
- **Conferência (16:18)**: o agente também atualizou o `AGENTS.md` do e2e (seções "Tempo real" e "Participação por workspace" e o histórico da tarefa). A rodada completa repete no fechamento, comigo.

### 08.13 (15/12 16:40): causa do smoke do `board` e o que fazer

- **Fato** (proxy que registrou as requisições do `FlociHierarchyTest` ao Floci, 61 requisições): todas as escritas na tabela do `board` são lentas, e não só a do cartão filho (`TransactWriteItems` de 1,8 s a 7,7 s; um `DeleteItem` com 1,9 s); um `put` simples leva de 1,2 a 1,7 s nas seis tabelas locais e 0,66 s numa tabela nova sem PITR. O `/app/data` do Floci tem 6,9 GB, e o diário do PITR (`dynamodb-point-in-time.json`) tem 58 MB. O cartão filho é só a maior transação, a primeira a passar dos 2 s por tentativa.
- **Fonte anterior**: o mesmo defeito foi achado na 06 (relatório da 06, D1 do 06.9: "8 puts levam 5 s, porque o diário do PITR tem 54 MB e só cresce; todas as tabelas locais têm PITR ligado pelo padrão do módulo"), com a recomendação de zerar o estado local e desligar o PITR no ambiente local, levada ao mantenedor e ainda pendente.
- **Opções**: 1) zerar o Floci (`pnpm nx reset infra-local`) e desligar o PITR: resolve com certeza; perde todo o estado local (volumes), e a política de exclusão exige a confirmação do mantenedor para apagar volumes. 2) desligar só o PITR das tabelas no ambiente local (`point_in_time_recovery = false` nas chamadas do módulo em `infra/terraform/envs/local/data`, mantendo o padrão `true` do módulo para os ambientes futuros) e medir: reversível pelo `apply`, sem apagar nada; pode não bastar se o Floci continuar gravando o diário antigo a cada escrita. 3) aumentar o prazo por tentativa do DynamoDB nos serviços: perde, porque esconde no código um defeito do ambiente e muda o comportamento na AWS.
- **Escolhida**: 2 agora; se a escrita não voltar ao normal, o 1 vai ao mantenedor como pergunta, com a medição.
- **Por quê**: é a metade não destrutiva da recomendação da 06, e o PITR não protege nada num emulador local; na AWS, o padrão do módulo continua `true`.
- **Resultado (16:34)**: o `apply` desligou o PITR das 6 tabelas locais (`infra/terraform/envs/local/data/main.tf`, com o motivo no `NOTE` do topo), e o `FlociHierarchyTest`, que falhava por prazo, passou em 57 s. O 1 (zerar o Floci) não foi preciso; a pendência "Floci/PITR das 06" fica resolvida pela metade não destrutiva da recomendação.

### 08.13 (15/12 16:45): como registrar o servidor do Temporal fora do Floci

- **Questão**: o mantenedor escolheu tratar o servidor do Temporal no Floci numa issue própria depois da 08 (tabela do topo, 16:40); a rule `github-tracking` manda o trabalho nascer de uma issue completa, e o trabalho transversal entra na milestone da entrega em andamento.
- **Opções**: 1) abrir a issue agora, bloqueada pela #11; 2) abrir depois do merge. Escolhida: 1, pelo `tools/ai/github/issue-create.mjs`: [#39](https://github.com/mateusmacedo/process-platform/issues/39), tipo `Improvement`, áreas `area:infra` e `area:run`, milestone 08, P2, estimativa 5, `Todo`, bloqueada por #11.
- **Por quê**: o registro fica fora da conversa e entra no fechamento da milestone 08 (vai para a seguinte se a 08 fechar antes).

### 08.13 (15/12 16:55): smoke do `run-worker` e o passo que faltou no meu script

- **Fato**: os smokes do `board`, do `run`, do `task` e do `backoffice-bff` passaram; o do `run-worker` falhou (health sem resposta e o workflow de verificação em `TIMEOUT` na fila `run-worker`). O worker está no ar (tarefa `run-worker:10`, log de partida sem erro).
- **Causa**: o meu script do 08.13 seguiu a ordem push, `apply` e deploy, mas pulou o `pnpm nx promote run-worker`, que o `apps/backend/run/worker/README.md` (seção "Comandos") manda rodar depois do `apply`: com Worker Versioning, workflow novo só vai à versão corrente, e a versão da imagem nova não tinha sido promovida. O health falhou porque o smoke usa `http://127.0.0.1:8080/health` por padrão, que é o do `docker:run`; para a tarefa do ECS, o próprio smoke pede `HEALTH_URL`.
- **Opções**: 1) promover a versão e repetir o smoke com `HEALTH_URL` apontando o container da tarefa na rede `playground-floci`; 2) subir o worker por `docker:run` só para o smoke (testaria outro container, e não o implantado). Escolhida: 1.
- **Por quê**: é o caminho documentado e confere o worker implantado.
- **Resultado (17:00)**: a promoção pela tag do commit atual falhou ("a versão `run-worker:sha-835a03a` não apareceu"), porque a imagem implantada é a `sha-345d416` (os commits seguintes não tocam `apps/backend` nem `packages`, e a tag segue o commit). Com `IMAGE_TAG=sha-345d416`, como o `promote-version.sh` aceita, a versão virou a corrente, e o smoke passou (health UP e o workflow de verificação concluído).

### 08.9 e 08.13 (15/12 17:10): `flociTest` do `board-consumer`

- **Fato**: o teste do reprocessamento pela DLQ (`FlociCommandsTest.appliesTheMilestoneOnceWhenTheMessageComesBackFromTheDlq`) passou, com o efeito aplicado uma vez. Falhou `FlociPublisherTest.sendsTheStartThatThePublisherMissedThroughTheSweep`: a varredura republicou o evento (log `Outbox event overdue, republished by the sweep`), mas o teste não o achou na fila `playground-local-run-inbox`.
- **Investigação**: o teste lê a fila real, que o `run-worker` implantado também lê (ADR 0040); com o serviço do worker em 0 tarefas, o teste passou (`BUILD SUCCESSFUL`, 27 s), e o worker voltou a 1 tarefa em seguida. O arquivo do teste não mudou nesta entrega.
- **Opções**: 1) mudar o teste para uma fila e uma regra temporárias, como o `FlociCommandsTest` já faz: corrige a disputa na causa, mas é código anterior e fora do escopo; 2) registrar a causa e levar a correção ao Escoteiro do fechamento. Escolhida: 2. O `flociTest` não roda no CI, e a disputa só aparece com o worker no ar.
- **Por quê**: o defeito não é desta entrega nem afeta o que ela entrega; a regra do repositório pede investigar o teste instável, e a investigação está aqui, com a causa provada.

### 08.13 (15/12 17:25): a jornada do `run` e a tarefa vencida

- **Fato**: a jornada (`pnpm nx run run:smoke:journey`) passou em todos os cenários até "a tarefa vencida não ficou expired no task". O vencimento chega ao `task` pela mensagem `task.withdrawn.v1` (motivo `expired`), aplicada pelo `withdraw` da tarefa, que não mudou nesta entrega; o log do consumidor mostra a mensagem processada (`MessageAge` 2072 ms). O script confere o estado `expired` uma vez só, logo depois de o incidente abrir no `run`, enquanto todos os outros estados assíncronos dele passam por `wait_until`.
- **Leitura**: são duas mensagens de serviços diferentes (o incidente no `run` e a retirada no `task`), sem ordem entre elas (ADR 0040). Com o PITR desligado, o Floci ficou mais rápido, o incidente aparece antes, e a conferência única passou a perder a corrida. A jornada apaga os próprios dados na saída, então não deu para ler a tarefa depois.
- **Opções**: 1) esperar a tarefa ficar `expired` com o `wait_until` do próprio script: trata a consistência eventual como o resto da jornada já trata; 2) aumentar um `sleep` antes da leitura (proibido: esconde a corrida com tempo); 3) mudar o produto para o `run` só abrir o incidente depois de o `task` confirmar (acopla os serviços por uma regra que o ADR 0040 não pede). Escolhida: 1, com a jornada rodada de novo para provar.
- **Por quê**: o defeito é da conferência, e não do produto; a rule `testing-conventions` pede investigar o instável, e a espera é pelo estado, e não por tempo.

### 08.8 e 08.20 (15/12 17:35): como conduzir a conferência pela tela

- **Questão**: o 08.20 pede dois navegadores com o Floci (mudança num aparece no outro; queda e volta da conexão; sessão vencida durante a conexão; pessoa de outro workspace sem acesso), e o 08.8, o canal pela origem do painel; o servidor do MCP do Playwright abre um contexto só por cliente.
- **Opções**: 1) dois contextos no navegador do usuário (Claude in Chrome): mexe nas sessões dele, fora do pedido. 2) o MCP do Playwright como a primeira pessoa, com captura de tela, e um script Playwright de navegador sem tela, em contexto próprio, como a segunda pessoa, que faz a mudança; a queda e a volta pela parada e subida do BFF local; a sessão vencida pela limpeza dos cookies antes da reconexão; e uma terceira pessoa, fora do workspace, entrando pelo MCP depois. 3) só o e2e, sem Floci: não é conferência pela tela.
- **Escolhida**: 2. Pessoas: a Ana (`ana@example.com`, administra a plataforma; senha do README do BFF, redefinida se preciso) cria o workspace "Conferência 08"; duas pessoas novas criadas pela administração do Cognito do Floci (comando do README do BFF, como na 04), com senha definida agora: `fabi.tempo-real@example.com` (membro, com papel de leitura e escrita do quadro) e `gil.tempo-real@example.com` (de outro workspace, sem acesso a este). As métricas do canal do BFF (08.11) são lidas na saída do BFF local.
- **Por quê**: cobre os quatro casos com navegador de verdade e o BFF e os serviços reais no Floci, sem tocar no navegador pessoal do mantenedor.

### 08.20 (15/12 17:40): defeito achado na conferência, queda do BFF

- **Fato** (conferência pela tela, Fabi no navegador e Ana por script, no workspace "Conferência 08"): a mudança de título e o movimento do cartão feitos pela Ana apareceram na tela da Fabi sem recarregar (em até cerca de 10 s); com o BFF local parado, apareceu "Reconectando…". Mas a reconexão do `EventSource` recebeu `500` do proxy do Next (o BFF fora do ar), e, pela especificação do SSE, resposta diferente de 200 encerra o `EventSource` de vez; o painel então releu a sessão, que também falhou com o BFF fora, e trocou a tela por "Não foi possível carregar suas permissões"; com o BFF de volta, nada se recuperou sozinho até a pessoa clicar em "Tentar de novo". Na AWS, a troca da tarefa do canal atrás da borda (502 ou 503) deixaria toda aba assim.
- **Opções**: 1) o adaptador do `EventSource` reabrir o canal com espera crescente quando ele fecha de vez, com o estado "reconectando" e a releitura completa no `ready` da reabertura, e a releitura da sessão pelo canal ficar silenciosa (falha passageira mantém a sessão da tela; só a sessão ausente leva a `/entrar`); 2) recarregar a página inteira quando o canal fecha (perde o que a pessoa digitava); 3) deixar como está e documentar (perde o tempo real até a pessoa agir). Escolhida: 1, corrigida nesta entrega, com testes de unidade e a conferência repetida.
- **Por quê**: o ADR 0045 promete reconexão sem perda; o adaptador é o único lugar que sabe que o canal fechou, e a sessão não pode cair por um 500 passageiro.

### 08.20 (15/12 18:05): decisões do agente que corrigiu a reabertura do canal

Origem: retorno do agente do painel (completo, com as opções e os porquês, em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-reabrir.md`, D1 a D15), lido às 18:00. Causa confirmada por ele: o `reload` da sessão era uma navegação completa, e com o BFF fora a página recarregada caía no erro do `SessionGate`, sem nenhuma tela de canal montada para se recuperar.

- **D1 sinal de "fechou de vez"**: emitir `closed` e logo `reconnecting`, ou um sinal próprio de recusa no ouvinte. Escolhida: o sinal próprio; o `EventSource` não informa o status HTTP, e "fechou de vez" é o que distingue a recusa da queda comum.
- **D2 estado `closed` e o aviso "Atualização automática indisponível"**: manter (código morto) ou remover. Escolhida: remover, porque o adaptador sempre reabre; o e2e não usa o texto.
- **D3 releitura silenciosa da sessão**: `recheck` opcional no contrato `Session`, implementado no `useBffSession`, ou mudar o `reload` de todas as telas. Escolhida: o `recheck` opcional, sem mudar outras telas.
- **D4 o que a releitura silenciosa faz**: `unavailable` (rede, prazo, `5xx`) mantém o estado; `signed-out` (`401`) vai a `/entrar`; resposta válida troca as permissões pelas relidas.
- **D5 sessão sem `recheck`**: não fazer nada ou cair no `reload` (que é o próprio defeito). Escolhida: não fazer nada.
- **D6 variação na espera**: espera exata (todas as abas voltariam juntas na troca da tarefa do canal) ou variação entre a metade e o total de cada degrau. Escolhida: a variação, pela rule `performance` (backoff com jitter).
- **D7 limite de tentativas**: sem fim, com teto de 30 s, ou desistir depois de N. Escolhida: sem fim, porque desistir reproduz o defeito; divergência aceita com o "com limite" da rule `performance`: o limite é o teto da espera.
- **D8 limite da releitura da sessão**: o de uma por minuto por aba que já existe, ou um contador por assinatura. Escolhida: o existente.
- **D9 testes da espera**: relógio falso do Vitest ou agendador injetado. Escolhida: o relógio falso, como os specs do `toast` e do `http-client`.
- **D10 quando a espera volta ao começo**: em qualquer `ready` ou só no da reabertura. Escolhida: em qualquer `ready`.
- **D11 o `ready` da reabertura como "volta depois da queda"**: o ouvinte recebe que a conexão é reabertura e relê no `ready`; ou reler no momento da recusa (com o BFF ainda fora). Escolhida: no `ready`.
- **D12 regra da leitura inicial e da releitura**: extrair `applyCheck` para as duas ou repetir o trecho. Escolhida: extrair.
- **D13 teste de "5xx mantém, 401 leva a `/entrar`"**: falsos de `SessionCheck` ou a `createSessionApi` real sobre `fetch` falso. Escolhida: a real, que prova o caminho inteiro.
- **D14 validação com pouca memória**: esperar a vez, baixar o mínimo do `heavy-run` (proibido) ou parar processos (o `next dev` e o BFF da conferência). Escolhida: esperar.
- **D15 duas falhas do Biome**, ambas do agente (componente definido dentro de função num spec e formatação): corrigidas.
- **Validação do agente**: `pnpm nx test backoffice` (429 arquivos, 3766 testes) e `biome check`. A cobertura não foi medida pelo comando do briefing; roda na validação de fechamento.
- **Fica para mim**: a seção "Tempo real" do guia da API do painel (feito em seguida) e a conferência pela tela repetida. O `use-bff-session.spec.tsx` passou de 400 linhas, e a divisão vai ao Escoteiro.

### Fechamento (15/12 18:30): commits, push e PR

- **Questão**: a validação de fechamento passou (registro do plano, 18:27); a delegação de 10:47 inclui commits, PR, CI e merge na `main`.
- **Opções**: 1) agrupar os 27 commits da branch antes do push: perde o histórico por projeto, que a 07 manteve, sem ganho (bem abaixo do limite de 100 commits do merge por rebase); 2) push como está e PR pelo `tools/ai/github/pr-create.mjs`, com `Closes #11` e o título `feat(backoffice-bff): [GH-11] ...`, no formato dos PRs #35 a #37. Escolhida: 2.
- **Por quê**: a rule `github-tracking` manda o PR pelo script, e os commits já estão por projeto, como nas entregas anteriores.

### PR #40 (15/12 19:00): o gate do SonarCloud reprovou pela duplicação

- **Fato**: todas as verificações passaram, menos a "Análise" (SonarCloud): o gate falhou só pela duplicação no código novo, 3,87% (748 de 19.348 linhas novas) contra o limite de 3%; cobertura do código novo 98,3% e as notas A. Os blocos são desta entrega: o escritor EMF igual no BFF e no `activity-worker` (`metrics.go`, 101 linhas em cada) e trechos do `runtime.go`; o registro de mudanças repetido nos três donos (`ChangesResource`, `ListChanges`, `ChangeCursor`, `ChangeEntryResponse`); a captura do contexto de log (`StreamHandler` dos três consumidores, `RequestCapture` das três APIs); e as linhas da constante `REQUIRED` nos recursos REST do `board`.
- **Opções**: 1) consolidar na causa o que já tem lugar compartilhado no repositório: as regras do cursor, da página, da margem e da retenção do registro de mudanças na lib `outbox` (que já tem `ChangeLog` e `ChangeLogReader`), com os núcleos ficando só com a permissão e a porta; o contexto de log dos consumidores e das APIs nas libs que todos já usam (`outbox` e `rest-errors`); cerca de 390 linhas a menos de duplicação, para cerca de 2%. 2) além disso, criar um módulo Go compartilhado para o escritor EMF: não existe módulo Go compartilhado nem `go.work` no repositório (os dois `go.mod` são independentes), e o `@nx-go` está no roadmap, e não existe; é decisão de estrutura. 3) reescrever os trechos para o detector não os achar iguais: proibido (rule `github-tracking`, contorno que só cala a ferramenta).
- **Escolhida**: 1 agora; o 2 vai ao mantenedor como pendência, com a recomendação, sem segurar o merge, porque o gate passa com o 1 e a duplicação do Go não é achado próprio do SonarCloud.
- **Por quê**: a rule `github-tracking` manda corrigir na causa e levar ao mantenedor só o que pede decisão de arquitetura; as libs `outbox` e `rest-errors` já são as dependências comuns dos três serviços.
- **Fonte**: `get_project_quality_gate_status` e `get_component_measures` do PR 40, `search_duplicated_files` e `ls packages`.

### PR #40 (15/12 19:10): os achados abertos do SonarCloud

- **Fato**: além do gate, 32 achados abertos no código novo (`search_sonar_issues_in_projects`, 21 lidos com o texto exato e gravados em `/tmp/claude-1000/s/467485562343/scratchpad/issues40-list.txt`), todos de manutenção: `S1135` (a palavra "todo" dos comentários em PT-BR lida como TODO), `S1192`, `S1845`, `S107`, `S5778`, `S6213`, um `typescript:S7776` e um `go:S1135`.
- **Opções**: 1) corrigir cada um na causa; 2) marcar como aceito ou falso positivo (proibido pelas rules `github-tracking` e `ci-quality`). Escolhida: 1. Os de Java vão ao agente da duplicação, que mexe nos mesmos arquivos; o `go:S1135` (frase reescrita em `realtime_routes.go`: "invalida o cursor inteiro") e o `typescript:S7776` (`RESOURCE_TYPES` como `Set` com `has`, em `realtime-event-source.ts`) foram corrigidos por mim às 19:08. A lista completa é conferida de novo na análise seguinte.
- **Por quê**: as rules mandam corrigir todo achado na causa antes do merge.
- **Complemento (19:20)**: a lista completa, lida em páginas de 10 (a ferramenta de contexto tinha cortado a primeira leitura), tem também `go:S3776` em dois testes (`connector_metrics_test.go` e `realtime_metrics_test.go`, complexidade 25 e 23 contra 15), `typescript:S5906` (`use-realtime.spec.tsx`), `java:S1135` no `PermissionMatrixTest` do `process` e do `task`, `java:S6213` no `task` e o `java:S107` do `run-persistence`. Corrigidos por mim, fora da lista do agente: os dois testes Go com as asserções extraídas para funções auxiliares com `t.Helper()`, sem mudar o que conferem; `expect(sessionStorage).toHaveLength(0)`; e o comentário do `process` ("Cada comando"). Os do `task` e do `run-persistence` foram ao agente.

### PR #40 (15/12 21:41): decisões do agente da duplicação, pelo status parcial

Fonte: mensagem de status do agente (21:41); o retorno completo virá em `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-dup.md`.

- **Onde ficam as regras do registro de mudanças**: opções 1) no núcleo de cada serviço, como hoje (o `ChangeCursor` triplicado); 2) na lib `outbox`, num `ChangeFeed` sobre o `ChangeLogReader`, com o cursor opaco tratado no adaptador. Escolhida a 2: o `ChangeFeed` guarda o cursor (o mesmo base64 url), a página de 100, a margem de 1 s e a retenção de 7 dias, e recusa o cursor ilegível e o vencido pelo erro do núcleo de quem lê (`ChangeFeed.Refusals`); a porta `Changes` de cada núcleo passa a receber o cursor como texto opaco e devolve o cursor seguinte e o `hasMore`, e o `ListChanges` fica com a permissão e a porta. Por quê: é o formato de paginação que o repositório já usa (a `DynamoRunTimeline` do `run-persistence` tem cursor opaco no adaptador), e as três cópias viram uma.
- **`ChangesResource`, `ChangeEntryResponse` e `Commands`**: opções 1) compartilhar numa lib nova com JAX-RS e OpenAPI; 2) manter por serviço. Escolhida a 2. Por quê: a lib nova pediria anotações de OpenAPI e JAX-RS fora dos serviços (mudança de lock e de estrutura), o enum `ChangeResource` difere por serviço e o risco de mudar o contrato que o BFF, o painel e o e2e conferem é alto; os tipos do `Commands` são de cada serviço.
- **Teste do recurso REST**: o `ChangesResourceTest` passa a usar um falso em memória sobre o adaptador real, para seguir testando as regras que saíram do núcleo; os testes de regra do `ListChangesTest` e do `ChangeCursorTest` vão para o `ChangeFeedTest`.
- **Achados**: `S1845` resolvido renomeando a constante `APPLICATION` para `APPLICATION_PROPERTY`; o `S107` dos `OutboxItem` do `run` e do `task` resolvido derivando a validade de 7 dias dentro do `OutboxItem`, em vez de recebê-la como parâmetro.
- **Contexto de log**: `LogContext.ofRoute` (APIs) e `LogContext.ofStreamImage` (consumidores, sobre o `OutboxItem.logFieldsOf` e o `StreamImage` que já existiam).

### PR #40 (15/12 22:00): retorno do agente da duplicação e conferência

Fonte: `/tmp/claude-1000/s/467485562343/scratchpad/ret-08-dup.md` (decisões D1 a D14 do agente), lido às 21:55. Completa a entrada das 21:41.

- **D1 (onde ficam as regras)**: opções (a) `ChangeFeed` na `outbox`, usado pelos adaptadores de persistência; (b) lib Java pura nova para os núcleos, fora dos caminhos liberados; (c) manter nos núcleos. Escolhida (a): o núcleo não pode depender da `outbox`, que traz Quarkus e DynamoDB (rule `services-java`), e as outras listas já têm o cursor opaco no adaptador (`BoardsCursor`, `CardsCursor` do `board-persistence`).
- **D2 (porta `Changes`)**: (a) `after(WorkspaceId, Optional<String>)` devolvendo `Page(changes, cursor, hasMore)`; (b) leitura por posição com o cursor no núcleo, que só cabe com D1 (b). Escolhida (a); o `Result` do `ListChanges` saiu por ser igual à `Page`.
- **D3 (recusa do cursor)**: (a) `ChangeFeed.Refusals` com as funções de erro de cada núcleo; (b) exceção da `outbox` traduzida em cada adaptador, um ramo repetido nos três; (c) tradução no `ErrorMapper`, que faria a `rest-errors` conhecer a `outbox`. Escolhida (a): as libs de persistência já traduzem recusas no erro do núcleo.
- **D4 (formato do cursor)**: (a) manter o base64 url de `Instant#eventId`; (b) chave de largura fixa, que invalidaria os cursores já entregues ao BFF. Escolhida (a).
- **D5 (teste da rota)**: (a) o falso da API vira o adaptador de verdade sobre uma fonte em memória; (b) falso simples da porta, perdendo a integração; (c) falso que reimplementa as regras. Escolhida (a); custo: construtor público `Dynamo*Changes(ChangeFeed.Source, Clock)`.
- **D6 (`ChangesResource`/`ChangeEntryResponse`)**: (a) manter por serviço; (b) interface JAX-RS numa lib; (c) DTOs compartilhados com o esquema por serviço. Escolhida (a), já registrada às 21:41; ficam cerca de 172 linhas.
- **D7 (`StreamHandler`)**: (a) levar só o contexto de log para a `outbox`; (b) levar `StreamHandler`, `ChangeRecord` e a interface `Changes` do consumidor inteiros, mexendo em quatro classes e quatro testes por consumidor. Escolhida (a), sem mudar comportamento.
- **D8 (`RequestCapture`)**: (a) `LogContext.ofRoute` na `outbox`; (b) filtro na `rest-errors`, que passaria a rodar no `access` e no `process`; (c) lib nova com `IncomingRequest` e `RequestCapture`. Escolhida (a).
- **D9 (`IncomingRequest` do `board`) e D11 (`Commands`)**: mantidos; o que se repete é código antigo com tipos de cada serviço.
- **D10 (`ArchiveCard`/`RestoreCard`)**: (a) helper pacote-privado `CardTreeShifts`; (b) classe base abstrata; (c) manter. Escolhida (a), como os helpers do pacote (`CardLookup`, `CardTrees`, `WriteAttempts`) e "um caso de uso por classe".
- **D12 (`S107` no `OutboxItem`)**: (a) agrupar parâmetros num record, como eu sugeri; (b) derivar a validade dentro do item. Escolhida (b): todo chamador passava `now + 7 dias`. Aceito a divergência: remove o parâmetro na causa, sem record só para carregar valores.
- **D13 (`S1845`)**: renomear a constante para `APPLICATION_PROPERTY`, em vez do campo, que se confundiria com `APPLICATION_NAME`.
- **D14 (validação do agente)**: `spotlessApply` e depois uma execução única com `test`, `jacocoTestCoverageVerification` e `spotlessCheck` dos 13 projetos e `quarkusBuild` de `board`, `run` e `task`: 2.760 testes, nenhuma falha; `git diff --stat -- apps/backend/*/openapi` vazio.
- **Minha conferência**: diff de 60 arquivos, 650 linhas a mais e 1.242 a menos; o `ChangeFeed` (147 linhas) guarda a página de 100, a margem de 1 s, a retenção de 7 dias e as recusas pelo erro de cada núcleo, como o ADR 0045 descreve. Estimativa do agente: de 360 a 420 linhas duplicadas a menos (de 1,7% a 2,0%), a confirmar pela próxima análise.
- **O que sobra de duplicação (decisão minha)**: as saídas de causa para o resto (lib REST de contrato compartilhado, D6; consumidor do stream inteiro na lib, D7 (b); lib com `IncomingRequest` e `RequestCapture`, D8 (c); e o módulo Go compartilhado do escritor EMF) são decisões de estrutura. Opções: 1) levar ao mantenedor no relato final, com a recomendação, sem segurar o merge se o gate passar; 2) segurar o merge até a decisão. Escolhida 1: com o gate verde não há achado aberto (rule `github-tracking`), e cada saída pede ADR e mudança de lock que não cabem na correção do PR.
- **Validação do lote (decisão minha)**: um alvo por vez, pela trava e pelo `heavy-run`, com `nx affected --base=a52603ce` (a ponta já enviada): `lint`, `typecheck`, `test` e `build`, e depois `pnpm format:check`.

### Mantenedor (15/12 22:00): a esteira roda na máquina antes do PR, e o Sonar fica em A sempre

- **Decisão do mantenedor**: antes de abrir o PR, todo processo do CI roda localmente, e a esteira é só a garantia; ao pé da letra do ADR 0015, todos os indicadores do Sonar ficam em A em todos os estados, momentos e situações. Para o Sonar local, ele escolheu, entre as três opções apresentadas, o **scanner local na branch do SonarQube Cloud** (as outras: SonarQube em Docker, com resultado diferente da esteira, e checagens parciais, que deixariam os achados de regra para o CI).
- **Gravado em**: rule nova `.agents/rules/local-ci-first.md` (sem `paths:`), linha no índice do `.agents/README.md` e a frase do `AGENTS.md` da raiz que pedia "o equivalente antes de abrir o PR"; o script `tools/sonar/analyze-branch.sh` reproduz o `sonar.yml` (testes com cobertura de todos os projetos, análise da branch e `check-quality-gate.sh` no commit), lendo o token de `~/.config/sonar/token`, que já existia com permissão 600.
- **Achado na conferência (22:02)**: a `main` estava com o gate vermelho e a nota B em segurança no código novo, por um `jssecurity:S5145` (log injection) em `tools/ai/github/cli.mjs:73`, aberto desde 08/12, e com 21 achados abertos. Pela decisão acima, a correção entra neste PR, que é o próximo a chegar à `main` (opções: 1) neste PR; 2) PR próprio antes do #40, que atrasaria os dois). Escolhida 1.
- **Garantia de primeira (22:04, mantenedor)**: "antes do PR deve ter garantia de 100% que a esteira de CI sempre vai passar de primeira". Gravado na rule `local-ci-first`: a execução local espelha cada job do CI, e a esteira que reprova um PR é falha de processo, corrigida na causa e no passo local que a deixou passar.
- **Bloqueio (22:06)**: o token de `~/.config/sonar/token` recebe 401 do SonarQube Cloud (`/api/qualityprofiles/search`); sem token válido, o `analyze-branch.sh` não roda, e o PR #40 não recebe push antes da análise local verde. Pedido ao mantenedor: gravar um token válido no arquivo. Os 21 achados da `main` (`jssecurity:S5145` em `tools/ai/github/cli.mjs`, `shell:S7679` e `shell:S1192` nos scripts de smoke e no `probe-orchestration.sh`, `java:S4032` nos `package-info.java` vazios do `run` e do `task` e 4 `docker:S8431`, que o ADR 0015 diz desativada num perfil próprio, mas seguem abertos) são corrigidos enquanto isso; a `docker:S8431` espera o token para conferir o perfil de qualidade do projeto.
- **Achados da `main` corrigidos (22:40, por mim, sem agente)**: opções 1) delegar a um agente; 2) fazer direto, por serem poucos arquivos conhecidos. Escolhida 2: a leitura de contexto do último agente levou horas, e aqui são seis arquivos. `jssecurity:S5145`: a saída dos scripts do GitHub (`defaultDeps` do `cli.mjs`) passa a escrever cada linha em separado, com os caracteres de controle (`\p{Cc}`) escapados, para uma entrada não forjar linhas nem mandar sequências ao terminal; teste novo no `cli.spec.mjs`. `java:S4032`: os `package-info.java` vazios de `adapters/out/persistence` do `run` e do `task` foram para a lixeira (o pacote só existe nos testes). `shell:S7679` e `shell:S1192`: parâmetros posicionais em variáveis locais nos `smoke-local.sh` do `run` e do `task` e no `probe-orchestration.sh`, que ganhou `OUTCOME_RESPONDS` e `STATUS_SUCCEEDED`. Validado: `nx test ai-instructions` (419 testes), Biome, `compileJava` do `run` e do `task`, `bash -n` e `shellcheck` dos scripts. A confirmação de que o `S5145` saiu depende da análise local, que espera o token.
- **Token (22:19, mantenedor)**: autorizou copiar o token do MCP do SonarQube para `~/.config/sonar/token` (600, sem exibir o valor); o antigo foi para `/tmp/claude-backups/20261215_221947`. `/api/authentication/validate` respondeu `valid: true`.
- **`docker:S8431` (22:21)**: o ADR 0015 diz que a regra fica desativada num perfil próprio de Docker, cópia do "Sonar way", mas o projeto usa o perfil embutido "Sonar way comprehensive" (`/api/qualityprofiles/search`), e a organização não tem perfil próprio de Docker: a decisão de 11/12 nunca chegou ao SonarQube Cloud, por isso os 4 achados seguem abertos na `main`. Opções: 1) aplicar a decisão do ADR: copiar o "Sonar way comprehensive" de Docker para um perfil próprio, desativar só a `docker:S8431` e ligá-lo ao projeto; 2) trocar `tag@digest` por só o digest nos Dockerfiles, o que contraria a rule `security` e o ADR. Escolhida 1, por ser a decisão em vigor do mantenedor; o nome do perfil e o passo a passo vão para o ADR 0015.
- **`docker:S8431`, resultado (22:24)**: o perfil "Playground Docker" foi criado e a regra desativada nele, mas o SonarQube Cloud recusou tanto ligá-lo ao projeto (`add_project`) quanto torná-lo o padrão de Docker (`set_default`): "Organization ... is not allowed to perform this action", limite do plano gratuito. O perfil, que não pode ser usado, foi apagado. A exceção do ADR 0015 não existe na prática e os 4 achados seguem abertos na `main`; eles não mudam nota (a manutenibilidade segue A). Como a saída contraria a rule `security` ou pede plano pago, vai ao mantenedor como decisão, sem segurar a análise local.
- **`docker:S8431`, decisão do mantenedor (15/12)**: entre aceitar só os achados dessa regra, usar só o digest nos Dockerfiles e o plano pago, ele escolheu **aceitar só a `S8431`**. Feito em 16/12: os 4 achados da `main` (`activity-worker/Dockerfile:6` e `:37`, `run/worker/Dockerfile:10` e `:30`) marcados como aceitos com comentário que cita o ADR 0015; o ADR 0015 e a rule `ci-quality` passam a descrever a exceção assim, no lugar do perfil próprio.
- **Análise local, primeira tentativa (15/12 22:38)**: os testes com cobertura passaram, mas o kernel matou o scanner por memória (`oom-kill` no escopo do `heavy-run`, 4 GB): a JVM do scanner e o Node da análise de JavaScript e TypeScript, sem teto, passaram do limite juntos. Opções: 1) teto de memória no próprio script (`-Xmx1g` na JVM e `sonar.javascript.node.maxspace=2048`), que não muda o resultado da análise; 2) rodar o scanner fora do `heavy-run`, proibido pela rule `agent-orchestration`. Escolhida 1, com o modo `--analysis-only`, que reaproveita os relatórios de cobertura quando o código testado não mudou (só o script e a documentação mudaram depois deles), para não repetir 15 minutos de testes.
- **Análise local, segunda tentativa (16/12 11:21)**: morreu de novo por memória. Causa: a análise de TypeScript achou 106 `tsconfig.json`, quase todos da worktree `.claude/worktrees/GH-33-pending-sonar-findings` e de restos em `tmp/`, que o checkout do CI não tem; o git rastreia 5. Opções: 1) passar ao scanner só os `tsconfig.json` rastreados (`sonar.typescript.tsconfigPaths`), o mesmo conjunto que o CI enxerga; 2) analisar numa worktree limpa, copiando relatórios e bytecode; 3) apagar a worktree da GH-33, que tem alterações de outra sessão sem commit (rule `github-tracking` só remove worktree de trabalho concluído). Escolhida 1.
- **Análise local, terceira tentativa (16/12 11:38) e memória (decisão do mantenedor)**: com os 5 `tsconfig.json`, a análise passou por Java e Go e morreu na de TypeScript, no teto de 4 GB do `heavy-run` (a JVM do scanner e o Node de 2 GB juntos). Opções levadas ao mantenedor: 6 GB só para a análise do Sonar, ou tentar caber nos 4 GB. Ele escolheu **6 GB só para o Sonar** (`HEAVY_RUN_MEM=6G` no comando da análise), gravado no script e na rule `local-ci-first`; o padrão dos demais comandos segue 4 GB.
- **Análise local, quarta tentativa (16/12 12:16)**: com 6 GB, a análise foi enviada, mas a leitura do gate falhou: "Organization is not allowed to access data from non main branches"; o plano gratuito só deixa ler a análise da `main` e a de PR. Opções: 1) analisar a branch como PR (`sonar.pullrequest.key`), com o PR do GitHub quando existe ou uma chave informada, e conferir pelo script novo `tools/sonar/check-pull-request.sh` (gate, notas do código novo, cobertura acima de 90%, duplicação até 3%, nenhum achado aberto, nenhum hotspot a revisar e o commit analisado); 2) plano pago, que libera a análise de branch. Escolhida 1, sem custo e com o mesmo tipo de análise que o CI faz no PR. Antes de abrir um PR novo, a chave sai do `--pull-request`; se a chave fora do GitHub funciona no plano gratuito ainda vai ser conferido.
- **Análise local do PR 40, quinta tentativa (16/12 12:22)**: gate `PASSED`, duplicação do código novo 2,75% e cobertura 98,2%, mas 5 achados abertos, que o CI teria mostrado só depois do push: `shell:S7679` no `analyze-branch.sh` novo, `javascript:S7780` no `cli.mjs` (`String.raw`), `java:S4276` no `LogContext.ofRoute` (`UnaryOperator<String>`), `java:S1135` no `PermissionMatrixTest` do `run` (o agente corrigiu o do `board` e o do `task`) e `java:S1845` no campo `service` do `MetricLines` (o agente renomeou só a constante `APPLICATION`). Corrigidos na causa; o `check-pull-request.sh` passou a ler o valor das métricas do código novo em `periods[0]`, onde a API o devolve. Como o código testado mudou, a próxima análise roda completa, com os testes.
- **Esteira local antes do push (16/12 12:25 a 13:05, rule `local-ci-first`)**: no commit `eac5bda2`, um job por vez, pela trava e pelo `heavy-run`: `format:check` e `gofmt -l`, `sync:check`, `check-instructions`, `nx affected --base=origin/main` com `lint`, `typecheck`, `test` (32 projetos), `build` (26) e `e2e` (256 de 256), e o `analyze-branch.sh --pull-request 40` completo, com os testes de cobertura: gate OK, as quatro notas do código novo em A, cobertura 98,2%, duplicação 2,75%, nenhum achado aberto e nenhum hotspot a revisar. O `actionlint` não rodou porque nada em `.github/` mudou; o `PR rules` não muda (título, labels e milestone do PR são os mesmos). Push liberado.
- **CI do push de `eac5bda2` (16/12 13:20)**: passaram `Análise` (gate do PR), `E2E`, `Format`, `PR rules`, `actionlint`, CodeQL e labels; o `Checks` falhou no passo `Verificar sync` porque o `@nx/gradle` passou de 10 minutos montando o grafo ("timed out after 10 minutes during createNodes"). Evidências de que é o executor, e não a mudança: o mesmo passo levou 57 s na execução anterior do PR (15/12 21:32); nenhum arquivo do Gradle nem o `nx.json` mudou desde então (`git diff --stat a52603ce..HEAD` vazio para eles); no mesmo push, o `E2E` e a `Análise` montaram o mesmo grafo sem problema; na máquina, o `sync:check` passou em segundos. Opções: 1) repetir só o job que falhou (`gh run rerun --failed`); 2) mexer no CI para dar mais tempo ao plugin, sem causa no código para isso. Escolhida 1. Pela rule `local-ci-first`, a falha de executor não tem passo local que a pegue; fica para o relato final como ponto de atenção da esteira (o passo não tem nova tentativa quando o Gradle trava).
- **Conferência da `main` depois do merge (16/12 13:54)**: workflows `CI`, `SonarQube` e CodeQL verdes no `41870970`; `check-quality-gate.sh main` com o commit: gate OK, as quatro notas em A, cobertura de linhas 98,2% e de ramos 94,2%, duplicação 1,3%, nenhum hotspot a revisar. Sobrou um achado aberto, anterior à entrega (03/12): `shell:S1192` em `infra/local/scripts/probe-orchestration.sh:239`, o literal `'^None$'` repetido 12 vezes. Pela rule `local-ci-first` (a `main` sem achado aberto é prioridade), aberta a [#41](https://github.com/mateusmacedo/process-platform/issues/41) (Refactor, `area:infra`, milestone 09, P1), com a branch `refactor/GH-41-sonar-none-filter`: o filtro repetido virou a função `listed_values`; na leitura dos alvos da regra, o `read -ra` virou `mapfile -t`, porque a função entrega um valor por linha (conferido: três valores lidos, e nenhum quando a AWS CLI devolve `None`). Os registros do fechamento da 08 vão no mesmo PR.
