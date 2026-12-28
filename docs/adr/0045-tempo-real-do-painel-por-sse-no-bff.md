# ADR 0045: Tempo real do painel por SSE no BFF, com registro de mudanças nos donos

- **Status**: Aceito
- **Data**: 2026-12-15

## Contexto

O painel só descobre o que outra pessoa ou o motor gravou quando relê: ao voltar para a aba (`useReloadOnFocus`, guia [`backoffice-api.md`](../guides/backoffice-api.md), "Releitura ao voltar para a aba") ou depois de um comando próprio. O quadro, a execução e "Minhas tarefas" precisam mostrar as mudanças sem essa ação.

Restrições que valem para qualquer caminho:

- O navegador fala só com a própria origem, pelo cookie `HttpOnly`, sem token e sem chamar serviço de domínio direto (rule `login-required`, [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)).
- O BFF faz sessão, tradução e composição; não guarda dado, não declara fila nem tabela e não lê o banco nem a fila de um serviço (rule `services-bff`).
- Entre serviços, consulta é leitura e operação é mensagem ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)); cada dado tem um dono ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)): o quadro, a coluna e o cartão são do `board`, a execução é do `run`, a tarefa é do `task`.
- Serverless é o padrão, e processo de longa duração é exceção decidida caso a caso ([ADR 0025](./0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md)).

Fatos medidos na prova de SSE da fundação, em 02/12/2026, no Floci 2.6.0, com Go 1.27.3, Next 16.4.6 em `next dev` e `aws-lambda-go` 1.55.1:

- Um servidor Go no papel do BFF, atrás do rewrite `/panel-api/:path*` do Next, entrega os eventos sem atraso (159 eventos em 160 s, de 0 a 3 ms) **só com `Cache-Control: no-transform`** (sem ele o Next comprime em gzip e nada chega); o cookie de sessão chega em todo pedido; a retomada pelo `Last-Event-ID` não perde nem repete evento; com o fluxo parado, o proxy do Next corta aos 30 s.
- A Lambda em Go não transmite em fluxo no Floci (o `aws-lambda-go` 1.55.1 não envia o modo de resposta em streaming); o API Gateway HTTP guarda tudo em buffer no Floci, e na AWS a integração do HTTP API tem teto de 30 s, não ampliável.
- A API WebSocket do API Gateway funciona no Floci, mas pede bilhete de uso único, authorizer, tabela de conexões e, para a mesma origem, repasse do upgrade.

Fatos do código, conferidos em 15/12/2026:

- Toda mudança do `board`, do `run` e do `task` grava um fato na outbox na mesma `TransactWriteItems` ([ADR 0032](./0032-outbox-eventos-e-idempotencia.md)), com `workspaceId`, `aggregateId`, `aggregateVersion` (a revisão depois da mudança), `type`, `occurredAt` e `eventId`, e o item fica 7 dias, publicado ou não. Só os tipos com esquema em `packages/contracts` vão ao barramento. O `process` e o `access` não têm outbox.
- As leituras que o painel usa (cartões por coluna com a contagem, "Minhas tarefas", execuções, incidentes, histórico do cartão, linha do tempo da execução) já são consultas na tabela do dono, gravadas na mesma transação do comando.
- O BFF roda em Lambda (rotas `/auth/*` e `/panel-api/v1/workspaces/{proxy+}` no API Gateway) e em modo HTTP, que no ambiente local roda em container no ECS do Floci, com imagem no ECR ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)), e é por onde o painel chega a todo `/panel-api`; a borda (L5) não existe.

## Decisão

- **Transporte**: Server-Sent Events (`text/event-stream`) servido pelo BFF em `GET /panel-api/v1/realtime/stream`, na origem do painel, autenticado pelo cookie de sessão. Uma conexão por aba, com os recursos da tela na consulta. Os comandos continuam por HTTP; o canal só avisa.
- **O que o canal leva**: cada evento diz "o recurso X mudou para a revisão N", com o tipo do recurso, o identificador, a revisão e o escopo (quadro, cartão, execução); o painel relê por HTTP a visão autorizada quando a revisão é maior que a que tem. Quando a continuidade se perde (cursor vencido), o canal manda um evento de releitura completa.
- **Registro de mudanças nos donos**: cada dono (`board`, `run` e `task`) indexa os próprios itens da outbox por workspace e pelo instante da gravação (e não o do fato, que pode ter sido carimbado antes de uma espera), num índice esparso da própria tabela, e serve `GET /v1/workspaces/{workspaceId}/changes?after=<cursor>`. O cursor é opaco e crescente; a consulta só entrega itens mais velhos que uma margem curta, para gravações concorrentes e a consistência eventual do índice não pularem item; a retenção é a da outbox (7 dias), e o cursor mais velho que ela responde `410 changes_cursor_expired`. Cada dono entrega só o que a pessoa pode ler, conferido pela porta `Grants` ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). No `task`, vale a permissão `tasks:read`, sem o filtro por responsável que a leitura da tarefa aplica: o registro leva só identificador, revisão e escopo, nunca o conteúdo, e assim quem perde uma tarefa para outra pessoa também é avisado e relê a própria caixa. Nenhuma escrita nova: o fato da outbox já é gravado com a mudança.
- **O BFF compõe e traduz**: lê os três registros com o `Bearer` da pessoa, em ciclo curto, filtra pelos recursos da tela e escreve os eventos; o `id:` de cada evento é o cursor composto dos três donos, que o `EventSource` devolve no `Last-Event-ID` ao reconectar. Responde com `Cache-Control: no-cache, no-transform`, manda um comentário de manutenção a cada 15 s (abaixo dos 30 s do proxy do Next e dos 60 s do ALB), encerra a conexão num prazo máximo bem abaixo da validade do access token e quando um dono responde `401`. A sessão é conferida e renovada na abertura da conexão, antes do primeiro byte, quando ainda se grava cookie. O BFF não guarda estado entre conexões.
- **Ambiente local**: o canal roda no BFF em modo HTTP, no ECS do Floci ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)), alcançado pela regra do balanceador que leva `/panel-api/*` direto a ele, como as demais rotas do painel. O `no-transform` e o comentário de manutenção continuam: o corte por inatividade do balanceador é de 60 s.
- **Destino**: só o canal de tempo real sai da Lambda, como exceção ao ADR 0025 (seção abaixo): o mesmo artefato do BFF ([ADR 0008](./0008-adapters-de-runtime.md)) em container, servindo `/panel-api/v1/realtime/*` atrás da borda; as demais rotas do BFF continuam na Lambda. No ambiente local, a imagem, o repositório no ECR e o serviço no ECS já existem ([ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)); na AWS, nascem junto com a borda (L5), e não antes.
- **Projeções**: nenhuma projeção nova alimentada por evento. As leituras do painel continuam no dono, consistentes com a escrita; os consumidores que já existem (`board-inbox`, `task-inbox` e `run-inbox`) são os que tratam mensagem repetida, atrasada, fora de ordem e com lacuna.
- **Histórico**: cada dono mantém o próprio histórico paginado e sem expiração: o do cartão no `board`, a linha do tempo da execução no `run` e, a partir desta decisão, o histórico da tarefa no `task`, gravado na mesma transação do fato.
- **Fora**: WebSocket do API Gateway (bilhete, authorizer, tabela de conexões e repasse do upgrade, sem necessidade de mensagem do painel ao servidor pelo canal; a P16 do programa cai com ele); consulta periódica pelo painel (sem tempo real); Lambda com streaming de resposta (não transmite com o runtime Go no Floci e, atrás do HTTP API, corta em 30 s na AWS); serviço central de notificação alimentado pelo barramento (só 14 tipos de fato chegam a ele).

### Exceção ao guardrail serverless (os seis itens do ADR 0025)

1. **O que deixa de ser construído ou só assim existe**: notificação em tempo real na origem do painel com o cookie, sem bilhete de uso único, authorizer, tabela de conexões nem repasse de upgrade, que o WebSocket do API Gateway exigiria; a Lambda não segura a conexão longa.
2. **Custo com a plataforma ociosa**: uma tarefa mínima do canal no ECS fica ligada sem uso; ela não escala a zero. Nada mais: o canal não tem banco, fila nem estado, e o registro de mudanças usa a outbox e um índice das tabelas que já existem, cobrados por uso.
3. **Operação que entra**: atualizar a imagem, pelo mesmo caminho de build e publicação do `activity-worker`; acompanhar pelos logs JSON e pelas métricas EMF do canal; o mantenedor responde por incidente. Não há backup, porque não há dado.
4. **Crescimento**: cada conexão é uma goroutine e três consultas por ciclo; a capacidade cresce com mais tarefas, sem afinidade, porque qualquer tarefa retoma pelo `Last-Event-ID`. O redimensionamento manual é o limite de conexões por tarefa, medido no Floci nesta entrega e revisto com dados de uso.
5. **Alternativa mais próxima do padrão**: Lambda com streaming de resposta, que não transmite com o runtime Go no Floci, corta em 30 s atrás do HTTP API e, na AWS, cobra a conexão inteira mesmo depois de o cliente desconectar; WebSocket do API Gateway, serverless, mas com as quatro peças do item 1 e risco à mesma origem; AppSync Events, gerenciado, mas fora da origem do painel, com a mesma questão do WebSocket.
6. **Como voltar atrás**: desligar o adaptador SSE do painel não quebra nada, porque a releitura ao voltar para a aba continua como reserva; trocar por WebSocket ou por consulta periódica muda só o adaptador do painel e o do BFF, e o registro de mudanças nos donos fica.

## Consequências

- **Ganhos**: o painel recebe as mudanças sem sair da origem e sem token no navegador, e a rule `login-required` fica sem exceção; nenhuma mudança se perde entre a gravação e o aviso, porque o aviso nasce do fato gravado na mesma transação; nenhum serviço, fila ou tabela nova; o BFF continua sem estado.
- **Custos e riscos**: cada conexão soma consultas aos três donos, e o custo cresce com as pessoas conectadas; o índice por workspace concentra as gravações de um workspace numa partição; o canal no destino é a primeira parte do BFF fora da Lambda; o streaming pelo ALB passou sem buffer no Floci 2.6.0 (eventos a cada 15 s por 75 s, sem corte aos 30 s, [ADR 0050](./0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)) e não foi provado no ALB da AWS; o canal depende do comentário de manutenção para não ser cortado por inatividade no balanceador; o histórico mesclado entre execução e tarefas não existe (cada dono mostra o seu).
- **Gatilho de revisão**: a borda (L5) existir, quando nasce o serviço do canal na AWS e se prova o ALB dela; necessidade de mensagem do painel ao servidor pelo canal (então WebSocket); o custo por conexão medido passar do que a plataforma ociosa justifica (então Centrifugo ou AppSync Events, cada um com a própria exceção); pedido de uma linha do tempo única entre execução e tarefas.
