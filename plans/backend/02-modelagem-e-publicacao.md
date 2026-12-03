# 02. Modelagem e publicação

Estado: não iniciada | Depende de: 00 | Itens do levantamento: 5 (catálogo de nós), 7 (simulação, comparação, rascunhos, versões), 9 (validação da chamada a subprocesso)

## Objetivo

A definição de processo passa a viver no `workflow`: rascunho com revisão (objeto imutável no S3 e ponteiro condicional), catálogo de nós (`GET /v1/node-types`), validação com erros por nó (`422`), simulação no servidor com atividades trocadas por resultados controlados, comparação de revisões e publicação assíncrona (`202`) que compila o grafo para Amazon States Language e cria uma versão imutável da máquina de estado. O editor do painel continua desenhando o grafo, mas valida, simula, compara e publica pela API. Ao fim, o `backoffice-mock` e o modo `localStorage` saem do repositório (P20).

## Estado atual (com evidência: caminho de arquivo)

- Tipos de nó: 18 fixos no código (`apps/frontend/backoffice/src/app/(painel)/processos/model/blocks.ts`: `start`, `task`, `human-task`, `approval`, `automated-task`, `send-message`, `wait-event`, `timer`, `decision`, `merge`, `inclusive-split`, `inclusive-join`, `parallel-split`, `parallel-join`, `exception`, `subprocess`, `end`, `annotation`).
- Validação no navegador: `processos/model/validation.ts`, `validation-graph.ts`, `validation-nodes.ts`, `validation-data.ts`, `validation-fields.ts`, `validation-pairs.ts`, `validation-rule.ts`, `validation-step-fields.ts`; chamada a subprocesso em `subprocess-call.ts` (versão publicada fixa, até 5 níveis).
- Compilação para o roteiro do motor do navegador: `processos/model/plan-compile.ts` e `shared/process/plan.ts`, `plan-parse.ts`.
- Simulação com o motor real sem gravar: `processos/simulation-dialog.tsx`, `simulation-step.tsx` sobre `shared/process/engine*.ts`.
- Comparação: `processos/model/revision-diff.ts`, `processos/revision-compare.tsx`. Publicação: `processos/publication.ts`, `use-publish.ts`, `publish-controls.tsx`.
- Expressões CEL: porta `ExpressionEngine` (`shared/process/expression.ts`), adaptador `@bufbuild/cel` (`shared/process/cel-expressions.ts`), dialeto no ADR 0019.
- Persistência: documento inteiro `ProcessDefinitionDocument` com `If-Match` (`shared/api/process-definitions-api.ts`, `shared/process/catalog-http-store.ts`, ADR 0018) ou `localStorage` (`shared/process/catalog-store.ts`, `processos/draft-store.ts`).
- Não há histórico de rascunhos nem rotas de validação, simulação e versões em backend (item 7).
- Permissões no catálogo: `processes:read`, `processes:create`, `processes:update`; não há permissão de publicação (proposta, seção 8: "Quem tem permissão de publicação ativa versões").

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Contexto `process` do `workflow-core`.

- Modelo: `ProcessDefinition`; `Draft` com `DraftRevision` (objeto imutável por revisão); `Graph` (nós com ID estável, tipo, portas, configuração e esquemas; ligações; metadados de apresentação separados, proposta seção 4); `NodeType` versionado (portas, esquema de configuração); `ValidationIssue` (`nodeId` ou `edgeId`, campo, motivo, correção aplicável); `ProcessVersion` imutável (grafo, hash, ASL, ARN da versão da máquina, manifesto de atividades, estado `publicando`, `publicada`, `desativada`); `Simulation`; `RevisionDiff`.
- Portas: `Definitions`, `DraftDocuments` (S3), `Versions`, `ExpressionEngine` (CEL, P08), `StateMachines` (criar, atualizar, validar e publicar versão), `Clock`, `Ids`. O compilador e o simulador são puros no núcleo (sem I/O).
- Rotas:

| Rota                                                                                                  | Permissão                            | Retorno e erros                                                                    |
| ----------------------------------------------------------------------------------------------------- | ------------------------------------ | ---------------------------------------------------------------------------------- |
| `GET`, `POST /v1/workspaces/{ws}/processes`                                                           | `processes:read`, `processes:create` | lista paginada; `201`                                                              |
| `GET /v1/processes/{id}`, `POST /v1/processes/{id}/archive`                                           | `processes:read`, `processes:update` | `404`, `409`                                                                       |
| `GET`, `PUT /v1/processes/{id}/draft`; `GET /v1/processes/{id}/draft/revisions`                       | `processes:read`, `processes:update` | `412` com a revisão corrente, `428`                                                |
| `GET /v1/node-types`                                                                                  | autenticado                          | catálogo com portas e esquemas                                                     |
| `POST /v1/processes/{id}/validations`                                                                 | `processes:read`                     | `200` com `issues` (vazia quando válido)                                           |
| `POST /v1/processes/{id}/simulations`                                                                 | `processes:read`                     | caminho, regra escolhida em cada decisão, tarefas, efeitos previstos, erros por nó |
| `GET /v1/processes/{id}/comparisons?from=&to=`                                                        | `processes:read`                     | diferenças por nó, ligação e campo                                                 |
| `POST /v1/processes/{id}/versions`                                                                    | `processes:publish` (P14)            | `202` com `Location` da operação; `422 invalid_graph` com `issues`                 |
| `GET /v1/processes/{id}/versions`, `GET .../versions/{version}`, `GET .../publications/{operationId}` | `processes:read`                     | grafo exato da versão; estado da publicação                                        |
| `POST /v1/processes/{id}/versions/{version}/deactivation`                                             | `processes:publish`                  | versão fica fora de novos inícios                                                  |

- A publicação usa `Idempotency-Key` e o `revisionId` do motor (proposta, seção 4).

### BFF (rotas, allowlist, o que repassa)

- Allowlist de `/panel-api/v1/processes*` e `/panel-api/v1/node-types`, com `If-Match`, `Idempotency-Key`, `ETag` e `Location`.
- Saem as rotas `/process-definitions` e `/process-definitions/{id}`; o primeiro destino (`PANEL_API_BASE_URL`, o mock) deixa de existir (P20).

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- Telas existentes: `/processos` (editor e catálogo) e o diálogo de simulação, a comparação e os controles de publicação.
- Menu "Processos" e "Editor" com `permission: 'processes:read'`; publicar só com `processes:publish`; barreira por permissão na rota.
- Estados: carregando o catálogo e o rascunho; vazio ("Nenhum processo neste espaço"); erro com a mensagem do `code`; validação mostrada por nó no canvas a partir das `issues`; publicação em andamento ("Publicando...") com acompanhamento da operação até `publicada` ou falha.
- A paleta lê `GET /v1/node-types` (rótulo e ícone continuam no painel).

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L2: bucket de documentos (se a 01 não o criou), SSM `workflow/documents-bucket/{name,arn}`.
- L1 (IAM base): role de execução das máquinas de estado, com permissão de enviar às filas e invocar as Lambdas que a 03 cria (ARNs lidos do SSM quando existirem). SSM `workflow/state-machine-role/arn`.
- Máquinas de estado e versões: criadas pelo serviço em tempo de execução (P21), com prefixo `playground-local-workflow-`.
- `serverless.yml`: permissões `states:CreateStateMachine`, `UpdateStateMachine`, `PublishStateMachineVersion`, `ValidateStateMachineDefinition`, `DescribeStateMachine` restritas ao prefixo, `iam:PassRole` só na role acima, e S3 no bucket.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Sai: `processos/model/validation*.ts`, `revision-diff.ts`, a validação de `subprocess-call.ts`; a simulação pelo motor do navegador em `simulation-dialog.tsx`; `shared/process/catalog-store.ts`, `catalog-http-store.ts`, `definitions-api-fake.ts`, `processos/draft-store.ts`, `catalog-draft-store.ts`; `shared/api/process-definitions-api.ts`, `document-resource.ts` e o `ProcessDefinitionDocument` de `shared/api/contract.ts`; a flag `NEXT_PUBLIC_PANEL_API` e `appConfig.panelApiEnabled`; o `apps/frontend/backoffice-mock` inteiro e `apps/frontend/backoffice-e2e/src/support/panel-api-relay.ts` (P20).
- Fica até a 03 (execução no navegador, P06 e P07): `plan-compile.ts`, `shared/process/plan.ts`, `plan-parse.ts`, `engine*.ts`, `expression.ts`, `cel-expressions.ts`. O motor do navegador passa a ler o grafo da versão publicada pela API (`GET /v1/processes/{id}/versions/{version}`) e a compilá-lo localmente até a 03.
- Fica no painel (apresentação): canvas, React Flow (ADR 0016), arranjo e geometria, edição local do grafo, área de transferência, histórico de desfazer.

## Fora de escopo

- Executar a versão publicada (03): aqui a ASL é validada e publicada, e o teste de equivalência a executa só no Floci, sem quadro.
- Conectores e atividades de catálogo com credenciais (07).
- Iteração por coleção e laço com limite no editor (05).

## Passos

- [ ] 02.1 Resolver com o mantenedor P08, P14, P21 e P24 (e a P10, se não resolvida na 00). Pronto quando as escolhas estão no Registro e nos ADRs.
- [ ] 02.2 Inventário de `processos/model` e `shared/process`: destino de cada arquivo (backend, painel, fica até a 03) e o teste que cobre o comportamento hoje. Pronto quando a seção "Retirada do TypeScript" virou tabela sem arquivo sem destino.
- [ ] 02.3 Apresentar as dependências novas com evidência conferida: biblioteca CEL (P08); cliente do Step Functions (conferir se o `quarkus-amazon-services-bom`, já usado no `access`, tem extensão para Step Functions e S3; senão, o módulo do AWS SDK for Java v2 de cada serviço). Pronto quando a escolha está no Registro; a adoção entra com os locks e o `gradle/verification-metadata.xml` (rule `services-java`).
- [ ] 02.4 `access`: acrescentar `processes:publish` e `executions:manage` ao catálogo (P14), com o papel `Administrador` recebendo as duas; rótulos na tela de papéis do painel. Pronto quando os testes do `access` e da tela de papéis passam e o `access` está implantado no Floci.
- [ ] 02.5 Núcleo: `Graph`, `NodeType` (18 tipos com portas e esquema de configuração), `ProcessDefinition`, `Draft`, `ProcessVersion`. Pronto quando `pnpm nx test workflow-core` passa com cobertura acima de 90%.
- [ ] 02.6 CEL: porta `ExpressionEngine`, adaptador com a biblioteca escolhida, regras do dialeto do ADR 0019 (grupos `etapas` e `entrada`, inteiro escrito tratado como decimal, data como texto). Casos de conformidade em JSON em `packages/contracts` rodados pelo Vitest (adaptador `@bufbuild/cel`) e pelo JUnit. Pronto quando os mesmos casos passam nas duas linguagens.
- [ ] 02.7 Validação: regras de `validation*.ts` e de `subprocess-call.ts` reescritas no núcleo, com `ValidationIssue` por nó ou ligação, incluindo salto entre ramos de um bloco paralelo (proposta, seção 4). Pronto quando cada regra tem teste, e os grafos de exemplo do painel (`processos/model/sample-process.ts`, `test-graph.ts`) dão as mesmas `issues` no Java e no TypeScript (tabela de equivalência no teste).
- [ ] 02.8 Persistência do rascunho: objeto imutável por revisão no S3 e ponteiro atualizado com condição no DynamoDB; histórico de revisões. Pronto quando o teste de integração com o Floci grava duas revisões, recusa a terceira com revisão velha e lista o histórico.
- [ ] 02.9 Rotas de definição e rascunho (tabela acima). Pronto quando `@QuarkusTest` cobre sucesso, `403`, `404`, `412` e `428`.
- [ ] 02.10 `GET /v1/node-types`. Pronto quando o teste fixa o catálogo e o esquema de cada tipo.
- [ ] 02.11 Simulador (P24) no núcleo: caminho com dados de exemplo, regra que escolheu cada saída, tarefas, efeitos previstos e erros por nó; rota de simulação. Pronto quando os testes cobrem decisão, decisão inclusiva, paralelo, subprocesso e regra que não decide (ADR 0019: a escolha fica com uma pessoa).
- [ ] 02.12 Comparação de revisões. Pronto quando o teste cobre nó acrescentado, removido, alterado e ligação trocada.
- [ ] 02.13 Compilador para ASL dos 18 tipos (P07), com a semântica atual: tarefas, aprovação, atividades automáticas, mensagem, temporizador e espera por evento como callback `.waitForTaskToken`; decisão por avaliação CEL (P09) seguida de `Choice`; paralelo e inclusivo com `Parallel`; subprocesso como cópia congelada embutida; anotação ignorada. Tabela "tipo de nó para estados ASL" no `README.md` do `workflow`. Pronto quando testes de arquivo esperado (golden) cobrem cada tipo e combinações.
- [ ] 02.14 Infra: role de execução das máquinas em L1 e SSM. Pronto quando `pnpm nx run infra-local-platform:plan` e `apply` passam e `pnpm nx run infra-local-platform:smoke` continua passando.
- [ ] 02.15 Adaptador `StateMachines`: `ValidateStateMachineDefinition` antes de publicar; criar ou atualizar a máquina do processo e `PublishStateMachineVersion` com `revisionId`. Pronto quando o teste de integração publica duas versões no Floci e lê os dois ARNs.
- [ ] 02.16 Publicação: operação idempotente com estado `publicando` até a versão e o manifesto confirmados, `202` com `Location`, consulta da operação, desativação. Pronto quando os testes cobrem repetição com a mesma chave, publicação concorrente e falha do motor.
- [ ] 02.17 Equivalência entre simulador e ASL: um conjunto de grafos de exemplo é executado no Floci com as tarefas respondidas por um script de teste conforme a simulação, e o caminho é comparado. Pronto quando o teste de integração passa para todos os grafos do conjunto.
- [ ] 02.18 Contrato e implantação: `openapi/openapi.yaml` regenerado, esquemas novos em `packages/contracts`, `pnpm nx deploy workflow`, smoke ampliado (criar, salvar rascunho, validar, publicar). Pronto quando o smoke passa no Floci.
- [ ] 02.19 BFF: allowlist das rotas de processo e retirada das rotas `/process-definitions` e do destino do mock. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 02.20 Painel: cliente de processos em `src/shared/api`; editor salvando com `If-Match`, validação, simulação e comparação pela API; paleta pelo catálogo; publicação acompanhada; o motor do navegador lendo a versão publicada pela API. Pronto quando os testes de unidade de `processos` passam com o cliente simulado na porta.
- [ ] 02.21 Painel: `permission` nos itens "Processos", "Editor"; botão de publicar só com `processes:publish`; barreira na rota. Pronto quando os testes cobrem quem tem e quem não tem cada permissão.
- [ ] 02.22 Retirada (D2) dos arquivos marcados no inventário e, com a 01 concluída, da flag `NEXT_PUBLIC_PANEL_API` e do texto "os dois modos" em `apps/frontend/backoffice/AGENTS.md`; atualizar `docs/guides/backoffice-api.md` e o status do ADR 0018 (substituído pelo ADR de contratos da 00). Pronto quando `rg 'NEXT_PUBLIC_PANEL_API|panelApiEnabled'` não acha nada fora do histórico e `pnpm nx test backoffice` passa.
- [ ] 02.23 Retirada do mock (P20), só com a 01 concluída (se a 02 terminar antes, este passo vai para o fim da 01): `apps/frontend/backoffice-mock` e o `panel-api-relay` com `trash`, jobs do CI que sobem o mock (`.github/workflows/ci.yml` e `release.yml`), a menção ao mock no `AGENTS.md` da raiz e no `docs/README.md`; e2e conforme a P05. Pronto quando `bash tools/lint-actions.sh` passa, `pnpm nx show projects` não lista `backoffice-mock` e `pnpm nx e2e backoffice-e2e` passa.
- [ ] 02.24 Conferência pela tela, no navegador, com o Floci: criar processo, editar, ver erro por nó, simular com dados de exemplo, comparar duas revisões, publicar e ver a versão; abrir sem `processes:read`; tentar publicar sem `processes:publish`. Pronto quando cada caso foi visto e anotado no Registro, e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow-core:test :workflow-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :workflow:test :workflow:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p workflow workflow-core access access-core'
~/.claude/bin/heavy-run 'pnpm format:check'
~/.claude/bin/heavy-run 'pnpm nx sync:check'
bash tools/lint-actions.sh
node tools/ai/check-instructions.mjs
pnpm nx run infra-local:local:provision
pnpm nx deploy access
pnpm nx deploy workflow
pnpm nx smoke workflow
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Parte "modelar e publicar uma versão com tarefa humana" da entrega 1 (seção 9), sem a execução.
- Dois editores que salvam a mesma revisão do rascunho recebem um sucesso e um conflito recuperável (seção 9, entrega 3).
- Um grafo inválido devolve `422` com os erros por nó e o editor os mostra no canvas (proposta, seção 6).
- A versão publicada é imutável: publicar outra não altera o ARN nem o grafo da anterior.
- Nenhuma validação, simulação ou comparação roda mais no navegador; o mock e o `localStorage` não existem mais.

## Riscos e como voltar atrás

- **Duas semânticas** (simulador e ASL) podem divergir: o teste 02.17 é a defesa; a alternativa da P24 elimina o risco ao custo de latência.
- **Paridade das regras de validação** com o painel: a tabela de equivalência de 02.7 compara os dois lados enquanto o TypeScript existe.
- **Contrato da ASL com os adaptadores da 03** (formato da mensagem de tarefa, ARNs): definido aqui como esquema em `packages/contracts`; se a 03 precisar mudar, a versão do esquema sobe e as versões publicadas antes são republicadas (dados locais são descartáveis).
- Voltar atrás: `git revert` dos commits; máquinas de estado `playground-local-workflow-*` apagadas no Floci pelo prefixo.

## Decisões pendentes (com recomendação)

- **P48** motor de execução (decidido na 00): esta entrega foi escrita para o Step Functions (compilador para ASL em 02.13, adaptador `StateMachines` em 02.15, equivalência contra a ASL em 02.17). O destino do compilador depende da P48: ASL (Step Functions), BPMN XML (Operaton), com `bpmn-moddle` 10.3.1 (MIT, só lê e grava XML BPMN) como apoio se a geração ou a importação e exportação pedirem, ou nenhum artefato compilado, com o grafo interpretado por um workflow genérico (Temporal). Se a P48 não for o Step Functions, o primeiro passo da entrega é revisar 02.13 a 02.17 e a seção de infra conforme o ADR do motor (00.11), sem mudar o resto. A simulação por interpretador Java (P24) vale em qualquer motor.
- **P08** CEL em Java: (recomendado pela pesquisa de 01/12/2026, `pesquisa-open-source.md`) `dev.cel:cel` 0.15.0 (Apache-2.0, implementação de referência, repositório agora na organização `cel-expr`); alternativa `org.projectnessie.cel` 0.8.0. No Go (se a 07 ou a 10 precisarem), `cel.dev/cel-go` v0.33.4, com `CostLimit`; no painel, o `@bufbuild/cel` 0.6.2 que já está no catálogo. Versões levantadas por pesquisa, não reconferidas: conferir no 02.3 antes de adotar.
- **P14** permissões novas: (recomendado) `processes:publish` (publicar e desativar versões) e `executions:manage` (cancelar, pausar, intervir; usada na 03 e na 06). Alternativa: reaproveitar `processes:update` para publicar (perde a separação que a proposta, seção 8, pede).
- **P21**: ver 00.
- **P24** simulação: (recomendado, vale em qualquer motor da P48) interpretador do grafo em Java, puro, no núcleo, com teste de equivalência contra a ASL executada no Floci (02.17; com outro motor, contra a definição executada nele). Rápido, sem custo de transição, testável sem I/O. Alternativa: executar a ASL compilada no motor com um adaptador de simulação que responde as tarefas; uma semântica só, porém mais lenta, com custo por transição na AWS e dependente do motor para uma prévia.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: pesquisa de projetos open source anotada: P48 (motor, decidido na 00) muda o destino do compilador e a equivalência; P08 com a recomendação da pesquisa; P24 vale em qualquer motor; nenhum passo mudou.
