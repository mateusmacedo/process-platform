# 08. Consultas, tempo real e operação

Estado: não iniciada | Depende de: 03 (e, para os critérios completos, 04 a 07) | Itens do levantamento: 1 (permissões no menu e barreira nas rotas)

## Objetivo

Fechar as entregas 3 e 4 da proposta (seção 9): projeções alimentadas por eventos, notificação em tempo real com reconexão e releitura, timeline consolidada, ferramentas de recuperação (reprocessar fila de falhas, publicador interrompido), observabilidade com correlação, métricas de latência, atraso e custo, e a auditoria de permissões em todas as leituras, assinaturas e telas, com `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel.

## Estado atual (com evidência: caminho de arquivo)

- A tela relê ao voltar para a aba e o conflito vira escolha entre recarregar e manter (ADR 0018, "Painel"; `docs/guides/backoffice-api.md`, "Releitura ao voltar para a aba"); continua assim até aqui.
- Nenhum item do menu declara `permission` antes da 01 (`apps/backoffice/src/layout/nav.ts`); a 01 cria o mecanismo e as entregas 01 a 07 o aplicam nas telas delas. Itens que ficaram sem: "Início" e "Administração" (conferir no passo 08.15).
- Logs: formato mínimo `time`, `level`, `message`, `requestId` (`apps/services/AGENTS.md`); sem correlação de `workspaceId`, `cardId`, `runId`, `activationId`, `operationId`.
- Observabilidade de infraestrutura fora de escopo até o gatilho do ADR 0011 (`infra/terraform/AGENTS.md`, "Sem estrutura antecipada").
- Reentrega de início, marco e decisão e publicador interrompido: testados na 03 (03.9, 03.24); perda da resposta externa: 07.13.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- Projeções (Java, D1) por consumidor: cada uma com fila própria assinada no barramento, deduplicação por `eventId`, revisão crescente por agregado e releitura da origem quando há lacuna (proposta, seção 7, segunda linha). Projeções previstas: resumo do quadro por coluna, caixa de tarefas, atividade recente do workspace, lista de execuções.
- Tempo real (P16): o `workflow` emite um bilhete de uso único (`POST /v1/realtime/tickets`, autenticado, com TTL curto) e mantém as assinaturas por recurso (`board`, `run`, `card`, `me/tasks`), conferindo a permissão na assinatura; o notificador envia só "recurso X mudou para a revisão N"; o cliente relê por HTTP.
- Timeline: `GET /v1/cards/{id}/timeline` e `GET /v1/runs/{id}/timeline`, paginadas, combinando fatos de cartão, execução e tarefa (proposta, seção 5).
- Recuperação: reprocessar a fila de falhas preservando a identidade da mensagem; reconciliadores já existentes revisados.
- Correlação nos logs (MDC no Quarkus, `slog` no Go) com os cinco identificadores da proposta (seção 8) e métricas (P31): latência p95 de movimento, atraso entre marco e atualização do cartão, idade da mensagem mais antiga, pendências na outbox, falhas por conector, tempo de espera humana, transições por execução.
- Erros novos: `ticket_invalid` (401 no `$connect`), `subscription_forbidden` (403).

### BFF (rotas, allowlist, o que repassa)

- `POST /auth/realtime-ticket` (ou rota sob `/panel-api/v1/realtime/tickets`): o BFF troca o cookie pelo `Bearer` e repassa ao `workflow`; ele só traduz (rule `services-bff`).
- Conforme a P16, o BFF em modo HTTP pode precisar repassar o upgrade de WebSocket para manter a mesma origem no ambiente local.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Cliente de tempo real em `src/shared/api` (único lugar com rede, `apps/backoffice/AGENTS.md`): assina o recurso da tela, relê ao receber revisão maior ou ao reconectar, indicador discreto de "reconectando".
- Timeline no cartão e na execução.
- `permission` em todos os itens do menu e barreira por permissão em todas as rotas do painel; ações sem permissão ocultas ou desabilitadas com o motivo.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: regras do barramento e uma fila (com DLQ) por consumidor de projeção; tabela de conexões WebSocket com TTL. SSM `workflow/projection-<nome>-queue/{url,arn}`, `workflow/connections-table/{name,arn}`.
- L4 (`serverless.yml` do `workflow`): API WebSocket com `$connect` (authorizer do bilhete), `$disconnect`, `$default`; Lambdas das projeções e do notificador; publica `workflow/websocket/{url,id}`.
- L5: a rota da mesma origem para o WebSocket fica descrita para quando a borda existir (ADR 0009); no Floci, conforme a P16.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a releitura ao voltar para a aba como único mecanismo (fica como reserva) e o texto correspondente em `docs/guides/backoffice-api.md`.

## Fora de escopo

- Painéis de observabilidade em Terraform, alarmes e CloudWatch (gatilho do ADR 0011).
- Metas de latência e orçamento (a proposta, seção 9, diz que dependem de dados de uso); aqui se mede, não se fixa meta.

## Passos

- [ ] 08.1 Resolver com o mantenedor P16 e P31. Pronto quando registradas, e a P16 num ADR (ela mexe na leitura da rule `login-required` e do ADR 0023).
- [ ] 08.2 Infra L2: regras, filas por consumidor, DLQs, tabela de conexões, SSM. Pronto quando `plan` e `apply` passam.
- [ ] 08.3 Projeções com deduplicação, ordem por revisão e releitura na lacuna. Pronto quando os testes de evento duplicado, atrasado e fora de ordem passam.
- [ ] 08.4 Bilhete de uso único no `workflow` e rota no BFF. Pronto quando os testes cobrem bilhete reutilizado e vencido.
- [ ] 08.5 API WebSocket: `$connect` com o bilhete, assinatura com conferência de permissão, `$disconnect`. Pronto quando o teste de integração com o Floci conecta, assina e é recusado sem permissão.
- [ ] 08.6 Notificador: mudanças das projeções viram mensagens por recurso; conexões mortas são limpas. Pronto quando o teste de integração recebe a revisão nova depois de um movimento.
- [ ] 08.7 Mesma origem no ambiente local (P16). Pronto quando o navegador conecta sem sair da origem do painel, ou quando a exceção aprovada está no ADR.
- [ ] 08.8 Timeline do cartão e da execução. Pronto quando os testes cobrem paginação e a mistura dos três tipos de fato.
- [ ] 08.9 Reprocessamento da fila de falhas preservando a identidade, e um runbook em `docs/runbooks/` no modelo `TEMPLATE.md`. Pronto quando o teste de integração reprocessa uma mensagem e o efeito acontece uma vez.
- [ ] 08.10 Correlação nos logs do `workflow` e do `activity-worker`. Pronto quando os testes de log conferem os campos e a lista de chaves seguras do logger.
- [ ] 08.11 Métricas (P31). Pronto quando cada medida da lista aparece numa execução de teste no Floci.
- [ ] 08.12 Auditoria de permissões: matriz rota por permissão com teste em cada rota de leitura e comando, e em cada assinatura. Pronto quando a matriz cobre 100% das rotas do OpenAPI.
- [ ] 08.13 Contrato, implantação e smoke (conectar, assinar, mover, receber). Pronto quando `pnpm nx smoke workflow` passa.
- [ ] 08.14 BFF: rota do bilhete e, se a P16 pedir, o repasse do upgrade. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 08.15 Painel: `permission` em todos os itens de `layout/nav.ts` e barreira em todas as rotas. Pronto quando o teste de `nav` falha para item sem `permission` (fitness function) e os testes de barreira passam.
- [ ] 08.16 Painel: cliente de tempo real e releitura no quadro, na execução e em "Minhas tarefas". Pronto quando os testes de unidade cobrem mensagem, lacuna e reconexão.
- [ ] 08.17 Painel: timeline no cartão e na execução. Pronto quando os testes de unidade passam.
- [ ] 08.18 E2E (P05): acesso entre workspaces e papéis, e reconexão do quadro durante mudanças. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 08.19 Medição no Floci com um processo representativo: latência, atraso, transições e escritas por cartão concluído (proposta, seção 8, "Custo e capacidade"); resultado registrado em `docs/guides/desempenho-e-recursos.md` ou num ADR, com a ressalva de que o Floci não é a AWS. Pronto quando os números estão registrados.
- [ ] 08.20 Conferência pela tela, no navegador, com o Floci e dois navegadores: mudança num aparece no outro; queda e volta da conexão; pessoa de outro workspace sem acesso. Pronto quando anotado no Registro e a validação de fechamento passou.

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

## Riscos e como voltar atrás

- **WebSocket e a regra de mesma origem** (P16): pode exigir exceção do mantenedor; a alternativa de leitura periódica pelo BFF mantém a regra sem tempo real de verdade.
- **API WebSocket no Floci**: depende da prova 00.8.
- **Fan-out de notificações** cresce com usuários conectados (proposta, seção 8); medir em 08.19.
- Voltar atrás: o painel continua relendo ao voltar para a aba; desligar o cliente de tempo real não quebra nada.

## Decisões pendentes (com recomendação)

- **P16** tempo real com cookie `HttpOnly` e "navegador só fala com a própria origem": (recomendado) WebSocket na mesma origem, roteado pela borda para a API WebSocket do `workflow`, com bilhete de uso único emitido pelo `workflow` via BFF; no ambiente local, o BFF em modo HTTP repassa o upgrade (a confirmar num spike, porque o rewrite do Next pode não repassar WebSocket). Alternativas: WebSocket direto na API do `workflow` com o bilhete (exceção explícita à rule `login-required`, sem token no navegador); leitura periódica pelo BFF com `If-None-Match` (cumpre a regra, sem tempo real).
- **P31** métricas: (recomendado) métricas no formato EMF dentro dos logs JSON, sem painéis nem alarmes em Terraform até o gatilho do ADR 0011. Alternativa: OpenTelemetry (dependência nova a apresentar; o Floci não foi conferido para X-Ray).

## Registro

- 01/12/2026: plano criado.
