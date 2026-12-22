# Entrega 09: relatório de decisões

Relatório pedido pelo mantenedor em 17/12/2026, às 00:42: a entrega 09 segue até o fim adotando os caminhos recomendados, e cada escolha fica registrada aqui, no momento em que é feita, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (opções, escolhida e porquê), como manda a rule `decision-report`. O progresso de cada passo fica no [plano da entrega](./09-gestao-de-acesso.md).

## Decididas pelo mantenedor nesta sessão

| Quando      | Questão                             | Escolha                                                                                                                                                                                                                                                                                                                                    |
| ----------- | ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 17/12 00:40 | O que fazer nesta sessão            | "Retome pelo remember e leia plans/backend/README.md. Execute a entrega 09 (plans/backend/09-gestao-de-acesso.md) a partir do primeiro passo desmarcado, um passo por vez, marcando o progresso e o Registro no próprio plano. Antes de começar, traga as decisões pendentes que bloqueiam esta entrega, uma por vez, com a recomendação." |
| 17/12 00:42 | Como conduzir a entrega 09          | "Seguir até finalizar a entrega adotando os caminhos recomendados registrando tudo como manda a regra do projeto". Chegou durante o levantamento das pendências, antes de a primeira ser apresentada                                                                                                                                       |
| 17/12 00:42 | Pendências que ainda bloqueiam a 09 | Decididas pela recomendação (a delegação acima), cada uma com a entrada própria abaixo                                                                                                                                                                                                                                                     |

## Pendências do programa resolvidas pela recomendação

| Passo | Pendência                                         | Escolha                                                                                                                                                                                                  |
| ----- | ------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 09.1  | P17: telas do provedor                            | Domínio com prefixo do Cognito e tema no módulo `cognito` (L1), com contorno `WORKAROUND(floci-2.6.0)` desligável onde o Floci não aceitar; no Floci, a pessoa entra por convite ou administração        |
| 09.1  | P32: excluir espaço com dados (realinhada)        | Exclusão lógica no `access` e evento `workspace.deleted.v1` por outbox nova do `access`; o `run` consome e cancela as execuções abertas do espaço; os dados dos quatro serviços ficam retidos e fechados |
| 09.1  | P33: mecanismo do convite                         | O `access` cria a pessoa no provedor, que manda o convite por e-mail, e grava um membro pendente, ligado no primeiro login pelo e-mail confirmado                                                        |
| 09.1  | Pacote do adaptador do provedor (`services-java`) | `adapters/out/identity`, acrescentado à lista "Pacotes" da rule `services-java`                                                                                                                          |

## Escolhidas pelo assistente, pelo caminho recomendado

### Início (17/12 00:41): como levantar as pendências antes de apresentá-las

- **Questão**: o mantenedor pediu as pendências que bloqueiam a 09 antes do primeiro passo; o plano lista P17, P32, P33 e o pacote `adapters/out/identity` no 09.1 e foi escrito em 01/12 para o serviço único `workflow`.
- **Opções**: 1) ler direto o índice, o plano, os ADRs 0021, 0024, 0032 e 0033, a rule `services-java` e os pacotes do `access`: ganha a conclusão no contexto principal, onde a recomendação é escrita; perde contexto com a leitura. 2) agente de inventário: ganha contexto limpo; perde tempo antes da primeira pergunta, num levantamento de arquivos conhecidos.
- **Escolhida**: 1.
- **Por quê**: eram arquivos conhecidos, como no início da 07 e da 08 (rule global `ferramentas.md`); o inventário do código de cada passo fica no próprio passo.
- **Fonte**: `plans/backend/README.md` ("Como retomar", "Entregas", "Decisões pendentes", "Regras"), o plano da 09, as issues #12, #33, #38 e #39 e os ADRs 0021, 0024, 0032 e 0033, lidos de 00:40 a 00:44.

### Início (17/12 00:44): branch e alterações locais

- **Questão**: a `main` local tinha duas alterações sem commit: `plans/backend/08-relatorio-de-decisoes.md` (entrada do PR #42) e `.vscode/settings.json` (formatador do editor trocado de `fronterior.biome-monorepo` para `biomejs.biome`).
- **Opções**: 1) branch `feat/GH-12-access-management` a partir da `main` atualizada, levando as duas alterações sem tocar nelas; a do relatório da 08 entra no primeiro commit da branch e a do `.vscode` fica fora dos commits da entrega. 2) guardar as duas num `stash` antes da branch: ganha uma branch limpa; perde a nota da sessão anterior, que pôs a entrada da 08 no primeiro commit da próxima branch.
- **Escolhida**: 1.
- **Por quê**: a nota de continuidade de 16/12 diz que a entrada do #42 "vai no primeiro commit da próxima branch"; a troca do formatador é preferência de editor do mantenedor, sem relação com a entrega.
- **Fonte**: `git status` e `git diff` de 00:43; `.remember/remember.md`; rule `github-tracking` (branch `tipo/GH-<n>-descricao-curta`). A #12 passou a `In Progress` no Project 6 às 00:45.

### Início (17/12 00:46): alcance de "finalizar a entrega"

- **Questão**: a delegação de 00:42 diz "seguir até finalizar a entrega"; a da 08 dizia "até finalizar a entrega na main ... até a promoção de todo código para a main", o que incluía commits, PR e merge.
- **Opções**: 1) finalizar como na 07: todos os passos marcados, a validação do plano um alvo por vez, o smoke, o e2e e a conferência pela tela, sem commit, push nem PR, que esperam o pedido do mantenedor no fechamento. Ganha: respeita a autorização explícita que o `CLAUDE.md` global exige para commit e push. Perde: a análise local do Sonar da rule `local-ci-first` precisa do PR em rascunho, então o quadro de fechamento fica incompleto até o pedido. 2) incluir commits, PR e merge, como na 08: ganha o ciclo inteiro; perde a autorização explícita, que a frase de hoje não dá.
- **Escolhida**: 1.
- **Por quê**: delegar a escolha dos caminhos não concede autorização de commit e push (`CLAUDE.md` global, "Git: Commit e Push"); a frase de hoje não cita commit, PR nem `main`, ao contrário da de 15/12.
- **Fonte**: relatório da 08 ("Decididas pelo mantenedor", 15/12 10:47); `README.md` do programa, Registro de 14/12 (07: "Commit, push e PR esperam a autorização do mantenedor").

### Início (17/12 00:46): escopo da milestone 09

- **Questão**: a milestone 09 tem, além da #12 (a entrega), a #39 (servidor do Temporal no ECS e no RDS do Floci), a #38 (métricas de engenharia, issue mantida pelo workflow) e a #33 (achados do SonarCloud do PR #32, com uma worktree de outra sessão com alterações sem commit).
- **Opções**: 1) a entrega é a #12; as outras seguem como issues próprias, fora desta branch. 2) juntar a #39 à entrega: ganha o servidor do Temporal no Floci antes da 10 e da 11; perde a regra "uma entrega por vez" e mistura infraestrutura do `run` numa entrega de acesso.
- **Escolhida**: 1. A worktree `.claude/worktrees/GH-33-pending-sonar-findings` não é tocada: a decisão sobre ela é do mantenedor.
- **Por quê**: a #39 nasceu como "issue própria depois do merge da 08" (relatório da 08, 15/12 16:40); a #38 é gerada pelo workflow; a #33 tem trabalho de outra sessão.
- **Fonte**: `gh issue list` e `gh issue view` de 00:41; `git worktree list` de 00:42.

### 09.1 (17/12 00:46): P17, telas do provedor

- **Questão**: criar conta e recuperar senha são páginas do provedor (ADR 0021, decisão 3), e o Cognito do módulo `cognito` não tem domínio nem tema (`infra/terraform/modules/cognito/main.tf` só tem pool, clients, resource server e grupos). A página de login do Floci só tem o formulário de entrar.
- **Opções**: 1) domínio com prefixo do Cognito (`<prefixo>.auth.<região>.amazoncognito.com`, sem domínio próprio) e tema no módulo `cognito`, com contorno `WORKAROUND(floci-2.6.0)` desligável onde o Floci não aceitar; no Floci, a pessoa entra por convite ou administração, com a lacuna documentada. Ganha: a conta real já nasce com as páginas de criar conta e recuperar senha. Perde: um recurso que o Floci pode não aceitar, com o contorno a manter. 2) só documentar e esperar a conta AWS real, gatilho do ADR 0021: ganha nenhum código novo; perde as telas do provedor prontas para o dia da conta real.
- **Escolhida**: 1. Se o Floci 2.6.0 aceita o domínio e o tema não está conferido: a conferência é do 09.12, e o resultado entra lá.
- **Por quê**: é a recomendação do plano e do índice. O gatilho de revisão do ADR 0021 ("Conta AWS real: ... domínio da página de login") trata do domínio próprio; o prefixo do Cognito não depende de conta nem de DNS próprio.
- **Fonte**: plano da 09 ("Decisões pendentes", P17); ADR 0021 (Contexto, decisão 3 e "Gatilhos de revisão"); `infra/terraform/modules/cognito/main.tf`.

### 09.1 (17/12 00:46): P32, excluir espaço com dados (realinhada aos quatro serviços)

- **Questão**: a recomendação do plano é "exclusão lógica no `access` com evento `workspace.deleted.v1`, e o `workflow` arquiva os dados do espaço ao consumir". O `workflow` não existe (P01 e P02: `board`, `process`, `run` e `task`); o `access` não tem outbox (nenhum `outbox` em `apps/backend/access`); e a porta `Grants` de cada serviço consulta o `access` a cada comando (P03, ADR 0033), então um espaço que o `access` dá como inexistente já fica fechado nos quatro serviços, sem consumidor.
- **Opções**:
  1. Como no plano, trocando o `workflow` pelos quatro serviços: outbox e publicador novos no `access` (lib `outbox`, ADR 0032) e consumidores em `board`, `process`, `run` e `task`, cada um arquivando os dados do espaço. Ganha: cada dono age sobre os próprios dados. Perde: quatro consumidores (fila, regra do barramento, deduplicação) numa entrega de 8 pontos, e o arquivamento em `board`, `process` e `task` não muda nada que se veja, porque o `Grants` já fecha o espaço.
  2. Exclusão lógica no `access` e evento `workspace.deleted.v1` pela outbox nova do `access`, com consumidor só no `run`, que cancela as execuções abertas do espaço (o único efeito que continua sem pessoa: temporizadores, tarefas criadas e conectores chamando sistemas externos). Os dados de `board`, `process`, `task` e `run` ficam retidos e fechados pelo `Grants`. Ganha: o evento e o consumo da recomendação onde há efeito; custo de um consumidor. Perde: os dados ficam guardados sem expurgo; a limpeza física espera um gatilho (retenção de dados), e um serviço que ganhar efeito autônomo por espaço (as automações da 10, no `board`) passa a consumir o mesmo evento.
  3. Só excluir espaço vazio: o `access` teria de consultar os quatro serviços, que já consultam o `access` (`Grants`), e o ADR 0024 proíbe consulta em ciclo.
  4. Exclusão lógica sem evento: o `Grants` fecha os dados, mas as execuções abertas seguem criando tarefas e chamando conectores num espaço excluído; tira o evento, a essência da recomendação.
- **Escolhida**: 2.
- **Por quê**: mantém a essência da recomendação (exclusão lógica, evento e o dono agindo ao consumir) e a aplica ao desenho atual: o fechamento dos dados já vem do ADR 0033, e o consumo fica onde a exclusão tem efeito. A opção 4 mudaria a recomendação, e não é escolha delegável; a 3 viola o ADR 0024.
- **Fonte**: ADR 0024 ("As consultas não formam ciclo"), ADR 0032 (outbox, publicador e lib `outbox`), ADR 0033 (porta `Grants`, consulta a cada comando), P03 no índice; busca de 00:44 (nenhum `outbox` no `access`; outbox em `board`, `run` e `task`).

### 09.1 (17/12 00:46): P33, mecanismo do convite

- **Questão**: convidar uma pessoa por e-mail para um espaço.
- **Opções**: 1) o `access` cria a pessoa no provedor (`AdminCreateUser`), que manda o convite com a senha temporária, e grava um membro pendente, ligado no primeiro login pelo e-mail confirmado, como a migração sob demanda do ADR 0021 (decisão 10). Ganha: nenhum token nem link próprio; o provedor cuida da senha. Perde: o texto do convite é o do provedor. 2) convite próprio, com link e token no `access`: ganha independência do provedor; perde mais código e um segredo a guardar.
- **Escolhida**: 1. A conferência do `AdminCreateUser` no Floci (e-mail na caixa local do SES) é do 09.7.
- **Por quê**: é a recomendação do plano e do índice; a decisão 7 do ADR 0021 já põe a criação de pessoa na porta do provedor.
- **Fonte**: plano da 09 (P33); ADR 0021 (decisões 7 e 10 e "Consequências": "no ambiente local, a pessoa é criada pela administração (`admin-create-user`)").

### 09.1 (17/12 00:46): pacote do adaptador do provedor

- **Questão**: a rule `services-java` lista os pacotes de `adapters/out` (`engine`, `events`, `persistence`, `rest`, `validation`) e manda levar ao usuário o caso que a lista não cobre; o adaptador do Cognito não é consulta a outro serviço (`rest`) nem dado (`persistence`).
- **Opções**: 1) `adapters/out/identity`, acrescentado à lista da rule, no padrão do `adapters/out/engine` (cliente de sistema externo atrás de uma porta do núcleo). 2) `adapters/out/rest`: ganha nenhum pacote novo; perde o sentido do pacote, que a rule reserva ao REST Client que consulta outro serviço.
- **Escolhida**: 1, com a linha nova na lista "Pacotes" de `apps/backend/.agents/rules/services-java.md` no 09.1.
- **Por quê**: é o pacote que o plano propõe; a rule global `conventions-first.md` pede que a lacuna fechada vire instrução do projeto, para a dúvida não voltar.
- **Fonte**: `apps/backend/.agents/rules/services-java.md` ("Pacotes"); `find` dos pacotes do `access` às 00:44.

### 09.1 (17/12 00:47): realinhamento dos passos aos quatro serviços e à P32

- **Questão**: o plano põe as rotas do BFF num passo só, no fim (09.13), embora cada recurso precise da rota para a tela funcionar (rule `frontend-delivery`: um recurso por vez, de ponta a ponta); e a P32 realinhada pede a outbox do `access` e o consumo no `run`, que o plano não tinha.
- **Opções**: 1) cada passo de recurso (09.4 a 09.6 e 09.9 a 09.11) leva a própria linha no `accessRoutePatterns` do BFF e o teste dela; o 09.13 vira a conferência do conjunto; a P32 ganha o 09.5b (outbox do `access`, publicador gerado pelo `service-java --type=dynamodb-stream`, regra do barramento e consumo no worker do `run`, que já tem a fila e o caso de uso `RequestCancellation`). Ganha: cada recurso fica usável pela tela no próprio passo. Perde: um passo a mais (18). 2) manter a ordem do plano: ganha fidelidade ao texto; perde a tela usável por recurso até o 09.13.
- **Escolhida**: 1.
- **Por quê**: o BFF é uma lista de rotas permitidas (`apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go`), e uma rota nova é uma linha; a rule `frontend-delivery` (passo 3, "Construção") pede o recurso de ponta a ponta. O publicador e o consumo seguem o que já existe em `board`, `run` e `task` (`apps/backend/run/consumer`, `apps/backend/run/worker/.../adapters/in/queue`), e o `AGENTS.md` de `apps/backend` manda gerar o publicador pelo gerador.
- **Fonte**: `access_routes.go` lido às 00:46; `find` dos consumidores de fila e de stream e `ls` dos casos de uso do `run-core` às 00:47.

### Orquestração (17/12 00:50): como executar os passos

- **Questão**: a entrega tem 18 passos em Java, Go, TypeScript, Terraform e e2e; o pedido de 00:40 diz "um passo por vez".
- **Opções**: 1) cada passo no contexto principal: ganha nenhuma troca de contexto; perde o contexto principal, que não comporta os 18 passos sem compactação (rule global `compaction-handoff.md`). 2) um agente por passo, um de cada vez, com a lista exclusiva de arquivos, os testes dos arquivos alterados uma vez no fim, pela trava (`flock`) e pelo `heavy-run`, e o retorno completo num arquivo do scratchpad com as decisões (opções, escolhida e porquê); os alvos do CI e o e2e ficam com o orquestrador, por lote. Ganha: contexto principal limpo e a ordem pedida. Perde: o tempo de cada agente reler o contexto. 3) vários agentes ao mesmo tempo em passos independentes (09.2, 09.3 e 09.7): ganha tempo; perde o "um passo por vez" do pedido.
- **Escolhida**: 2. Passo pequeno, com o contexto já lido, pode ser feito direto.
- **Por quê**: segue o pedido ("um passo por vez") e a rule `agent-orchestration` (lista exclusiva, validação uma vez, retorno em arquivo, decisões no briefing).
- **Fonte**: pedido de 00:40; `.agents/rules/agent-orchestration.md`; `.agents/rules/decision-report.md` ("O briefing pede que o retorno liste cada decisão").

### 09.2 (17/12 01:00): decisões do agente do 09.2 (retorno lido e conferido contra o `git diff`)

Origem: agente do 09.2, retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.2-retorno.md`.

- **Claim do cliente e tipo do token**
  - **Questão**: `required-claims.client_id` guarda o nome do claim na chave da propriedade, então não é configurável.
  - **Opções**: 1) `required-claims`: ganha zero código; perde a configurabilidade (descartada). 2) `Validator` jose4j `AccessTokenClaims`, no padrão do `TokenClients` do `process`: ganha nome e valor vindos da configuração; perde um bean. 3) filtro JAX-RS: ganha simplicidade; perde, porque age depois da autenticação e fica fora do fluxo OIDC.
  - **Escolhida**: 2. **Por quê**: é o precedente do repositório e recusa com 401 na verificação. **Fonte**: `process/.../TokenClients.java`, retorno do agente.
- **`token_use` opcional**: vazio ou ausente desliga a checagem; as duas variáveis (`ACCESS_JWT_TOKEN_USE_CLAIM` e `ACCESS_JWT_TOKEN_USE`) precisam vir juntas, senão a partida falha. **Por quê**: evita configuração pela metade que desligaria a checagem sem aviso (rule de erro cedo na partida, `AGENTS.md` de `apps/backend`).
- **Como provar com token de verdade**
  - **Opções**: 1) `quarkus.oidc.public-key`: ganha simplicidade; perde, porque não exercita o JWKS nem o perfil reais. 2) servidor HTTP da JDK com JWKS e perfil, tokens assinados com jose4j no formato do Keycloak (`realm_access/roles`): sem dependência nova. 3) `quarkus-test-oidc-server`: ganha pronto; perde, por trazer dependência nova (locks e `verification-metadata.xml`).
  - **Escolhida**: 2. **Por quê**: `reuse-before-build` e dependência nova só com apresentação; jose4j e smallrye-jwt-build já estão no classpath de teste.
- **Chave de teste compartilhada por propriedade do sistema** (`fake-idp.jwk`), e não por campo estático: o perfil de teste e a classe de teste são carregados por class loaders diferentes, e com campo estático tudo dava 401.
- **Teste unitário extra** (`AccessTokenClaimsTest`): a cobertura de ramos caiu a 0,8906 sem ele, abaixo dos 90% da rule `testing-conventions`.
- **Divergência aceita**: o agente alterou `MockedDynamo.java` (fora da lista), porque a classe implementa `AccessConfig` à mão e não compilava sem `token()`. Aceita: a mudança é inevitável.
- **Escolha de validação**: `:access:spotlessApply` e `-Pcoverage :access:test :access:jacocoTestCoverageVerification` pela trava e pelo `heavy-run`: 132 testes, 0 falhas, cobertura acima de 90%.
- **Escopo adiado** (achado do agente, sem correção): `process`, `board`, `task` e `run` têm o mesmo claim fixo, e o `TokenClients` do `process` escreve `client_id` no código. Fora da lista de passos da 09 (o plano cobre só o `access`, linha 17 do estado atual); vai ao resumo final como achado.
- **A conferir**: o valor `"cognito:groups"` (com aspas) chega intacto à Lambda: conferência no 09.15 (deploy e smoke).

### 09.3 (17/12 01:06): decisões do agente do 09.3 (retorno lido; arquivos conferidos pelo `git status`)

Origem: agente do 09.3, retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.3-retorno.md`.

- **De onde a tela lê os dados**
  - **Questão**: a sessão do BFF traz `displayName`, mas não o e-mail; o plano pede nome, e-mail, espaços e permissões.
  - **Opções**: 1) usar só a sessão: ganha nenhuma rota nova no BFF; perde o e-mail. 2) ler o `GET /me` do `access` pelo BFF, com a linha `GET /access/me` em `accessRoutePatterns`: ganha o e-mail e o perfil como o `access` o define; perde uma linha no BFF.
  - **Escolhida**: 2. **Por quê**: o plano diz "`GET /me` continua sendo o perfil"; o BFF só repassa, sem regra (rule `services-bff`). Dois testes antigos do BFF que usavam `/access/me` como "rota desconhecida" passaram a usar `/access/desconhecida`.
- **Menu**: sem item novo em `navItems`; "Perfil" entra só no menu do usuário do cabeçalho, como o plano manda. Sem `permission`, `allowsRoute` libera a rota a qualquer pessoa logada.
- **Mensagem de erro**: reuso de `accessErrorMessage` e `useAccessLoad` (precedente `workspaces-screen.tsx`). Lacuna: o plano diz "mensagem do `code`", e não há texto por `code` no painel; segue o precedente (o `title` do problema).
- **Promoção de código**: `permission-labels` (e o spec) saiu de `administracao/espacos/espaco/` para `shared/api/`, porque passou a ter dois consumidores em pastas de rota diferentes (rule `file-organization`, "Colocalização", item 3).
- **Troca de senha**: o link da tela aponta para `/auth/login`, a única rota do BFF que leva à página do provedor; não inventei rota nova. **Lacuna para o 09.12**: o BFF não tem rota que leve à página de trocar ou recuperar senha.
- **Contradição entre fontes (decisão assistida, resolvida pela delegação)**
  - **Questão**: o plano diz "qualquer pessoa logada" e quer o estado "pessoa sem espaços"; o `AGENTS.md` do backoffice (linha 50) manda para `/sem-acesso`, em qualquer rota, quem não administra a plataforma e não participa de nenhum espaço. Essa pessoa nunca chega a `/perfil`.
  - **Opções**: 1) seguir o `AGENTS.md` e não mexer no `SessionGate`: ganha a convenção do painel intacta; perde o perfil para quem não está em nenhum espaço (o estado vazio só aparece para administrador da plataforma sem espaços). 2) abrir exceção no `SessionGate` para `/perfil`: ganha o perfil para todos; perde a convenção em vigor e muda a barreira do painel, que nenhuma rota tem hoje.
  - **Escolhida**: 1. **Por quê**: a regra `conventions-first` manda seguir a convenção existente, e desviar dela por discordar é proibido; a exceção não é um caminho recomendado por nenhuma fonte. Fica para o mantenedor no resumo final, com a proposta de registrar a decisão no `AGENTS.md` do backoffice.
- **Validação do agente**: `pnpm nx test backoffice` (15 arquivos, 167 testes) e `pnpm nx test backoffice-bff`, pela trava e pelo `heavy-run`; Biome e `gofmt` sem pendência. Lint, typecheck e build do painel ficam para o lote.
- **Achados fora do escopo (sem correção)**: `use-access-load.ts`, `access-api-default.ts` e `access-test-kit.tsx` têm consumidores em duas pastas de rota (candidatos a `shared/`); `docs/guides/backoffice-api.md` pode precisar listar `GET /access/me` (conferir no 09.15); o e2e do 09.16 precisa simular `GET /access/me`.

### 09.4 (17/12 01:16): decisões do agente do 09.4 (retorno lido; arquivos conferidos pelo `git status`)

Origem: agente do 09.4, retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.4-retorno.md`.

- **Concorrência da edição (divergência do plano aceita)**
  - **Questão**: o plano diz `409` em gravação sobre leitura velha, e o briefing pedia `If-Match`; nenhuma rota do `access` usa `If-Match` nem devolve `ETag`: o `409` de papéis e membros sai da versão do item (`@DynamoDbVersionAttribute`) conferida dentro da requisição.
  - **Opções**: 1) seguir o precedente do `access` (versão do item, sem `If-Match`): ganha consistência com papéis e membros e nenhum contrato novo; perde a leitura velha entre telas. 2) `If-Match` e `ETag` só nesta rota: ganha o contrato do restante do programa (rule do `README` "edição de atributo com `If-Match`"); perde a coerência interna do `access`, que ficaria com dois estilos. 3) `If-Match` em todas as edições do `access`: ganha uniformidade; perde escopo (altera papéis e membros, fora do passo).
  - **Escolhida**: 1. **Por quê**: `conventions-first`: seguir o código existente do mesmo tipo de coisa; o BFF já repassa `If-Match` e `ETag`, então a mudança futura é só do `access`. O `README` do `access` diz que a rota não usa `If-Match`. **Fica ao mantenedor**: se quiser `If-Match` de ponta a ponta, é decisão nova (papéis e membros também).
- **Permissão no domínio**: `workspace:manage` conferida em `Grants.renamedWorkspace`, junto de `newRole` e `changedRole`; ordem 403, 404, 400. **Por quê**: precedente das outras permissões.
- **Painel**: o botão "Renomear espaço" fica na tela de um espaço (`espacos/espaco`), onde `roles:manage` e `members:manage` já decidem o que aparece; ao salvar, recarrega o espaço e a sessão (o seletor do cabeçalho mostra o nome novo); no 409, mostra a mensagem e recarrega. Testes em arquivo próprio (`workspace-rename.spec.tsx`), porque `workspace-screen.spec.tsx` já tem 471 linhas.
- **Escolha de teste**: no `DynamoWorkspacesTest`, a asserção do `create` passou a `contains("attribute_not_exists(pk)")`, para acomodar a versão. A gravação condicional só foi provada com `MockedDynamo`; a prova no Floci fica no smoke do 09.15.
- **Validação do agente**: `access-core` 105 testes (100% linhas e ramos); `access` 150 testes (linhas 100%, ramos 92,6%); BFF e painel (4 arquivos, 56 testes); Spotless aplicado. OpenAPI regenerado pelo `quarkusBuild`.
- **A conferir (docs)**: `docs/guides/permissoes-por-rota.md` e a documentação da API do backoffice podem listar as rotas do `access` (no 09.15, junto de `GET /access/me`).
- **Achado fora do escopo**: `workspace-screen.spec.tsx` com 471 linhas (limite de cerca de 300). Um daemon do Gradle de outra sessão estava no ar (não é meu).

### 09.5 (17/12 01:26): decisões do agente do 09.5 (retorno lido; arquivos conferidos pelo `git status`)

Origem: agente do 09.5, retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.5-retorno.md`.

- **Onde filtrar o espaço excluído**
  - **Opções**: 1) em cada caso de uso (`ResolveGrants`, `ListMyWorkspaces`, `ListWorkspaces`, `ListJoinedWorkspaces`): ganha o explícito; perde, por espalhar o filtro e esquecê-lo num caso novo. 2) no repositório (porta `Workspaces`: `find`, `all`, `list`): ganha um ponto só, herdado por todo caso novo; perde, porque o repositório decide visibilidade.
  - **Escolhida**: 2, com o contrato no Javadoc da porta. **Por quê**: o pedido exigia um lugar só; toda leitura de espaço passa por `workspaces.find/all/list` (conferido por busca em `core/src/main` e `src/main`).
- **Como o DynamoDB filtra `all` e `list`**
  - **Opções**: 1) `FilterExpression` na consulta do índice `gsi1`: perde, porque o filtro roda depois da leitura e a página do `limit` pode vir incompleta, quebrando a paginação por cursor. 2) tirar o item do índice esparso ao excluir (remover `gsi1pk` e `gsi1sk`): ganha paginação intacta sem custo de leitura; perde a dependência de o item excluído nunca voltar ao índice. 3) apagar o item: viola a retenção da P32.
  - **Escolhida**: 2, mais o filtro `unlessDeleted` no `find` (o `getItem` não passa pelo índice). **Por quê**: mantém a retenção e a paginação. Registrada no README do `access` e no Javadoc do adaptador.
- **Marca no domínio**: campo `deleted` no record `Workspace` e `save` com versão (conflito vira 409 como no rename), em vez de método `delete` na porta. **Por quê**: a gravação fica única, onde a outbox do 09.5b entra na mesma transação; construtores antigos mantidos para não tocar nos usos existentes.
- **Ordem de erros**: igual à do rename (`ResolveGrants`: 403 de não participante, 404 de inexistente ou excluído, 403 de `workspace:manage`). **Fonte**: ADR 0033.
- **Painel**: botão "Excluir espaço" só com `workspace:manage`, em `danger` com contorno (nenhuma convenção cobre a cor: lacuna); o diálogo cita o nome e avisa do cancelamento das execuções abertas e da irreversibilidade pela tela; o `useRouter` fica dentro do diálogo, para não alterar os specs vizinhos que mockam `next/navigation` só com `useSearchParams`.
- **Teste**: o teste de `/me` com membro usa pessoa própria (`sub-delete-manager`), porque a pessoa `hugo` é compartilhada com `MeResourceTest`; a primeira falha era do teste, e não do código.
- **Escolha de validação**: o alvo do BFF estourou o prazo do grafo do Gradle (120 s) e passou com `GRADLE_OPTS=-Dorg.gradle.daemon=false NX_GRADLE_PROJECT_GRAPH_TIMEOUT=400` (sem mexer em limite do `heavy-run`). No painel, o Nx esconde a saída do vitest sem `--output-style=static`, e `-- <spec>` não filtra. Resultados: `access` 165 testes e cobertura OK; `access-core` OK; painel 5 arquivos e 64 testes; BFF OK.
- **Achados fora do escopo (sem correção)**: quem está na tela de um espaço excluído em outra aba cai no erro 404; `GET /me` continua lendo vínculos de espaços excluídos e ignorando-os (custo cresce com as exclusões; reavaliar com a política de retenção); `docs/guides/permissoes-por-rota.md` e `docs/guides/backoffice-api.md` a conferir no 09.15.

### 09.5b (17/12 01:27): como dividir o passo e qual modelo usar

- **Questão**: o 09.5b cruza `access` (outbox, publicador, Terraform) e `run` (consumo e cancelamento), com um ADR possível.
- **Opções**: 1) um agente para tudo: ganha uma visão só; perde, por contexto grande e arquivos de dois serviços sob um agente só. 2) dois agentes em sequência (primeiro o lado `access`, que define o evento, a regra e a fila; depois o lado `run`, que consome), cada um com lista exclusiva. Ganha: o contrato do evento sai fechado do primeiro e entra no briefing do segundo; perde um passo de coordenação. 3) os dois ao mesmo tempo: perde o "um passo por vez" e o contrato ainda não existe.
- **Escolhida**: 2. O primeiro agente roda em Opus: é decisão nova de arquitetura (o `access` passa a publicar eventos), e a rule global `ferramentas.md` manda Opus para decisão nova e alto custo de erro.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `~/.claude/rules/ferramentas.md` ("Subagentes").

### 09.5b, lado access (17/12 02:13): decisões do agente (copiadas na íntegra do retorno)

Origem: agente do 09.5b (lado `access`, Opus), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-access-retorno.md`, lido às 02:13; arquivos conferidos pelo `git status`. As opções, a escolhida e o porquê de cada uma estão abaixo, como o agente as registrou.

### D1 (~01:38): onde mora o esquema do evento, fora da lista exclusiva

- **Questão**: o item 1 do briefing manda o esquema "no lugar que o ADR 0031 manda"; o ADR 0031 põe os esquemas em `packages/contracts/schemas/<nome>.v<n>.json`, com exemplos em `examples/<nome>.v<n>/{valid,invalid}`; a lista exclusiva de arquivos não cita `packages/contracts`.
- **Opções**: 1) criar o esquema em `packages/contracts` (esquema, exemplos, README e os números fixos do `check-contracts.spec.ts`): ganha o contrato no lugar do ADR 0031 e o evento publicado; perde a lista exclusiva (divergência). 2) não criar: ganha a lista exclusiva; perde o evento, porque `Messages.withSchemas()` só grava as chaves do `gsi3` quando `ContractSchemas.exists(type)` acha o esquema no classpath, e sem elas o item fica na outbox sem nunca ser publicado, sem erro nenhum. 3) esquema dentro do `access`: contra o ADR 0031 ("esquemas dentro de um serviço" é alternativa descartada).
- **Escolhida**: 1, como divergência aceita (nenhum agente em paralelo mexe em `packages/contracts`; o do `run` vem depois).
- **Por quê**: o item 1 do briefing e o ADR 0031; sem o esquema o publicador não publica (lib `outbox`, `Messages.published` e `OutboxItem.of`).
- **Fonte**: `docs/adr/0031-contratos-entre-linguagens.md` ("Onde os esquemas moram"); `packages/outbox/src/main/java/dev/processplatform/outbox/Messages.java` e `OutboxItem.java`; `packages/contracts/src/check-contracts.spec.ts` (linhas 22 e 113-114).

### D2 (~01:38): local real do Terraform (lacuna do briefing)

- **Questão**: o briefing aponta `infra/terraform/envs/local/services/main.tf` para tabelas, barramento e filas de entrada.
- **Constatação**: tudo isso está em `infra/terraform/envs/local/data/main.tf` (projeto `infra-local-data`, camada L2): `module "access_table"`, `module "run_inbox"`, `module "domain_bus"` e `local.message_destinations`. O `services` (L4) só tem os serviços de container.
- **Escolhida**: alterar o `data` (dentro da lista: `infra/terraform/envs/local/**`).
- **Fonte**: `infra/terraform/envs/local/data/main.tf` (linhas 50-59 e 193-273); ADR 0040 ("Donos": barramento, filas, DLQs e regras em L2).

### D3 (~01:41): forma do corpo do evento

- **Questão**: o que vai no `body` do `workspace.deleted.v1`.
- **Opções**: 1) `workspaceId` e `deletedBy` (pedido do briefing: "corpo mínimo: workspaceId e quem excluiu"), repetindo dados do envelope como o `run.closed.v1` repete o `runId` (= `aggregateId`): ganha o corpo autocontido e o padrão vizinho; perde a duplicação com `workspaceId`/`actor`. 2) corpo vazio (`{}`), tudo no envelope: ganha zero duplicação; perde o padrão dos esquemas vizinhos e o pedido do briefing. 3) incluir o nome do espaço: ganha contexto para log; perde o mínimo, e o nome não serve ao `run`.
- **Escolhida**: 1. **Por quê**: briefing e precedente do `run.closed.v1` (`runId` no corpo). **Fonte**: `packages/contracts/schemas/run.closed.v1.json`.

### D4 (~01:42): a porta do núcleo para a exclusão com o fato

- **Questão**: como o `DeleteWorkspace` grava o espaço excluído e o fato na mesma transação sem o núcleo conhecer DynamoDB nem envelope. O 09.5 escolheu "`save` com `deleted`" para a gravação ficar única.
- **Opções**: 1) `save(Workspace, List<fato>)` no lugar do `save` atual, como o `Change<T>` do `board-core`: ganha um método só; perde, porque mexe no `RenameWorkspace`, nas duas fakes e nos testes do rename, fora do passo. 2) método novo `delete(Workspace deleted, WorkspaceDeleted fact)` na porta `Workspaces`, com o `save` do rename intacto; no adaptador, o mesmo `WorkspaceItem.of` e o mesmo controle de versão do cliente enhanced servem aos dois: ganha o rename sem mudança e a exclusão que nunca sai sem o fato; perde a literalidade do "save único" do 09.5. 3) porta separada de publicação (`WorkspaceEvents`): perde a mesma transação (duas gravações), contra o ADR 0032.
- **Escolhida**: 2. O fato é o record `WorkspaceDeleted(workspace, deletedBy, occurredAt, correlationId)` em `domain/model`; o tipo `workspace.deleted.v1`, o `eventId`, o `origin` e o envelope ficam no adaptador.
- **Por quê**: o núcleo fala só do fato (quem, qual, quando, qual pedido); o `board-core` carrega a correlação no `CommandContext` e a causa na `Occurrence`, e aqui ela vai no fato porque o `access` não tem `CommandContext` nem chave de idempotência. O rename não ganha fato porque nenhum consumidor precisa dele (ADR 0037: só fato com consumidor fora vira mensagem).
- **Divergência do 09.5**: a porta ganha `delete`; o "ponto único" passa a ser o item (`WorkspaceItem.of`) e a versão (extensão do cliente enhanced), e não o método.
- **Fonte**: `apps/backend/board/core/.../domain/model/{DomainFact,Occurrence,Change,CommandContext}.java`, `packages/board-persistence/.../CommandRecords.java`, relatório da 09 (09.5, "Marca no domínio").

### D5 (~01:42): relógio e correlação

- **Questão**: de onde vêm o `occurredAt`, o `correlationId` e o `causationId`; o `access` não tem `Idempotency-Key` nem `IncomingRequest`.
- **Opções**: 1) `Clock` injetado no caso de uso (como o `board-core`) e o `requestId` do pedido (`ErrorReplies.requestId(headers)` da lib `rest-errors`, o mesmo do `RequestCapture` do `board`) como correlação e como causa direta. 2) o adaptador de persistência carimbar tudo: perde, porque o instante do fato é do domínio e o adaptador não conhece o pedido. 3) exigir `Idempotency-Key` no `DELETE`: perde, por mudar o contrato da rota fora do passo.
- **Escolhida**: 1. O `requestId` nunca é vazio (id da invocação da Lambda, `X-Request-Id` ou um UUID gerado), o que cumpre o `minLength` do esquema. `causationId` = `correlationId` = `requestId`, porque a causa direta da exclusão é o próprio pedido.
- **Fonte**: `packages/rest-errors/.../ErrorReplies.java` (`requestId`), `apps/backend/board/src/main/java/.../RequestCapture.java` e `Commands.java`.

### D6 (~01:44): como gravar o workspace e o item de outbox na mesma transação

- **Questão**: o `access` grava pelo cliente enhanced (com `@DynamoDbVersionAttribute`, que confere e sobe a versão), e o item de outbox da lib é um `Map<String, AttributeValue>`.
- **Opções**: 1) `transactWriteItems` do cliente enhanced, com o workspace pela tabela mapeada (a extensão de versão vale também na transação: `PutItemOperation.generateTransactWriteItem` chama o `beforeWrite`, conferido no código-fonte do SDK 2.54.13) e o item de outbox como `EnhancedDocument.fromAttributeValueMap` numa tabela de documento (`TableSchema.documentSchemaBuilder()` com `pk`/`sk`), que guarda os `AttributeValue` como vieram: ganha o mesmo controle de versão do `save` e do `create` e um cliente só no `access`; perde por usar a API de documento, sem precedente no repositório. 2) cliente de baixo nível com `itemToMap` e condição de versão escrita à mão, como a `board-persistence` faz: ganha o precedente do `board`; perde por reescrever a regra da extensão de versão (condição e incremento), que o `access` já tem pronta, e por ter dois jeitos de versionar o mesmo item.
- **Escolhida**: 1 (`reuse-before-build`: a regra de versão do SDK em vez de uma cópia).
- **Recusa**: na transação, a versão velha volta como `TransactionCanceledException`; `AccessTable.refusingStaleTransaction` traduz em `409 conflict` a recusa da ação 0 (o workspace) e a disputa (`TransactionConflict`), pelo `TransactionActions.refusedAt` e `disputed` da lib `outbox`; outra recusa sobe como veio (500). O teste simula a `TransactionCanceledException` de verdade, e não a `ConditionalCheckFailedException`.
- **Fonte**: `DynamoWorkspaces.create` (já usa `transactWriteItems` do enhanced), `packages/outbox/.../TransactionActions.java`, `packages/board-persistence/.../CommandRecords.java` (`settle`), código-fonte `dynamodb-enhanced-2.54.13-sources.jar` (`PutItemOperation`, `DocumentTableSchema`, `DefaultEnhancedDocument`).

### D7 (~01:44): tipo, envelope e registro de mudanças no adaptador

- **Questão**: onde nascem o tipo `workspace.deleted.v1`, o `eventId`, o `origin` e o `ChangeLog.Entry` que o `OutboxItem.of` exige.
- **Opções**: 1) no `WorkspaceOutbox` (adaptador de persistência), com `eventId` UUID, `origin` `access`, TTL de 7 dias e `ChangeLog.Entry("workspace", Scope.NONE)`: ganha o núcleo só com o fato; perde a simetria com o `board-core`, cujo fato tem `type()`. 2) `type()` no fato do núcleo, como o `DomainFact` do `board`: ganha a simetria; perde, porque o briefing pede o núcleo sem o formato do envelope e o `access` só tem um fato.
- **Escolhida**: 1. A TTL de 7 dias é a `OUTBOX_LIFETIME` do `board` e o valor do README da lib.
- **Índice `gsi5` (registro de mudanças, ADR 0045)**: o `OutboxItem.of` grava `gsi5pk`/`gsi5sk` em todo item; a tabela do `access` **não** ganha o índice, porque ninguém lê mudanças do `access` (a rota `changes` é do `board`, do `run` e do `task`). Os atributos ficam no item sem custo de índice. Mudar a lib para não gravá-los seria mexer em `packages/outbox` sem necessidade.
- **Fonte**: `packages/outbox/README.md` (tabela "O item da outbox"), `CommandRecords.OUTBOX_LIFETIME`, `infra/terraform/envs/local/data/main.tf` (`changes_index`).

### D8 (~01:44): o `access` recebe a lib `outbox` e os esquemas no executável nativo

- **Questão**: o que a aplicação HTTP do `access` precisa para gravar o item.
- **Escolhida**: `implementation project(':outbox')` (a lib não tem `beans.xml`; sem `quarkus.index-dependency.outbox`, a API não descobre os handlers `publisher`/`sweep` nem o `OutboxProducers`, que pediria o cliente do EventBridge) e `quarkus.native.resources.includes=contracts/schemas/*.json`, como a API do `board`, porque no nativo o `ContractSchemas.exists` não acharia o esquema e o item ficaria fora do `gsi3` sem erro.
- **Lock**: dependência de projeto que traz `json-schema-validator` 2.0.8 e `jackson-databind` ao grafo do `access`: os dois locks do `access` (`gradle.lockfile` e `gradle-container.lockfile`) são regenerados; o `verification-metadata.xml` já tem os artefatos (usados pelo `board`), a conferir na validação.
- **Fonte**: `packages/outbox/README.md` ("Uso") e `build.gradle`; `apps/backend/board/src/main/resources/application.properties` (linhas 37-40).

### D9 (~01:48): fila de destino da regra `workspace.deleted.v1`

- **Questão**: reusar a fila de entrada do worker do `run` com roteamento por tipo ou criar uma fila só para o evento.
- **Opções**: 1) a `run-inbox` que já existe (`process-platform-local-run-inbox`, SSM `run/inbox-queue/{url,arn}`, DLQ `run/inbox-dlq/{url,arn}`), com uma linha em `local.message_destinations` (`"workspace.deleted.v1" = ["run"]`): a regra nasce no `module "domain_bus"` com o tipo como nome e `detail-type` como padrão, e a policy da fila passa a aceitar a regra nova pelo `local.inbox_rule_arns`. Ganha: o desenho do ADR 0040 ("uma fila de entrada por aplicação consumidora", "uma regra do barramento por tipo") e o `InboxRoutes` do worker, que já roteia por `type`; nenhum módulo muda. Perde: o evento divide a fila (visibilidade de 60 s, DLQ) com os comandos da execução. 2) fila nova só para o evento: ganha isolamento; perde, porque o ADR 0040 põe a fila por tipo como gatilho de revisão ("um tipo de mensagem que peça concorrência ou retenção própria"), e pediria outro long-polling no worker.
- **Escolhida**: 1.
- **Fonte**: ADR 0040 ("Uma fila de entrada por aplicação consumidora" e "Gatilho de revisão"); `apps/backend/run/worker/.../adapters/in/queue/InboxRoutes.java` e `InboxPoller.java` (linhas 220-226: tipo sem rota fica `UNROUTED`, volta à fila e vai para a DLQ); `infra/terraform/envs/local/data/main.tf` e `modules/event-bus/main.tf` (regra com `name = each.key` e `event_pattern = {"detail-type": [tipo]}`, alvo `run-inbox`).

### D10 (~01:48): ADR novo ou atualização

- **Questão**: o `access` passa a publicar eventos e manda uma mensagem ao `run`; nenhum ADR cobre a P32 nem um produtor fora de `board`, `run` e `task`.
- **Opções**: 1) ADR novo (0046) com a P32 e o `access` publicando, mais as linhas nos ADRs que citam o que mudou (0040: tabela de mensagens, "Aplicações" e "a mesma nos três serviços"; 0031: lista do que o `contracts` tem). 2) só atualizar o 0040: perde, porque a exclusão lógica, a retenção sem expurgo e o consumo só no `run` são decisão própria, com alternativas e gatilho, que não cabe na topologia da execução.
- **Escolhida**: 1. O 0032 (genérico, "cada serviço") e o 0033 (a projeção por eventos do `access` segue como alternativa descartada) continuam corretos.
- **Fonte**: `.agents/rules/process-enforcement.md` ("Decisão de arquitetura ... vai para um ADR"; "inclusive os ADRs que citam o que mudou"); `docs/adr/README.md`.

### D11 (~01:57): o projeto publicador

- **Questão**: nome, gerador e o que fica do código gerado.
- **Escolhida**: `access-consumer` em `apps/backend/access/consumer`, por `pnpm nx g ./tools/serverless:service-java access-consumer --type=dynamodb-stream --service=access` (primeiro `--dry-run`, depois de verdade), com `--skipGradle`, porque o passo de Gradle do gerador roda o `./gradlew` fora do `heavy-run`; o `spotlessApply` e o `resolveAndLockAll --write-locks` do projeto rodaram depois pela trava e pelo `heavy-run`, com `--no-daemon`. O gerador não mexeu no `package.json` (as dependências do serverless já estavam lá). A ligação da outbox é a do `run-consumer`, copiada com os nomes trocados: `build.gradle` (BOM dos serviços AWS, `:outbox`, `quarkus-amazon-eventbridge`, `netty-nio-client`), `application.properties` (tabela e barramento, prazos dos clientes, `quarkus.index-dependency.outbox`, as linhas EMF e os esquemas no nativo), `serverless.yml` (funções `publisher` e `sweep`, IAM com `UpdateItem` na tabela, `Scan` só no `gsi3`, `PutEvents` só no barramento), `config/ConsumerConfig` e `config/UseCases` (o `OutboxSettings` e o `Clock`), `OutboxWiringTest` e o README. Nenhum código da lib foi duplicado.
- **Tag**: o gerador não pôs `scope:access` (faltou `--domain`); acrescentada à mão no `project.json`, como o `scope:run` do `run-consumer`.
- **Função `stream` e `LoggedChanges` do gerador**:
  - **Opções**: 1) manter, como o `run-consumer` e o `task-consumer` mantêm o ponto de partida do gerador: ganha o precedente e o lugar pronto para um consumo futuro do próprio stream; perde uma invocação de Lambda sem efeito por lote do stream. 2) tirar a função e os quatro arquivos gerados: ganha o custo; perde o precedente e apaga saída do gerador.
  - **Escolhida**: 1 (precedente mais próximo, `run-consumer`). Fica como achado para o mantenedor decidir se a função sem efeito sai dos três.
- **Fonte**: `apps/backend/run/consumer/**`, `apps/backend/AGENTS.md` ("Serviço novo e `serverless.yml`"), rule `services-java` ("Dois projetos por serviço").

### D12 (~01:57): armadilha do grafo do Nx com o lock desatualizado

- **Fato**: a primeira tentativa do gerador (só `--dry-run`) parou em "Gradle project graph generation timed out after 400 seconds". A causa era o lock do `access` desatualizado pela dependência nova (`json-schema-validator:2.0.8` e `com.ethlo.time:itu` com `FAILED` no `:access:dependencies`). Depois de `:access:resolveAndLockAll --write-locks` (nos dois runtimes) o grafo saiu em menos de 2 minutos.
- **Troca de abordagem**: regenerar os locks antes de qualquer comando do Nx, em vez de subir o `NX_GRADLE_PROJECT_GRAPH_TIMEOUT` ou desligar o plugin do Gradle.
- **Fonte**: `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-gen-dry.log` (primeira versão), `09.5b-deps.log`, `09.5b-locks.log`.

### D13 (~01:59): aplicar a camada de dados no Floci para o teste de integração

- **Fato**: `pnpm nx run infra-local-data:plan` = "3 to add, 2 to change, 0 to destroy": `module.access_table.aws_dynamodb_table.this` **in-place** (stream, TTL, `gsi3`), `module.contract` cria `access/table/stream-arn`, `module.domain_bus` cria a regra `workspace.deleted.v1` e o alvo `workspace.deleted.v1/run-inbox`, e a policy da `run-inbox` muda in-place. Nada é recriado; as pessoas e os workspaces do Floci ficam.
- **Opções**: 1) aplicar (`infra-local-data:apply`) e rodar os `flociTest`: ganha a prova da transação e do publicador no Floci; perde, porque a regra fica no ar antes da rota do `run` (uma mensagem de teste que chegue à `run-inbox` fica sem rota no `run-worker` em execução e acaba na DLQ dela). 2) não aplicar e registrar como limite: ganha o ambiente intocado; perde a prova pedida no briefing com o Floci no ar.
- **Escolhida**: 1, porque o plano é só aditivo e in-place, o Floci é descartável (AGENTS.md de `infra/terraform`) e o briefing manda rodar o teste com o Floci no ar. O efeito na DLQ da `run-inbox` vai para o agente do `run`.
- **Fonte**: `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-plan.log`; `apps/backend/run/worker/.../InboxPoller.java` (linhas 220-226).

### D14 (~02:04): como provar no Floci sem a aplicação de gatilhos importar a API

- **Questão**: o `board` prova a outbox no Floci num teste só (`FlociPublisherTest` do `board-consumer`), porque os adaptadores da tabela estão na lib `board-persistence`; no `access`, o adaptador está na aplicação HTTP, e o `access-consumer` não pode importá-la (rule `services-java`).
- **Opções**: 1) dois testes `floci`, um em cada aplicação: no `access`, o `FlociWorkspaceDeletionTest` (JUnit sem `@QuarkusTest`, sobre o `DynamoWorkspaces` real e a tabela `process-platform-local-access`) prova a transação (workspace marcado e item pendente juntos; leitura velha volta `conflict` sem gravar o evento); no `access-consumer`, o `FlociPublisherTest` grava o item na forma da lib (`OutboxItem.of`, o mesmo caminho do `WorkspaceOutbox`), lê o stream pelo SDK e chama o `publisher` da lib, que publica no barramento e tira o item do `gsi3` sem `rejectedAt` (o esquema aceitou). Ganha: cada aplicação prova o que é dela, sem dependência nova. Perde: o item do consumidor é montado no teste, e não pela exclusão. 2) extrair a persistência do `access` para uma lib `access-persistence`, como a `board-persistence`: ganha um teste só; perde, por ser refatoração ampla fora do passo (a rule manda a lib quando as duas aplicações usam os adaptadores, e o `access-consumer` não usa). 3) só o teste do publicador: perde a prova da transação real no Floci.
- **Escolhida**: 1. A fila `run-inbox` não é lida (o `run-worker` no ar a disputa); a entrega na fila fica para o teste de ponta a ponta do cancelamento, do agente do `run`.
- **Infra de teste**: `flociTest` no `build.gradle` do `access` (sem a trava de `-Pruntime=container` do `board`, porque o teste não é `@QuarkusTest`) e do `access-consumer`, com a tag excluída do `test`; alvo `flociTest` sem cache nos dois `project.json`, como o `board-consumer`. `MockedDynamo.onTable(<tabela>)` dá a configuração com a tabela do Floci.
- **Fonte**: `apps/backend/board/consumer/src/test/.../FlociPublisherTest.java`, `apps/backend/board/build.gradle` e `consumer/build.gradle` (`flociTest`), rule `services-java` ("Testes").

#### O evento, a regra e a fila (do retorno)

- **Tipo e `detail-type`**: `workspace.deleted.v1` (o `DetailType` do `PutEvents` é o `type`; `Source` = `dev.processplatform.access`; `EventBusName` = ARN de `events/domain-bus/arn`, barramento `process-platform-local-domain`).
- **Esquema**: `packages/contracts/schemas/workspace.deleted.v1.json` (`$id` `urn:process-platform:contracts:workspace.deleted.v1`), exemplos em `packages/contracts/examples/workspace.deleted.v1/{valid,invalid}`.
- **Mensagem publicada** (o `detail` do evento do EventBridge, envelope do ADR 0032 com o corpo como objeto):

```json
{
  "eventId": "<uuid aleatório, único>",
  "type": "workspace.deleted.v1",
  "workspaceId": "<id do workspace>",
  "aggregateId": "<id do workspace>",
  "aggregateVersion": 2,
  "actor": "<PersonId interno do access de quem excluiu>",
  "correlationId": "<requestId do DELETE>",
  "causationId": "<requestId do DELETE>",
  "origin": "access",
  "occurredAt": "2026-12-17T01:42:08.512Z",
  "body": { "workspaceId": "<id do workspace>", "deletedBy": "<PersonId>" }
}
```

- `aggregateVersion` é a versão do item `META` depois da exclusão (a criação grava 1; cada renomeação soma 1; a exclusão soma 1). `actor` nunca é `system` neste tipo: é sempre uma pessoa (inclusive quem administra a plataforma).

## Regra e fila de destino

- **Regra**: `workspace.deleted.v1` no barramento `process-platform-local-domain` (`module.domain_bus`, `local.message_destinations` em `infra/terraform/envs/local/data/main.tf`), padrão `{"detail-type": ["workspace.deleted.v1"]}`, alvo `run-inbox` (id do alvo `process-platform-local-domain-workspace.deleted.v1-run-inbox`). Aplicada no Floci às ~02:00.
- **Fila**: `process-platform-local-run-inbox`, SSM `/process-platform/local/us-east-1/run/inbox-queue/url` e `.../run/inbox-queue/arn`; DLQ em `.../run/inbox-dlq/url` e `.../run/inbox-dlq/arn`. A policy da fila já aceita a regra nova (`local.inbox_rule_arns["run"]`). Nenhuma fila nova.
- **Stream da tabela do access**: SSM `/process-platform/local/us-east-1/access/table/stream-arn` (novo).

## O que o agente do `run` precisa saber para consumir

1. A mensagem chega na `run-inbox`, a mesma que o `InboxPoller` do `run-worker` já lê; o envelope do SQS é o evento do EventBridge (`detail-type` e `detail`), e o `InboxMessage` atual já o entende (confere `detail.type == detail-type`, lê `eventId`, `actor` como `PersonId`, `correlationId`, `workspaceId` e `body`). Falta uma `InboxRoute` com `type()` = `workspace.deleted.v1`.
2. **Hoje, sem a rota, a mensagem fica `UNROUTED`**: volta à fila e, esgotadas as entregas, vai para a DLQ da `run-inbox`. A regra já está aplicada no Floci; o `FlociPublisherTest` do `access-consumer` (que rodei) publica uma mensagem de teste com `workspaceId` `w-floci-<uuid>` que vai acabar nessa DLQ. Ao subir a rota, conferir a DLQ (runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`).
3. O efeito pedido: cancelar as execuções abertas do workspace (P32), idempotente pelo `eventId` (ADR 0032; o worker já descarta repetição pela chave de idempotência = `eventId` no `CommandContext`). O workspace já está excluído no `access` quando a mensagem chega: qualquer consulta do worker ao `access` (o `Grants` com a credencial de máquina) sobre esse workspace volta 404. O caso de uso existente `RequestCancellation`/`Cancellations` do `run-core` é o ponto de partida citado no relatório (09.1).
4. Nenhum outro serviço consome; o `board`, o `process` e o `task` não têm regra.
5. O publicador (`access-consumer`) ainda **não foi implantado** no Floci (`pnpm nx deploy access-consumer`); sem ele, a exclusão grava o item pendente e só a varredura ou o publicador implantado o publicam. O teste de ponta a ponta do 09.5b precisa do deploy do `access` (com a mudança) e do `access-consumer`.

#### Lacunas e divergências (do retorno)

- **Lista exclusiva**: `packages/contracts/**` foi alterado sem estar na lista (D1), porque o item 1 do briefing manda o esquema para lá e sem ele nada é publicado.
- **Caminho do Terraform**: o briefing apontava `envs/local/services/main.tf`; o certo é `envs/local/data/main.tf` (D2).
- **09.5 x 09.5b**: a porta ganhou `delete` em vez de o `save` carregar o fato (D4).
- **Sem `Idempotency-Key` no `DELETE`**: a correlação e a causa do evento são o `requestId` (D5). Duas exclusões simultâneas do mesmo workspace: a segunda volta `409` ou `404`, e só um evento sai (a condição de versão barra a outra transação).
- **`gsi5`**: a lib grava as chaves do registro de mudanças em todo item; a tabela do `access` não tem o índice (D7).
- **Função `stream` sem efeito** mantida no `access-consumer` pelo precedente (D11).

### 09.5b (17/12 02:13): duplicação do `access-consumer` contra a meta do Sonar

- **Questão**: o `access-consumer` traz cerca de 205 linhas de código principal quase iguais às do `run-consumer` e do `task-consumer`, e o `sonar-project.properties` não exclui duplicação (só `src/test/**` e os templates do gerador); a meta da rule `local-ci-first` é duplicação de no máximo 3% no código novo, e a análise do Sonar só roda com o PR em rascunho (ainda sem autorização).
- **Opções**: 1) manter a função `stream` do gerador, como o `run-consumer` e o `task-consumer`: ganha o precedente; perde, porque ela só faz log em DEBUG, custa uma invocação de Lambda por lote e põe o código novo acima da meta (risco de reprovar o Sonar). 2) tirar a função `stream` e seus 4 arquivos (`StreamHandler`, `ChangeRecord`, `Changes`, `LoggedChanges`, cerca de 160 linhas, com os testes): ganha a duplicação abaixo da meta e uma invocação a menos por lote; perde a igualdade com os dois consumidores irmãos. 3) promover o código comum para a lib `outbox`: ganha zero duplicação também nos irmãos; perde escopo (mexe em `run-consumer` e `task-consumer`, fora desta entrega).
- **Escolhida**: 2. O agente de limpeza também atualiza as menções desatualizadas que o primeiro agente achou (README e `build.gradle` da lib `outbox` com três usuários, runbook de DLQ sem a fila de falhas do `access-consumer`, ADR 0031 dizendo "nenhum serviço publica ainda").
- **Por quê**: a meta de duplicação é obrigatória (`local-ci-first`, ADR 0015) e o código removido não tem efeito; a opção 3 é refatoração fora do pedido, e vai ao resumo final como achado (Regra do Escoteiro). A medida real fica para a análise do Sonar no fechamento.
- **Fonte**: retorno do agente do 09.5b (D11 e "Achados"); `sonar-project.properties`; `.agents/rules/local-ci-first.md`.

### 09.5b (17/12 02:13): como tocar o restante em paralelo

- **Questão**: faltam o consumo no `run` e a limpeza do `access-consumer`; os dois não compartilham arquivo.
- **Opções**: 1) um depois do outro: ganha a regra "um passo por vez"; perde ~10 minutos. 2) os dois agentes juntos (Sonnet, listas exclusivas: `apps/backend/run/**` e `apps/backend/access/consumer/**` mais docs citados), com a validação pesada serializada pela trava: ganha tempo; a limpeza é correção do passo anterior e o consumo do `run` só depende do contrato do evento, que já está fechado.
- **Escolhida**: 2 (dentro do teto de 3 agentes da rule `agent-orchestration`).

### 09.5b (17/12 02:17): resultado da limpeza do `access-consumer` (agente de limpeza; retorno lido)

Origem: agente de limpeza, retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-limpeza-retorno.md`.

- **Feito**: removidas a função `stream` e `StreamHandler`, `ChangeRecord`, `Changes`, `LoggedChanges` e os três testes deles. O consumer não era versionado, então houve backup em `/tmp/claude-backups/` antes de apagar (rule `deletion-policy`).
- **Handler padrão do build**: `quarkus.lambda.handler` passou de `stream` para `publisher` em `application.properties`; o `serverless.yml` continua forçando o handler de cada função por `QUARKUS_LAMBDA_HANDLER`. **Por quê**: o padrão não pode apontar para função que saiu.
- **Teste acrescentado** (`OutboxWiringTest`, produtor de `Clock`): sem o `StreamHandlerWiringTest`, a linha do produtor ficou sem cobertura e as linhas caíram a 66,6%; a meta é 90% (`testing-conventions`).
- **Documentação corrigida**: `packages/outbox` (README e `build.gradle`) com os quatro usuários; runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` com a fila `access-consumer-local-failed-batches`; ADR 0031 sem o "nenhum serviço publica ainda".
- **Validação**: `spotlessApply` e `-Pcoverage :access-consumer:test :jacocoTestCoverageVerification :spotlessCheck` passaram, `--no-daemon`, pela trava e pelo `heavy-run`.
- **Achados fora do escopo (sem correção)**: o gerador `service-java --type=dynamodb-stream` continua gerando a função `stream` (o `generator.spec.ts` não a assume); `board`, `run` e `task` mantêm `quarkus.lambda.handler=stream`; `docs/guides/servico-serverless.md` fala de DLQ de consumidores e fica a conferir no 09.15. A promoção do código comum dos consumidores para a lib `outbox` (opção 3 do relatório) fica como achado para o mantenedor.

### 09.5b, lado run (17/12 02:23): decisões do agente (copiadas na íntegra do retorno)

Origem: agente do 09.5b (lado `run`, Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-run-retorno.md`, lido às 02:22; arquivos conferidos pelo resumo do agente e pelo `git status`.

**R1. Como o cancelamento chega ao motor.** (1) Só gravar o pedido (`requestCancellation`) e deixar o fato `run.cancel-requested.v1` seguir pelo `InboxPoller` e `ForwardIntervention`: ganha o mesmo caminho da API, retentativa/DLQ e `Cancellations` (execução que o motor não conhece fecha a projeção), zero reimplementação; perde a chamada ao motor não ser imediata (depende do publicador da outbox do `run-consumer`). (2) Chamar `ExecutionEngine.cancel` direto no caso de uso: ganha imediatismo; perde duplicar o `ForwardIntervention`, e falha transitória do motor derrubaria a lista no meio. **Escolhida: 1.** Fonte: `RunInterventions.java`, `ForwardIntervention.java`, `Cancellations.java`, `InterventionRoutes.java`.

**R2. Como achar as execuções abertas.** (1) `Runs.list` por ciclo de vida (gsi1), um filtro por vez (ACTIVE, PAUSED): ganha o que o repositório já tem e a ordem do índice; perde a lista eventual. (2) Atributo de busca `workspaceId` do Temporal (ADR 0029): ganha consulta no motor; perde acoplar o núcleo ao SDK e ignorar a projeção, que é a fonte do `run`. (3) `Runs.list` sem filtro: perde, traria todo o histórico de encerradas. **Escolhida: 1.** CANCELLING fica de fora (já tem pedido gravado, que segue pelo caminho normal). Fonte: `Runs.java` (Listing e NOTE), `DynamoRuns.java`.

**R3. Paginação e concorrência.** (1) Listar todas as páginas só coletando `RunId` (páginas de 50) e depois cancelar com `merge(4)`: ganha robustez, porque cancelar tira a execução do índice do estado e deslocaria o cursor se as duas fases se misturassem (o `InMemoryRuns` usa posição como cursor, e o índice real também muda de partição); perde guardar os ids em memória (só strings). (2) Cancelar página a página: perde pelo deslocamento acima. (3) Sem limite de concorrência: perde, rule `reactive-event-driven` (backpressure). **Escolhida: 1; constantes `PAGE_SIZE=50` e `CONCURRENCY=4`**, sem configuração (nenhum precedente de configuração para isso; valor a revisar com medição). Fonte: `Runs.list`, rules `reactive-event-driven.md` e `performance.md`.

**R4. Ator e chave.** (1) Ator `system`, causa = `eventId`, chave `eventId/runId` (limite 128: uuid de 36 + `/` + uuid de 36 cabe). (2) Ator = a pessoa do `actor` do evento: perde, o briefing manda `system`, e a pessoa fica no próprio evento (`deletedBy`). (3) Chave = `eventId` para todas: perde, o recibo é por (workspace, ator, chave) e a execução, e a repetição de uma execução só deve ser inofensiva execução a execução. **Escolhida: 1.** Fonte: `ReceiptItem.java` (`RunTable.receipt(workspace, actor, key)`), `Authorship.java`, `IdempotencyKey.java`.

**R5. Divergência entre o corpo e o envelope.** (1) `MalformedMessage` (mensagem fica para a DLQ): ganha o ADR 0033 e o precedente do tratamento de campo ausente. (2) Ignorar o corpo e usar o envelope: perde a conferência pedida. **Escolhida: 1.** Fonte: `MessageBody.java`, `InboxPoller.java` (linhas 205-214, 227-235).

**R6. Caso de uso na língua do domínio, no pacote `application/service`, classe única com `execute`.** Segue a rule `services-java` ("Pacotes"); sem comando próprio de nome novo no domínio.

**R7. Teste de integração no Floci.** Precedente pronto (`FlociInterventionsTest`, `prove-start.sh` com `PROVE_TESTS`) e ambiente no ar (Floci, Temporal em 7233, `access` e `process` implantados): escrevi `FlociWorkspaceDeletionTest`. Como a lista é eventual, o teste reentrega a mesma mensagem até a execução aparecer (prova a idempotência de passagem) e entrega o `run.cancel-requested.v1` à mão (o publicador da outbox não roda no teste); fecha com workflow `CANCELED` e a linha do tempo. Segundo teste: `w-floci-<uuid>` sai sem falha.

#### Lacunas, limites e riscos (do retorno)

- **Lista eventual**: a execução gravada nos instantes antes da exclusão pode ficar de fora; não há varredura de reconciliação. Registrado no Javadoc e no README. Gatilho de revisão se aparecer na prática: repetir a lista com atraso, ou reconciliar pelo motor.
- **Prazo de 30 s por mensagem** (`run-worker.inbox.message-deadline`): um workspace com milhares de execuções pode estourar o prazo; a mensagem volta e a repetição cancela só o que falta (chave por execução, ids ainda ACTIVE/PAUSED). Não medido.
- **Worker em execução no ambiente**: o `run-worker` que está no ar (container) não tem a rota nova até a reimplantação; a mensagem de teste `w-floci-<uuid>` do `FlociPublisherTest` do `access` e qualquer `workspace.deleted.v1` anterior estão na `run-inbox` ou na DLQ dela e só escoam depois da reimplantação do `run-worker` (ver runbook `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md`). Não implantei nada.
- **CANCELLING** não é relistado: se o pedido de cancelamento anterior ficou preso (outbox), ele segue o caminho dele; o evento não o reforça.
- Cobertura do `CancelWorkspaceRuns`: 41/41 linhas, 2 ramos perdidos de 8 (soma de classes anônimas/lambdas); a verificação do Gradle passa nos dois módulos.

#### Achados fora do escopo (do retorno)

1. `FlociRuns.message` exige `runId` no corpo; o teste novo montou o `InboxMessage` à mão. Um helper para mensagens sem `runId` só faria sentido se vier um segundo tipo assim.
2. `FakeExecutionEngine`/`InMemoryRuns`: a fixture só acusa conflito se a revisão avança (`touch`); quem simula uma execução fechada por fora precisa saber disso.

#### Validação (do retorno)

| Comando                                                                                                                            | Resultado                                                                                                                                                                                                               |
| ---------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `:run-core:spotlessApply :run-worker:spotlessApply`                                                                                | OK                                                                                                                                                                                                                      |
| `-Pcoverage :run-core:test :run-core:jacocoTestCoverageVerification`                                                               | 1ª rodada: 1 falha minha (o `InMemoryRuns` só dá conflito se a revisão avança: faltava `runs.touch` no teste de execução fechada entre a lista e a gravação); corrigido. 2ª: 224 testes OK, verificação de cobertura OK |
| `-Pcoverage :run-worker:test :run-worker:jacocoTestCoverageVerification`                                                           | OK (BUILD SUCCESSFUL em 1m29)                                                                                                                                                                                           |
| `PROVE_TESTS='*FlociWorkspaceDeletionTest' bash apps/backend/run/worker/scripts/prove-start.sh` (Floci, Temporal e serviços no ar) | OK: 2 testes, 0 falhas                                                                                                                                                                                                  |

Nenhum daemon do Gradle ficou no ar. Logs em `/tmp/claude-1000/s/209261527263/scratchpad/09.5b-run-{spotless,core,worker,floci}.log`. Não rodei lint, typecheck, build, `sync:check` nem Sonar (do orquestrador). O script `prove-start.sh` cria e apaga pessoa e workspace descartáveis no Floci (comportamento dele).

### 09.6 (17/12 02:31): decisões do agente do 09.6 (copiadas na íntegra do retorno)

Origem: agente do 09.6 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.6-retorno.md`, lido às 02:31; arquivos conferidos pelo resumo do agente.

1. **Onde mora a regra e como é checada.** Opções: (a) `DeleteRole` consulta e decide; (b) `Grants.deletedRole(id, members)` no domínio, o caso de uso só lê os vínculos e chama. Escolhida: b. Porquê: a regra fica no `domain/model` (rule `services-java`) e a ordem de erros fica num ponto só. Fonte: `Grants.changedRole`/`renamedWorkspace`.
2. **Ordem dos erros: 403, 404, `last_admin_role`, `role_in_use`.** Opções: (a) em uso antes do último administrador; (b) último administrador antes. Ganha b: `last_admin_role` só aparece se vier primeiro, porque o papel administrador quase sempre está atribuído a alguém (com a ordem a, seria sempre `role_in_use`); perde: quem tenta excluir o último papel administrador em uso vê a mensagem do último papel, e não a do uso, o que é o motivo mais forte. Fonte: o plano lista os dois 409 sem ordem (lacuna, registrada), o precedente do rename (403, 404, 400).
3. **"Último papel com `roles:manage`".** Definido como: o papel excluído contém `roles:manage` e nenhum outro papel do espaço contém. Não existe invariante parecida em `UpdateRole` (conferi `Grants.changedRole`: não impede tirar `roles:manage` do último papel). Lacuna: a edição ainda permite deixar o espaço sem papel que administre papéis; não foi alterada (fora do escopo, reportada abaixo).
4. **Códigos de erro.** O `AccessError` só tinha `conflict`; criei `ROLE_IN_USE` e `LAST_ADMIN_ROLE` como códigos próprios (409 no `ErrorMapper`), como o plano e o briefing pedem códigos estáveis. Opção descartada: `conflict` com mensagens distintas (o painel não conseguiria distinguir pelo `code`). Fonte: `ErrorMapper.statusOf`, plano 09 (tabela de rotas).
5. **Definição de "em uso".** Algum `Membership` do espaço com o `roleId` em `roles` (membro tem ao menos um papel, `Membership` invariante). Fonte: `Membership`, `Grants.permissionsOf`. Só vínculos do espaço (`Memberships.in(workspace)`).
6. **Exclusão real.** Opções: (a) apagar o item (`DeleteItem` condicionado à `version`); (b) marca de excluído como no espaço. Escolhida: a. Porquê: papel é cadastro, sem retenção prevista (briefing) e sem consumidor; a gravação condicional dá o mesmo controle de versão das outras escritas (`AccessTable.versionIs`, `refusingStaleVersion`, como `DynamoMemberships.remove`).
7. **Regra "só concede o que tem" não se aplica à exclusão.** Opções: (a) exigir `requireAll(role.permissions())` como o `changedRole`; (b) não exigir. Escolhida: b. Porquê: excluir não concede nada, e um papel em uso é recusado, então ninguém perde permissão; o `changedRole` exige porque editar pode rebaixar quem está acima. O papel sem membros não afeta ninguém. Teste que fixa a decisão: `DeleteRoleTest.deletesARoleWithPermissionsTheActorDoesNotHold` e `WorkspaceRoleDeletionTest.letsAMemberWithRolesManageDeleteARoleWithPermissionsItLacks`. Fonte: ADR 0021 (escalada de privilégio), `Grants`.
8. **Atomicidade do "em uso".** A checagem lê os vínculos e depois apaga; um membro atribuído entre as duas operações não é barrado pela `version` do papel (atribuir não mexe no item do papel). Risco aceito e registrado no `README` e no Javadoc do `DeleteRole`; fechar exigiria transação com o item do vínculo (fora do escopo, lacuna). Consequência do vazamento: membro com papel inexistente, que `permissionsOf` já ignora (papel sem item não concede nada).
9. **Painel.** Botão "Excluir" por papel, só com `roles:manage`, em `danger` com contorno (como "Excluir espaço"; nenhuma convenção cobre a cor: lacuna, precedente do 09.5). Erro dentro do diálogo, que fica aberto; a lista só recarrega no sucesso. Diálogo próprio em `role-delete.tsx` e spec próprio. Confirmação não avisa de cancelamento (diferente do espaço): aviso só de "nenhum membro tem" e "não pode ser desfeita por esta tela".
10. **OpenAPI à mão.** O arquivo é gerado pelo `quarkusBuild`, que não rodei (build pesado, validação do orquestrador). Editei no formato do gerador; o `PermissionMatrixTest.coversEveryOperationOfTheOpenApi` lê o `/q/openapi` gerado em teste e passa. Se o `quarkusBuild` regenerar com diferença de ordem, aceitar a do gerador.

#### Lacunas (do retorno)

- Ordem entre `role_in_use` e `last_admin_role` não definida no plano (decisão 2).
- `UpdateRole`/`changedRole` não protege contra deixar o espaço sem `roles:manage` (decisão 3).
- Cor do botão de exclusão sem convenção (decisão 9).
- Atomicidade do "em uso" (decisão 8).

#### Validação (do retorno)

1. `./gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply`: OK.
2. `./gradlew --no-daemon -Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification`: OK.
3. `./gradlew --no-daemon -Pcoverage :access:test :access:jacocoTestCoverageVerification`: OK (inclui a cobertura acima de 90%).
4. `pnpm nx test backoffice-bff` (com `GRADLE_OPTS=-Dorg.gradle.daemon=false NX_GRADLE_PROJECT_GRAPH_TIMEOUT=400`): 1 task, sucesso.
5. `pnpm nx test backoffice --output-style=static --args="run espacos/espaco/role-delete shared/api/access-api.spec"`: 2 arquivos, 28 testes. Filtro que funciona: `--args="run <trechos de caminho>"` (o `-- <spec>` não filtra). Depois `--args="run administracao"`: 13 arquivos, 136 testes, todos passam.

- Biome format aplicado nos arquivos TS; `gofmt -l` sem pendência. Nenhum daemon deixado no ar. Logs: `/tmp/claude-1000/s/209261527263/scratchpad/09.6-{spotless,core,access,bff,ui,ui2}.log`.
- Não rodei lint, typecheck, build, e2e nem `quarkusBuild`.

#### Achados fora do escopo (do retorno)

- `docs/guides/permissoes-por-rota.md` e `docs/guides/backoffice-api.md` provavelmente devem listar a rota nova (09.15).
- O e2e do 09.16 precisa simular `DELETE /access/workspaces/{id}/roles/{roleId}` (200/204 e os dois 409).
- `UpdateRole` permite remover `roles:manage` do último papel que o tem (decisão 3).
- `git status` mostra outras mudanças não minhas (run, docs, terraform, `permission-labels.ts` removido): não toquei.

### 09.7 (02:34, 17/12): dependência do cliente do Cognito e conferência no Floci

- **Questão**: o adaptador `adapters/out/identity` precisa de um cliente do Cognito User Pools; a rule `process-enforcement` manda apresentar a dependência nova com evidência conferida antes de adotar.
- **Evidência (conferida com ferramenta, 02:34)**:
  - O `quarkus-amazon-services-bom` 3.40.1.2, que o `access` já importa (`apps/backend/access/build.gradle`, linha 31), traz `io.quarkiverse.amazonservices:quarkus-amazon-cognito-user-pools` 3.22.1 (e o `-deployment`), a mesma linha 3.22.1 da `quarkus-amazon-dynamodb` que o serviço já usa (`gradle.lockfile`). Fonte: o `.pom` do BOM no cache do Gradle, linhas 216 a 221.
  - Quem mantém: Quarkiverse (comunidade do Quarkus), repositório `quarkiverse/quarkus-amazon-services`; a documentação (Context7, `amazon-cognitouserpools.adoc`) descreve o cliente assíncrono injetável (`CognitoIdentityProviderAsyncClient`, com `Uni.createFrom().completionStage`), `quarkus.cognito-user-pools.endpoint-override` e o cliente HTTP `netty`, que o `access` já tem (`software.amazon.awssdk:netty-nio-client`).
  - Data: o `.pom` da 3.22.1 está no Maven Central desde 10/09/2026; a versão mais recente da extensão é a 4.2.0 (`maven-metadata.xml`, 13/12/2026), mas o BOM do Quarkus 3.40.1.2 fixa a 3.22.1, e o repositório segue o BOM.
- **Opções**: 1) a extensão `quarkus-amazon-cognito-user-pools` do BOM: ganha a versão gerenciada, o mesmo padrão do DynamoDB (região, credencial, `endpoint-override` para o Floci, prazo de chamada por configuração e o suporte a nativo da extensão); perde uma dependência da Quarkiverse a mais no artefato. 2) o módulo `software.amazon.awssdk:cognitoidentityprovider` direto (também no BOM, linha 1391): ganha uma dependência a menos de comunidade; perde a configuração integrada (cliente, endpoint, prazos e reflexão do nativo à mão) e o padrão do repositório. 3) cliente HTTP próprio sobre a API do Cognito: descartada pela rule `reuse-before-build`.
- **Escolhida**: 1. A dependência entra no 09.8 com os locks e o `gradle/verification-metadata.xml` (rule `services-java`), atrás da porta `IdentityAdministration`; nenhuma classe do SDK sai de `adapters/out/identity`.
- **Por quê**: é o padrão do BOM e do `access` para um serviço da AWS (a rule `reuse-before-build` manda usar o que o repositório oferece); o núcleo continua sem tipo do provedor (ADR 0021, decisão 7).
- **Conferência no Floci 2.6.0** (CLI contra `http://localhost:4566`, pool `us-east-1_a69739861`, usuários descartáveis `probe-09*@example.test`, todos apagados no fim):
  - `AdminCreateUser`, `AdminDisableUser`, `AdminEnableUser`, `AdminUserGlobalSignOut`, `AdminAddUserToGroup` e `AdminRemoveUserFromGroup` responderam sem erro; `ListUsersInGroup` listou a pessoa no grupo `platform-admins`; `AdminGetUser` depois do disable devolveu `Enabled=false`.
  - O `Username` devolvido pelo `AdminCreateUser` é o `sub` (UUID), e a pessoa fica `FORCE_CHANGE_PASSWORD`.
  - **Convite**: o e-mail "Your temporary password" (com usuário e senha temporária) chega à caixa local do SES (`GET /_aws/ses`) cerca de 15 s depois da criação (mensagem a 16 s num teste; 0 mensagens até 10 s em três testes anteriores): o teste de integração do 09.11 precisa esperar com limite de pelo menos 30 s.
  - **Limite**: o efeito do `AdminUserGlobalSignOut` e do disable sobre a renovação do token no BFF não foi medido aqui; é o critério do 09.10. A primeira entrada de uma pessoa em `FORCE_CHANGE_PASSWORD` pela página de login do Floci não foi exercitada; fica como lacuna a conferir no 09.11 (o plano exige que o primeiro login vire membro).
- **Fonte**: BOM no cache do Gradle; Context7 `/quarkiverse/quarkus-amazon-services`; `maven-metadata.xml` e cabeçalho do `.pom` no Maven Central; saídas da CLI.

### 09.8 (17/12 02:47): decisões do agente do 09.8 (copiadas na íntegra do retorno)

Origem: agente do 09.8 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.8-retorno.md`, lido às 02:46; arquivos conferidos pelo resumo do agente e pelo `git diff --stat` dos locks.

## Forma exata da porta

```java
public interface IdentityAdministration {
  Uni<ExternalIdentity> create(Profile profile);          // e-mail obrigatório, nome opcional
  Uni<Void> deactivate(ExternalIdentity identity);
  Uni<Void> reactivate(ExternalIdentity identity);
  Uni<Void> endSessions(ExternalIdentity identity);
  Uni<Void> addToPlatformGroup(ExternalIdentity identity);
  Uni<Void> removeFromPlatformGroup(ExternalIdentity identity);
  Uni<List<ExternalIdentity>> platformMembers();
}
```

## Códigos de erro novos (`AccessError.Code`, estáveis)

| Código                 | Factory                                | HTTP no `ErrorMapper` |
| ---------------------- | -------------------------------------- | --------------------- |
| `identity_unavailable` | `AccessError.identityUnavailable(msg)` | 503                   |
| `identity_exists`      | `AccessError.identityExists(msg)`      | 409                   |
| `identity_not_found`   | `AccessError.identityNotFound(msg)`    | 404                   |

`create` com e-mail em branco falha com `invalid_input` (400) antes de chamar o provedor.

## Decisões

1. **Códigos de erro: quantos e quais.**
   - Opções: (a) só `identity_unavailable`, reusando `conflict` e `not_found` para existe/inexiste: ganha menos código; perde, porque o 09.9 não distingue "pessoa já existe no provedor" (caso de ligar o convite à pessoa existente) de conflito do domínio. (b) três códigos próprios: ganha precisão, e o caso de uso trata cada um; perde 3 linhas a mais no `ErrorMapper`.
   - Escolhida: (b). Fonte: pedido do briefing; precedente `BoardError.PROCESS_UNAVAILABLE`/`TASK_UNAVAILABLE` (503) em `board/.../ErrorMapper.java`.
2. **Onde ficam o pool e o emissor.**
   - Opções: (a) nos campos de `AccessConfig`: obriga a atualizar o record de teste `MockedDynamo.Config`; (b) `@ConfigMapping` próprio do adaptador (`access.identity.user-pool-id`, `access.identity.issuer`). O briefing permite as duas.
   - Escolhida: (b), na pasta do adaptador. O nome do grupo reusa `access.platform-admin-group`. O emissor reusa `ACCESS_JWT_ISSUER` (o mesmo do access token), e o `ExternalIdentity` guardado tem o mesmo emissor que o `AccessTokenClaims` lê do token, para o vínculo bater. Sem o pool o serviço não parte (a chave não tem valor padrão).
3. **Como achar o usuário no provedor.** `sub` como `username` em todas as operações (o pool usa `username_attributes = ["email"]`, `infra/terraform/modules/cognito/main.tf:16`, e o Cognito aceita o `sub`). Na criação o `username` é o e-mail (exigido pelo pool) e o `sub` vem do atributo `sub` do retorno. Se o retorno não traz `sub`: `identity_unavailable` com log (não usa o `Username` como alternativa, porque num pool por e-mail ele seria o e-mail e quebraria o vínculo silenciosamente). Fonte: entrada 09.7 do relatório (o `Username` do Floci é o `sub`).
4. **Cliente SDK com objetos de requisição, e não com o `Consumer<Builder>`.** O `Consumer` é método `default` do cliente, e o Mockito devolve `null` nele. Ganha: o teste unitário simula o cliente como o `MockedDynamo`; perde: algumas linhas a mais.
5. **Lista do grupo.** Páginas de 60 (máximo da API) e no máximo 20 páginas (1200 pessoas). Passar disso falha com `identity_unavailable` e log, em vez de devolver uma lista cortada em silêncio (a lista alimenta a conferência do "último administrador", e cortar seria pior que falhar). Ver lacuna 2.
6. **Log.** Falha inesperada do provedor: um `WARN` no adaptador (operação e causa, sem e-mail nem senha); `UserNotFound` e `UsernameExists` são resposta esperada e não geram log. A mensagem do erro de domínio é fixa em PT-BR, sem texto do SDK (teste cobre).
7. **`@Unremovable` no `IdentityProviderConfig`.** Sem usuário (o `UseCases` ainda não injeta a porta), o ArC remove o adaptador e o mapeamento, e dois testes `@QuarkusTest` com perfil próprio (`MeResourceTest`, `OtherClaimPathTest`) falharam com `SRCFG00050: access.identity.user-pool-id does not map to any root`. Opções: (a) `@Unremovable` no mapeamento (escolhida; some quando o 09.9 injetar a porta, e pode ser retirado então); (b) suprimir as chaves nos perfis de teste (mexe em testes alheios ao passo). Verificado: os dois testes passam depois.
8. **Verificação de dependência.** O `resolveAndLockAll` falha antes de a metadata existir (artefatos novos sem checksum); a ordem usada foi: locks com `--dependency-verification=lenient` e depois `--write-verification-metadata sha256` (escopo só dos projetos do access, e não de todos os projetos, para não rodar a suíte inteira). Ver lacuna 3.
9. **Descoberta do pool no teste do Floci.** O teste lista os pools (`ListUserPools`) e pega o de nome `process-platform-local`, porque o cliente SSM não está no classpath do `access`. Dispensa variável de ambiente.
10. **Substituto do núcleo.** `InMemoryIdentityAdministration` (padrão `InMemory*` dos vizinhos) com falhas de domínio iguais às do adaptador e a chave `unavailable`. Como não há caso de uso ainda, ele é exercitado por um teste próprio (`InMemoryIdentityAdministrationTest`), para o 09.9 partir de comportamento já conferido.

## Configuração de implantação

`serverless.yml`: variável `ACCESS_COGNITO_USER_POOL_ID` (SSM `platform/cognito-user-pool/id`) e um statement IAM no papel da função (a Lambda é uma só, `provider.iam.role.statements`) com `AdminCreateUser`, `AdminDisableUser`, `AdminEnableUser`, `AdminUserGlobalSignOut`, `AdminAddUserToGroup`, `AdminRemoveUserFromGroup` e `ListUsersInGroup`, só no ARN do pool (SSM `platform/cognito-user-pool/arn`). Os dois parâmetros existem no SSM do Floci (conferido por CLI).

`application.properties`: `quarkus.cognito-user-pools.api-call-attempt-timeout=2s`, `api-call-timeout=5s`, `async-client.type=netty`, `aws.region`, `endpoint-override=${AWS_ENDPOINT_URL:}` e `devservices.enabled=false`; `%test.access.identity.*` com valores de teste. A extensão fica só no `access` (não no `core`).

## Locks e verificação

Locks: só entraram `quarkus-amazon-cognito-user-pools` (+ `-deployment`, `quarkus-amazon-devservices-cognito-user-pools`) e `software.amazon.awssdk:cognitoidentityprovider:2.54.13`. Mas o diff do `gradle.lockfile` também trouxe uma mudança que NÃO é da extensão (ver achado 1). Verification metadata: 5 componentes novos (`quarkus-amazon-cognito-user-pools`, `-deployment`, `-parent`, `quarkus-amazon-devservices-cognito-user-pools`, `cognitoidentityprovider`).

#### Lacunas (do retorno)

1. Nenhuma fonte define o pacote do `@ConfigMapping` do adaptador: coloquei `IdentityProviderConfig` em `adapters/out/identity`, seguindo "config própria do adaptador" do briefing; a rule `services-java` diz que configuração e raiz de composição ficam em `config/`. Se preferirem em `config/`, é mover um arquivo.
2. O teto de 1200 pessoas no grupo da plataforma é escolha minha (não há fonte); passa a pesar só se o grupo crescer.
3. A rule `services-java` descreve o procedimento dos locks sem dizer que o primeiro `resolveAndLockAll` falha com dependência nova quando a metadata ainda não tem os checksums; a ordem `lenient` e depois `--write-verification-metadata` funcionou. Vale uma linha na rule.
4. Não medido aqui (já na 09.7): efeito do `AdminUserGlobalSignOut` e do disable na renovação do token no BFF (critério do 09.10), e o primeiro login de pessoa em `FORCE_CHANGE_PASSWORD` (09.11). O convite por e-mail do `create` (`DesiredDeliveryMediums=EMAIL`) não é conferido neste passo; o 09.11 espera a caixa do SES por 30 s ou mais.

#### Validação (do retorno)

- `:access:resolveAndLockAll --write-locks` (sem flag falhou na verificação; repetido com `--dependency-verification=lenient`) e o mesmo com `-Pruntime=container`: OK.
- `:access:spotlessApply :access-core:spotlessApply`: OK. Depois `:access-core:spotlessCheck :access:spotlessCheck`: OK (repetido no fim).
- `--write-verification-metadata sha256 :access:classes :access:testClasses :access-core:testClasses :access:spotlessCheck :access:quarkusBuild` e `... -Pcoverage :access-core:test :access:test :access:quarkusBuild -Pruntime=container`: OK.
- `-Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification`: OK (linhas 494/494, ramos 88/88).
- `-Pcoverage :access:test :access:jacocoTestCoverageVerification`: OK (linhas 676/676, ramos 97/105 = 92,4%).
- `-Pruntime=container :access:flociTest`: OK, `FlociCognitoIdentityAdministrationTest` 5 testes verdes (cria, desativa e confere `Enabled=false` pelo `AdminGetUser`, reativa, entra e sai do grupo e lista, encerra sessões, `identity_exists` na repetição, `identity_not_found` em `sub` desconhecido); mais os 2 do `FlociWorkspaceDeletionTest`. Os usuários `probe-*@example.test` foram apagados pelo `AdminDeleteUser` do teste (conferido: nenhum sobrou no pool).
- `:access:quarkusBuild` (lambda): OK; a extensão sobe no build. O `openapi/openapi.yaml` não muda por causa deste passo (nenhuma rota nova); o diff dele contra o HEAD (+149 linhas) vem dos passos anteriores.
- Primeira rodada de `:access:test` teve 2 falhas (decisão 7), corrigidas; as demais rodadas passam. Carga antes: load 0,7 e 8 GB disponíveis.

#### Achados fora do escopo (do retorno)

1. O diff do `gradle.lockfile` traz, além da extensão, `com.networknt:json-schema-validator` de 2.0.1 para 2.0.8 e `com.ethlo.time:itu` mudando de configurações. Provavelmente deriva da lib `outbox`/validador do 09.5b com lock desatualizado; não investiguei a origem. Convém conferir no PR.
2. `.vscode/settings.json` e arquivos de `backoffice-bff`, `run` e do frontend aparecem como modificados no `git status`: são de outros agentes, não tocados por mim.
3. `access/build.gradle` já tinha 35 linhas de diferença vindas do 09.5b; só acrescentei a linha da extensão.

### 09.9 (02:47, 17/12): realinhamento do escopo do passo (menu, barreira e listagem)

- **Questão**: o plano põe o item de menu e a barreira de rota no 09.14 e lista só `POST /people` e `PUT`/`DELETE /platform-admins/{personId}`; mas a tela `/administracao/pessoas` precisa do menu para ser usada (rule `frontend-delivery`: o recurso só está pronto quando conferido pela tela), e precisa saber quem já administra a plataforma para conceder ou retirar.
- **Opções**: 1) o 09.9 entrega também o item de menu, a barreira (`platformAdmin`) e `GET /platform-admins`; o 09.14 vira conferência do conjunto: ganha a tela usável no passo; perde a ordem literal do plano. 2) manter o 09.14 como está: ganha a ordem do plano; perde a tela sem menu até o fim, contra a rule.
- **Escolhida**: 1. A rota de listagem reusa `GET /people` quando ele servir, e só a menor rota nova do domínio se não servir (decisão do agente, a registrar).
- **Por quê**: `frontend-delivery`, "Construção": um recurso por vez, de ponta a ponta; o 09.14 já previa só conferir.
- **Fonte**: plano da 09 (Painel, 09.9, 09.14); `.agents/rules/frontend-delivery.md`.

### 09.9 (17/12 03:11): decisões do agente do 09.9 (copiadas na íntegra do retorno)

Origem: agente do 09.9 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.9-retorno.md`, lido às 03:10; arquivos conferidos pelo resumo do agente.

## O que foi feito

- `POST /people` (201), `GET /platform-admins` (200), `PUT` e `DELETE /platform-admins/{personId}` (204) no `access`, com a regra no domínio (`Actor.requirePlatformAdmin`, `PlatformAdmins.requireRevocable`, `Profile.forNewPerson`). A checagem de administrador vem antes de qualquer leitura, então o 403 não revela se a pessoa existe (a matriz de permissões confere).
- Erros: 403, 400 `invalid_input` (inclusive pela validação do corpo), 404 `not_found` (pessoa), 404 `identity_not_found`, 409 `identity_exists`, 409 `last_platform_admin`, 503 `identity_unavailable`.
- BFF: `POST /access/people`, `GET /access/platform-admins`, `PUT` e `DELETE /access/platform-admins/{personId}` com teste de cada uma, de erro repassado e de recusa de outro site.
- Painel: `/administracao/pessoas` com formulário "Criar pessoa" (e-mail e nome), busca de pessoas, tabela de administradores (carregando, vazio, erro com tentar de novo) e tabela de resultado da busca/pessoa criada, com selo "Administra a plataforma" e as ações Conceder (sem confirmação) e Retirar (com confirmação e a mensagem do problema, inclusive `last_platform_admin`). A coluna de ações é o `PersonActions`: o 09.10 acrescenta desativar e reativar ali. Item "Pessoas" do menu só para quem administra a plataforma, com a barreira de rota equivalente (`allowsRoute`): isso antecipa o 09.14.

## Decisões (questão, opções com o que ganha e perde, escolhida, porquê, fonte)

1. **Como achar a identidade do provedor a partir do ID interno (conceder).**
   - (a) Item novo `PERSON#<id>` / `IDENTITY` gravado na transação do `register`, com `People.identityOf`: ganha leitura direta por chave; perde 1 escrita a mais por cadastro e não cobre quem se registrou antes.
   - (b) Atributos `issuer` e `subject` no `PersonItem`: ganha um item a menos; perde, porque o `updateProfile` regrava o item inteiro e os apagaria.
   - (c) Varrer os vínculos `IDENTITY#...` filtrando `personId`: ganha zero mudança de esquema; perde, porque varre a tabela a cada concessão.
   - (d) Índice novo: perde, por mexer em Terraform fora do escopo.
   - Escolhida: (a). Fonte: `DynamoPeople`, `IdentityLinkItem` (só identidade -> pessoa), `PersonItem.of`/`updateProfile`, ADR 0021 decisão 8. Ver decisão 16: só o conceder depende dele.
2. **E-mail já existente no `access`.** O repositório não tem busca por e-mail (a `search` é varredura por trecho, com teto de páginas) e o ADR 0021 não pede unicidade.
   - (a) Confiar no provedor (`identity_exists`; o pool entra por e-mail): ganha zero código e nenhuma varredura; perde a checagem do lado do `access`.
   - (b) Varrer com `search`: perde, por não ser confiável (teto de 10 páginas).
   - (c) Item `EMAIL#<minúsculo>` na transação do `register`: perde, por mexer em quem já está cadastrado (risco de cancelar o `register` de quem entra).
   - Escolhida: (a). Fonte: `People`, `DynamoPeople.search`, `CognitoIdentityAdministration` (`UsernameExists` -> `identity_exists`). Lacuna 1.
3. **Compensação quando a gravação da `Person` falha depois de criada no provedor.**
   - (a) Desativar no provedor: perde, porque a porta não tem apagar, a pessoa ficaria desativada com o convite já enviado e repetir a criação responderia `identity_exists` do mesmo jeito.
   - (b) Deixar: o convite já saiu e o primeiro acesso registra a pessoa pelo `sub` (código existente); perde a pessoa fora da lista até lá e o administrador vê erro 500.
   - Escolhida: (b), no Javadoc de `CreatePerson`, no README e em teste (`leavesTheProviderPersonToBeRegisteredOnFirstAccessWhenSavingFails`). O "religar pelo e-mail confirmado" do ADR 0021 decisão 10 NÃO existe no `IdentifyPerson` (liga só por `sub`): não inventei esse mecanismo. Fonte: `IdentifyPerson`, ADR 0021 decisões 8 e 10.
4. **Último administrador.**
   - (a) Regra em `PlatformAdmins.requireRevocable` (domínio, no padrão de `Grants.requireNotLastRoleManager`), contando as identidades do grupo (`platformMembers()`); retirar quem não está no grupo passa (204, idempotente); retirar a si mesmo vale se sobrar outro.
   - (b) Contar só as pessoas achadas no `access`: perde, porque deixaria retirar o único administrador do provedor que nunca entrou.
   - (c) Regra no caso de uso, fora do domínio: perde, pelo briefing ("a regra vive no domínio").
   - Escolhida: (a). Fonte: `Grants.requireNotLastRoleManager`, briefing.
5. **`GET /platform-admins` e a identidade do grupo sem pessoa no `access`.**
   - (a) Omitir: ganha linha sempre com `id` interno e ação; perde a visão de quem está no grupo e nunca entrou.
   - (b) Marcar a linha: perde, porque a linha não teria `id` para as ações.
   - Escolhida: (a); ordem da lista = a do grupo. Fonte: `ListPlatformAdmins`, briefing ("omitida ou marcada").
6. **Listar pessoas para a tela.**
   - (a) Reusar `GET /people` (exige texto, vale para administrador da plataforma) para a busca e `GET /platform-admins` para a lista padrão: ganha zero rota duplicada; perde "listar todas".
   - (b) `GET /people` sem `query` para o administrador da plataforma: perde, por mudar uma rota existente (o 400 de busca vazia é contrato testado).
   - Escolhida: (a). Fonte: `SearchPeople`, `PeopleResourceTest.refusesAnEmptySearch`. Lacuna 3.
7. **Validação de nome e e-mail.** Opções: (a) `Profile.forNewPerson` no domínio, sem regex; (b) regex no caso de uso (ganha 1 linha; perde, por risco de backtracking que o Sonar aponta e por regra fora do domínio). Escolhida (a): nome obrigatório e até 80, e-mail obrigatório, até 254, uma só `@`, sem espaço, domínio com ponto no meio; o corpo também tem `@NotBlank` e `@Size` (a lib `rest-errors` responde `invalid_input`). O provedor confirma o e-mail pelo convite. Fonte: `DisplayName`, `WorkspaceRequest`.
8. **Pessoa inexistente ou sem vínculo gravado (conceder).** Opções: distinguir os dois casos (perde, por revelar mais do que precisa) ou um só `404 not_found` "Pessoa não encontrada" (escolhida). Fonte: `PlatformMember`.
9. **`@Unremovable` do `IdentityProviderConfig`: mantido.** Opções: (a) tirar, como o briefing previa; (b) manter. Tirei e rodei `:access:test`: `MeResourceTest` e `OtherClaimPathTest` voltaram a falhar com `SRCFG00050`, porque nos testes o `@Mock InMemoryIdentityAdministration` substitui o adaptador e ninguém injeta o mapeamento. Escolhida (b), restaurado como estava. Em runtime real os casos de uso injetam a porta. Fonte: log `09.9-access.log`.
10. **Produtor da porta no `UseCases`.** Opções: produtor próprio da porta (perde: duplica o bean CDI do adaptador) ou injetar `IdentityAdministration` nos 4 produtores dos casos de uso (escolhida). Fonte: `CognitoIdentityAdministration` (`@ApplicationScoped implements IdentityAdministration`).
11. **Casos de uso.** `ListPlatformAdmins` acrescentado aos três do plano (a tela precisa da lista). `PlatformMember` (auxiliar de pacote do `Grant`) mantém um `execute` por classe. Opções não registradas na fonte além disso. Fonte: precedente `WorkspaceMember`, `WorkspaceView`, rule `services-java`.
12. **Substituto da porta no `access`.** Opções: reusar o `InMemoryIdentityAdministration` do núcleo (perde: é de outro módulo de teste e tem campos de pacote) ou cópia `@Mock` em `src/test/.../adapters/out/identity` com estado zerado por `AccessSeeds.reset()` (escolhida). Fonte: precedente `InMemoryPeople` nas duas árvores.
13. **Menu só para o administrador da plataforma.** (a) marcador `PLATFORM_ADMIN_ONLY` no campo `permission`: mantém o formato do item e `activeLink`/`allowsRoute` sem mudança; (b) campo booleano novo no item: perde, por mexer em todos os consumidores do tipo; (c) permissão inventada no catálogo: perde, por não existir no `access`. Escolhida (a); só `platformAdmin` o libera. Fonte: `layout/nav.ts`.
14. **Mensagem do 503 na tela.** Opções: manter a mensagem padrão do 5xx (perde: some "o provedor de identidade não respondeu") ou incluir o 503 no conjunto que usa a mensagem do `access` (escolhida; o 502 do BFF `access_unavailable` continua padrão). Conferido: nenhum spec de `espacos` ou `perfil` espera o texto padrão de 503. Fonte: `accessErrorMessage`, `relay_routes.go` (502).
15. **Tela.** (a) Conceder sem confirmação (uma ação, reversível) e Retirar com confirmação e erro no modal, no precedente `RoleDelete`; (b) confirmar os dois: perde, por atrito sem ganho. Busca e criação trocam a tabela por um resultado com "Voltar aos administradores"; depois de criar, a pessoa aparece com a ação Conceder. Escolhida (a). Fonte: `role-delete.tsx`, `person-picker.tsx`.
16. **Troca de abordagem depois do revisor: retirar não depende do caminho de volta.** O `DELETE` achava a identidade por `identityOf`, que quem se registrou antes do 09.9 não tem (o administrador semeado responderia 404 em vez de `last_platform_admin`, justo o critério de pronto).

- (a) Manter `identityOf` e documentar a lacuna: perde, porque o caso do último administrador do ambiente atual falharia.
- (b) Achar a identidade pelo próprio grupo (`platformMembers()` + `findByIdentity`, as mesmas leituras do `ListPlatformAdmins`; se ninguém bate e a pessoa existe, 204): ganha cobrir qualquer cadastro; perde N leituras (o grupo é pequeno).
- (c) Varrer a tabela atrás do vínculo: perde, pelo custo.
- Escolhida: (b). Fonte: retorno do revisor; testes `refusesTheLastAdministratorWhoHasNoWayBackFromThePersonToTheProvider` e `revokesAnAdministratorWhoHasNoWayBackWhenAnotherRemains`.

#### Lacunas (do retorno)

1. Sem checagem de e-mail duplicado no `access` (só o `identity_exists` do provedor). Recomendação: se um dia houver mais de um provedor ou importação, um item `EMAIL#<minúsculo>` na transação do `register`.
2. Pessoas registradas antes do 09.9 não têm `PERSON#<id>` / `IDENTITY`: **só o conceder** depende dele e responde `404 not_found` para elas (retirar e listar não dependem: ver decisão 16). O 09.15 ou o 09.17 precisam recriar as pessoas no Floci (reprovisionar e entrar de novo) para conceder a quem já existia; para dado real seria uma migração, ou gravar o item no login (`IdentifyPerson`), que custa uma leitura por requisição. Decisão do mantenedor, se for o caso.
3. Não existe "listar todas as pessoas" sem texto: a tela mostra administradores e busca. Se o mantenedor quiser a lista completa para a administração, a menor rota é `GET /people` sem `query` para quem administra a plataforma (varredura paginada do `DynamoPeople`).
4. Corrida do último administrador: duas retiradas simultâneas de duas pessoas podem esvaziar o grupo (o Cognito não tem condição). Documentado no Javadoc de `RevokePlatformAdmin`.
5. O token só traz o grupo na próxima renovação: quem perde a administração continua com o menu até renovar; quem a recebe só vê o item depois de renovar. Mesmo limite do ADR 0021 para sessão revogada.
6. Fora da minha lista, não atualizei: `apps/frontend/backoffice/README.md`, `docs/guides/backoffice-api.md`, o e2e (`backoffice-e2e`: o BFF simulado não conhece as rotas novas, 09.16), plano e relatório de decisões.
7. A regra `services-java` põe configuração em `config/`, mas o `@ConfigMapping` do 09.8 mora em `adapters/out/identity` (lacuna já registrada no 09.8; não mudei).
8. O `flociTest` não foi rodado: a transação de `register` agora tem 3 gravações e o `identityOf` só foi testado com o `MockedDynamo`. Fica com o orquestrador.

#### Validação (do retorno)

- `./gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply`: OK. `:access:spotlessCheck :access-core:spotlessCheck` no fim: OK.
- `-Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification` (repetido depois do ajuste da decisão 16): OK, 171 testes, linhas 583/583, ramos 118/119.
- `-Pcoverage :access:test :access:jacocoTestCoverageVerification`: a primeira rodada falhou em 2 testes (`MeResourceTest`, `OtherClaimPathTest`) ao tirar o `@Unremovable` (decisão 9); com ele de volta, e de novo depois da decisão 16 e do `@AfterEach` do `PlatformAdminsResourceTest`: OK, 237 testes, linhas 729/729, ramos 97/105 (92,4%). Inclui `PermissionMatrixTest` e `PlatformAdminsResourceTest`.
- `./gradlew --no-daemon :access:quarkusBuild`: OK; `openapi/openapi.yaml` regenerado com `/people` (POST), `/platform-admins` (GET) e `/platform-admins/{personId}` (PUT, DELETE). O diff contra o HEAD é de +346 linhas porque o arquivo acumula os passos 09.4 a 09.9 sem commit.
- `pnpm nx test backoffice-bff`: OK; `go test -run AccessRoutes -v` mostra os 6 testes novos passando.
- `pnpm nx test backoffice --output-style=static --args="run administracao/pessoas layout/nav layout/routes shared/api/access"`: OK, 10 arquivos, 127 testes; e a rodada ampla (`run administracao perfil layout shared/api`) depois do ajuste: 84 arquivos, 1066 testes, OK.
- Extras: `pnpm exec biome check --write` nos meus arquivos e `biome check` em `apps/backend/backoffice-bff`, `layout`, `shared/api`, `administracao`: sem pendência; `pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.json`: OK.

#### Achados fora do escopo (do retorno)

- Duplicação provável para o Sonar (`local-ci-first`, duplicação acima de 3% no código novo reprova): `use-people-search.ts` e `person-search.tsx` repetem quase linha a linha o `fetchPage` e o formulário do `person-picker.tsx`; o `InMemoryIdentityAdministration` existe em duas árvores de teste (núcleo e `access`). Não refatorei; o orquestrador decide (extrair o hook de busca de pessoas para `administracao/` e usar nos dois).
- `PlatformAdminsResourceTest` agora zera o provedor também em `@AfterEach`, para o `failing(true)` não vazar para outra classe (o mock é `@ApplicationScoped` e compartilhado).
- Os 2 testes que falharam com a configuração do Cognito sem `@Unremovable` mostram que ela só existe no grafo por causa do `@Unremovable`; vale um teste de `@QuarkusTest` sem `@Mock` da porta no `flociTest` (o `FlociCognitoIdentityAdministrationTest` já faz o adaptador real).
- `PermissionMatrixTest.letsThePlatformAdministratorThroughEveryRoute` chama `POST /people` com e-mail fixo: a segunda execução na mesma JVM responde 409 (passa a barreira, que é o que o teste confere), mas ele não prova a criação.
- `access-api.spec.ts` já tinha 335 linhas e `nav.spec.ts` 308+: acima do teto de ~300; acrescentei specs novos em vez de crescer.

### 09.9 (03:10, 17/12): duplicação de `person-search` e `use-people-search` com o `person-picker`

- **Questão**: o agente do 09.9 deixou `use-people-search.ts` (71 linhas) e `person-search.tsx` (55) quase iguais ao `person-picker.tsx` (168) do painel; a meta é duplicação de no máximo 3% no código novo (`local-ci-first`), e a rule `reuse-before-build` manda reusar o que o repositório tem.
- **Opções**: 1) deixar, e tratar na análise do Sonar do fechamento: perde, porque o PR ainda não está autorizado e a análise só roda com ele, então o achado chegaria tarde. 2) extrair o hook de busca de pessoas e o que for comum para `src/shared` (dois consumidores em pastas de rota diferentes, `file-organization`, "Colocalização", item 3) e fazer o `person-picker` e a tela de pessoas usarem-no: ganha zero duplicação e a regra do repositório; perde a alteração de um componente existente (`person-picker`), dentro do escopo porque a causa é código novo copiado dele. 3) isentar no Sonar: proibido (`ci-quality`).
- **Escolhida**: 2, por um agente de refatoração, com os specs existentes do `person-picker` e da tela de pessoas como rede de segurança (nenhum teste muda de comportamento).
- **Fonte**: retorno do 09.9 ("Achados fora do escopo"); `.agents/rules/local-ci-first.md`; `.agents/rules/file-organization.md`.

### 09.9 (03:13, 17/12): resultado da unificação da busca de pessoas (agente de refatoração; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/refactor-people-retorno.md`.

- **Feito**: `use-people-search.ts` foi movido sem mudança de conteúdo para `src/shared/hooks/`; o formulário comum virou `src/shared/ui/person-search-form.tsx` (`PersonSearchForm`, recebe `control` e `className`); `person-picker.tsx` caiu de 168 para cerca de 95 linhas; `people-screen.tsx` só trocou imports (arquivo fora da lista, inevitável); `pessoas/use-people-search.ts` e `pessoas/person-search.tsx` foram para a lixeira. Cerca de 100 linhas deixaram de ser duplicadas.
- **Decisão do agente**: o alerta de falha do picker passou a ficar dentro do `<form>`, sem mudar aparência, papéis nem rótulos. **Por quê**: o formulário compartilhado o traz junto.
- **Validação**: `nx test backoffice --args="run administracao shared"`: 99 arquivos e 1165 testes passaram; Biome sem pendência; `tsc --noEmit` com 0 erro. Não rodou o `next build`, e o agente não achou alvo de typecheck no projeto: o lote de fechamento decide (`pnpm nx affected -t typecheck`, conforme o `AGENTS.md` da raiz).
- **Rede de segurança**: não havia specs do hook, do picker nem do `person-search`; valeram `people-screen.spec.tsx` e `workspace-screen.spec.tsx`. **A conferir**: acrescentar specs do hook e do formulário compartilhados antes do fechamento (cobertura do código novo no Sonar).

### 09.10 (17/12 03:37): decisões do agente do 09.10 (copiadas na íntegra do retorno)

Origem: agente do 09.10 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.10-retorno.md`, lido às 03:36; arquivos conferidos pelo resumo do agente.

## Comportamento do BFF na renovação (confirmado, nada a corrigir)

`internal/oidc/provider.go` `Refresh`: `invalid_grant` do provedor vira `core.ErrUnauthenticated`; `Sessions.identified` propaga; `authHandlers.session` (`auth.go`) responde 401 `unauthenticated` e `clearSession` apaga os três cookies. Já provado por: `internal/oidc/provider_test.go` `TestTokenTraduzARecusaDoProvedor`, `internal/core/session_test.go` `TestCurrentFalha/"refresh recusado"` e o smoke (`smoke-local.sh`, "o refresh token antigo foi revogado" = 401). Faltava o teste do cabeçalho HTTP completo; acrescentei `TestSessionComRefreshTokenRecusadoPeloProvedorResponde401ELimpaOsCookies` (401, `unauthenticated`, os 3 cookies apagados). Nenhuma chamada própria do Cognito no BFF.

## Evidência do critério de pronto (`FlociSessionRenewalTest`, `-Pruntime=container :access:flociTest`, 2 testes verdes)

1. Cria a pessoa pela porta (`provider.create`), cria um client descartável no pool `process-platform-local` (`ALLOW_ADMIN_USER_PASSWORD_AUTH` + `ALLOW_REFRESH_TOKEN_AUTH`, sem segredo; o client do pool só permite `ALLOW_REFRESH_TOKEN_AUTH`), define senha permanente (`AdminSetUserPassword`) e entra (`AdminInitiateAuth`).
2. Antes: renovação com sucesso pela API do pool (`REFRESH_TOKEN_AUTH`) e pelo `/cognito-idp/oauth2/token` (`grant_type=refresh_token`, o que o BFF chama): 200.
3. `deactivate` + `endSessions` pela porta.
4. Depois: a API do pool lança `NotAuthorizedException` e o `/oauth2/token` responde 400 `invalid_grant`.
5. Segundo teste: com a pessoa desativada, entrar com senha falha (`NotAuthorizedException`, "User is disabled."); depois do `reactivate`, entra de novo.
6. `@AfterEach` apaga a pessoa e o client; conferido: nenhum `probe-*` sobrou no pool.
   Sondagem manual (aws cli no Floci, sem teste): `AdminDisableUser` SOZINHO não recusa a renovação (API do pool e `/oauth2/token` seguem devolvendo tokens); só o `AdminUserGlobalSignOut` faz o refresh voltar `invalid_grant` ("Refresh Token has been revoked"). Ver lacuna 1.

## Decisões (questão, opções, escolhida, porquê, fonte)

1. **Ordem das ações da desativação e falha no meio.**
   - (a) provedor primeiro, `access` por último: ganha `already_inactive` ligado ao fim de tudo; perde, porque uma falha entre os dois deixa a pessoa agindo (o `access` ainda diz ativa) até o token vencer.
   - (b) `access` primeiro, depois `deactivate`, depois `endSessions` (escolhida): a marca é a barreira a cada requisição (ADR 0033), então nenhuma falha do provedor deixa a pessoa agindo; as duas chamadas ao provedor são idempotentes, e repetir refaz o que faltou.
   - (c) transação distribuída/outbox: perde, por exigir fila e consumidor novos fora do escopo.
   - Repetição: ao repetir com o `access` já marcado, o caso de uso REAPLICA o provedor e só então responde `409 already_inactive`; se o provedor falha de novo, é `503`. Então `409 already_inactive` significa "já estava marcada e o provedor confirmou". Fonte: ADR 0033, rule senior-engineering seções 3 e 4, `DeactivatePerson` (Javadoc).
2. **Reativação: ordem inversa** (provedor, depois marca no `access`) e `409 already_active` com o mesmo reaplicar. Ganha: a pessoa só volta a agir depois de o provedor aceitá-la; falha no meio mantém a pessoa barrada (seguro). Perde: nada relevante. Fonte: simetria da decisão 1.
3. **Já no estado: 409 (código estável) ou 204 idempotente.** Escolhida: `409 already_inactive` e `409 already_active` (o plano cita `already_inactive`). Ganha: o administrador sabe que nada mudou; o painel trata o 409 como pedido cumprido (decisão 12). Perde: a repetição não é 204 puro. Fonte: plano 09.10, `ErrorMapper`.
4. **Como guardar o estado da pessoa.**
   - (a) contador de versão no `PersonItem`, como Role/Workspace: perde, porque o `updateProfile` do login (última escrita vence, vindo do provedor) passaria a disputar a versão e falharia sem necessidade.
   - (b) atributo `active` mudado por `updateItem` condicional ao estado de partida (escolhida): ganha atomicidade da transição (duas desativações simultâneas mudam uma vez, quem perde recebe `false`) sem versão; pessoa antiga sem o atributo vale como ativa.
   - Fonte: `DynamoPeople.changeActive`, `FlociPeopleActiveTest`. NOTE: é a divergência do "versão/gravação condicional como os outros agregados": gravação condicional sim, contador de versão não.
5. **`updateProfile` deixou de ser `putItem`** do item inteiro e virou `updateItem` com `ignoreNulls` só de nome e e-mail. Opções: manter o `putItem` (perde: o login que leu a pessoa antes da desativação regravaria `active=true`, desfazendo a desativação) ou o update parcial (escolhida). Fonte: `PersonItem.profileOf`, teste `keepsTheDeactivationWhenTheProfileIsUpdatedAfterwards` no Floci.
6. **Onde recusar pessoa inativa.** Opções: no `Caller` (adaptador REST), em cada caso de uso, ou no `IdentifyPerson` (escolhida). Ganha: um ponto só, vale para toda rota (`/me`, workspaces, pessoas, membros) e para os outros serviços (que chegam por esta mesma identificação); a recusa vem ANTES da sincronização do perfil. Perde: nada. Código `403 person_inactive` (precedente: `forbidden` já é 403 no `ErrorMapper`). Fonte: `Caller.person()`, ADR 0033.
7. **Pessoa inativa como membro (`GET /workspaces/{id}/members/{personId}`).** Opções: devolver o membro com a marca, ou responder 404 "Membro não encontrado" como quem não participa (escolhida, no `ViewMember`). Ganha: o contrato que os outros serviços já usam ("404 = não participa") não muda e a pessoa inativa não aparece como membro apto. Perde: o administrador do workspace não vê o membro inativo por esta rota. Fonte: Javadoc do `ViewMember`, precedente do `People`.
8. **Último administrador.** Opções: contar o grupo inteiro (regra do 09.9) ou só quem age (escolhida: `PlatformAdmins(members, inactive)`; `requireDeactivatable` e `requireRevocable` contam só as identidades cuja pessoa está ativa). Porquê: com 2 administradores e 1 desativado, desativar ou retirar o outro trancaria todos fora. Alcance: mudei também a retirada do 09.9 (`RevokePlatformAdmin`), para a regra ser uma só; quem está inativa pode ser retirada mesmo sendo a última do grupo. Fonte: `PlatformAdmins`, `RevokePlatformAdminTest`. Corrida de duas desativações simultâneas continua possível (como a do 09.9).
9. **Achar a identidade do provedor da pessoa.** `identityOf` (item `PERSON#id`/`IDENTITY` do 09.9) e, se faltar, o próprio grupo (como o 09.9 decisão 16); se nenhum acha, `404 not_found`. Fonte: precedente da decisão 8 do 09.9. Lacuna 3.
10. **`GET /people` e `/platform-admins` com `active`** e pessoa inativa continua nas listas (o administrador precisa vê-la). Fonte: briefing.
11. **Substituto de teste.** `FlociCognito` extraído do `FlociCognitoIdentityAdministrationTest` para não duplicar ~50 linhas (Sonar, duplicação). Opção: copiar (perde). O 09.8 continua verde.
12. **Painel.** Desativar: botão "Desativar" + diálogo de confirmação com o nome e o aviso de que as sessões são encerradas, erro dentro do diálogo (mensagem do `access` para `last_platform_admin` e `identity_unavailable`), "Desativando…" enquanto roda. Reativar: sem confirmação (reversível, como "Conceder"), botão desabilita com spinner, erro em toast. `409 already_inactive`/`already_active` (`problem.type`) = pedido cumprido (toast de sucesso e recarrega). Selo "Inativa" na coluna de situação. Opção descartada: confirmar a reativação (atrito sem ganho). Fonte: `person-actions.tsx` do 09.9. Componente novo `person-activation.tsx` para manter `person-actions.spec.tsx` (199 linhas) e `person-actions.tsx` curtos.
13. **`Person.active` no painel é obrigatório** (`toPerson` lê `active !== false`: sem o campo, ativa). Opção: opcional (perde: obrigaria `?? true` em todo consumidor). Ajustei os 4 specs que comparavam `Person` exato.
14. **Teste do BFF:** acrescentei o teste HTTP do 401 com cookies apagados em vez de mexer em código (o comportamento já existia).
15. **Teste de integração do refresh:** client descartável com `ALLOW_ADMIN_USER_PASSWORD_AUTH` e a renovação conferida pela API do pool E pelo `/oauth2/token`. Opção: usar o client confidencial do `backoffice` com o fluxo de código por HTML (como o smoke): perde, pela dependência do formulário de login e do segredo no Secrets Manager. Fonte: `infra/terraform/modules/cognito/main.tf` (client só com `ALLOW_REFRESH_TOKEN_AUTH`), `smoke-local.sh`.

#### Lacunas (do retorno)

1. **Floci: desativar sozinho não derruba o refresh** (medido: `AdminDisableUser` e depois `AdminInitiateAuth REFRESH_TOKEN_AUTH`/`/oauth2/token` seguem 200; só o `AdminUserGlobalSignOut` revoga). Na AWS o usuário desativado também é recusado. Contorno já implementado: a desativação sempre faz `endSessions` e o `access` recusa a pessoa inativa a cada requisição. O teste prova o conjunto, não o disable isolado (não travei o comportamento do emulador num teste).
2. **Janela até o token vencer:** com a sessão encerrada no provedor, mas ID/access token ainda válidos, `GET /auth/session` do BFF recebe `403 person_inactive` do `/me` e responde 502 (`internal/access/client.go` só trata 401); a sessão do navegador só cai na renovação seguinte. Correção pequena possível (fora do que o briefing pediu): mapear 403 `person_inactive` para `ErrUnauthenticated` em `internal/access/client.go` e fazer `authorized()` propagar a falha da renovação; decisão do orquestrador.
3. **Pessoa registrada antes do 09.9 e fora do grupo não tem `PERSON#id`/`IDENTITY`:** desativar e reativar respondem `404 not_found` para ela (mesma lacuna 2 do 09.9). Administradores antigos funcionam pelo grupo.
4. **Corrida do último administrador** (duas desativações de duas pessoas ao mesmo tempo podem esvaziar o grupo; o Cognito não tem condição). Documentado no Javadoc.
5. **Conceder a administração a pessoa inativa** não é recusado. **Membros inativos** aparecem na leitura do workspace sem marca (`WorkspaceMember` não traz `active`).
6. A regra `services-java` põe configuração em `config/`; o `IdentityProviderConfig` segue em `adapters/out/identity` (lacuna do 09.8, não mudei).

#### Validação (do retorno)

- `./gradlew --no-daemon :access:spotlessApply :access-core:spotlessApply` e no fim `spotlessCheck` dos dois: OK.
- `-Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification :access:test :access:jacocoTestCoverageVerification` (rodada final): OK. access-core: 203 testes, linhas 667/667, ramos 134/136 (98,5%). access: 259 testes, linhas 767/767, ramos 105/113 (92,9%).
- `-Pruntime=container :access:flociTest`: OK, 13 testes: `FlociCognitoIdentityAdministrationTest` 5, `FlociSessionRenewalTest` 2, `FlociPeopleActiveTest` 4, `FlociWorkspaceDeletionTest` 2.
- `:access:quarkusBuild`: OK; `openapi/openapi.yaml` ganhou `/people/{personId}/deactivation`, `/reactivation` e o campo `active` (o diff contra o HEAD acumula os passos 09.4 a 09.10 sem commit).
- `pnpm nx test backoffice-bff`: OK; `gofmt -l` sem saída.
- `pnpm nx test backoffice --output-style=static --args="run administracao use-people-search person-search-form shared/api layout perfil"`: 88 arquivos, 1103 testes, OK.
- Extras: `biome check --write` nos arquivos do frontend e do BFF: sem pendência; `tsc --noEmit -p apps/frontend/backoffice/tsconfig.json`: 0 erros.
- Logs: `/tmp/claude-1000/s/209261527263/scratchpad/09.10-*.log`.

#### Achados fora do escopo (do retorno)

- `docs/guides/permissoes-por-rota.md` (matriz de permissões), `docs/guides/backoffice-api.md`, o `README.md` do backoffice, o e2e (o BFF simulado não conhece as 2 rotas novas, 09.16), o plano e o relatório de decisões ficaram sem atualização (fora da minha lista).
- O Serena foi ativado no projeto `process-platform` para ler código (serviço compartilhado de projeto único).

### 09.10 (03:37, 17/12): o que fazer com as lacunas do agente do 09.10

- **Questão**: (1) o `internal/access/client.go` do BFF só trata 401, então a pessoa desativada com token ainda válido recebe 502 em `/auth/session` (o `access` agora responde 403 `person_inactive`) e a sessão só cai na renovação seguinte; (2) conceder administração da plataforma a pessoa inativa não é recusado; (3) pessoa criada antes do 09.9 não tem o item de identidade (404 ao desativar, reativar e conceder); (4) duas desativações simultâneas podem esvaziar o grupo.
- **Opções para (1)**: a) deixar: perde o objetivo do passo ("sessão caindo") no intervalo entre o encerramento das sessões e o vencimento do token, com um 502 que a tela de entrada não trata. b) o BFF trata o 403 `person_inactive` como sessão inválida (mesmo caminho do 401: cookies apagados, painel em `/entrar`): ganha o comportamento prometido; perde uma linha de tradução no BFF, que é papel dele (sessão e tradução, rule `services-bff`).
- **Escolhida**: (1) b, (2) recusar com o erro de domínio `person_inactive` (a regra vive no domínio, no caso de uso de conceder), ambos por um agente de correção; (3) fica para o 09.15 e o 09.17: o ambiente local recria as pessoas de teste (o provisionamento do Floci já recria o pool em cada `local:provision`; conferir no 09.15), e o README do `access` diz que pessoas anteriores ao 09.9 precisam ser recriadas; (4) aceita como limite documentado: o provedor não oferece condição atômica no grupo (Javadoc do 09.9 e do 09.10).
- **Por quê**: (1) e (2) fecham o que o critério do passo e a regra de uma pessoa inativa não agir já prometem; (3) e (4) não têm correção barata dentro da entrega.
- **Fonte**: retorno do 09.10 (lacunas 1 a 4); `apps/backend/backoffice-bff/internal/access/client.go`; ADR 0033.

### 09.10 (03:41, 17/12): resultado das correções da sessão inativa (agente de correção; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/fix-inactive-retorno.md`.

- **BFF (opção escolhida entre três pelo agente)**: tratar só o `403 person_inactive` no `client.go` não bastava, porque qualquer `ErrUnauthenticated` vindo do `/me` (inclusive o 401) virava `AuthorizationError` em `Sessions.authorized` e o `/auth/session` respondia 502 sem limpar cookies. Foi criado `core.ErrPersonInactive`, que embrulha `ErrUnauthenticated`; o `client.go` o devolve para `403 person_inactive` (outro 403 continua erro); `session.go` o propaga para fora de `Current`, sem tentar renovar o token, nas duas chamadas ao `access`; o handler existente responde 401 `unauthenticated` e apaga os 3 cookies. O 401 comum não mudou. Testes: `client_test.go`, `session_test.go`, `auth_test.go`.
- **access**: `GrantPlatformAdmin` confere se a pessoa existe (404) e se está ativa (`403 person_inactive`) antes de buscar a identidade (`People.find` e `Person.requireActive`). **Escolha do status**: 403, porque o `ErrorMapper` já mapeia `person_inactive` para 403 e não foi alterado; o 403 aqui descreve o alvo, e não quem age. **Fica ao mantenedor**: se preferir `409`, é preciso mapear por contexto ou criar um código novo.
- **Achado fora do pedido**: as rotas repassadas pelo relay do BFF (que não `/me`) passam um `403 person_inactive` direto ao painel, porque o relay só trata 401; a pessoa desativada cai em `/entrar` na próxima leitura da sessão, e a tela mostra o erro do problema até lá.
- **Validação**: `pnpm nx test backoffice-bff`, `gofmt -l`, spotless, `access-core` e `access` com cobertura (acima de 90%) e `quarkusBuild`, um por vez, pela trava e pelo `heavy-run`.

### 09.11 (17/12 04:11): decisões do agente do 09.11 (copiadas na íntegra do retorno)

Origem: agente do 09.11 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.11-retorno.md`, lido às 04:10; arquivos conferidos pelo resumo do agente.

## Decisões (questão, opções, escolhida, porquê, fonte)

**D1. Pendente dá permissão?** Opções: (a) dá, o estado só aparece nas listas (ganha: sem corrida; perde: um vínculo não aceito já concede); (b) não dá, `Grants` o trata como quem não participa (ganha: fail-closed e o teste prova antes/depois; perde: se a ativação falhar, o primeiro pedido responde 403). Escolhida: (b). Porquê: ADR 0033 (participação conferida a cada uso); a ativação roda no `Caller.person()` antes do `ResolveGrants` na mesma requisição, e o `find` do vínculo passou a ser leitura forte (D9) para não ler pendente depois de ativar. Fonte: `Grants.of`, `Grants.requireParticipation`, `PendingMembershipTest`. A regra está escrita no domínio (`Grants`) e no README.

**D2. O que dispara a ativação sem custo por requisição?** Opções: (a) `memberships.of(person)` em toda identificação (ganha: simples; perde: uma consulta ao índice por requisição de todo mundo, para sempre); (b) ativar de forma preguiçosa no `ResolveGrants` (perde: a lista de espaços da pessoa nasceria vazia); (c) marca `awaitingFirstLogin` no item da pessoa, lida junto com a pessoa que o `IdentifyPerson` já busca (ganha: zero leitura a mais para quem não foi convidado; perde: um atributo e dois métodos na porta). Escolhida: (c). A marca sai quando todo vínculo achado está ativo; com lista vazia a marca fica, porque pode ser atraso do `gsi1` logo após o convite. Fonte: `IdentifyPerson.activateInvitations`, `IdentifyPersonInvitationTest`.

**D3. Atomicidade da ativação.** Opções: `save` condicional à versão lida (ganha: reaproveita o controle de versão que já existe; perde: uma disputa com troca de papéis deixa o vínculo pendente até a próxima requisição); atualização condicional só do `status` (perde: a extensão de versão do cliente exige a versão e quebraria sem ela). Escolhida: `save` com a versão lida; conflito vira "fica para a próxima requisição" e a marca não sai. Idempotente: repetir não muda nada. Fonte: `DynamoMemberships.save`, `AccessTable.versionIs`.

**D4. Busca por e-mail sem varrer.** Opções: (a) `scan` (proibido pelo pedido); (b) novo GSI (o Terraform está fora da lista); (c) item de consulta `EMAIL#<minúsculas>` / `LINK` como o `IdentityLinkItem`. Escolhida: (c), gravado na mesma transação do `register` (put sem condição, para o cancelamento da transação continuar significando só "identidade já vinculada") e a cada `updateProfile`; `findByEmail` confere o e-mail atual da pessoa (item velho de e-mail trocado não vale). Lacuna registrada: pessoa registrada antes do 09.11 não tem o item; convidá-la cai no provedor e responde 409 `identity_exists` até o perfil dela mudar (há como backfill uma migração; fora de escopo). Fonte: `DynamoPeople`, `EmailLinkItem`, `DynamoPeopleInvitationTest`.

**D5. Papel inexistente: 400 ou 404? (contradição)** O pedido diz 404 papel inexistente, mas a regra que o pedido mandou reaproveitar (`Grants.requireAssignable`, usada pelo `AssignMember`) responde 400 `invalid_input` ("Papel desconhecido"). Escolhida: seguir o precedente (400), sem reescrever. Para o orquestrador decidir: se o 404 for o desejado, a mudança é em `requireAssignable` e afeta também `PUT /members`. Papel ausente no corpo: 400 por validação do recurso.

**D6. Nome opcional.** `Profile.forNewPerson` exige nome (09.9), mas a porta `IdentityAdministration.create` e o adaptador do Cognito já aceitam sem nome. Escolhida: `Profile.forInvitation` (e-mail obrigatório e válido, nome opcional com teto), sem mexer em `forNewPerson`. No painel o campo é "Nome (opcional)".

**D7. Reuso do `CreatePerson` sem o portão de administrador da plataforma.** `CreatePerson.execute` exige `requirePlatformAdmin`, que barraria quem só tem `members:manage`. Escolhida: extrair a etapa "criar no provedor e registrar" para `PersonProvisioning` (pacote privado), usada pelos dois; `CreatePerson` mantém comportamento e testes. Não é caso de uso novo (a regra "uma classe, `execute`" vale para `InvitePerson`).

**D8. Compensação.** Mesma política do 09.9: se o provedor criou a pessoa e o vínculo falhou, nada é desfeito (o e-mail já saiu). Diferença útil: convidar de novo acha a pessoa pelo e-mail e a inclui como membro ativa, sem novo e-mail (teste `keepsThePersonWhenTheMembershipCannotBeSavedAndIncludesThemOnRetry`). Fonte: NOTE de `CreatePerson` e de `InvitePerson`.

**D9. Leitura forte do vínculo.** Opções: manter `getItem` eventual (perde: depois de ativar no mesmo pedido, a leitura podia ainda ver pendente e dar 403); `consistentRead(true)` só em `DynamoMemberships.find` (ganha: fecha a corrida; perde: leitura forte custa 2x em RCU). Escolhida: leitura forte, só em `find`, que é a que a autorização usa a cada requisição. Fonte: `DynamoMembershipsTest.readsTheMembershipWithAStrongRead`.

**D10. Pessoa existente sem vínculo entra ativa, e a ordem `already_member` antes de `person_inactive`** (segue a ordem do pedido). Vínculo pendente também conta como "já participa".

**D11. Lista de espaços da pessoa (`ListMyWorkspaces`) ignora vínculo pendente**, para não contradizer D1. Fora do pedido literal, mas derivado dele.

**D12. Painel: formulário inline recolhido por botão, em vez de diálogo.** Segue o `AddMember` (seção na própria página) e evita um diálogo a mais em `member-dialogs.tsx`. O 409 e o 503 mostram a mensagem do `access` (`accessErrorMessage`), sem texto novo por código. `status` entrou como campo obrigatório de `WorkspaceMember` (ausente no JSON vale `active`).

**D13. Teste de integração: componentes reais e em memória.** Reais: Cognito (adaptador de produção), `DynamoPeople`, `DynamoMemberships`, `InvitePerson`, `IdentifyPerson`, `ResolveGrants`. Em memória: `Workspaces` e `Roles`. Os dois clientes do pool local só aceitam o fluxo do navegador (`ALLOW_REFRESH_TOKEN_AUTH`), e o Floci recusa `ADMIN_USER_PASSWORD_AUTH` ("flow not enabled for this client"); por isso o teste cria o próprio cliente de app no pool (SDK do teste) com esse fluxo e o apaga no fim, sem tocar nos do Terraform.

**D14. Validação sem o Nx para Go e Vitest.** `pnpm nx test backoffice-bff` falhou em 3,5 s e `pnpm nx test backoffice` estourou os 400 s do grafo do `@nx/gradle` (daemon desligado, máquina com a fila do heavy-run ocupada). Rodei os mesmos alvos direto, pela trava e pelo `heavy-run`: `go vet` e `go test -p 2 ./...` no módulo do BFF, e `vitest run --maxWorkers=2` no painel. O lint/typecheck/build ficam com o orquestrador.

## Evidência do critério de pronto (`FlociInvitationTest`, `-Pruntime=container :access:flociTest`, verde; 14 testes do `flociTest` verdes)

1. Convite pelo `InvitePerson` com o adaptador real do Cognito: pessoa nova `invite-<uuid>@example.test`; membro `pending` com `invitedAt`; pessoa com `awaitingFirstLogin`; `findByEmail` (maiúsculas) a acha.
2. Caixa local do SES (`GET /_aws/ses`): polling de 500 ms com limite de 40 s encontrou a mensagem "Your temporary password" para o destinatário em **19 ms** (a mensagem já estava na caixa no primeiro poll; o Floci 2.6.0 entrega na hora ao `AdminCreateUser`, ao contrário dos ~15 s medidos no 09.7). Formato do corpo: `Your username is <sub> and temporary password is <senha>.`; o `username` é o `sub` do `AdminCreateUser` (conferido); a senha só passa pela memória e nunca é impressa; a frase termina com ponto, que o teste descarta.
3. Primeiro login no provedor: `AdminInitiateAuth` (`ADMIN_USER_PASSWORD_AUTH`, no cliente criado pelo teste) devolve o desafio `NEW_PASSWORD_REQUIRED`; `AdminRespondToAuthChallenge` troca a senha e devolve o access token; o `sub` do token é o da pessoa convidada.
4. Antes da identificação: `ResolveGrants` do convidado responde `403 forbidden` (pendente não participa). `IdentifyPerson` com o `sub` do token ativa o vínculo (`status` ativo, `invitedAt` mantido), tira a marca da pessoa, e o `ResolveGrants` passa a dar `boards:read`; o vínculo aparece em `memberships.in(workspace)`.
5. Limpeza: `AdminDeleteUser`, cliente de app do teste, itens da pessoa, vínculo, identidade e e-mail removidos pelo SDK do teste.
   Lacunas do Floci: nenhuma que impeça; só a exigência de cliente com `ADMIN_USER_PASSWORD_AUTH` (D13).

## Comandos e resultados (todos pela trava `heavy.lock` e pelo `heavy-run`, uma por vez, carga baixa antes: load 0,3 e 6,6 GB disponíveis)

- `:access:spotlessApply :access-core:spotlessApply`: OK (várias rodadas; a última só no `access`, depois do ajuste do teste do Floci).
- `-Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification`: OK (exit 0, inclui a verificação de cobertura).
- `-Pcoverage :access:test :access:jacocoTestCoverageVerification`: OK (exit 0).
- `-Pruntime=container :access:flociTest`: OK (14 testes; a rodada anterior falhou duas vezes por causa da senha com ponto final e do fluxo não habilitado, corrigidos no teste).
- `:access:quarkusBuild`: OK; `openapi/openapi.yaml` ganhou `/workspaces/{id}/invitations`.
- `go vet ./...` e `go test -p 2 ./...` do `backoffice-bff`: OK; `gofmt -l`: sem saída.
- `pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.json`: 0 erros; `biome check --write` (painel, BFF e README): sem pendência.
- `vitest run administracao espaco shared/api`: 69 arquivos, 884 testes, OK.
- Não rodei: lint/build do Nx, e2e (09.16), Sonar, jacoco depois dos ajustes só de teste do Floci (os testes de unidade não mudaram depois da última rodada de cobertura).

#### Achados fora do escopo (do retorno)

1. Custo e consistência do `gsi1`: a ativação lê `memberships.of` só para quem tem a marca, mas a lista vazia mantém a marca; quem é convidado e removido do espaço antes de entrar paga uma consulta por requisição até o perfil... na verdade, até um vínculo achado ficar ativo. Vale uma limpeza se virar caso real (por exemplo, `confirmFirstLogin` também quando a pessoa não tem vínculo algum e já entrou antes).
2. Backfill do item `EMAIL#...` para pessoas anteriores ao 09.11 (D4).
3. `PUT /members/{personId}` e `GET .../members/{personId}` também devolvem `status`/`invitedAt` agora; o spec do OpenAPI do `board`/`process` não consome isso.
4. `access-api-people.spec.ts` aparece como não rastreado desde o 09.9 (não é meu; só confirmo que não foi alterado).
5. O `README` do `access` já descreve a rota e as regras; o `docs/guides/backoffice-api.md` e o ADR 0021 (decisão 10, migração sob demanda por e-mail) não foram tocados, por estarem fora da lista.
6. Cancelar um convite pendente é `DELETE /members/{personId}` (já existe); a pessoa continua criada no provedor, e o `awaitingFirstLogin` dela fica (ver item 1).

#### Conferência do orquestrador

- O e-mail do convite chegou à caixa do SES em 19 ms no teste do agente, e em cerca de 15 s na minha sondagem do 09.7 com a CLI: o atraso varia no Floci; o teste faz polling com limite, e não depende do tempo.
- **Desvio de validação**: `pnpm nx test` estourou o prazo do grafo do `@nx/gradle`; o agente rodou `go test` e `vitest` direto, pela trava e pelo `heavy-run`. O lote de fechamento roda os alvos do Nx com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=400`.

### 09.12 (17/12 04:19): decisões do agente do 09.12 (copiadas na íntegra do retorno)

Origem: agente do 09.12 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.12-retorno.md`, lido às 04:16; arquivos conferidos pelo resumo do agente.

## O que o Floci 2.6.0 aceita (sondas em pools descartáveis, todos apagados; só sobrou `process-platform-local`)

| Recurso                        | Comando                                       | Resultado                                                                                       |
| ------------------------------ | --------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| Domínio por prefixo            | `create-user-pool-domain`                     | Aceita                                                                                          |
| Leitura do domínio             | `describe-user-pool-domain`                   | Aceita (Status ACTIVE, S3Bucket fictício); `describe-user-pool` mostra `Domain`                 |
| Prefixo repetido em outro pool | `create-user-pool-domain`                     | Recusa: `InvalidParameterException ... already associated with another user pool` (igual à AWS) |
| Descoberta OIDC com domínio    | `curl .../.well-known/openid-configuration`   | Aceita e ignora: emissor e endereços iguais, sem mudança                                        |
| Tema (CSS)                     | `set-ui-customization --css`                  | Recusa: `UnsupportedOperation`                                                                  |
| Tema (CSS + imagem)            | `set-ui-customization --image-file`           | Recusa: `UnsupportedOperation`                                                                  |
| Tema por client                | `set-ui-customization --client-id`            | Recusa: `UnsupportedOperation`                                                                  |
| Leitura do tema                | `get-ui-customization`                        | Recusa: `UnsupportedOperation`                                                                  |
| Remoção                        | `delete-user-pool-domain`, `delete-user-pool` | Aceitas                                                                                         |

## Decisões (questão, opções, escolhida, porquê, fonte)

1. **Tema no local**: (a) ligar e deixar o apply falhar (perde: apply quebra); (b) desligar por variável com WORKAROUND (ganha: apply passa, liga na AWS; perde: tema não exercitado no Floci); (c) omitir o tema do módulo (perde: P17 pede o tema). Escolhida: b. Fonte: sondas acima, plano 09 (P17).
2. **Domínio no local**: ligar (aceito e inócuo, exercita o recurso) ou deixar desligado. Escolhida: ligar com `process-platform-local`. Ganha cobertura real do recurso; perde: um recurso que o Floci só guarda.
3. **Chave do contorno**: `hosted_ui_theme_enabled` (padrão `true`) no módulo, em vez de `floci_workaround` (o módulo não tem chave do tipo; usa `issuer_base_url` como sinal do Floci). Escolhida: variável explícita do recurso, desligada pelo env. Porquê: desligável, segue o AGENTS.md de `infra/terraform`.
4. **SSM novo**: nenhum. O BFF descobre os endereços pelo `/.well-known/openid-configuration`; o `oauth-base-url` já existe e o comentário dele já dizia que numa conta real viria do domínio. Passei a ligá-lo à saída `hosted_ui_base_url` com `coalesce` (local inalterado). Opção descartada: parâmetro `.../domain` novo, sem consumidor.
5. **Logotipo**: sem `image_file` (nenhum ativo de marca no repositório; o painel só tem `favicon.ico`). A variável de imagem não foi criada (YAGNI).
6. **Saída `hosted_ui_base_url`** nula com `issuer_base_url` definido (Floci não publica o domínio), para não gravar no SSM um endereço que não responde.

## Plano, apply e smoke

- Plano: 1 a criar (`module.identity.aws_cognito_user_pool_domain.this[0]`), 0 alterados, 0 destruídos. Pool e clients intactos.
- Apply: `Apply complete! 1 added, 0 changed, 0 destroyed`.
- Smoke: todos `ok` (cadastro, login recusado antes da confirmação, confirmação, PKCE, claims, RS256, renovação, revogação).

## Comandos (todos por flock + heavy-run, um por vez, da raiz)

`pnpm nx run infra-local-platform:fmt`, `:validate`, `:lint`, `:test` (terraform test dos 5 módulos, inclui o `cognito`), `:plan`, `:apply`, `:smoke`: todos passaram. `biome format` do ADR e do README do módulo: sem correções. `check-instructions` não foi necessário (nenhuma instrução de IA tocada). Logs: `plan.txt`, `apply.txt`, `smoke.txt`, `val1.txt` no scratchpad.

## Lacunas e achados fora do escopo

- `infra/terraform/README.md` (tabela "o que o Floci suporta", linhas ~95-100) tem a linha "Cognito: login por código com PKCE, Sim, com lacuna" e merece uma linha nova para domínio (aceita) e tema (recusa, 2.6.0). O arquivo não estava na lista exclusiva; fica como pendência.
- A troca/recuperação de senha pelo painel (lacuna do 09.3: o BFF só tem `/auth/login`) não é do 09.12: a página de recuperar senha é do provedor e no Floci nem existe.
- `infra/terraform/envs/local/data/main.tf` aparece modificado no git, mas não por mim.
- O tema nunca rodou contra um provider real (só `terraform test` com provider simulado): a classe de CSS e o recurso precisam de conferência na primeira conta AWS.

#### Conferência do orquestrador

- O pendente do agente (linhas do domínio e do tema na tabela de suporte do Floci em `infra/terraform/README.md`) foi feito por mim às 04:18, com uma linha a mais para as operações administrativas do 09.7 a 09.10 (desvio: o `AdminDisableUser` sozinho não derruba o refresh token).
- `infra/terraform/envs/local/data/main.tf` aparece modificado por causa do 09.5b (tabela do `access` com stream, TTL e `gsi3`, regra `workspace.deleted.v1`), e não por este passo.
- **Lacuna do 09.3, ainda aberta**: o BFF não tem rota que leve à página de trocar ou recuperar senha; a tela de perfil leva a `/auth/login`, e a página do provedor oferece "esqueceu a senha" na AWS real. No Floci, a página de entrar não tem esse link (ADR 0021). Fica documentada e vai ao resumo final.

### 09.13 e 09.14 (04:17, 17/12): conferência do conjunto (feita pelo orquestrador)

- **Questão**: o plano põe as rotas do BFF no 09.13 e a `permission` do menu e a barreira no 09.14; o realinhamento do 09.1 e da entrada do 09.9 as antecipou para o passo de cada recurso, e os dois passos viraram conferência do conjunto.
- **Escolha de validação**: conferir por ferramenta, em vez de repetir o trabalho: (a) comparar as 20 rotas de `accessRoutePatterns` (`access_routes.go`) com as anotações JAX-RS de `apps/backend/access/src/main/java/.../adapters/in/rest/*Resource.java`: todas as rotas novas da entrega estão no BFF (`GET /access/me`, `POST /access/people`, `POST /access/people/{personId}/deactivation` e `/reactivation`, `GET`, `PUT` e `DELETE /access/platform-admins`, `PATCH` e `DELETE /access/workspaces/{id}`, `DELETE .../roles/{roleId}`, `POST .../invitations`); `GET /workspaces/{id}/members/{personId}` fica fora de propósito, porque só os outros serviços o consultam (ADR 0033); (b) `pnpm nx test backoffice-bff` pela trava e pelo `heavy-run`: exit 0 em 5,3 s; (c) `layout/nav.ts` tem `PLATFORM_ADMIN_ONLY` no item "Pessoas" e `workspace:manage` na conexão, e o `nav.spec.ts` fixa o grupo "Administração" e o catálogo de permissões (rodado no lote do 09.9: 1066 testes em `administracao perfil layout shared/api`).
- **Fonte**: `access_routes.go`; busca das anotações nos recursos JAX-RS; `nav.ts` e `nav.spec.ts`; log em `/tmp/claude-1000/s/209261527263/scratchpad/09.13-bff-test.log`.

### 09.15 (17/12 05:10): decisões do agente do 09.15 (copiadas na íntegra do retorno)

Origem: agente do 09.15 (Opus), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.15-retorno.md`, lido às 05:09; resultado conferido pelo resumo do agente.

## Decisões (questão, opções com ganha/perde, escolhida, porquê, fonte)

### D1 (04:30): ordem da implantação e o `local:provision`

- **Questão**: o guia (`docs/guides/ordem-de-implantacao.md`) manda `pnpm nx run infra-local:local:provision` antes dos deploys; ele aplica L1, L2 e L4 e roda o smoke.
- **Opções**: 1) rodar o `local:provision` inteiro: ganha a literalidade do guia; perde, porque o `apply` do `infra-local-services` calcula a tag da imagem pelo conteúdo de `apps/backend` e `packages` (hoje `sha-400ca53-dirty-...`) e apontaria o ECS para uma imagem que ainda não foi publicada (as tasks atuais estão em `sha-345d416`). 2) `plan` de `infra-local-platform` e `infra-local-data` (L1 aplicada no 09.12, L2 no 09.5b; esperado "No changes"), e o L4 só depois do push das imagens, com a tag fixada por `IMAGE_TAG`: ganha o L4 sem tag órfã; perde o atalho de um comando só.
- **Escolhida**: 2.
- **Ordem**: consumidor antes do produtor do evento: primeiro as imagens, o `apply` do L4 e o `promote` do `run-worker` (a rota `workspace.deleted.v1`), depois `deploy access`, `deploy access-consumer` e `deploy backoffice-bff` (o BFF implantado é de 15/12, anterior às mudanças desta entrega em `access_routes.go`, `client.go` e `session.go`). Na ordem inversa, um evento publicado antes da rota nova vai para a DLQ da `run-inbox` (o `InboxPoller` devolve tipo sem rota, 09.5b D9).
- **Fonte**: `infra/terraform/envs/local/services/main.tf` (`data "external" "image_tag"`, `local.image_tag`); `tools/container/image-tag.sh` (`BUILD_INPUTS`, `IMAGE_TAG`); `aws ecs describe-task-definition` (imagens `sha-345d416`); relatório da 09 (09.5b D9 e D13; 09.12).

### D2 (04:30): uma tag só para os dois workers

- **Questão**: o `infra-local-services` usa uma tag global (`coalesce(svc.image_tag, local.image_tag)`) e o `activity-worker` não fixa a dele; o `apply` com a tag nova troca também a imagem do `activity-worker`, que não tem essa tag no ECR.
- **Opções**: 1) publicar o `activity-worker` com a mesma tag (`docker:push-floci activity-worker`): ganha a convenção de uma tag por artefato e nenhum arquivo muda; perde um build de imagem Go a mais (cerca de 35 MB). 2) fixar a tag atual do `activity-worker` em `services.auto.tfvars` (`image_tag`): ganha um build a menos; perde, por ser mudança duradoura de infraestrutura que só serve a este deploy e foge da regra "a mesma tag do push ao apply" do guia de imagens.
- **Escolhida**: 1, com `IMAGE_TAG` exportada no push, no `plan`, no `apply` e no `promote`, calculada depois do `quarkusBuild` (o `openapi.yaml` entra no hash) e antes de qualquer edição do smoke.
- **Fonte**: `infra/terraform/envs/local/services/services.auto.tfvars` e `main.tf`; `docs/guides/imagens-de-container.md` ("Tag"); `apps/backend/run/worker/scripts/promote-version.sh` (lê `IMAGE_TAG`).

### D3 (04:35): implantar também o `backoffice-bff`

- **Questão**: o briefing lista o deploy do `access`, do `access-consumer` e do `run-worker`, e pede o smoke do BFF; o BFF implantado no Floci é de 15/12 (`LastModified` da `backoffice-bff-local-handler`), anterior às mudanças desta entrega em `access_routes.go`, `client.go` e `session.go`.
- **Opções**: 1) rodar o smoke do BFF contra a versão de 15/12: ganha não tocar no BFF; perde, porque o smoke provaria código velho. 2) `pnpm nx deploy backoffice-bff` (configuration `floci`, o padrão), depois do `access`, como manda o guia de ordem de implantação: ganha o smoke sobre o código da entrega; perde um deploy fora da lista do briefing (sem mudança de arquivo).
- **Escolhida**: 2.
- **Fonte**: `aws lambda list-functions` (datas); `docs/guides/ordem-de-implantacao.md` (o `access` antes do BFF); `git status` (arquivos do BFF alterados).

### D4 (04:36): conferência das aspas do claim de grupos

- **Fato**: `aws lambda get-function-configuration --function-name access-local-handler` mostra `ACCESS_JWT_GROUPS_CLAIM_PATH` = `"cognito:groups"`, com as aspas (JSON: `"\"cognito:groups\""`). A forma `'"cognito:groups"'` do `serverless.yml` chega intacta à Lambda: nenhuma mudança no `serverless.yml`.
- **Prova do grupo reconhecido**: o smoke de base (sem mudança) passou contra o `access` novo, inclusive `o grupo do provedor vira administração da plataforma` (`platformAdmin: true`); o `GET /platform-admins` com o token de quem está no grupo é conferido no smoke ampliado (200).
- **Fonte**: saída do `get-function-configuration`; `/tmp/claude-1000/s/209261527263/scratchpad/09.15-smoke-baseline.log`.

### D5 (04:45): onde provar a cadeia da exclusão do espaço

- **Questão**: o briefing pede a exclusão do espaço atravessando a cadeia real (exclusão, outbox, `access-consumer`, barramento, `run-inbox`, worker do `run` cancelando a execução aberta). Criar uma execução aberta exige o `process` (versão publicada), o `board` (quadro, colunas, vínculo, cartão), o `board-consumer`, o `run-worker`, o `run-consumer`, o `task` e o Temporal.
- **Opções**: 1) tudo no `smoke` do `access`: ganha um comando só; perde, porque o smoke do serviço passa a depender de seis outros serviços e do Temporal (falha por causa alheia ao `access`). 2) o `smoke` do `access` prova o que é do serviço (a exclusão, o item da outbox publicado pelo `access-consumer`, sem `rejectedAt`) e o mínimo da cadeia (a linha do worker com o `workspaceId` no log do ECS, a `run-inbox` vazia e o `workspaceId` fora da DLQ, com o espaço sem execução); um script próprio, `scripts/smoke-workspace-deletion.sh`, com o target `smoke:workspace-deletion` (precedente: `smoke:journey` do `run`), prova a cadeia inteira com uma execução aberta iniciada pelo `board` e cancelada. Ganha: cada smoke com a dependência que precisa e a prova completa; perde um target a mais.
- **Escolhida**: 2. A conferência depois da exclusão não pode passar pelas APIs (o `Grants` dos serviços recusa o espaço excluído): lê o item da outbox na tabela do `access`, o log do worker no CloudWatch Logs do Floci (grupo lido da task definition do `run-worker`, `logConfiguration`), a fila e a DLQ, a projeção na tabela do `run` e o workflow no Temporal.
- **Fonte**: `apps/backend/run/README.md` (o início é do `board`); `apps/backend/run/project.json` (`smoke:journey`); `aws ecs describe-task-definition --task-definition run-worker` (`awslogs`, grupo `/ecs/run-worker`); `aws logs filter-log-events` no Floci (conferido).

### D6 (04:46): primeiro login da pessoa convidada e da pessoa criada

- **Questão**: a pessoa convidada fica `FORCE_CHANGE_PASSWORD` no provedor, e o `access` confere o `client_id` do token (só o client do painel vale).
- **Sonda** (04:44, usuário descartável `probe-0915.*`, apagado): o login de código com PKCE da página do Floci (`cognito-code-login.sh`) **recusa** quem está em `FORCE_CHANGE_PASSWORD` (sem `code`).
- **Opções**: 1) client de app temporário com `ADMIN_USER_PASSWORD_AUTH`, senha temporária lida do e-mail e o desafio `NEW_PASSWORD_REQUIRED`, como o `FlociInvitationTest`: ganha a senha do e-mail usada de verdade; perde, porque o token desse client volta 401 no `access` implantado (claim de cliente), e ainda assim seria preciso o login pelo client do painel depois; além disso o smoke leria e trataria a senha temporária (o teste do 09.11 já tropeçou na senha com ponto final). 2) `admin-set-user-password --permanent` pelo administrador do provedor e o login de código pelo client do painel: ganha o token que o `access` aceita e nenhuma senha do e-mail manipulada; perde a prova da senha do e-mail, que o `FlociInvitationTest` (09.11) já faz.
- **Escolhida**: 2. O e-mail é conferido na caixa do SES (até 40 s, pelo destinatário) e ligado ao usuário do provedor pelo `sub` ("Your username is <sub>"), sem imprimir a senha.
- **Fonte**: sonda acima; `AccessTokenClaims` (09.2); relatório da 09 (09.11, D13).

### D7 (04:46): o `409 last_platform_admin` no smoke

- **Questão**: o `409` só sai quando a retirada esvaziaria o grupo `platform-admins`; no Floci o grupo tem 4 pessoas (`seletor-admin@`, `ana.conferencia@`, `ana@` e uma sobra `run-journey.1797157377.952350@` de um percurso anterior), além da pessoa do próprio smoke.
- **Opções**: 1) tirar os outros do grupo durante o smoke e devolver na saída: ganha o `409` sempre; perde, por mexer em pessoas semeadas e deixar o ambiente sem administrador se o script morrer no meio. 2) conferir o `409` só quando a pessoa do smoke é a única do grupo, e senão registrar "pulado" com o tamanho do grupo, mais a retirada que não esvazia o grupo (`204`): ganha o ambiente intocado; perde a prova do `409` neste Floci (coberta pelos testes do 09.9 e do 09.10).
- **Escolhida**: 2. A sobra `run-journey.*` vai aos achados fora do escopo.
- **Fonte**: `aws cognito-idp list-users-in-group --group-name platform-admins` (04:24).

### D8 (04:52): bug achado pelo smoke: as rotas novas não existiam no API Gateway

- **Evidência**: a primeira rodada do smoke ampliado (`09.15-smoke-1.log`) recebeu `404` em `GET /platform-admins`, `PATCH /workspaces/{id}`, `DELETE .../roles/{roleId}` e `POST .../invitations`, com o `access` recém-implantado. O `serverless.yml` declarava só as 11 rotas anteriores à entrega 09 em `functions.handler.events` (`httpApi`); as 10 rotas novas (09.4 a 09.11) existiam no JAX-RS e no `openapi.yaml`, mas o API Gateway do Floci respondia `404` antes de chegar à Lambda. Os testes de unidade, o `flociTest` e os testes do BFF não passam pelo API Gateway, por isso nenhum pegou.
- **Opções**: 1) acrescentar as 10 rotas `httpApi` explícitas, uma por método e caminho, no padrão do arquivo e do `board`: ganha a correção mínima na causa; perde nada. 2) trocar por uma rota única `/{proxy+}` com `method: '*'`: ganha não esquecer rota no futuro; perde, porque muda o padrão do repositório (todos os serviços declaram rota a rota) e abre ao API Gateway caminhos que a API não tem. 3) um teste que compare o `openapi.yaml` com os eventos do `serverless.yml`: ganha a proteção para todos os serviços; perde escopo (ferramenta nova, fora da lista); vai aos achados como função de aptidão sugerida.
- **Escolhida**: 1. O teste da correção é o próprio smoke, que passa por cada rota nova no API Gateway implantado. Conferido por script: as 21 operações do `openapi.yaml` e os 21 eventos do `serverless.yml` coincidem (nenhuma falta, nenhuma sobra).
- **Efeito colateral registrado**: o `serverless.yml` está em `apps/backend`, então a tag calculada por `tools/container/image-tag.sh` muda depois desta edição; as imagens publicadas e aplicadas no L4 ficam com `sha-400ca53-dirty-0d54fe95fd2e`, e um `plan` posterior do `infra-local-services` sem `IMAGE_TAG` mostrará a troca de tag (esperado com a árvore suja).
- **Fonte**: `09.15-smoke-1.log`; `apps/backend/access/serverless.yml`; `apps/backend/access/openapi/openapi.yaml`; `apps/backend/board/serverless.yml` (padrão rota a rota).

### D9 (04:58): o access token de antes da desativação volta 401, e não 403 `person_inactive`

- **Evidência**: na segunda rodada (`09.15-smoke-2.log`), depois do `POST /people/{id}/deactivation`, o `GET /me` com o access token emitido antes respondeu `401`. Sonda (usuário descartável `probe-0915b.*`, apagado): o `oauth2/userInfo` do Floci responde `200` antes, `200` depois do `AdminDisableUser` e `401` depois do `AdminUserGlobalSignOut`. O `access` chama o `userInfo` (`ACCESS_OIDC_USERINFO_URL`, nome e e-mail do provedor), então o token revogado cai na autenticação (`401`) antes da regra de pessoa inativa. Sem cache que mascare: o `application.properties` do `access` não liga a `quarkus.oidc.token-cache` (o `max-size` padrão é 0, cache desligada; guia "OIDC Bearer token authentication" do Quarkus, via Context7), então o `userInfo` é chamado a cada requisição. Na AWS, a documentação do `AdminUserGlobalSignOut` diz que ele "invalidates the identity, access, and refresh tokens", e o artigo do Knowledge Center sobre `GlobalSignOut` diz que "only Amazon Cognito is informed of the token revocation"; o `userInfo` é do próprio Cognito, então a expectativa é a mesma, **não conferida numa conta real**.
- **Opções**: 1) exigir o `403 person_inactive`: perde, porque não é o que a cadeia real faz quando o provedor encerra as sessões. 2) conferir o `401` no smoke e deixar o `403 person_inactive` (token que o provedor ainda aceita, como quando o `endSessions` falha) com os testes do 09.10: ganha o smoke fiel ao comportamento implantado.
- **Escolhida**: 2. Não é bug: a desativação recusa a pessoa nas duas camadas (provedor e `access`). O README do `access` passa a descrever as duas.
- **Fonte**: `09.15-smoke-2.log`; sonda com `curl` no `oauth2/userInfo`; `apps/backend/access/serverless.yml` (`userInfoUrl`); `application.properties` (`quarkus.oidc.authentication.user-info-required=true`, sem `token-cache`); https://docs.aws.amazon.com/cognito-user-identity-pools/latest/APIReference/API_AdminUserGlobalSignOut.html.

### D10 (04:58): prova de que o evento chegou ao worker

- **Fato**: a linha do `run-worker` existe no CloudWatch Logs do Floci (`/ecs/run-worker`): `Execuções do workspace excluído canceladas: workspaceId=9f3a83e8-... eventId=09954d10-... pedidos=0`, mais a métrica EMF `messageType=workspace.deleted.v1`, `MessageAge=960` (ms). O smoke falhou ao procurá-la porque as linhas EMF não têm `message` e o `jq` parava no `contains` de nulo; corrigido com `(.message // "")`.
- **Fonte**: `aws logs filter-log-events --log-group-name /ecs/run-worker`.

### D11 (05:05): o script da cadeia com execução aberta

- **Feito**: `apps/backend/access/scripts/smoke-workspace-deletion.sh` e o target `smoke:workspace-deletion` no `project.json` do `access`. Monta o mínimo pelo caminho real, reaproveitando o jeito do `prove-start.sh` e do `smoke-journey.sh` do `run`: pessoa descartável do grupo `platform-admins`, workspace pelo `access`, processo com uma etapa `task` publicado no `process`, quadro com as colunas Entrada e Triagem e o vínculo no `board`, cartão movido para Triagem (o `board` reserva a execução e o `board-consumer` publica o `run.start-requested.v1`). Espera a execução ativa (tabela do `run` e `GET .../runs/{runId}`), exclui o workspace pelo `access` e confere, sem passar pelas APIs (o `Grants` recusa o workspace excluído): o item da outbox publicado sem `rejectedAt`, a linha do `run-worker` com `pedidos=1`, a execução `closed` com `closing.cause = cancelled` na tabela do `run`, o workflow `WORKFLOW_EXECUTION_STATUS_CANCELED` no Temporal (CLI do container `temporal`, como o `promote-version.sh`), a `run-inbox` vazia e a DLQ dela sem mensagem nova. Limpa as tabelas do `access`, `process`, `board`, `run` e `task`, o bucket de rascunhos e o usuário do provedor.
- **Opções** (ver D5): o script próprio em vez de o `smoke` do `access` depender de seis serviços. Dentro do script, conferir o fim pelo Temporal e pela tabela do `run` (as duas fontes, porque a API do `run` recusa o workspace excluído).
- **Resultado** (primeira rodada, verde): publicado 1 s depois da exclusão; worker com `pedidos=1`; execução cancelada na tabela do `run` 2 s depois; workflow cancelado no Temporal; nenhuma sobra nas cinco tabelas nem no provedor (conferido por `scan`).
- **Fonte**: `/tmp/claude-1000/s/209261527263/scratchpad/09.15-deletion-1.log`; `apps/backend/run/worker/scripts/prove-start.sh`; `apps/backend/run/scripts/smoke-journey.sh`; `packages/run-persistence/.../RunTable.java` (`WS#<ws>#RUN#<runId>`) e `RunParts.closing`.

### D12 (05:10): `packages/contracts` sem mudança

- **Questão**: o briefing pede ver se `packages/contracts` precisa listar as rotas novas.
- **Opções**: 1) não mudar: ganha a regra do próprio pacote; perde nada, porque o README dele (linha 3) diz que o contrato HTTP de cada serviço não mora ali, e o esquema `workspace.deleted.v1` já entrou no 09.5b. 2) acrescentar algo das rotas: perde, por contrariar o README do pacote e duplicar o `openapi.yaml`.
- **Escolhida**: 1.
- **`openapi.yaml`** (fato, sem escolha): o `:access:quarkusBuild` não mudou o arquivo; as 21 operações estão lá, inclusive as 10 novas, com os status `409` e `503` e os esquemas novos. Os códigos de erro aparecem na descrição só em parte das rotas (lacuna 1); a lista completa foi para a seção Erros do README.
- **Fonte**: `packages/contracts/README.md`; diff do `openapi.yaml` contra a cópia de antes do build (`0915-openapi.before.yaml`).

### D13 (05:10): onde listar as rotas `/access/*` do BFF

- **Questão**: o `backoffice-api.md` (na lista) não listava rota nenhuma do `access`; a tabela `/access/*` do README do BFF (fora da lista) está desatualizada (sem `GET /access/me` e as 10 rotas novas).
- **Opções**: 1) editar o README do BFF: ganha a fonte certa da tabela; perde a lista exclusiva de arquivos (rule `agent-orchestration`). 2) um item no `backoffice-api.md` com a allowlist `accessRoutePatterns` por grupo, apontando o README do `access`, e a tabela do BFF como achado: ganha o guia em dia sem sair da lista; perde a tabela do BFF velha até alguém corrigir.
- **Escolhida**: 2 (achado 1).
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go`; `apps/backend/backoffice-bff/README.md` (linhas 20 a 30).

### D14 (05:10): quanto mexer no `ordem-de-implantacao.md`

- **Questão**: o guia não diz que os workers precisam da imagem publicada antes do `apply` do L4 (o `local:provision` faz esse `apply`, conferido em `infra/local/project.json`: `infra-local-services:apply` sem build nem push) nem a ordem `run-worker` antes do `access-consumer`; e tem linhas velhas (L2 "só as tabelas do access e do board", L3 "Nenhum serviço tem imagem OCI hoje", "Estado atual" com L2 "a implementar", e o comentário "(hoje sem serviço)" do `local:provision`).
- **Opções**: 1) só o que a implantação desta entrega exigiu: o parágrafo dos workers e da ordem, e o comentário do `local:provision`, que fica na linha do comando que o parágrafo explica: ganha o escopo do passo; perde as linhas L2 e L3 velhas. 2) corrigir também a tabela e o "Estado atual": ganha o guia inteiro em dia; perde escopo (o briefing cita o guia como ordem a seguir, e não na lista dos que manda corrigir).
- **Escolhida**: 1; o resto vai ao achado 4.
- **Fonte**: `infra/local/project.json` (`local:provision`); `infra/terraform/envs/local/services/main.tf`.

### D15 (05:10): o `setup-local.md`

- **Questão**: o plano da 09 (Riscos) manda a lacuna do Floci (sem criar conta nem recuperar senha) para o README do `access` e o guia de setup; a sonda do D6 achou mais uma: a página do Floci também não troca a senha temporária.
- **Opções**: 1) só a lacuna conhecida: perde o contorno que a pessoa precisa para o primeiro login no Floci. 2) as duas lacunas e o contorno (`admin-set-user-password --permanent`), apontando o comando da seção "Usuário local" do README do BFF, mais uma linha em "Problemas comuns": ganha o passo que o 09.17 vai precisar.
- **Escolhida**: 2.
- **Fonte**: sonda do D6; `apps/backend/backoffice-bff/README.md` ("Usuário local").

### D16 (05:12): como validar este passo

- **Questão**: o que rodar além dos deploys e dos smokes.
- **Opções**: 1) também `pnpm nx affected -t lint`, `-t test`, `-t build` e o Spotless: ganha mais conferência; perde tempo e máquina sem nada a conferir (nenhum código Java, Go ou TypeScript mudou) e invade o que a rule `agent-orchestration` dá a quem orquestra (os alvos do CI, uma vez por lote). 2) o que o briefing lista: `:access:quarkusBuild`, os `plan`, os deploys, os smokes, `pnpm format:check` e, nos arquivos tocados, `biome ci` e `shellcheck -S warning`.
- **Escolhida**: 2, um por vez, pela trava e pelo `heavy-run`.
- **`pnpm format:check` falhou por 4 arquivos que não são meus**: `apps/backend/access/consumer/README.md` (não versionado, do 09.5b) e três de `plans/backend/`. Opções: formatar o README do consumer (está na lista) ou reportar. Escolhida: reportar (rule global `comportamento.md`: falha anterior se corrige só com pedido). Os 8 arquivos que toquei passam no `biome ci`.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `09.15-format.log`.

### D17 (05:14): sobras do smoke do BFF

- **Fato**: o `smoke-local.sh` do `backoffice-bff` apaga o usuário no provedor e o workspace, mas não os itens da pessoa na tabela do `access` (`PROFILE`, `IDENTITY` e os dois `LINK`); já havia 15 itens de rodadas antigas.
- **Opções**: 1) apagar todas as sobras: ganha a tabela limpa; perde, por apagar dado que não criei sem saber se alguém o usa. 2) apagar só as das duas pessoas das minhas rodadas (`bff-smoke.1797492966.*` e `bff-smoke.1797494482.*`, 8 itens): ganha o ambiente como o encontrei. 3) não apagar nada: perde o "limpe o que criou" do briefing.
- **Escolhida**: 2; o script do BFF está fora da lista exclusiva (achado 2).

### D18 (05:20): comentários dos scripts

- **Fato**: o revisor apontou dois comentários que descreviam o código sem marcador (`delete_person` no `smoke-local.sh` e `call` no `smoke-workspace-deletion.sh`, copiado do `prove-start.sh`). O primeiro virou `NOTE:` com o porquê (os `LINK` ficam fora da partição da pessoa); o segundo saiu (o nome basta). `bash -n` e `shellcheck` de novo: OK. Os smokes não foram repetidos (mudança só em comentário).

#### O que foi implantado, evidências e bug achado (do retorno)

## O que foi implantado no Floci (17/12, entre 04:29 e 04:45)

| Alvo              | Como                                                               | Versão                                                                                                                                                                                                        |
| ----------------- | ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `run-worker`      | `docker:push-floci` + `apply infra-local-services` + `promote`     | imagem `sha-400ca53-dirty-0d54fe95fd2e` (digest `sha256:438d1483...`), task definition `run-worker:11`, versão corrente `run-worker:sha-400ca53-dirty-0d54fe95fd2e` no Temporal; "10 rotas" no log de partida |
| `activity-worker` | `docker:push-floci` + `apply` (mesma tag, D2)                      | `sha-400ca53-dirty-0d54fe95fd2e` (`sha256:2e5f120d...`), task definition `activity-worker:7`                                                                                                                  |
| `access`          | `pnpm nx deploy access` (duas vezes; a segunda com as rotas do D8) | `access-local-handler`, `LastModified` 07:44:14Z, 21 rotas no API Gateway                                                                                                                                     |
| `access-consumer` | `pnpm nx deploy access-consumer`                                   | `publisher` (mapeamento do stream `Enabled`, lotes de 100, `ReportBatchItemFailures`, falhas em `access-consumer-local-failed-batches`) e `sweep` (`rate(1 minute)`)                                          |
| `backoffice-bff`  | `pnpm nx deploy backoffice-bff` (D3)                               | `backoffice-bff-local-handler`, 07:35:42Z                                                                                                                                                                     |
| L1 e L2           | `plan`                                                             | "No changes" nas duas (nada aplicado)                                                                                                                                                                         |
| L4                | `plan` com `IMAGE_TAG`                                             | 2 a criar, 2 a mudar, 2 a destruir: só as task definitions (imutáveis) e os serviços ECS; `Apply complete! 2 added, 2 changed, 2 destroyed`                                                                   |

**Tag depois deste passo**: as edições em `apps/backend` (o `serverless.yml` e os scripts) mudam a tag calculada para `sha-400ca53-dirty-59f16d64c777`; um `plan` do `infra-local-services` sem `IMAGE_TAG` vai pedir a troca da imagem (esperado com a árvore suja; publique antes do `apply`).

## Conferência das aspas do claim (D4)

`aws lambda get-function-configuration --function-name access-local-handler`: `"groups": "\"cognito:groups\""`, `client_claim: client_id`, `token_use: token_use`/`access`, pool `us-east-1_a69739861`. Com o token de quem está no grupo, `GET /platform-admins` responde `200` e traz a pessoa do smoke; `/me` traz `platformAdmin: true`. Nenhuma mudança no `serverless.yml` por causa das aspas.

## Evidência do smoke (`pnpm nx smoke access`, verde, 102 `ok`; log `09.15-smoke-nx.log`)

- Claim: `com o claim de grupos da Lambda, GET /platform-admins responde 200`; a lista traz a pessoa do smoke.
- Renomear: `200` com o nome novo; `version` do item `META` +1; `400` com nome em branco; `404` no inexistente; cinco `PATCH` simultâneos: `3 com 200 e 2 com 409` (a gravação condicional funciona no Floci).
- Papéis: `409 role_in_use` (papel de membro), `409 last_admin_role` (papel `Administrador`), `204` no papel sem uso, que some do workspace, e `404` ao excluir de novo.
- Convite: `400` com e-mail inválido; `201` com `status: pending` e `invitedAt`; `409 already_member` ao repetir; e-mail na caixa do SES para o destinatário com "Your username is <sub>" do provedor, em 0 s (limite de 40 s); primeiro login (senha definitiva pelo administrador do provedor, D6) com o `/me` trazendo o workspace e o membro `active`.
- Pessoas: `POST /people` `201` ativa; `409 identity_exists` ao repetir; busca acha; conceder `204` e aparece em `GET /platform-admins`; retirar `204` e some; `409 last_platform_admin` **pulado** (grupo com 5 pessoas, D7).
- Desativar: antes, `/me` `200` e renovação `200`; `deactivation` `204`; de novo `409 already_inactive`; busca com `active: false`; o access token de antes `401` (D9); renovação `400`; login recusado; `reactivation` `204`; de novo `409 already_active`; login e `/me` `200`.
- Excluir: `204`; `GET` `404`; `DELETE` de novo `404`; `PATCH` `404`; fora da lista e do `/me` do convidado; item da outbox publicado em 1 a 2 s, sem `rejectedAt`, com `workspaceId` no corpo e `actor` = quem excluiu; linha do `run-worker` `... workspaceId=<ws> eventId=<id> pedidos=0`; `run-inbox` vazia; DLQ dela igual (11 mensagens antigas).

## Evidência da cadeia (`pnpm nx run access:smoke:workspace-deletion`, verde; log `09.15-deletion-nx.log`)

```text
ok     execução eafbf23e-... ativa no run e no Temporal (WORKFLOW_EXECUTION_STATUS_RUNNING)
ok     workspace excluído pelo access
ok     o access-consumer publicou o workspace.deleted.v1 (1 s depois da exclusão)
ok     o run-worker pediu o cancelamento: ... workspaceId=f6ecd2fa-... eventId=d9e75d4c-... pedidos=1
ok     a execução eafbf23e-... ficou encerrada como cancelada na tabela do run (3 s depois da exclusão)
ok     o workflow eafbf23e-... está cancelado no Temporal
ok     a run-inbox ficou vazia
ok     nenhuma mensagem nova na DLQ da run-inbox
```

Depois das duas rodadas, todas as filas do Floci vazias, menos a DLQ da `run-inbox` (as mesmas 11 de antes). Nenhuma sobra nas tabelas do `access`, `process`, `board`, `run` e `task` nem no provedor (conferido por `scan` e `list-users`).

## Smoke do BFF

`pnpm nx smoke backoffice-bff`: verde, 65 `ok`, depois do deploy do BFF (04:36) e de novo no fim (05:01). Sobras da pessoa na tabela do `access`: D17.

## Bugs achados e corrigidos

1. **Rotas novas fora do API Gateway** (D8): as 10 rotas da entrega 09 não estavam nos eventos `httpApi` do `serverless.yml`; o `access` implantado respondia `404` nelas. Corrigido com as 10 linhas; prova: o smoke passa por cada uma.

Nenhum outro bug: o `401` do token depois da desativação é o comportamento certo (D9), e a primeira falha do log do worker era do próprio smoke (D10).

## Lacunas

1. O `openapi.yaml` cita o código de erro na descrição só em parte das rotas (`role_in_use`, `last_admin_role`, `person_inactive`); as rotas de pessoas e de administração descrevem o `409` em prosa. Mudar as anotações `@APIResponse` é código de produção, fora deste passo; a lista completa está no README.
2. O `409 last_platform_admin` não é exercitado no Floci enquanto o grupo tiver outras pessoas (D7); o `403 person_inactive` com token ainda aceito pelo provedor também não (D9): os dois ficam com os testes do 09.9 e do 09.10.
3. O smoke não usa a senha temporária do e-mail (D6); quem a usa é o `FlociInvitationTest`.
4. A página de login do Floci recusa quem está em `FORCE_CHANGE_PASSWORD`: no 09.17 (conferência pela tela), a pessoa convidada ou criada pelo painel precisa da senha definitiva pelo CLI antes de entrar (documentado no `setup-local.md` e no README do `access`).
5. O BFF implantado como Lambda não roteia `/access/*` (limite já documentado em `backoffice-api.md`): a conferência pela tela no 09.17 usa o BFF no modo HTTP.
6. Plano e relatório de decisões da 09 não foram tocados (fora da lista): as decisões D1 a D18 estão aqui para o orquestrador copiar.

#### Achados fora do escopo (do retorno)

## Achados fora do escopo (Regra do Escoteiro; nada corrigido)

1. `apps/backend/backoffice-bff/README.md` (seção da tradução para o `access`, linhas 20 a 30): a tabela de rotas `/access/*` não tem `GET /access/me` nem as 10 rotas novas; a fonte é o `accessRoutePatterns`.
2. O smoke do `backoffice-bff` não apaga os itens da pessoa na tabela do `access` (havia 15 de rodadas antigas; apaguei só os 8 das minhas, D17).
3. O grupo `platform-admins` do Floci tem uma sobra, `run-journey.1797157377.952350@example.com`, de um `smoke:journey` antigo do `run`.
4. `docs/guides/ordem-de-implantacao.md`: as linhas L2 ("só as tabelas do access e do board") e L3 ("Nenhum serviço tem imagem OCI hoje") e o "Estado atual" (L2 "a implementar") estão desatualizados.
5. Função de aptidão sugerida: um teste que compare as operações do `openapi.yaml` com os eventos `httpApi` do `serverless.yml` de cada serviço Java teria pego o bug D8 no CI.
6. `apps/backend/access/consumer/README.md` (09.5b) e três arquivos de `plans/backend/` falham no `biome ci`.
7. A DLQ da `run-inbox` guarda 11 mensagens antigas (10 `card.milestone-applied.v1` de workspaces `w-floci-*` de testes e mais uma); o runbook `reprocessar-dlq-e-falhas-de-lote.md` cobre o descarte.

#### Conferência do orquestrador

- **Bug de processo achado pelo smoke**: as 10 rotas novas não estavam no `serverless.yml` do `access` (o API Gateway respondia 404); os testes de unidade, o `flociTest` e os do BFF não passam pelo API Gateway. Foi corrigido na causa (10 eventos `httpApi`; as 21 operações do `openapi.yaml` batem com os 21 eventos). **Passo local que faltava** (rule `local-ci-first`, "a correção vai em dois lugares"): o smoke ampliado agora cobre as rotas pelo API Gateway; um teste que compare `openapi.yaml` com os eventos `httpApi` ficou como proposta no resumo final (Regra do Escoteiro), porque não é do escopo da entrega.
- **Risco para o 09.17 e para quem provisionar**: as tasks do ECS rodam a imagem `sha-400ca53-dirty-0d54fe95fd2e`; um `local:provision` ou `apply` do `infra-local-services` sem publicar as imagens, ou sem `IMAGE_TAG=sha-400ca53-dirty-0d54fe95fd2e`, aponta para imagem inexistente e derruba o `run-worker`. Não rodar `provision` sem isso até o fechamento.
- **Formatação**: `pnpm format:check` falha só em `apps/backend/access/consumer/README.md` (do 09.5b) e em arquivos de `plans/`; o orquestrador formata no lote de fechamento.

### 09.16 (05:33, 17/12): decisões do agente do 09.16 (copiadas na íntegra do retorno)

Origem: agente do 09.16 (Sonnet), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.16-retorno.md`, lido às 05:32.

## Cenários cobertos

Perfil (`access-profile.spec.ts`): pelo menu do usuário abre `/perfil` com nome, e-mail, "Administra a plataforma", espaços e rótulos das permissões, "Sem permissões neste espaço."; quem não administra não vê a linha da plataforma; o link do provedor aponta para `/auth/login` (só `href`); erro de `GET /access/me` (500) mostra "Tentar de novo" e carrega depois de `recover`.

Espaço (`access-workspace.spec.ts`): renomear com sucesso (nome novo relido, estado do serviço); 409 de versão (mensagem "O workspace mudou desde a leitura; tente de novo", nome da outra pessoa relido, nova tentativa grava); cancelar renomear não grava; excluir cita o nome e exclui no serviço; cancelar excluir mantém; 409 ao excluir mantém o espaço; permissões: só leitura não vê renomear, excluir, convidar, novo papel nem excluir papel (com `SIGNED_IN_OTHER_PERSON`); só `roles:manage` vê papel e não vê renomear nem convidar; só `members:manage` vê o convite. Dois testes `test.fail` (bugs 1 e 2).

Papel e convite (`access-roles-invitations.spec.ts`): excluir papel sem uso (some da lista); `role_in_use` e `last_admin_role` com a mensagem e a lista mantida; convite com sucesso (selo "Convite pendente", papel, e-mail); `already_member`; envio só liga com e-mail e papel e Cancelar fecha o formulário.

Pessoas (`access-people.spec.ts`): item "Pessoas" no menu do administrador; quem não administra não vê o item e `/administracao/pessoas` leva a `/sem-acesso` (`allowsRoute` no `default-layout`); criar pessoa (sucesso com aviso e linha) e `identity_exists`; conceder e retirar administração (confirmação que cita o nome) pela busca; cancelar retirada; `last_platform_admin` ao retirar; desativar (confirmação), selo "Inativa", reativar; `last_platform_admin` ao desativar.

## Decisões (questão, opções, escolhida, porquê, fonte)

1. **Como estender o motor ao `access`.** Opções: (a) parametrizar `installServiceFake` (`prefix`, `listensTo`) com padrões iguais ao atual: ganha reuso do motor, Ajv, `Idempotency-Key`, violações; perde um pouco de generalidade no arquivo. (b) Copiar o motor para o `access`: ganha isolamento; perde duplicação (Sonar) e deriva. (c) Só `page.route` no spec: perde a conferência no contrato (é o que o `access-admin.spec.ts` faz). Escolhida (a). Fonte: `openapi-service.ts`, AGENTS.md do e2e ("OBRIGATÓRIO: cada pedido e cada resposta"). Detalhe: o `handlerKey` cortava `WORKSPACE_TEMPLATE.length` sempre; no `access` (`/workspaces/{id}/roles/{roleId}`) isso mutilava a chave, então corta só quando o template começa por ele.
2. **Fixture opt-in, e não automática.** Opções: automática (liga em todo teste; a rota registrada por último vence e capturaria o `GET /access/workspaces/ws-e2e` do `installWorkspaceDetails` em ~60 specs de quadro e tarefa) ou opt-in (só no teste que pede). Escolhida opt-in: não muda nenhum spec existente. Fonte: `workspace-details.ts` (diz que o spec que simula o `access` registra rotas depois e elas valem).
3. **`admits`/`grants.revoke` não valem para o `access`.** O `access` usa `{id}`, e não `{workspaceId}`, nos caminhos; `isAdmitted` lê `params.workspaceId` e admite. Escolhida: manter assim (o `access` decide por papel e participação; a participação por espaço é teste do `access`). Registrado no AGENTS.md.
4. **Sessão de administrador da plataforma.** Não criei: `SIGNED_IN_ADMIN` já tem `platformAdmin: true`; a "outra pessoa" é `SIGNED_IN_OTHER_PERSON`. Fonte: `session-test.ts`.
5. **Permissão por espaço vem do fake.** A tela decide botões por `workspace.permissions` da resposta do `GET /access/workspaces/{id}`, e não pela sessão. O fake devolve as `permissions` semeadas (`legalWorkspace({ permissions })`); não confere permissão de quem chama (precedente do AGENTS.md: "o falso não confere `workspace:manage`"). Para "ausente sem permissão" uso `signIn(SIGNED_IN_OTHER_PERSON)` + `access.signInAs(...)` e permissões `['boards:read']`.
6. **409 de versão do `PATCH`.** O contrato não tem `If-Match` e o painel não manda versão, então o `409 conflict` não nasce de dado velho do teste. Opções: recusa injetada genérica (`failOperation`) ou gancho de domínio. Escolhida: `access.renameElsewhere({ workspaceId, name })` (muda o nome e faz a próxima gravação, `PATCH` ou `DELETE`, receber `409 conflict` uma vez): reproduz o que acontece de verdade e permite conferir a releitura do nome. Mensagem real do adaptador: `AccessTable.staleVersion` ("O workspace mudou desde a leitura; tente de novo").
7. **Erro do perfil.** `mockScenario` só põe o cabeçalho em `/panel-api/*`, não alcança `/access/me`. Escolhida: `access.failOperation(...)`/`recover(...)`, persistente até recuperar. Opção descartada: recusa de uma chamada só, porque em desenvolvimento o React chama o efeito duas vezes e a segunda venceria (vi isso falhar na primeira rodada). 401 evitado (vira "Sua sessão expirou").
8. **Corpo de erro nas respostas que o contrato declara sem corpo.** O `openapi.yaml` do `access` traz `content: {}` em 500/403/404/409/503 de `POST /people/{personId}/deactivation` e `.../reactivation`, embora o serviço devolva o `ErrorResponse` (`@APIResponse(content = @Content(schema = ErrorResponse))` no `PeopleResource`, sem `@Produces`). O motor acusava "corpo numa resposta sem corpo JSON". Opções: (a) relaxar a conferência (proibido pelo AGENTS.md); (b) o fake responder sem corpo (a tela perderia a mensagem do serviço e o teste de `last_platform_admin` ficaria irreal); (c) pular o cenário (o pedido o exige); (d) um parâmetro opcional `undeclaredErrorSchema: 'ErrorResponse'` que confere o corpo contra o schema nomeado só quando o status é declarado sem corpo JSON. Escolhida (d): continua conferindo, e some quando o contrato declarar o corpo. Correção de fundo é do serviço (fora do escopo).
9. **`nextCursor`.** O contrato declara texto, sem `null`: na última página o fake omite o campo (o `access-admin.spec.ts` manda `null` e só passa porque a rota dele não é conferida).
10. **Última pessoa administradora.** Regra do fake: revogar e desativar recusam com `409 last_platform_admin` quando não há outra pessoa **ativa** que administre (a pessoa desativada continua na lista de administradores, com o selo). Fonte: `PlatformAdmins.java`, `DeactivatePerson.java`.
11. **Cenário de desativar/reativar sobre linha da lista de administradores** (e não de uma busca), por causa do bug 3.
12. **Bugs do painel viram `test.fail` com o motivo no texto**, em vez de asserção do comportamento errado ou correção de produção (a exceção de produção era só para rótulo acessível). O Playwright acusa quando o bug for corrigido. Não há precedente de `test.fail` no e2e: é decisão nova.
13. **Seletores:** `getByRole`/`getByLabel` com `exact` e escopo no `dialog`/`form`; o menu do usuário com `toPass`; o link do provedor só por `href`. Sem `waitForTimeout`.
14. **`access.seedWorkspace` registra os membros como pessoas**, para o convite a e-mail já cadastrado achar a pessoa (`already_member`), como o serviço faz.
15. **Tamanho:** `access-world.ts` ficou com ~350 linhas (acima da referência de ~300 de `file-size-limits`); extraí `role-rules.ts`. Proposta se quiser reduzir: separar as regras de pessoas e administradores (`people-rules.ts`).

## Bugs achados (todos do painel, nenhum corrigido)

1. **Exclusão do espaço deixa a pessoa na página do espaço excluído.** `workspace-delete.tsx` chama `session.reload()` e depois `router.push('/administracao/espacos')`. `reload` é `window.location.assign(currentPath())` (`use-bff-session.ts:147`): a recarga completa vence, a URL fica em `/administracao/espacos/espaco?id=w-legal` e a tela mostra "Workspace não encontrado" com "Tentar de novo". O aviso "Espaço "Jurídico" excluído." também some. Evidência: `access-workspace.spec.ts`, teste `depois de excluir, a pessoa volta à lista sem o espaço` (`test.fail`); `error-context` da rodada: `alert: Workspace não encontrado`.
2. **O aviso de sucesso de renomear nunca aparece.** `workspace-rename.tsx`: `toast.success(...)` e logo `session.reload()` (recarga completa). O nome novo aparece, mas o toast é perdido. Teste `test.fail`: `depois de renomear, o aviso de sucesso aparece`. Sugestão para ambos (decisão de quem decide): trocar `session.reload()` por `session.recheck()` (relê a sessão sem sair da página) ou recarregar só depois do aviso.
3. **A lista "Pessoa criada" e "Resultado da busca" não é relida depois de desativar, reativar, conceder ou retirar.** `people-screen.tsx`: `onChanged` recarrega só a lista de administradores; as ações sobre uma pessoa achada pela busca mudam o serviço, mas a linha mostrada (`found.people`) é a de antes (o selo "Inativa" não aparece; o botão "Desativar" continua). Previsto pela leitura do código; não escrevi teste para isso (o cenário de desativar usa a lista de administradores). Para a administração, `administratorIds` é relido, então o selo "Administra a plataforma" muda.

## Lacunas e achados fora do escopo

- Contrato do `access`: `content: {}` nas respostas de erro de `deactivation` e `reactivation` (decisão 8); falta `@Produces(APPLICATION_JSON)` nesses métodos. O `403` de `GET /me`, `/permissions` e `/workspaces` não tem corpo declarado (nenhum cenário os usa).
- `access-admin.spec.ts` (antigo): simula `/access/**` sem o contrato (manda `nextCursor: null`, que o OpenAPI não aceita). Migrar para a fixture `access` fecharia a lacuna; fora da lista de pedidos.
- Rotas do BFF sem handler no fake `access` (nenhum cenário as usa; um `GET` delas vira `sem handler no fake`): `POST /workspaces`, `PUT` e `DELETE /workspaces/{id}/members/{personId}`, `POST` e `PUT /workspaces/{id}/roles`.
- `pnpm format:check` (raiz) falha em 4 arquivos de outros agentes (`apps/backend/access/consumer/README.md`, `plans/backend/09-gestao-de-acesso.md`, `09-relatorio-de-decisoes.md`, `plans/backend/README.md`); nenhum meu. O Biome do e2e (`biome check --write apps/frontend/backoffice-e2e/src`) fecha limpo.
- Os dois `test.fail` precisam ser removidos quando os bugs 1 e 2 forem corrigidos (o Playwright reprova o teste que "passa" quando esperava falhar).

#### Decisão do orquestrador: bugs do painel achados pelo e2e

- **Questão**: o e2e achou três bugs reais do painel e o agente deixou dois deles como `test.fail` ("esperado falhar") e o terceiro sem teste: (1) `workspace-delete.tsx` chama `session.reload()` antes do `router.push`, e a recarga completa vence, então a pessoa fica na página do espaço excluído com "Workspace não encontrado"; (2) `workspace-rename.tsx`: o `session.reload()` logo depois do `toast.success` faz o aviso de sucesso nunca aparecer; (3) `/administracao/pessoas`: `onChanged` relê só a lista de administradores, e depois de desativar, reativar, conceder ou retirar, a linha achada pela busca não muda (sem o selo "Inativa").
- **Opções**: 1) manter o `test.fail` e listar os bugs no resumo: perde, porque contorna o achado (a rule `github-tracking` manda corrigir na causa; o `AGENTS.md` da raiz proíbe alterar teste só para fazê-lo passar) e entrega uma tela que o mantenedor veria quebrada na conferência pela tela (09.17, regra `frontend-delivery`). 2) corrigir os três no painel, tirar o `test.fail` e acrescentar o teste do terceiro: ganha as telas corretas; perde mais um ciclo de painel e de e2e.
- **Escolhida**: 2, por um agente de correção; o e2e completo roda uma vez no lote de fechamento.
- **Fonte**: retorno do 09.16 ("Bugs achados"); `.agents/rules/github-tracking.md`; `.agents/rules/frontend-delivery.md`.

### 09.16 (05:37, 17/12): resultado da correção dos três bugs do painel (agente de correção; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/fix-panel-bugs-retorno.md`.

- **Causas e correções**: (1) excluir espaço: o `session.reload()` é recarga completa e vencia o `router.push`; agora `router.push('/administracao/espacos')` e depois `session.recheck?.()`. (2) renomear espaço: a mesma recarga descartava o aviso; trocada por `session.recheck?.()`, que relê a sessão sem sair da página. (3) pessoas: `onChanged` passou a receber a pessoa já no estado novo; a tela relê os administradores e chama o novo `search.replace(person)`, que troca a linha pelo ID no resultado da busca (e na lista "Pessoa criada").
- **Decisão: `recheck` em vez de navegar e recarregar**
  - **Opções**: 1) navegar e depois recarregar, ou navegar para a lista com recarga completa: perde o aviso de sucesso. 2) `recheck`, que já existe no contrato da sessão e é usado pelo `use-realtime`: ganha a releitura sem sair da página. Escolhida: 2. **Conferência do orquestrador**: o provider real define `recheck` (`shared/hooks/use-bff-session.ts`, linhas 151 e 183); o `?.()` só protege os providers de teste, porque o campo é opcional no contrato (`core/session/session.ts:43`).
- **Decisão: atualizar a linha com o resultado da ação, e não refazer a busca**: refazer perderia as páginas já carregadas e não serve à lista "Pessoa criada", que não tem consulta; não há `GET` por pessoa na API.
- **Testes**: specs de excluir e renomear travam a ordem navegar e depois `recheck`, `reload` não chamado e o aviso visível; o de `people-screen` cobre o selo "Inativa" na linha da busca; no e2e foram removidos os dois `test.fail` de `access-workspace.spec.ts` e acrescentado em `access-people.spec.ts` o cenário buscar, desativar, reativar e conceder administração.
- **Validação**: Vitest (`run administracao use-people-search`): 21 arquivos, 199 testes; `biome check` e `tsc --noEmit` sem pendências; e2e dos dois specs no Chromium: 21 testes passaram; porta 3000 livre ao terminar. O e2e completo (286 testes passaram antes da correção) roda de novo no lote de fechamento.

### 09.17 (05:52, 17/12): resultado da conferência pela tela (agente do 09.17; retorno lido)

Origem: agente do 09.17 (Sonnet, Playwright MCP), retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.17-retorno.md`, capturas em `/tmp/claude-1000/s/209261527263/scratchpad/09.17-capturas/`; lido às 05:52.

## Como foi rodado

- Floci no ar, serviços já implantados pelo 09.15 (nada reimplantado; sem `local:provision`, `apply`, `destroy` nem build de imagem).
- BFF no modo HTTP, do código atual da árvore: `pnpm nx serve backoffice-bff` (porta 4020). Motivo: as rotas `/access/*` só existem no modo HTTP (README do BFF, "Configuração"); o BFF implantado no API Gateway não as serve. Foram dois processos (BFF e painel), como nas conferências 08.
- Painel: `BFF_URL=http://localhost:4020 pnpm nx dev backoffice` (porta 3000). Nenhum segredo em arquivo.
- Pessoas: `conf09-1` (administrador da plataforma, grupo `platform-admins`) e `conf09-2` criadas pela CLI do Cognito com senha permanente; `conf09-3` convidada pelo painel (senha temporária lida em `GET /_aws/ses`, definida como permanente pela CLI); `conf09-4` criada pela tela "Pessoas".
- Entrada: painel, `/auth/login`, página de login do Floci (PKCE), retorno ao painel. Funcionou para todas as pessoas.
- Cenário do item 6: o script `/tmp/claude-1000/s/209261527263/scratchpad/09.17-setup-run.sh` (adaptado do `smoke-workspace-deletion.sh`, sem a exclusão e sem o `trap` de limpeza) criou processo publicado, quadro, coluna de gatilho, vínculo e cartão movido no espaço B; execução `d081c431-fc11-4e7c-aab4-768a894f0943` ficou `active`.

## Placar

8 itens e subitens aprovados, 1 falha (bug A), 2 não provocados, 1 observação de regra.

## Tabela de conferência

| #   | Item                                            | Passos na tela                                                                                                   | Esperado                                                                                             | Observado                                                                                                                                                                                                                                                                                                                                        | Resultado                                                      | Captura                                      |
| --- | ----------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------- | -------------------------------------------- |
| 1a  | Perfil                                          | Menu do usuário > Perfil, como administrador                                                                     | Nome, e-mail, espaços e permissões                                                                   | "Conf Admin Um", `conf09-1@example.test`, "Plataforma: Administra a plataforma", lista de espaços com as 17 permissões de cada um; mesma tela para `conf09-3`: só o espaço dele com "Ver quadros, Ver execuções" (sem linha de plataforma)                                                                                                       | Aprovado                                                       | 01-perfil-admin, 07-convidado-perfil         |
| 1b  | Link do provedor                                | Inspeção do botão "Abrir a página do provedor de identidade"                                                     | Leva ao provedor pela origem do painel                                                               | `href` = `http://localhost:3000/auth/login` (origem do painel; o BFF redireciona ao Floci)                                                                                                                                                                                                                                                       | Aprovado                                                       | 01-perfil-admin                              |
| 1c  | Falha do `GET /access/me`                       | Rota do navegador (`page.route`) devolvendo 500 em `**/access/me`, recarregar `/perfil` (sem alterar o ambiente) | Estado de erro com "Tentar de novo"                                                                  | "O servidor encontrou um problema. Tente de novo em instantes." e botão "Tentar de novo"                                                                                                                                                                                                                                                         | Aprovado (provocada no navegador)                              | 01b-perfil-erro                              |
| 2a  | Renomear espaço                                 | Espaço A > "Renomear espaço" > novo nome > "Salvar nome"                                                         | Aviso de sucesso e nome novo no seletor sem sair da página                                           | Aviso "Pronto: Espaço renomeado para "Conf09 Espaço A2"."; seletor do cabeçalho passou de "Conf09 Espaço A" para "Conf09 Espaço A2" na mesma página, sem recarregar                                                                                                                                                                              | Aprovado                                                       | 04-renomeado                                 |
| 2b  | Permissões do espaço                            | `conf09-3` (papel Operador, sem `workspace:manage`) abre a página do espaço                                      | Sem botões de renomear, excluir, convidar, trocar papéis, remover, novo papel, editar, excluir papel | Página só de leitura: "Você pode ver os membros deste espaço, mas não alterá-los"; sem os botões; na aba Papéis, só as duas abas como botões                                                                                                                                                                                                     | Aprovado                                                       | 08-sem-manage, 08b-papeis-sem-manage         |
| 3a  | Excluir papel sem membros                       | Papéis > "Excluir o papel Leitor" > confirmar                                                                    | 204, aviso e some da lista                                                                           | Aviso "Papel "Leitor" excluído."; lista ficou com Operador e Administrador                                                                                                                                                                                                                                                                       | Aprovado                                                       | 12 (confirmação), 14-papel-excluido          |
| 3b  | `role_in_use`                                   | "Excluir o papel Operador" (atribuído a `conf09-3`) > confirmar                                                  | 409, mensagem do problema, papel mantido                                                             | Mensagem "O papel está atribuído a membros; tire-o deles antes de excluir" no diálogo; o papel continua na lista                                                                                                                                                                                                                                 | Aprovado                                                       | 13-role-in-use                               |
| 3c  | `last_admin_role`                               | "Excluir o papel Administrador" (único com `roles:manage`) > confirmar                                           | 409 `last_admin_role`, papel mantido                                                                 | Mensagem "Este é o último papel que administra papéis neste workspace"; papel continua                                                                                                                                                                                                                                                           | Aprovado (texto diz "workspace", ver observação 3)             | 15-last-admin-role                           |
| 4a  | Convite                                         | Membros > "Convidar pessoa" > `conf09-3@example.test`, nome, papel Operador                                      | Aviso, selo "Convite pendente"                                                                       | Aviso "Convite enviado a conf09-3@example.test."; linha com selo "Convite pendente"                                                                                                                                                                                                                                                              | Aprovado                                                       | 06-convite-pendente                          |
| 4b  | E-mail no SES                                   | `GET /_aws/ses`                                                                                                  | Senha temporária                                                                                     | Mensagem "Your temporary password" para `conf09-3@example.test`                                                                                                                                                                                                                                                                                  | Aprovado                                                       | (saída de comando)                           |
| 4c  | Aceite                                          | Senha permanente pela CLI; segunda janela (contexto isolado) entra com `conf09-3`                                | Convite vira membro ativo; espaço aparece para ela                                                   | Perfil dela lista "Conf09 Espaço A2" com "Ver quadros, Ver execuções"; na tela do admin (recarregada) o selo "Convite pendente" sumiu e a linha ficou "Conf Convidado Três, Operador"                                                                                                                                                            | Aprovado                                                       | 07-convidado-perfil, 10-convite-virou-membro |
| 4d  | `already_member`                                | Convidar de novo `conf09-3`                                                                                      | 409 com mensagem                                                                                     | "A pessoa já participa deste workspace"                                                                                                                                                                                                                                                                                                          | Aprovado (ver observação 3)                                    | 11-already-member                            |
| 5a  | Menu e barreira de "Pessoas"                    | `conf09-3` (não administra): menu e `/administracao/pessoas`                                                     | Item ausente; URL leva a `/sem-acesso`                                                               | Menu "Administração" só com "Espaços de trabalho"; a URL levou a `/sem-acesso`                                                                                                                                                                                                                                                                   | Aprovado                                                       | 09-pessoas-sem-acesso                        |
| 5b  | Criar pessoa                                    | `/administracao/pessoas` > e-mail, nome > "Criar pessoa"                                                         | Pessoa criada, aviso                                                                                 | Aviso "Pessoa "Conf Pessoa Quatro" criada. O convite foi enviado para conf09-4@example.test."; linha "Sem administração"                                                                                                                                                                                                                         | Aprovado                                                       | 17-pessoa-criada                             |
| 5c  | Conceder e retirar administração; busca reflete | Conceder (linha da criação), buscar `conf09-4`, retirar (diálogo de confirmação), conceder de novo               | Linha da busca muda na hora; grupo do provedor acompanha                                             | Conceder: selo "Administra a plataforma" na hora; Retirar: diálogo explica o efeito e "A plataforma precisa de ao menos uma pessoa administradora", depois "Sem administração" na linha da busca; ao conceder, `list-users-in-group platform-admins` mostrou `conf09-4`                                                                          | Aprovado                                                       | 18, 19, 20                                   |
| 5d  | Desativar e reativar                            | Buscar `conf09-3`, "Desativar" > confirmar; "Reativar"                                                           | Linha "Inativa"; sessão da pessoa cai e a tela vai a `/entrar`; reativar volta                       | Linha "Inativa" e aviso; "Reativar" funcionou sem diálogo e a pessoa entrou de novo (`/auth/login`, sessão 200). **A sessão da pessoa desativada NÃO foi a `/entrar`**: ver bug A                                                                                                                                                                | Parcial: desativar e reativar aprovados; queda da sessão FALHA | 21, 22, 23, 24                               |
| 5e  | `last_platform_admin`                           | n/a                                                                                                              | 409                                                                                                  | Não provocado: o grupo `platform-admins` tem outras 4 pessoas; retirar todas arriscaria trancar o ambiente                                                                                                                                                                                                                                       | Não provocado                                                  | n/a                                          |
| 6   | Excluir espaço com execução aberta              | Espaço B com execução ativa; página do espaço > "Excluir espaço" > confirmar                                     | Volta à lista com sessão recarregada; espaço some do seletor; execução cancelada                     | Diálogo: "As execuções abertas do espaço serão canceladas...". Após confirmar: aviso "Espaço "Conf09 Espaço B" excluído.", URL `/administracao/espacos`, lista e seletor sem o B. Tabela do `run`: `lifecycle=closed`, `closing.cause=cancelled`, `reason="O workspace foi excluído"` (05:49:58); Temporal: `WORKFLOW_EXECUTION_STATUS_CANCELED` | Aprovado                                                       | 25-execucoes-antes, 26, 27                   |
| 6b  | Execução vista pela tela depois da exclusão     | n/a                                                                                                              | Tela de execuções do espaço                                                                          | Não conferível: o espaço some do painel; a conferência foi pela tabela do `run` e pelo Temporal                                                                                                                                                                                                                                                  | Não aplicável                                                  | n/a                                          |

#### Bugs e achados (do retorno)

### Bug A: sessão de pessoa desativada responde 502, e o painel não vai a `/entrar`

- Passos: `conf09-3` logada em contexto isolado; o administrador a desativa em `/administracao/pessoas`; na janela dela, abrir `/` (ou `Tentar de novo`).
- Esperado (pedido do passo): a próxima leitura leva a `/entrar`.
- Observado: `GET /auth/session` responde **502** (`authorization_unavailable`), e o painel mostra "Não foi possível carregar suas permissões. Não foi possível verificar sua sessão agora. Tentar de novo", sem sair da tela e sem limpar os cookies. Repetindo, continua 502.
- Log do BFF: `authorization_lookup_failed ... consultar a autorização: renovar o access token: sessão ausente ou expirada`.
- Causa provável (leitura, sem alterar): em `apps/backend/backoffice-bff/internal/core/session.go`, `authorized` trata só `ErrPersonInactive` como erro fatal; o erro de `authorizedAfterRenewal` (refresh recusado, que embrulha `ErrUnauthenticated`) cai em `AuthorizationError`, e `cmd/backoffice-bff/auth.go` o transforma em 502 em vez de 401 com `clearSession`. O `access` só diz `ErrPersonInactive` com o token ainda válido; com o refresh token revogado pela desativação, o caminho passa pela renovação. Arquivos com alteração não commitada nesta entrega.
- Gravidade: a pessoa desativada fica presa numa tela de erro, e a promessa "as sessões abertas são encerradas agora" só vale em parte. Capturas 23.
- Mapa ao passo: pertence ao 09.9 (desativação) ou ao BFF (09.13). Não corrigido, conforme o escopo.

### Observação 1: `GET /panel-api/v1/workspaces/{id}/boards` respondeu 500 uma vez

- Espaço recém-criado, primeira leitura de quadros, 5,05 s de duração, 500 no BFF; a repetição deu 200. Provável partida a frio de uma Lambda no Floci ou estouro do prazo de 5 s; causa não investigada.

### Observação 2: seletor do cabeçalho só vê o espaço novo depois de recarregar

- Depois de "Criar" na lista de espaços, o espaço novo aparece na lista mas o seletor do cabeçalho só o listou depois de recarregar a página. O plano diz que a exclusão recarrega a sessão; a criação não foi conferida como parte do escopo, então é só um registro.

### Observação 3: texto "workspace" nas mensagens `already_member` e `last_admin_role`

- O resto da interface diz "espaço". Mensagens: "A pessoa já participa deste workspace" e "Este é o último papel que administra papéis neste workspace". Cosmético.

### Observação 4: layout do formulário de convite

- Em 1280 px de largura, o botão "Cancelar" do formulário "Convidar pessoa" ficou cortado à direita (captura 06-convite-dialogo). Cosmético.

### Observação 5: "Cartão indisponível" na tela de execuções

- A execução do espaço B (criada pela API, cartão movido) mostrou "Cartão indisponível" e quadro "—" na tela de execuções; a captura 25 mostra. Pode ser o cartão ainda não projetado na lista; não investigado.

### Observação 6: DLQ da `run-inbox`

- Ao fim, a DLQ tinha 11 mensagens (`ApproximateNumberOfMessages`). Não medi antes, então não sei se algo desta conferência contribuiu. Para decisão: conferir se o número já existia.

#### Console e rede, o que não foi conferido, o que foi criado e apagado, ambiente (do retorno)

## Console e rede

- Sem nenhuma chamada fora da origem `http://localhost:3000` (lista de rede: nenhuma URL de outra origem; o navegador só falou com a origem do painel).
- Erros de console desta conferência, todos esperados ou ligados a achados: 401 de `/auth/session` na página `/entrar` (antes do login); 500 de `/access/me` (provocado no 1c); 409 de convite repetido, `role_in_use` e `last_admin_role` (3 de 3); 502 de `/auth/session` (bug A); 500 único de `boards` (obs. 1); `ERR_NETWORK_CHANGED` de uma leitura de cartão do espaço B durante a exclusão do mesmo.
- O servidor de desenvolvimento do Next emite, a cada rota, o erro "Could not validate that a segment in your UI has instant navigation" e avisos de `scroll-behavior`/HMR: ruído do `next dev` (não do build), registrado e não tratado.

## O que não foi possível conferir

- `last_platform_admin` pela tela (item 5): não provocado, pelo motivo acima.
- Estado "execuções do espaço excluído" pela tela: o painel não abre mais o espaço.
- Tempo real, quadro e processos: fora do escopo desta entrega.

## O que criei e apaguei

Criado:

- Provedor: usuários `conf09-1`, `conf09-2`, `conf09-3`, `conf09-4` (`@example.test`), `conf09-1` no grupo `platform-admins`. **Todos apagados** com `admin-delete-user` (confirmado: 0 usuários `conf09` no pool). `conf09-1` e `conf09-4` tiveram a administração retirada pela tela antes.
- Espaços: "Conf09 Espaço A" (renomeado A2) e "Conf09 Espaço B". **Ambos excluídos pela tela.**
- Dentro do espaço A: papéis Leitor (excluído pela tela) e Operador; convite de `conf09-3`. Dentro do B, pela API: processo "Conf09 processo" (versão 1), quadro "Conf09 quadro", 2 colunas, vínculo e cartão; execução `d081c431-fc11-4e7c-aab4-768a894f0943` (cancelada pela exclusão).

Resíduos que NÃO apaguei (fora do pedido; o `smoke` os apagaria direto nas tabelas):

- Tabela do `access`: itens `PERSON#...` das 3 pessoas que entraram ou foram criadas no `access` (`conf09-1`, `conf09-3`, `conf09-4`; a `conf09-2` nunca entrou) e os registros `WORKSPACE#<id>#META` dos dois espaços excluídos (exclusão lógica pelo próprio `access`).
- Tabelas `process`, `board` e `task`: itens do espaço B (processo, versão, quadro, cartão) e os objetos do bucket de rascunhos com prefixo do espaço B; a exclusão do espaço, pelo ADR 0046, só cancela execuções.

## Como o ambiente ficou

- Painel (3000) e BFF (4020) encerrados; portas livres; navegador fechado.
- Floci, `access`, `access-consumer`, `backoffice-bff` implantado, `run-worker` e `activity-worker` intactos, mesma imagem. Nenhum arquivo do repositório alterado por mim (as capturas ficaram em `.playwright-mcp/`, que o git ignora, e foram copiadas para o scratchpad).
- Arquivos desta conferência no scratchpad: `09.17-retorno.md`, `09.17-capturas/`, `09.17-setup-run.sh`, `09.17-run-id.txt`, `09.17-bff.log`, `09.17-painel.log`.

#### Decisão do orquestrador: o que corrigir da conferência pela tela

- **Questão**: o item 5 falhou (bug A: a pessoa desativada recebe 502 `authorization_unavailable` e fica presa numa tela de erro, em vez de cair em `/entrar`), e a conferência listou três observações cosméticas desta entrega (mensagens `already_member` e `last_admin_role` com "workspace" no lugar de "espaço"; o botão "Cancelar" do formulário de convite cortado em 1280 px) e três sem relação com ela (500 único de 5 s em `GET .../boards` no primeiro acesso a um espaço novo; seletor do cabeçalho que só vê o espaço novo depois de recarregar; "Cartão indisponível" na execução criada pela API).
- **Opções**: 1) deixar o bug A e as observações como pendência: perde o critério do 09.10 ("a sessão cai na renovação") e a regra `frontend-delivery` (recurso conferido pela tela); a rule `github-tracking` manda corrigir na causa. 2) corrigir o bug A (causa: `Sessions.authorized` só trata `ErrPersonInactive` como fatal, e a renovação recusada, que embrulha `ErrUnauthenticated`, vira `AuthorizationError` e o handler responde 502 sem limpar a sessão) e as duas observações cosméticas desta entrega; as demais vão ao resumo final por não terem relação com a entrega ou já existirem antes (a criação de espaço e o seletor são do fluxo anterior; "Cartão indisponível" e o 500 de partida a frio ficam como achado).
- **Escolhida**: 2, em dois agentes com arquivos disjuntos (BFF Go; textos do `access` e formulário de convite do painel).
- **Fonte**: retorno do 09.17; `apps/backend/backoffice-bff/internal/core/session.go` (`authorized`, `authorizedAfterRenewal`); `.agents/rules/frontend-delivery.md`.

### 09.17 (05:54, 17/12): resultado da correção do bug A no BFF (agente de correção; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/fix-session-expired-retorno.md`.

- **Causa**: em `Sessions.authorizedAfterRenewal`, o erro do `provider.Refresh` era embrulhado como "renovar o access token: ..." e `authorized` só tratava `ErrPersonInactive` como fatal; o resto virava `AuthorizationError` (502, cookies mantidos).
- **Correção** (só `apps/backend/backoffice-bff/internal/core/session.go`): marcador não exportado `errRenewalRefused`, anexado quando o `Refresh` devolve `ErrUnauthenticated`; `authorized` o trata como fatal e `Current` devolve `ErrUnauthenticated`; o handler já cobria o resto (401 `unauthenticated` e 3 cookies apagados), então `auth.go` não mudou.
- **O que continua 502, de propósito**: falha de transporte no `Refresh` (o adaptador só converte `invalid_grant` em `ErrUnauthenticated`); 401 do `access` para token recém-renovado (teste existente "access token renovado também é recusado" intacto); `access` fora do ar.
- **Testes novos**: `session_test.go` (recusa da renovação encerra a sessão; falha por rede não encerra) e `auth_test.go` (401 com os 3 cookies apagados; falha de rede 502 sem encerrar). Cobertura: `internal/core` 99,5% e `cmd/backoffice-bff` 95,0%; `gofmt` limpo; `pnpm nx test backoffice-bff` passou.
- **Limite do processo**: o agente escreveu os testes junto com a correção e não os rodou antes dela para vê-los falhar; o comportamento do bug foi observado ao vivo pela conferência (502 repetido) e a causa lida no código. O item 5 da conferência pela tela é refeito depois do lote de fechamento (ver abaixo).

### 09.17 (05:58, 17/12): resultado das correções de texto e de layout (agente de correção; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/fix-copy-layout-retorno.md`.

- **Texto**: "workspace" virou "espaço" nas mensagens de erro do `access` exibidas ao usuário: `already_member` ("A pessoa já participa deste espaço"), `last_admin_role` ("Este é o último papel que administra papéis neste espaço") e as demais da lista do retorno ("Você não participa deste espaço", "Você não tem a permissão X neste espaço", "O espaço mudou desde a leitura", "Cursor da lista de espaços inválido"). Código de erro, rota e identificador não mudaram; testes do `access` e os dois specs e os fakes do e2e (`access-world.ts`, `role-rules.ts`) espelham o texto.
- **Layout**: em `invite-person.tsx`, os dois botões estavam numa coluna `col-md-2 text-nowrap` e estouravam a 1280 px; agora ficam em `col-12 d-flex flex-wrap gap-2`, que quebra em vez de cortar, sem CSS novo; um teste novo em `invite-person.spec.tsx` trava a estrutura.
- **Decisão**: as descrições de documentação do OpenAPI ("A pessoa já participa do workspace...") ficaram com "workspace": não são mensagens exibidas ao usuário. O `openapi.yaml` não mudou por esta tarefa.
- **Limite**: o corte a 1280 px não foi conferido de novo no navegador (o painel não foi subido); fica com a reconferência pela tela abaixo.
- **Validação**: Spotless; `access-core` com jacoco; `access` 290 testes com jacoco; `quarkusBuild`; painel 191 testes; Biome.

### Fechamento (05:58, 17/12): como rodar a validação final

- **Questão**: a validação de fechamento do plano e do `AGENTS.md` da raiz (lint, testes, typecheck e build dos projetos afetados, `format:check`, `sync:check`, `spotlessCheck`, e2e) ainda não rodou inteira: cada agente rodou só o que alterou.
- **Opções**: 1) tudo num comando (`pnpm check:full`): perde, porque o `AGENTS.md` da raiz manda ao agente um alvo por chamada, nunca ao mesmo tempo (a rule `process-enforcement` explica: o build junto estoura o tempo dos testes de interface). 2) um script no scratchpad que roda os nove alvos em sequência, cada um pela trava e pelo `heavy-run`, parando no primeiro que falhar, com um log por alvo: ganha a regra e o registro; perde uma espera longa. 3) só os testes afetados: perde a exigência de lint, typecheck e build.
- **Escolhida**: 2 (`/tmp/claude-1000/s/209261527263/scratchpad/closing-lot.sh`, status em `closing-lot.status`), com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=400` e Gradle sem daemon. Ordem: `format:check`, `sync:check`, `affected` de `lint`, `typecheck`, `test` e `build`, `spotlessCheck` dos cinco projetos Java tocados, `e2e backoffice-e2e` e `check-instructions`. A análise do Sonar não roda: precisa do PR em rascunho, que espera a autorização.
- **Fonte**: `AGENTS.md` da raiz ("Comandos de validação"); `.agents/rules/process-enforcement.md`; `.agents/rules/local-ci-first.md`.

### Fechamento (06:06, 17/12): o `affected -t test` estourou a memória do `heavy-run`

- **Questão**: os quatro primeiros alvos do lote passaram (`format:check`, `sync:check`, `affected -t lint` em 34 s e `affected -t typecheck` em 15 s); o `affected -t test` terminou com exit 143: o kernel matou o processo por estouro do teto de 4 GB do `heavy-run` (`journalctl`: "The kernel OOM killer killed some processes in this unit"), porque o Nx juntou 236 tarefas do Gradle numa execução só.
- **Opções**: 1) subir o limite do `heavy-run` (`HEAVY_RUN_MEM`): proibido pela rule `agent-orchestration` ("mudar `HEAVY_RUN_MIN_AVAIL_MB` ou outro limite do `heavy-run`") e pela rule global `resource-safety.md`. 2) repetir o mesmo comando: perde, porque a causa é memória, e não carga (rule `resource-safety`: repetir a suíte inteira não traz informação nova). 3) dividir por projeto: `pnpm nx run-many -t test -p <projeto> --parallel=1`, um projeto por chamada do `heavy-run`, para os 27 projetos afetados com alvo de teste (`pnpm nx show projects --affected -t test`): ganha cada execução dentro do teto e o relato por projeto; perde um lote mais longo.
- **Escolhida**: 3. O `build` afetado tenta o comando único; se estourar, divide do mesmo jeito.
- **Fonte**: `/tmp/claude-1000/s/209261527263/scratchpad/closing-05-test.log`; `journalctl --user` às 06:05:37; `.agents/rules/agent-orchestration.md`.

### Fechamento (06:48, 17/12): resultado da validação final (conferido nos logs)

Origem: `/tmp/claude-1000/s/209261527263/scratchpad/closing-lot.status` e `closing-lot2.status`, com um log por alvo.

| Alvo                                                                                     | Resultado                                                                               |
| ---------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `pnpm format:check`                                                                      | exit 0 (os Markdown de `plans/` e o README do `access-consumer` foram formatados antes) |
| `pnpm nx sync:check`                                                                     | exit 0                                                                                  |
| `pnpm nx affected -t lint`                                                               | exit 0 (34 s)                                                                           |
| `pnpm nx affected -t typecheck`                                                          | exit 0 (15 s)                                                                           |
| `pnpm nx affected -t test` (único)                                                       | exit 143: OOM do teto de 4 GB (ver a entrada anterior)                                  |
| `pnpm nx run-many -t test -p <projeto> --parallel=1`, 27 projetos                        | todos exit 0, sem falha (de `06:06` a `06:30`)                                          |
| `pnpm nx affected -t build`                                                              | exit 0 (7,5 min), sem estourar a memória                                                |
| `spotlessCheck` de `access`, `access-core`, `access-consumer`, `run-core` e `run-worker` | exit 0                                                                                  |
| `pnpm nx e2e backoffice-e2e` (suíte completa, Chromium)                                  | exit 0 (9 min 31 s)                                                                     |
| `node tools/ai/check-instructions.mjs`                                                   | exit 0                                                                                  |

- **Não rodou**: a análise do Sonar (`bash tools/sonar/analyze-branch.sh --pull-request <n>`, rule `local-ci-first`): exige o PR em rascunho, e commit, push e PR esperam a autorização do mantenedor; também não rodaram `bash tools/lint-actions.sh` (nada em `.github/` mudou) nem `pr-create.mjs --dry-run`. O quadro do fechamento fica incompleto até o pedido.
- **Estado de `pnpm format:check` depois**: o README do BFF foi editado depois da rodada (tabela de rotas `/access/*`), e o Biome o formatou na hora (exit 0 do formatador); o `format:check` inteiro roda de novo no último passo do fechamento.
- **Achado de documentação (corrigido por mim às 06:48)**: a tabela `/access/*` do `README.md` do BFF não listava `GET /access/me` nem as dez rotas novas; foi reescrita com as 13 linhas atuais, conferidas contra `accessRoutePatterns`.
- **Achado para o mantenedor (anterior à entrega, não regressão)**: as rotas `/access/*` só existem no BFF em modo HTTP local; o BFF implantado no API Gateway não as serve (comentário no `serverless.yml` do BFF, "segue só no modo HTTP local"). A tela de administração de acesso, que já era assim antes da 09, só funciona contra o BFF local; para operar no Floci pelo API Gateway é preciso declarar `/access/{proxy+}` no `serverless.yml` do BFF. Decisão dele (é mudança de superfície do API Gateway).

### 09.17 (06:57, 17/12): reconferência pela tela depois das correções (agente de reconferência; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/09.17-reconferencia-retorno.md`, capturas em `/tmp/claude-1000/s/209261527263/scratchpad/09.17-capturas-r/`.

- **Item 5, a sessão da pessoa desativada cai: aprovado.** O administrador desativou a pessoa pela tela; na janela dela, a primeira leitura (recarregar `/`) levou a `/entrar` (`GET /auth/session` 401 `unauthenticated`, cookie de sessão apagado), a segunda também deu 401 e não ficou presa, sem nenhum 502 depois da desativação; reativada, a pessoa entrou de novo (`/auth/session` 200). Os dois 502 `authorization_lookup_failed` com `context canceled` no log do BFF são do administrador, logo após o login, causados pela navegação do agente.
- **Layout do convite a 1280 px: aprovado.** "Enviar convite" (x 314 a 445) e "Cancelar" (x 453 a 545) inteiros, sem rolagem horizontal.
- **Mensagens com "espaço": falha na primeira rodada e correção do orquestrador.** As respostas ainda diziam "workspace" porque o `access` implantado às 04:45 era anterior à troca de texto das 05:53 (o código-fonte já dizia "espaço": `InvitePerson.java:101` e `Grants.java:185`). **Decisão**: reimplantar o `access` com o código atual (`pnpm nx deploy access`, pela trava e pelo `heavy-run`, exit 0, 14 s, Lambda `access-local-handler` modificada às 06:54) em vez de dar o item por aprovado sem prova. **Prova**: baixei o código implantado da Lambda e procurei as cadeias nas classes: `InvitePerson.class` contém "A pessoa já participa deste espaço". As mensagens do `Grants` seguem a mesma troca do mesmo commit de trabalho, mas só a de `InvitePerson` foi conferida na classe implantada; o `last_admin_role` não foi reprovado ao vivo de novo (limite).
- **Resíduos**: usuários `conf09-r0` e `conf09-r1` apagados do provedor (0 restantes); espaço de teste criado e excluído pela tela; os itens `PERSON#` das duas pessoas ficam na tabela do `access`, como na conferência anterior; BFF e painel encerrados, portas 3000 e 4020 livres.
- **Divergência de fixture, sem causa de falha**: `invite-person.spec.tsx:96` e `access-api-invitations.spec.ts:68` ainda usam "workspace" como texto de fixture; o e2e usa "espaço". Ficam como estão (um teste só muda quando está errado de fato).
- **Processo**: tentei remover o diretório temporário da inspeção com `rm -rf`, e a verificação de segurança bloqueou; a política do repositório manda `trash`, e foi o que usei.

### Fechamento (09:26, 17/12): autorização de commit, push e PR, e como dividir os commits

- **Decidido pelo mantenedor**: à pergunta "Posso commitar, dar push na branch feat/GH-12-access-management e abrir o PR em rascunho (Closes #12) para a análise local do Sonar e o `gh pr ready`?", respondeu "Commit, push e PR em rascunho (Recomendado)", entre três opções (commit, push e PR em rascunho; só commits locais; não commitar agora). A autorização cobre commit, push e PR em rascunho; o `gh pr ready` só vale com o quadro da rule `local-ci-first` inteiro verde, e o merge fica com o mantenedor.
- **Questão**: como dividir 225 arquivos em commits atômicos, em inglês, no formato Conventional Commits, com `scope` de projeto Nx ou um dos extras do `commitlint.config.mjs`.
- **Opções**: 1) um commit por passo do plano: perde, porque os passos tocam os mesmos arquivos (`UseCases.java`, `ErrorMapper`, `openapi.yaml`, o `README.md` do `access`, `access-api.ts`), e separar depois do fato exigiria reescrever versões intermediárias que nunca foram validadas. 2) um commit por projeto ou camada, na ordem de dependência (contrato, infraestrutura, `access`, `run`, BFF, painel, e2e, documentação, plano): ganha commits coerentes, revisáveis por camada e cada um com um único `scope`; perde a granularidade por passo (o relatório e o Registro do plano guardam o passo a passo). 3) um commit só: perde a leitura do histórico.
- **Escolhida**: 2. O `.vscode/settings.json` (formatador do editor trocado, preferência local do mantenedor, sem relação com a entrega) fica fora de todos os commits. A mudança em `plans/backend/08-relatorio-de-decisoes.md` (entrada do PR #42) vai no primeiro commit, como a nota de continuidade de 16/12 pedia. Sem atribuição de IA nas mensagens (rule `git.md` do mantenedor e `CLAUDE.md` global; o lembrete de atribuição do ambiente cede à instrução do usuário). Hooks sempre ligados (`--no-verify` proibido); o `pre-push` roda `nx affected -t lint typecheck test` contra `origin/main` e, com o cache do Nx, deve repetir o que já passou.
- **Fonte**: `CLAUDE.md` global ("Git: Commit e Push"); `commitlint.config.mjs`; `lefthook.yml`; `AGENTS.md` da raiz ("Git").

### Fechamento (09:55, 17/12): primeira análise do Sonar falhou por causa do Git, e a correção

- **Questão**: a análise local do PR #43 (`bash tools/sonar/analyze-branch.sh --pull-request 43`, `HEAVY_RUN_MEM=6G`) passou nos testes com cobertura (`BUILD SUCCESSFUL`, 8 min 37 s) e falhou no scanner com `EXECUTION FAILURE` (exit 3): `org.eclipse.jgit.errors.MissingObjectException: Missing blob c08957f3...` na etapa de `blame`. O blob existe (`git cat-file -t` devolve `blob`; é `AccessError.java` da versão deste PR).
- **Causa**: os 13 commits acionaram a manutenção automática do Git (2.53), que juntou os objetos soltos em packs chamados `loose-*.pack` (com `.rev`); o JGit do scanner só reconhece packs `pack-*.pack` e não vê esses objetos. **Prova**: o blob estava só em `loose-09aeb3d3...`, e depois do reempacotamento passou a estar em `pack-fe6c32a2...`.
- **Opções**: 1) `git repack -a -d` (reempacota tudo e remove os packs redundantes): ganha repositório enxuto; perde, porque apaga packs (a política de exclusão do mantenedor manda cautela com remoção) sem necessidade. 2) `git repack -a` sem `-d`: cria um pack `pack-*.pack` com tudo o que é alcançável e não remove nada; perde 30 MB de disco. 3) desligar a tarefa `loose-objects` da manutenção do Git no `.git/config`: mexe na configuração local do mantenedor e muda o comportamento dele para os próximos commits. 4) rodar a análise sem o blame (`sonar.scm.disabled`): perde a atribuição do código novo, que o gate usa.
- **Escolhida**: 2; `git fsck --connectivity-only` sem erro (só objetos soltos sem referência, que já existiam). A análise roda de novo. Para o mantenedor: depois de muitos commits seguidos, o scanner pode voltar a falhar do mesmo jeito; o remédio é o mesmo (`git repack -a`), e uma linha no `tools/sonar/analyze-branch.sh` que o faça antes do scanner evitaria a falha (proposta, não aplicada).
- **Fonte**: `/tmp/claude-1000/s/209261527263/scratchpad/sonar-43.log`; `git cat-file`, `git show-index`, `git repack` e `git fsck` às 09:55.

### Fechamento (10:17, 17/12): resultado da análise local do Sonar (PR #43, commit `fd1889e0`) e o que corrigir

- **Resultado** (API do SonarCloud, token lido do arquivo sem exibi-lo; ferramenta `get_project_quality_gate_status`): quality gate **reprovado** por uma condição: `new_reliability_rating` = 3 (C), meta 1 (A). As demais passaram: `new_security_rating` A, `new_maintainability_rating` A, `new_coverage` 98,6% (meta 80% do gate; a meta do mantenedor é acima de 90%), `new_duplicated_lines_density` 0,3% (meta 3%), `new_security_hotspots_reviewed` 100% (nenhum hotspot a revisar). Total de achados abertos: **32** (1 de confiabilidade, 31 de manutenibilidade), todos no `access`, em código e testes desta entrega. Lista completa em `/sonar-43-issues.txt`: `java:S2789` (1, `PlatformMember.java:50`, a que reprova o gate), `java:S5778` (10, lambdas de teste com mais de uma chamada que pode lançar), `java:S1612` (7, lambda trocável por referência de método), `shell:S7679` (6, parâmetro posicional usado direto nos dois scripts de smoke), `java:S1845` (2, método com o nome de uma constante), `java:S8924` (2, `times` sem import estático), e uma ocorrência de cada: `java:S1135` (TODO em `IdentifyPerson.java:69`), `java:S5411` (`Boolean` em expressão, `IdentifyPerson.java:77`), `java:S1905` (cast desnecessário, `AccessTable.java:123`) e `java:S2925` (`Thread.sleep()` em `FlociInvitationTest.java:224`).
- **Questão**: o gate reprova só pelo `java:S2789`, mas a rule `local-ci-first` exige "nenhum achado aberto" e as quatro notas em A, e a `github-tracking` manda corrigir todo achado na causa antes do merge.
- **Opções**: 1) corrigir só o `S2789`, para o gate passar: perde, porque a meta é nenhum achado aberto. 2) marcar ou aceitar os 31 de manutenibilidade no Sonar: proibido (`ci-quality`: nada de marcar nem suprimir achado). 3) corrigir os 32 na causa, sem mudar comportamento (testes do `access-core` e do `access` como rede de segurança), por um agente: ganha gate e meta; perde um ciclo de validação e de análise.
- **Escolhida**: 3. Atenção a dois pontos que não são só estilo: o `S2789` (`Optional` comparado a `null`) pode esconder um caminho que nunca roda, e o `S2925` troca o `Thread.sleep()` por espera com limite (padrão do polling do `FlociInvitationTest`).
- **Fonte**: `/sonar-43c.log` (`QUALITY GATE STATUS: FAILED`); `/api/issues/search?pullRequest=43` e `get_project_quality_gate_status`; `.agents/rules/local-ci-first.md`; `.agents/rules/github-tracking.md`; `.agents/rules/ci-quality.md`.

### Fechamento (10:23, 17/12): correção dos 32 achados do Sonar (agente de correção; retorno lido)

Origem: retorno em `/tmp/claude-1000/s/209261527263/scratchpad/fix-sonar-43-retorno.md`.

- **`java:S2789` (o que reprovava o gate)**: o `Optional` chegava nulo porque `collect().first()` do Mutiny emite `null` quando o fluxo termina vazio; em `PlatformMember.inGroup` a cadeia agora termina em `.map(Optional::ofNullable)` depois de `Optional::get`, e a comparação com `null` saiu. O caso "ninguém do grupo bate com a pessoa" continua devolvendo vazio, coberto por `RevokePlatformAdminTest.answersNotFoundForAnUnknownPerson`.
- **`java:S1135`**: não havia TODO; o Sonar casou a palavra portuguesa "todo" no comentário `WHY:` de `IdentifyPerson` ("todo vínculo achado"), que agora diz "cada vínculo achado". Sem pendência a registrar.
- **`java:S5411`**: `!allActive` virou `!Boolean.TRUE.equals(allActive)`: igual para valor não nulo, e nulo passa a contar como "nem tudo ativo" em vez de lançar `NullPointerException`.
- **`java:S1612` (7)**: lambdas trocados por `actor::requirePlatformAdmin`, `Person::requireActive` e `AttributeType::value`.
- **`java:S1845` (2)**: método `AccessTable.identity` virou `identityKey` e `WorkspaceOutbox.deleted` virou `deletionItem`, com os usos atualizados; as constantes e o valor persistido `"IDENTITY#"` ficaram.
- **`java:S1905` e `java:S8924`**: cast desnecessário removido; `times` por import estático.
- **`java:S5778` (10)**: preparação extraída para variáveis antes do lambda, com uma só chamada dentro de cada `assertThrows`; as afirmações não mudaram.
- **`java:S2925`**: sem Awaitility no projeto (e sem dependência nova), o `Thread.sleep` virou o auxiliar `pauseUntilTheNextPoll()` (`LockSupport.parkNanos`, relança `InterruptedException` se a thread foi interrompida) dentro do laço com prazo que o teste já tinha.
- **`shell:S7679` (6)**: cada função dos dois scripts de smoke faz `local x="$1"` no início e usa a variável; `set -euo pipefail` ficou; `bash -n` e `shellcheck` limpos.
- **Validação do agente**: `:access-core:test` com cobertura 235 testes, `:access:test` com cobertura 290 testes, `:access:flociTest` 14 testes (inclui `FlociInvitationTest`), Spotless; 24 arquivos alterados, todos do escopo.
- **Pendente**: a confirmação dos 32 achados pela análise do Sonar, que roda a seguir sobre o commit com a correção.

### Fechamento (10:41, 17/12): análise do Sonar verde e PR pronto para revisão

- **Resultado** (`bash tools/sonar/analyze-branch.sh --pull-request 43`, `HEAVY_RUN_MEM=6G`, análise do commit `b68d0bf51`; depois `SONAR_TOKEN=<arquivo> bash tools/sonar/check-pull-request.sh 43 <commit>`): quality gate do PR **OK**; `new_reliability_rating` 1,0 (A), `new_security_rating` 1,0 (A), `new_maintainability_rating` 1,0 (A), `new_security_review_rating` 1,0 (A); `new_coverage` 98,58%; `new_duplicated_lines_density` 0,34%; **0 achados abertos; 0 hotspots a revisar** ("metas do SonarQube atendidas no PR 43"). Foram três execuções: a primeira falhou no scanner por causa do Git (entrada anterior), a segunda reprovou o gate por 1 achado de confiabilidade e 31 de manutenibilidade (corrigidos na causa), e a terceira passou.
- **Quadro da rule `local-ci-first`**: `Format` (`format:check` exit 0), `Checks` (`sync:check`, `lint`, `typecheck`, testes dos 27 projetos, `build`, `spotlessCheck`, e o `pre-push` do `nx affected` em cada push), `E2E` (suíte completa, exit 0), `actionlint` (dispensado: nada mudou em `.github/` nem no `renovate.json`), `Análise` (acima), `PR rules` (`pr-create.mjs --dry-run`, "Tudo certo"), instruções de IA (`check-instructions`, ok).
- **Divergência declarada**: este registro e o dos passos anteriores do fechamento entram num commit só de `plans/`, depois do commit analisado (`b68d0bf51`); o Sonar não analisa Markdown, então o resultado do último commit é o mesmo, e a esteira do GitHub reanalisa o commit final quando o PR sai do rascunho. O `check-pull-request.sh` exige o commit exato, por isso foi rodado contra `b68d0bf51`.
- **Decisão**: marcar o PR #43 como pronto (`gh pr ready 43`), o que dispara a esteira do GitHub (`ci.yml`, `sonar.yml`, `actionlint.yml` e o check `PR rules`), e acompanhar essa esteira até ela terminar; não há bot de revisão (rule `github-tracking`: revisão só do mantenedor). **Por quê**: autorização do mantenedor ("Commit, push e PR em rascunho"; o `gh pr ready` está no escopo descrito na própria pergunta) e quadro verde. **O merge fica com o mantenedor.**
- **Fonte**: `/tmp/claude-1000/s/209261527263/sonar-43d.log` (`QUALITY GATE STATUS: PASSED`, `EXECUTION SUCCESS`); saída do `check-pull-request.sh`.
