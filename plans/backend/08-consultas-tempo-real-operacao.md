# 08. Consultas, tempo real e operação

Estado: não iniciada | Depende de: 03 (e, para os critérios completos, 04 a 07) | Itens do levantamento: 1 (permissões no menu e barreira nas rotas)

## Objetivo

Fechar as entregas 3 e 4 da proposta (seção 9): projeções alimentadas por eventos, notificação em tempo real com reconexão e releitura, timeline consolidada, ferramentas de recuperação (reprocessar fila de falhas, publicador interrompido), observabilidade com correlação, métricas de latência, atraso e custo, e a auditoria de permissões em todas as leituras, assinaturas e telas, com `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel. O transporte de tempo real fica atrás de uma porta, com dois adaptadores possíveis (SSE pelo BFF e WebSocket pelo API Gateway), escolhidos na P34.

## Estado atual (com evidência: caminho de arquivo)

- A tela relê ao voltar para a aba e o conflito vira escolha entre recarregar e manter (ADR 0018, "Painel"; `docs/guides/backoffice-api.md`, "Releitura ao voltar para a aba"); continua assim até aqui.
- Nenhum item do menu declara `permission` antes da 01 (`apps/frontend/backoffice/src/layout/nav.ts`); a 01 cria o mecanismo e as entregas 01 a 07 o aplicam nas telas delas. Itens que ficaram sem: "Início" e "Administração" (conferir no passo 08.17).
- Logs: formato mínimo `time`, `level`, `message`, `requestId` (`apps/backend/AGENTS.md`); sem correlação de `workspaceId`, `cardId`, `runId`, `activationId`, `operationId`.
- Observabilidade de infraestrutura fora de escopo até o gatilho do ADR 0011 (`infra/terraform/AGENTS.md`, "Sem estrutura antecipada").
- Reentrega de início, marco e decisão e publicador interrompido: testados na 03 (03.9, 03.24); perda da resposta externa: 07.13.
- BFF: roda em Lambda no Floci, com só `/auth/*` declaradas no API Gateway, e em modo HTTP local (`pnpm nx serve backoffice-bff`), alcançado pelo rewrite `/panel-api/:path*` do `next.config.js`; `/panel-api/*` só funciona no modo HTTP (ADR 0023, "Consequências").
- O BFF não guarda dado próprio, não declara fila nem tabela e não lê o banco nem a fila de uma API de domínio (`apps/backend/.agents/rules/services-bff.md`, "Limite do BFF").

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- Projeções (Java, D1) por consumidor: cada uma com fila própria assinada no barramento, deduplicação por `eventId`, revisão crescente por agregado e releitura da origem quando há lacuna (proposta, seção 7, segunda linha). Projeções previstas: resumo do quadro por coluna, caixa de tarefas, atividade recente do workspace, lista de execuções.
- Tempo real atrás de uma porta (P34): o que chega ao painel é sempre só "o recurso X mudou para a revisão N", e o painel relê a visão autorizada por HTTP. O notificador grava cada mudança num **feed de mudanças** por workspace (itens com cursor crescente e TTL na tabela do `workflow`), e o feed é a fonte comum dos dois adaptadores:
  - **SSE pelo BFF** (recomendado na P34): o `workflow` expõe `GET /v1/workspaces/{ws}/changes?after=<cursor>&resources=` (consulta, ADR 0024), que devolve só as mudanças dos recursos que a pessoa pode ler, com espera curta e limitada quando não há novidade; cursor fora da retenção responde `410 changes_cursor_expired`, e o cliente relê tudo.
  - **WebSocket pelo API Gateway** (só se a P34 o incluir): bilhete de uso único (`POST /v1/realtime/tickets`, autenticado, com TTL curto; P16) e assinaturas por recurso (`board`, `run`, `card`, `me/tasks`), conferindo a permissão na assinatura; o notificador envia a mesma mensagem às conexões.
- Timeline: `GET /v1/cards/{id}/timeline` e `GET /v1/runs/{id}/timeline`, paginadas, combinando fatos de cartão, execução e tarefa (proposta, seção 5).
- Recuperação: reprocessar a fila de falhas preservando a identidade da mensagem; reconciliadores já existentes revisados.
- Correlação nos logs (MDC no Quarkus, `slog` no Go) com os cinco identificadores da proposta (seção 8) e métricas (P31): latência p95 de movimento, atraso entre marco e atualização do cartão, idade da mensagem mais antiga, pendências na outbox, falhas por conector, tempo de espera humana, transições por execução.
- Erros novos: `changes_cursor_expired` (410), `subscription_forbidden` (403); com WebSocket, também `ticket_invalid` (401 no `$connect`).

### BFF (rotas, allowlist, o que repassa)

- Com SSE (P34): `GET /panel-api/v1/realtime/stream` na mesma origem, autenticado pelo cookie de sessão. O BFF responde `text/event-stream`, uma conexão por aba com todos os recursos da tela, `id:` de cada evento igual ao cursor do feed, comentário periódico de manutenção da conexão, prazo máximo da conexão abaixo da validade do token e encerramento quando a sessão vence (o `EventSource` reconecta, o cookie renova e o `Last-Event-ID` retoma do cursor). O BFF só repassa: lê o feed do `workflow` com o `Bearer` da pessoa (consulta, ADR 0024) e não decide permissão nem guarda estado (rule `services-bff`).
- **Restrição a apresentar, não decidida aqui**: o BFF ler uma fila ou o barramento para receber as notificações contraria a rule `services-bff` ("Sem dado próprio", "Sem atalho para o dado"); por isso o desenho recomendado é a consulta ao feed. Se a prova mostrar que a consulta não basta, a leitura de fila ou barramento pelo BFF vai ao mantenedor como mudança de rule, por ADR.
- Com WebSocket (P34 e P16): `POST /auth/realtime-ticket` (ou rota sob `/panel-api/v1/realtime/tickets`), em que o BFF troca o cookie pelo `Bearer` e repassa ao `workflow`; o BFF em modo HTTP pode precisar repassar o upgrade de WebSocket para manter a mesma origem no ambiente local.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Porta de tempo real em `src/shared/api` (único lugar com rede, `apps/frontend/backoffice/AGENTS.md`), com o adaptador escolhido na P34: `EventSource` na própria origem (SSE) ou cliente WebSocket. A tela assina os recursos que mostra, relê por HTTP ao receber revisão maior, ao detectar lacuna (cursor pulado ou `changes_cursor_expired`) e ao reconectar, e mostra um indicador discreto de "reconectando".
- Timeline no cartão e na execução.
- `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel; ações sem permissão ocultas ou desabilitadas com o motivo.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: regras do barramento e uma fila (com DLQ) por consumidor de projeção. SSM `workflow/projection-<nome>-queue/{url,arn}`. O feed de mudanças mora na tabela do `workflow` (itens com TTL), sem recurso novo.
- L2, só com WebSocket: tabela de conexões com TTL. SSM `workflow/connections-table/{name,arn}`.
- L4 (`serverless.yml` do `workflow`): Lambdas das projeções e do notificador; com WebSocket, a API WebSocket com `$connect` (authorizer do bilhete), `$disconnect` e `$default`, publicando `workflow/websocket/{url,id}`.
- L4, BFF com SSE: restrições a confirmar na prova 00.8b, sem afirmar como certas: uma conexão SSE longa não cabe numa Lambda atrás do API Gateway HTTP (teto de integração de cerca de 30 s); o SSE exige o BFF em modo HTTP (container) ou streaming de resposta da Lambda, se o Floci e o runtime do BFF (Go) o suportarem. No ambiente local, o BFF em modo HTTP serve o SSE pelo rewrite do Next, se a prova mostrar que o rewrite não segura os eventos em buffer.
- L5: a rota da mesma origem para o tempo real (SSE pelo BFF ou WebSocket) fica descrita para quando a borda existir (ADR 0009); no Floci, conforme a P34 e a prova.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a releitura ao voltar para a aba como único mecanismo (fica como reserva) e o texto correspondente em `docs/guides/backoffice-api.md`.

## Fora de escopo

- Painéis de observabilidade em Terraform, alarmes e CloudWatch (gatilho do ADR 0011).
- Metas de latência e orçamento (a proposta, seção 9, diz que dependem de dados de uso); aqui se mede, não se fixa meta.
- Mensagens do painel para o servidor pelo canal de tempo real: o painel envia comandos sempre por HTTP; o canal só avisa mudanças.

## Passos

- [ ] 08.1 Resolver com o mantenedor P34, P16 (só se a P34 incluir WebSocket) e P31, com o resultado da prova 00.8b à mão. Pronto quando registradas, e a P34 (com a P16, se valer) num ADR, porque ela mexe na leitura da rule `login-required`, do ADR 0023 e, se o BFF passar a ler fila, da rule `services-bff`.
- [ ] 08.2 Infra L2: regras, filas por consumidor, DLQs e SSM; tabela de conexões só com WebSocket. Pronto quando `plan` e `apply` passam.
- [ ] 08.3 Projeções com deduplicação, ordem por revisão e releitura na lacuna. Pronto quando os testes de evento duplicado, atrasado e fora de ordem passam.
- [ ] 08.4 Porta de tempo real e feed de mudanças no `workflow`: o notificador grava "recurso X, revisão N" com cursor crescente e TTL; `GET /v1/workspaces/{ws}/changes` filtra pela permissão de leitura, espera no máximo um prazo curto e responde `410 changes_cursor_expired` fora da retenção. Pronto quando os testes cobrem cursor, filtro por permissão, espera vazia dentro do prazo e cursor vencido.
- [ ] 08.5 (só com WebSocket) Bilhete de uso único no `workflow` e rota no BFF. Pronto quando os testes cobrem bilhete reutilizado e vencido.
- [ ] 08.6 (só com WebSocket) API WebSocket: `$connect` com o bilhete, assinatura com conferência de permissão, `$disconnect`. Pronto quando o teste de integração com o Floci conecta, assina e é recusado sem permissão.
- [ ] 08.7 Notificador: mudanças das projeções viram itens do feed e, com WebSocket, mensagens às conexões assinantes; conexões mortas são limpas. Pronto quando o teste de integração lê a revisão nova no feed depois de um movimento (e, com WebSocket, a recebe na conexão).
- [ ] 08.8 (com SSE) Adaptador SSE no BFF: `GET /panel-api/v1/realtime/stream` com o cookie de sessão, `id:` igual ao cursor, retomada pelo `Last-Event-ID`, comentário de manutenção, prazo máximo da conexão, encerramento na sessão vencida e limite de conexões por sessão; leitura do feed com o `Bearer` da pessoa, sem estado no BFF. Pronto quando `pnpm nx test backoffice-bff` cobre a entrega de eventos, a retomada, a sessão vencida e o `410` do feed virando um evento de releitura.
- [ ] 08.9 Mesma origem no ambiente local (P34, e P16 se WebSocket). Pronto quando o navegador recebe as mudanças sem sair da origem do painel, ou quando a exceção aprovada está no ADR.
- [ ] 08.10 Timeline do cartão e da execução. Pronto quando os testes cobrem paginação e a mistura dos três tipos de fato.
- [ ] 08.11 Reprocessamento da fila de falhas preservando a identidade, e um runbook em `docs/runbooks/` no modelo `TEMPLATE.md`. Pronto quando o teste de integração reprocessa uma mensagem e o efeito acontece uma vez.
- [ ] 08.12 Correlação nos logs do `workflow` e do `activity-worker`. Pronto quando os testes de log conferem os campos e a lista de chaves seguras do logger.
- [ ] 08.13 Métricas (P31). Pronto quando cada medida da lista aparece numa execução de teste no Floci.
- [ ] 08.14 Auditoria de permissões: matriz rota por permissão com teste em cada rota de leitura e comando, no feed de mudanças e, com WebSocket, em cada assinatura. Pronto quando a matriz cobre 100% das rotas do OpenAPI.
- [ ] 08.15 Contrato, implantação e smoke (mover um cartão e ler a revisão nova pelo transporte escolhido). Pronto quando `pnpm nx smoke workflow` passa.
- [ ] 08.16 BFF: allowlist das rotas novas; com WebSocket, a rota do bilhete e, se a P16 pedir, o repasse do upgrade. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 08.17 Painel: `permission` em todos os itens de `layout/nav.ts` e barreira em todas as rotas. Pronto quando o teste de `nav` falha para item sem `permission` (fitness function) e os testes de barreira passam.
- [ ] 08.18 Painel: porta de tempo real com o adaptador escolhido e releitura no quadro, na execução e em "Minhas tarefas". Pronto quando os testes de unidade cobrem mensagem, lacuna, cursor vencido e reconexão.
- [ ] 08.19 Painel: timeline no cartão e na execução. Pronto quando os testes de unidade passam.
- [ ] 08.20 E2E (P05): acesso entre workspaces e papéis, e reconexão do quadro durante mudanças. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 08.21 Medição no Floci com um processo representativo: latência, atraso, transições e escritas por cartão concluído (proposta, seção 8, "Custo e capacidade"), e o custo do transporte de tempo real (consultas ao feed por conexão SSE, ou mensagens por conexão WebSocket); resultado registrado em `docs/guides/desempenho-e-recursos.md` ou num ADR, com a ressalva de que o Floci não é a AWS. Pronto quando os números estão registrados.
- [ ] 08.22 Conferência pela tela, no navegador, com o Floci e dois navegadores: mudança num aparece no outro; queda e volta da conexão; sessão vencida durante a conexão; pessoa de outro workspace sem acesso. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core'
~/.claude/bin/heavy-run 'pnpm format:check'
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy workflow
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Entrega 3 da seção 9 completa (com 03.24, 03.9, 07.13 e 01.14).
- Entrega 4 da seção 9: acesso entre workspaces e papéis, reconexão durante mudanças, histórico após cancelamento, latência, atraso e custo medidos.
- Todo item do menu declara `permission` e toda rota do painel tem barreira.
- O painel recebe mudanças sem sair da própria origem e sem token no navegador (rule `login-required`), ou a exceção está aprovada num ADR.

## Riscos e como voltar atrás

- **SSE e o tempo de vida da Lambda** (P34): se a prova 00.8b mostrar que nem o streaming de resposta da Lambda nem o BFF em modo HTTP servem no ambiente de destino, o SSE fica só no ambiente local e a P34 volta ao mantenedor (WebSocket ou leitura periódica).
- **Rewrite do Next em desenvolvimento** pode segurar os eventos em buffer; a prova 00.8b confere, e a alternativa é o painel apontar o `EventSource` para o BFF pela mesma origem por outra rota do `next.config.js`.
- **Limite de conexões por origem** no HTTP/1.1 (cerca de seis por navegador): uma conexão SSE por aba, com todos os recursos da tela, e HTTP/2 na borda quando ela existir.
- **WebSocket e a regra de mesma origem** (P16, só com WebSocket): pode exigir exceção do mantenedor; a alternativa de leitura periódica pelo BFF mantém a regra sem tempo real de verdade.
- **API WebSocket no Floci**: depende da prova 00.8.
- **Fan-out de notificações** cresce com usuários conectados (proposta, seção 8); com SSE, cada conexão soma consultas ao feed; medir em 08.21.
- Voltar atrás: o painel continua relendo ao voltar para a aba; desligar o adaptador de tempo real não quebra nada, e trocar de adaptador muda só o painel e o BFF (a porta e o feed ficam).

## Decisões pendentes (com recomendação)

- **P34** transporte de tempo real: WebSocket, SSE ou os dois. (Recomendado) **SSE servido pelo BFF** para o painel: o canal só precisa ir do servidor ao navegador (os comandos vão por HTTP), fica na mesma origem com o cookie de sessão, dispensa bilhete e authorizer e segue a rule `login-required` sem exceção; `EventSource` reconecta sozinho e manda o `Last-Event-ID`. WebSocket só se surgir necessidade bidirecional. Trade-offs: o SSE prende uma conexão no BFF por aba, o que não cabe numa Lambda atrás do API Gateway HTTP e pede o BFF em modo HTTP (container) ou streaming de resposta da Lambda; o BFF passa a consultar o feed do `workflow` em ciclo, somando custo por conexão; o WebSocket do API Gateway escala as conexões sem o BFF, mas pede bilhete (P16), tabela de conexões e, para a mesma origem, repasse do upgrade. A prova (00.8b e 08.9) precisa mostrar: eventos chegando sem buffer pelo caminho local (Next, BFF, `workflow`), retomada pelo `Last-Event-ID` sem perder mudança, encerramento e retomada na sessão vencida, e o comportamento no Floci da Lambda com streaming de resposta ou o motivo de usar o BFF em modo HTTP. **Candidatas da pesquisa** (`pesquisa-open-source.md`, levantadas em 01/12/2026, não reconferidas): primeiro o que já existe, SSE com `net/http` no BFF (Go) e Quarkus REST com `Multi` e `@RestStreamElementType` no `workflow`, sem dependência nova; `tmaxmax/go-sse` só se o `net/http` não bastar. Achado da pesquisa: o SSE por response streaming da Lambda cobra a duração inteira da conexão e não para quando o cliente desconecta (documentação da AWS), o que reforça o SSE pelo BFF em container. Adaptadores de escala, só se o SSE pelo BFF não escalar: Centrifugo v6.10.4 (Apache-2.0, binário Go com SSE e WebSocket, processo de longa duração e Redis para vários nós) ou AppSync Events (gerenciado). O BFF em container sempre ligado e o Centrifugo são exceções ao guardrail, a justificar pelos seis itens do [ADR 0025](../../docs/adr/0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md), dentro da própria P34.
- **P16** tempo real com cookie `HttpOnly` e "navegador só fala com a própria origem": depende da P34 e só vale se ela incluir WebSocket; com SSE pelo BFF, a P16 cai. (Recomendado, se valer) WebSocket na mesma origem, roteado pela borda para a API WebSocket do `workflow`, com bilhete de uso único emitido pelo `workflow` via BFF; no ambiente local, o BFF em modo HTTP repassa o upgrade (a confirmar num spike, porque o rewrite do Next pode não repassar WebSocket). Alternativas: WebSocket direto na API do `workflow` com o bilhete (exceção explícita à rule `login-required`, sem token no navegador); leitura periódica pelo BFF com `If-None-Match` (cumpre a regra, sem tempo real).
- **P31** métricas: (recomendado) métricas no formato EMF dentro dos logs JSON, sem painéis nem alarmes em Terraform até o gatilho do ADR 0011. Alternativa: OpenTelemetry (dependência nova a apresentar; o Floci não foi conferido para X-Ray).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: a pedido do mantenedor, SSE pelo BFF incluído como alternativa ao WebSocket, com o transporte atrás de uma porta e um feed de mudanças no `workflow`; P34 criada, P16 passa a depender dela; passos renumerados de 08.1 a 08.22 (novos: 08.4 feed de mudanças e 08.8 adaptador SSE).
- 01/12/2026: candidatas da pesquisa de projetos open source anotadas na P34 (SSE com o que já existe, Centrifugo e AppSync Events como escala, custo do response streaming da Lambda) e a ligação com o ADR 0025 para o que sair do serverless; nenhum passo mudou.
