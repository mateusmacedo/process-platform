# 10. Automações e integrações

Estado: não iniciada | Depende de: 01, 03, 07 | Itens do levantamento: nenhum diretamente (pedido do mantenedor em 01/12/2026)

## Objetivo

Trocar as regras fixas do quadro por automações configuráveis (gatilho, condição em CEL e ações), executadas no backend por um consumidor de eventos idempotente, com proteção contra laço, auditoria na atividade do cartão e tela de configuração com o histórico de execuções. Na mesma entrega, abrir a plataforma para outros sistemas: webhooks de saída assinados, com retentativa e tela de entregas, e entrada de sistemas externos que cria cartão ou entrega sinal, com credencial própria e segredos por workspace no Secrets Manager. Operações entre serviços só por mensagem (ADR 0024).

## Estado atual (com evidência: caminho de arquivo)

- Painel: seis regras fixas por quadro, ligadas e desligadas por caixa de marcação (`apps/frontend/backoffice/src/app/(painel)/quadro/model/rules.ts`, `BoardRules` em `quadro/model/board.ts`, tela em `quadro/dialogs/board-rules-field.tsx`). Três são **barreiras** de entrada na coluna de conclusão (`parentWaitsChildren`, `doneWaitsProcess`, `doneWaitsBlockers`, em `quadro/model/done-guard.ts`), duas são **reações** a mudanças (`parentFollowsChildren`, `processEndMovesCard`) e uma age na **criação** do cartão filho (`childInherits`, em `quadro/model/child-inherit.ts`).
- As reações rodam em rodadas até o quadro parar de mudar, com teto de 50 rodadas (`SETTLE_LIMIT` em `quadro/model/reactions.ts`), no navegador, como um passo só do desfazer.
- Depois da 01 e da 03 (planos): as seis regras passam ao backend como regras fixas (01.13, 01.18 e 03.17), o código delas sai do painel, e a tela de ligar e desligar continua gravando as regras no quadro.
- Conectores dentro de processos (07): atividade HTTP com proteção de destino, e-mail pelo SES, conexões do workspace com segredo no Secrets Manager (prefixo `playground/local/process/connections/<workspace>/`, ADR 0044) e limite agregado por destino (P28). Identidade de sistemas externos: P30.
- Eventos de domínio `card.*.v1` (01), `task.decided.v1` e `run.closed.v1` (03), com envelope `eventId`, `correlationId`, `causationId` e `origin` (00.15), publicados no barramento pela outbox.
- Sinais externos deduplicados: `POST /v1/runs/{id}/signals` (06), com credencial de sistema desta entrega: a P30, decidida no 07.1, passou para cá a credencial de cliente por workspace, junto da entrada externa.
- Não existem automação configurável, webhook de saída, entrada de sistema externo nem agenda de usuário; o EventBridge Scheduler só é provado na 00.7.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contextos novos `automation` (automações) e `integration` (webhooks e entradas) no `workflow-core`, registrados no ADR de fronteira (00.12) por ADR novo.

- Modelo de automação: `Automation` (escopo, P35; gatilho; condição; ações em ordem; ligada ou desligada; revisão; autor), `AutomationTrigger` (evento de domínio por nome e versão, por exemplo `card.moved.v1`, `card.created.v1`, `task.decided.v1`, `run.closed.v1`, ou agenda, P41), condição em CEL (P36; ADR 0019; biblioteca da P08), `AutomationAction` (comandos do quadro: mover, atribuir, alterar campo, etiquetar; iniciar processo; notificar; chamar conector da 07), `AutomationExecution` (evento de origem, profundidade da cadeia, resultado por ação, erro) e `AutomationTemplate` (modelos pré-definidos).
- Execução: um consumidor com fila própria, assinada no barramento só para os eventos que alguma automação usa. Idempotência por `(automationId, eventId)`. Cada ação vira um caso de uso do próprio `workflow` (mesmo serviço, sem rede), gravado com `origin=automation`, `automationId` e `causationId` igual ao `eventId` de origem; o que sai do serviço (conector, notificação por e-mail) vai por mensagem à fila de atividade da 07. Falha numa ação fica registrada na execução da automação, com o motivo, e nunca é descartada em silêncio.
- Proteção contra laço (P37): uma automação não reage a evento produzido por ela mesma; a profundidade da cadeia viaja no envelope do evento e, acima do limite, a execução é cortada e registrada como `automation_chain_limit`.
- Auditoria: cada efeito de automação aparece na atividade do cartão com a automação que o causou; cada execução fica consultável com retenção limitada (TTL).
- Modelos pré-definidos: as reações das regras fixas viram modelos de automação; as barreiras seguem a P39.
- Webhooks de saída: `WebhookSubscription` (workspace, eventos inscritos, URL, segredo de assinatura no Secrets Manager, ligada ou desligada) e `WebhookDelivery` (identificador estável da entrega, tentativas, estado, resposta resumida, próxima tentativa). Assinatura HMAC-SHA256 sobre identificador, instante e corpo (P40), retentativa com intervalo crescente, aleatoriedade e limite, fila de falhas e reenvio manual com o mesmo identificador. A URL passa pela mesma proteção de destino da 07 (faixas privadas e de link-local recusadas; rule `security`).
- Entrada de sistemas externos: `InboundIntegration` (workspace, ação permitida: criar cartão num quadro e tipo configurados, ou entregar sinal da 06; mapeamento dos campos por CEL; credencial, P38). A rota de entrada é chamada por sistemas, não pelo painel, e fica fora do BFF; idempotência pelo identificador que o remetente manda ou pela `Idempotency-Key`.
- Credenciais por workspace no Secrets Manager, reaproveitando o mecanismo de conexões da 07 (prefixo, política de leitura, segredo nunca devolvido nem logado).
- Rotas:

| Rota                                                                                                      | Permissão                                  | Retorno e erros                                                         |
| --------------------------------------------------------------------------------------------------------- | ------------------------------------------ | ----------------------------------------------------------------------- |
| `GET`, `POST /v1/boards/{id}/automations`; `GET`, `PATCH`, `DELETE /v1/automations/{id}`                  | `boards:read`, `boards:update` (P35)       | `422 automation_invalid` com `issues`; `412` com a revisão corrente     |
| `POST /v1/automations/{id}/test-runs`                                                                     | `boards:update`                            | resultado a seco sobre um evento de exemplo, sem efeito                 |
| `GET /v1/automations/{id}/executions?cursor=`                                                             | `boards:read`                              | execuções com resultado por ação                                        |
| `GET /v1/automation-templates`                                                                            | autenticado                                | modelos com gatilho, condição e ações                                   |
| `GET`, `POST /v1/workspaces/{ws}/webhooks`; `PATCH`, `DELETE /v1/webhooks/{id}`                           | `workspace:manage`                         | `422 invalid_destination`; o segredo aparece uma vez, na criação        |
| `GET /v1/webhooks/{id}/deliveries?cursor=`, `POST /v1/webhooks/{id}/deliveries/{deliveryId}/redeliveries` | `workspace:manage`                         | `409 delivery_in_progress`                                              |
| `GET`, `POST /v1/workspaces/{ws}/inbound-integrations`; `PATCH`, `DELETE /v1/inbound-integrations/{id}`   | `workspace:manage`                         | `422 inbound_mapping_invalid`; a credencial aparece uma vez, na criação |
| `POST /v1/inbound/{integrationId}/events`                                                                 | credencial da integração (P38), sem pessoa | `202` com recibo; `401`, `403`, `422 inbound_payload_invalid`, `413`    |

- Esquemas em `packages/contracts`: `automation.executed.v1`, o envelope público dos webhooks (`webhook-event.v1`) e a carga de entrada por ação.

### BFF (rotas, allowlist, o que repassa)

- Allowlist das rotas de configuração da tabela acima sob `/panel-api/v1/*`, com `Idempotency-Key`, `If-Match`, `ETag` e `Location`. A rota de entrada (`/v1/inbound/*`) não passa pelo BFF: é chamada por outros sistemas, direto no API Gateway do `workflow`. Segredos e credenciais nunca voltam ao painel depois da criação.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Tela "Automações" do quadro (rota a criar pelo guia `docs/guides/backoffice-nova-pagina.md`; sugestão `/quadro/automacoes`, filha de `/quadro` no menu hierárquico do `apps/frontend/backoffice/AGENTS.md`), com `permission: 'boards:read'` e edição com `boards:update`: lista, criar a partir de modelo ou do zero, editor de gatilho, condição (validada pelo backend) e ações, teste a seco, ligar e desligar, e histórico de execuções com o resultado por ação. Estados: carregando, vazio ("Nenhuma automação neste quadro" com os modelos sugeridos), erro com a mensagem do `code`.
- Tela "Integrações" (sugestão `/administracao/integracoes`, ao lado de "Conexões" da 07), com `permission: 'workspace:manage'`: webhooks (criar, segredo exibido uma vez, eventos inscritos, entregas com estado e reenvio) e entradas (criar, endereço e credencial exibidos uma vez, últimas recepções). Estados: carregando, vazio, erro, destino recusado.
- Cartão: a atividade mostra "feito pela automação X".
- Se a 08 já estiver concluída, as telas novas usam o tempo real dela; senão, releem após cada comando e ao voltar para a aba.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: fila do consumidor de automações e DLQ, com regra no barramento pelos eventos assináveis; fila de entregas de webhook e DLQ. SSM `workflow/automation-queue/{url,arn}`, `workflow/webhook-deliveries-queue/{url,arn}`.
- Agendas (P41): agendas do EventBridge Scheduler criadas pelo serviço em tempo de execução, sob a P21 (prefixo `playground-<stage>-workflow-`, role de agenda em L1 publicada em `workflow/scheduler-role/arn`), ou uma agenda fixa de varredura no `serverless.yml`.
- Segredos de webhook e de entrada: criados pelo `workflow` em tempo de execução (P21), nos prefixos `playground/local/workflow/webhooks/<workspace>/` e `playground/local/workflow/inbound/<workspace>/`; a role de quem entrega lê só o prefixo de webhooks.
- `serverless.yml` do `workflow`: Lambda do consumidor de automações (forma conforme a P12), rota pública de entrada na API HTTP do `workflow` com limite de taxa e teto de corpo, e o entregador de webhooks conforme a P40 (no `workflow` ou no `activity-worker`).

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai a tela das regras fixas (`quadro/dialogs/board-rules-field.tsx`) e o que restar de `quadro/model/rules.ts` e do campo `rules` do contrato do quadro, trocados pela tela de automações com modelos. O código das regras já saiu do painel na 01 e na 03; aqui sai do backend a regra fixa que virou modelo de automação, e as barreiras seguem a P39.
- Muda: `apps/frontend/backoffice/AGENTS.md` e os guias que citam as regras do quadro, se citarem.

## Fora de escopo

- Automação que espera (atraso entre ações, aguardar outro evento): é processo, não automação; a automação pode iniciar um processo.
- Automação por workspace, se a P35 ficar com o escopo por quadro.
- Formatos de webhook próprios de provedores (GitHub, Stripe e afins) na entrada: a primeira versão aceita o formato do `workflow`.
- Notificação push ou por aplicativo; a notificação desta entrega é e-mail pelo conector da 07 e, com a 08, aviso no painel.

## Passos

- [ ] 10.1 Resolver com o mantenedor P35 a P41 (e a P30, se ainda aberta). Pronto quando as escolhas estão no Registro.
- [ ] 10.2 Inventário das seis regras fixas: onde estão no backend (01.13, 01.18, 03.17) e no painel, os testes e e2e que cobrem cada uma e o destino (modelo de automação ou política de movimento, P39). Pronto quando a tabela substitui a seção "Retirada do TypeScript" e nenhuma regra ficou sem destino.
- [ ] 10.3 ADR "Automações e integrações": contextos `automation` e `integration`, execução por consumidor de eventos, idempotência, proteção contra laço (P37), quando usar automação e quando usar processo, assinatura dos webhooks (P40), autenticação da entrada (P38 com a P30) e agendas (P41). Pronto quando `Aceito` e no índice `docs/adr/README.md`.
- [ ] 10.4 Dependências: nenhuma nova prevista (CEL é a biblioteca da P08; HMAC pela biblioteca padrão do Java, `javax.crypto.Mac`; cliente do EventBridge Scheduler a conferir no BOM já usado). Apresentar ao mantenedor, com evidência conferida, o que o 10.3 apontar a mais. Pronto quando a escolha está no Registro.
- [ ] 10.5 Esquemas em `packages/contracts`: `automation.executed.v1`, `webhook-event.v1` e as cargas de entrada; os eventos assináveis com esquema público. Pronto quando o `validate` do `contracts` passa com exemplos válidos e inválidos.
- [ ] 10.6 Núcleo `automation`: modelo, validação (gatilho conhecido, condição que compila, ações coerentes com o escopo), modelos pré-definidos. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 10.7 Condição em CEL (P36) pela porta `ExpressionEngine` da 02.6, com as variáveis do evento e do cartão, custo e prazo limitados. Pronto quando os testes cobrem condição verdadeira, falsa e erro de avaliação registrado na execução.
- [ ] 10.8 Rotas de configuração, modelos e teste a seco. Pronto quando `@QuarkusTest` cobre sucesso, `403`, `412` e `422 automation_invalid` por motivo, e o teste a seco não grava nada.
- [ ] 10.9 Infra L2: filas de automações e de entregas, DLQs, regra do barramento e SSM. Pronto quando `plan` e `apply` de `infra-local-data` passam e as filas aparecem no Floci.
- [ ] 10.10 Consumidor de automações: idempotente por `(automationId, eventId)`, ações do quadro como casos de uso internos com `origin=automation` e `causationId`, atividade no cartão. Pronto quando o teste de integração com o Floci move um cartão, entrega o mesmo evento duas vezes e confere um efeito só.
- [ ] 10.11 Proteção contra laço (P37). Pronto quando o teste com duas automações que se disparam uma à outra para no limite, registra `automation_chain_limit` e a automação não reage ao próprio efeito.
- [ ] 10.12 Ações de processo e de saída: iniciar processo com a mesma reserva do início manual (03.8); chamar conector e notificar por e-mail por mensagem à fila de atividade da 07. Pronto quando os testes de integração mostram o processo iniciado uma vez e a mensagem na caixa local do SES do Floci.
- [ ] 10.13 Agendas (P41). Pronto quando, no Floci, uma automação agendada dispara ao menos duas vezes e é removida junto com a automação (depende da prova 00.7).
- [ ] 10.14 Modelos das regras fixas (P39): as reações viram modelos de automação, as barreiras ficam conforme a P39, e a regra fixa equivalente sai do backend. Pronto quando os mesmos casos de teste das regras fixas passam com os modelos.
- [ ] 10.15 Webhooks de saída: inscrição, segredo no Secrets Manager, assinatura (P40), entrega com retentativa limitada, fila de falhas, reenvio com o mesmo identificador e proteção de destino da 07. Pronto quando os testes cobrem assinatura conferida pelo receptor, destino privado recusado, retentativa e reenvio.
- [ ] 10.16 Entrada de sistemas externos (P38): integração, credencial, criação de cartão com mapeamento CEL e entrega de sinal da 06, idempotente pelo identificador do remetente. Pronto quando os testes cobrem credencial inválida, carga inválida, repetição com um cartão só e sinal entregue.
- [ ] 10.17 Segredos: nenhuma resposta (além da criação), log, evento ou histórico contém segredo de webhook ou credencial de entrada. Pronto quando o teste passa valores falsos pelas rotas e confere os logs, como na 07.11.
- [ ] 10.18 Auditoria de permissões das rotas novas: matriz rota por permissão, com teste em cada rota, no mesmo formato da auditoria da 08. Pronto quando a matriz cobre todas as rotas novas do OpenAPI.
- [ ] 10.19 Contrato, implantação e smoke: criar automação, mover cartão e conferir o efeito; webhook a um receptor local; entrada criando cartão. Pronto quando `pnpm nx smoke workflow` passa no Floci.
- [ ] 10.20 BFF: allowlist das rotas de configuração. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 10.21 Painel: tela "Automações" (lista, modelos, editor, teste a seco, histórico), menu, permissão e estados; atividade do cartão com a automação. Pronto quando os testes de unidade cobrem carregando, vazio, erro por campo, sucesso e quem não tem `boards:update`.
- [ ] 10.22 Painel: tela "Integrações" (webhooks com entregas e reenvio; entradas com endereço e credencial exibidos uma vez), menu com `workspace:manage` e estados. Pronto quando os testes de unidade passam.
- [ ] 10.23 Retirada (D2): tela das regras fixas, campo `rules` do contrato e textos que as citam; status dos ADRs afetados. Pronto quando `rg` não acha referência às regras fixas retiradas e `pnpm nx test backoffice` passa.
- [ ] 10.24 E2E (P05) e conferência pela tela, no navegador, com o Floci: criar automação a partir de modelo, mover cartão, ver o efeito e o histórico, laço cortado, webhook recebido por um receptor local com a assinatura conferida, entrada criando cartão. Pronto quando `pnpm nx e2e backoffice-e2e` passa, cada caso foi anotado no Registro e a validação de fechamento passou.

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
pnpm nx deploy activity-worker
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

O `pnpm nx deploy activity-worker` só entra se a P40 levar a entrega dos webhooks para o worker.

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Evento entregue mais de uma vez produz um único efeito de cada automação (mesmo critério de reentrega da entrega 3 da seção 9).
- Duas automações que se disparam uma à outra param no limite, e o corte aparece no histórico.
- O comportamento das seis regras fixas continua disponível, por modelos de automação ou pela política da P39, com os mesmos casos de teste.
- Webhook assinado, retentado e reenviável pela tela; entrada externa cria um cartão só por identificador do remetente.
- Nenhum segredo em resposta, log, evento ou histórico.
- Automações e integrações são configuradas e acompanhadas pela tela, de ponta a ponta, no Floci (rule `frontend-delivery`).

## Riscos e como voltar atrás

- **Tempestade de eventos**: uma automação mal configurada multiplica escritas e custo; a profundidade máxima (P37), a idempotência e o desligamento pela tela limitam o estrago.
- **Sobreposição com processos**: automação que tenta esperar vira processo mal feito; o ADR do 10.3 fixa o critério (reação curta e sem espera é automação; o resto é processo).
- **Rota pública de entrada**: abuso e carga grande; limite de taxa no API Gateway, teto de corpo e credencial por integração, revogável pela tela.
- **SSRF nos webhooks**: a URL é do usuário; mesma proteção de destino do conector HTTP da 07 e revisão pelo agente `security` antes de concluir.
- **Agendas no Floci**: dependem da prova 00.7; se o Scheduler não executar, a alternativa da P41 (varredura periódica) cobre.
- Voltar atrás: automações e webhooks são desligáveis pela tela sem deploy; até o passo 10.23, as regras fixas continuam no backend e a tela antiga no git; depois, `git revert` dos commits da entrega e recriação dos dados locais (beta).

## Decisões pendentes (com recomendação)

- **P35** escopo da automação: (recomendado) por quadro na primeira versão, com `boards:update` para configurar, porque gatilhos e ações citam colunas e tipos de um quadro; o modelo já guarda o escopo para acrescentar o workspace depois. Alternativa: por quadro e por workspace já agora (automação de workspace pede `workspace:manage` e ações que não dependem de coluna).
- **P36** linguagem da condição: (recomendado) CEL do ADR 0019, com a biblioteca da P08, avaliada no consumidor em Java sobre o evento e o cartão; uma linguagem só para processos e automações. Alternativa: filtros declarativos sem linguagem (campo, operador, valor), mais fáceis de montar na tela e menos expressivos.
- **P37** limite da cadeia e proteção contra laço: (recomendado) profundidade máxima 5 no envelope do evento, contada a cada efeito de automação, e nenhuma automação reage a evento produzido por ela mesma. Alternativa: efeito de automação nunca dispara automação nenhuma (mais seguro, mas impede encadear, por exemplo, "pai segue os filhos" depois de "filho herda").
- **P38** autenticação da entrada: (recomendado) alinhada à P30: credencial de cliente do provedor (fluxo de credenciais de cliente) com escopo por workspace, validada pelo mesmo `quarkus-oidc`, e chave de integração com assinatura HMAC só para remetentes que não falam OAuth, por ADR. Alternativa: só a chave de integração com HMAC (mais simples, fora do provedor de identidade e com rotação própria).
- **P39** as seis regras fixas: (recomendado) as três reações (`parentFollowsChildren`, `processEndMovesCard`, `childInherits`) viram modelos de automação; as três barreiras (`parentWaitsChildren`, `doneWaitsProcess`, `doneWaitsBlockers`) ficam como políticas de movimento do quadro, conferidas na transação do movimento e configuradas na mesma tela, porque uma automação assíncrona não impede um movimento já gravado. Quadros existentes: sem migrador, dados locais recriados (beta), e os modelos aparecem sugeridos no quadro novo. Alternativa: migrador idempotente que transforma as regras ligadas em automações e políticas.
- **P40** entrega dos webhooks: (recomendado) pelo conector HTTP do `activity-worker` (07), com fila própria, reaproveitando a proteção de destino e o limite por destino (P28), e assinatura no formato da especificação Standard Webhooks (v1.3.0): HMAC-SHA256 sobre `msg_id.timestamp.payload`, nos cabeçalhos `webhook-id`, `webhook-timestamp` e `webhook-signature`, para que o receptor confira com qualquer biblioteca da especificação; implementada sem dependência nova (HMAC da biblioteca padrão), ou com a biblioteca Go da especificação, apresentada antes como dependência nova. Alternativa: entregador em Java no `workflow` (uma linguagem a menos na entrega, mas a proteção de destino escrita duas vezes).
- **P41** agendas: (recomendado) uma agenda do EventBridge Scheduler por automação agendada, criada e removida pelo `workflow` em tempo de execução sob a P21. Alternativa: uma agenda fixa de varredura por minuto que dispara as automações vencidas (menos recursos criados pela aplicação, precisão de um minuto e uma leitura a cada minuto).
- **Candidatas da pesquisa** (`pesquisa-open-source.md`; levantadas em 01/12/2026, não reconferidas): a automação continua **mecânica própria**, porque nenhuma plataforma de automação pode ser embutida num produto oferecido a terceiros: n8n (Sustainable Use License), Windmill (AGPL-3.0 mais código proprietário) e o embed do Activepieces (plano Enterprise) saem por licença. Activepieces e Kestra ficam como referência de modelo (gatilho, condição, ações, catálogo). A assinatura dos webhooks segue o formato Standard Webhooks (P40). Para o catálogo de ações que chamam sistemas externos, Camel Quarkus e Kamelets entram pela P51 (07), com a mesma prova e a mesma tensão com a D1; Camel fora de Lambda seria exceção ao guardrail, a justificar pelos seis itens do [ADR 0025](../../docs/adr/0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: candidatas da pesquisa anotadas (automação própria, plataformas fora por licença, Standard Webhooks na P40, Camel e Kamelets pela P51); nenhum passo mudou.
