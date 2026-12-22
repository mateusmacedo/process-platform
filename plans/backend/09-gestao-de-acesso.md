# 09. Gestão de acesso

Estado: em andamento | Depende de: - | Itens do levantamento: 1

Decisões desta entrega: [relatório de decisões da 09](./09-relatorio-de-decisoes.md).

## Objetivo

Completar o item 1 do levantamento no que não depende do domínio de processos: perfil da pessoa, telas do provedor para criar conta e recuperar senha (com a lacuna do Floci), administração de pessoas e do grupo da plataforma pelo `access` através de uma porta, convite, renomear e excluir espaço, excluir papel, desativar pessoa e o claim de grupos por configuração. Pela rule `frontend-delivery`, cada recurso vem com a tela, um por vez.

**Quando fazer.** Não depende de 00 a 08: pode começar a qualquer momento, inclusive antes da 00, intercalada entre entregas. Só não pode ficar em andamento ao mesmo tempo que outra entrega (uma entrega por vez). A P03 ficou com a consulta ao `access` a cada comando (ADR 0033): pessoa desativada e espaço excluído valem na hora nos quatro serviços, sem projeção. O evento de espaço excluído sai por uma outbox nova do `access` (P32, realinhada no 09.1).

## Estado atual (com evidência: caminho de arquivo)

- Feito: entrar, renovar e sair pelo BFF com código e PKCE; JWT validado no `access`; Cognito no Terraform (`infra/terraform/modules/cognito`); telas e API de espaços, papéis e membros (`apps/backend/access/README.md`, `apps/frontend/backoffice/src/app/(painel)/administracao/espacos`).
- O `access` confere só três regras: `roles:manage`, `members:manage` e criar workspace por `platformAdmin` (levantamento, item 1); `workspace:manage` está no catálogo (`Permission.java`) e ninguém a confere.
- Não existem: perfil da pessoa, administração de usuários e grupos do Cognito pela plataforma (nenhuma porta no `access-core`, embora o ADR 0021 decisão 7 a preveja), convite, excluir ou renomear espaço, excluir papel, desativar pessoa.
- Telas do provedor: a página de login do Floci só tem o formulário de entrar, sem criar conta nem recuperar senha; o Cognito não tem domínio nem tema configurados (ADR 0021, Contexto e Consequências).
- Claim de grupos fixo: `quarkus.oidc.roles.role-claim-path="cognito:groups"` em `apps/backend/access/src/main/resources/application.properties` (linha 44), contra a rule `services-bff` ("o caminho do claim de grupos vem de configuração").
- Rotas `/access/*` do BFF: `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go`.

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

Serviço `access` (contexto `access`), rotas sem `/v1`, no padrão atual dele.

- Porta `IdentityAdministration` no `access-core` (`domain/port/out`), na língua do domínio: criar pessoa, desativar, reativar, encerrar sessões, incluir e retirar do grupo da plataforma, listar membros do grupo. Adaptador do Cognito em `adapters/out/identity` (pacote novo, decidido no 09.1 e acrescentado à rule `services-java`, "Pacotes").
- Outbox do `access` (P32): o item do evento `workspace.deleted.v1` na mesma transação da exclusão lógica, o publicador ligado ao DynamoDB Streams da tabela do `access` (lib `outbox`, ADR 0032) e a regra do barramento que entrega o evento à fila do worker do `run`, que cancela as execuções abertas do espaço.
- Casos de uso novos, um por classe: `RenameWorkspace`, `DeleteWorkspace`, `DeleteRole`, `InvitePerson`, `CreatePerson`, `DeactivatePerson`, `ReactivatePerson`, `GrantPlatformAdmin`, `RevokePlatformAdmin`.
- Rotas:

| Rota                                                                 | Quem                         | Erros                                              |
| -------------------------------------------------------------------- | ---------------------------- | -------------------------------------------------- |
| `PATCH /workspaces/{id}`                                             | `workspace:manage`           | `409` em gravação sobre leitura velha              |
| `DELETE /workspaces/{id}`                                            | `workspace:manage`           | `404` em espaço já excluído (exclusão lógica, P32) |
| `DELETE /workspaces/{id}/roles/{roleId}`                             | `roles:manage`               | `409 role_in_use`, `409 last_admin_role`           |
| `POST /workspaces/{id}/invitations`                                  | `members:manage`             | `400 invalid_input`, `409 already_member`          |
| `POST /people`, `POST /people/{id}/deactivation`, `.../reactivation` | quem administra a plataforma | `409 already_inactive`, `403`                      |
| `PUT`, `DELETE /platform-admins/{personId}`                          | quem administra a plataforma | `409 last_platform_admin`                          |

- `GET /me` continua sendo o perfil (nome e e-mail vêm do provedor).
- Claim de grupos e de cliente lidos do ambiente.

### BFF (rotas, allowlist, o que repassa)

- Acrescentar as rotas novas em `access_routes.go`, cada uma no passo do recurso dela (realinhamento do 09.1). A troca de senha e o "esqueci a senha" são páginas do provedor: o BFF só redireciona, sem chamada própria do Cognito (rule `services-bff`, "Provedor de identidade trocável").

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- `/perfil` (nova): nome, e-mail, espaços e permissões em cada um, link para trocar a senha na página do provedor. Acesso pelo menu do usuário no cabeçalho; qualquer pessoa logada.
- `/administracao/espacos` (existe): renomear e excluir espaço (`workspace:manage`), excluir papel (`roles:manage`), convidar pessoa (`members:manage`).
- `/administracao/pessoas` (nova): criar, desativar, reativar pessoa e dar ou tirar a administração da plataforma; item de menu visível só para quem administra a plataforma.
- Estados de cada tela: carregando, vazio, erro com a mensagem do `code`, confirmação antes de excluir ou desativar.
- Páginas novas seguem `docs/guides/backoffice-nova-pagina.md`.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- L1 (`infra/terraform/modules/cognito`): domínio da página de login e tema (P17), com contorno `WORKAROUND(floci-2.6.0)` desligável onde o Floci não suportar.
- `serverless.yml` do `access`: variáveis do claim de grupos e de cliente; permissões `cognito-idp:Admin*` restritas ao pool, com o ARN do SSM `platform/cognito-user-pool/arn`.
- E-mail de convite: no Floci, caixa local do SES (`GET /_aws/ses`, ADR 0021).
- Outbox do `access` (P32): stream na tabela do `access` e regra `workspace.deleted.v1` no barramento de domínio, com destino na fila do worker do `run`, cada um no dono que a rule de dono único (ADR 0004) indicar; o publicador é do `serverless.yml` dele.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada: o painel não tem regra de acesso para retirar.

## Fora de escopo

- Troca de provedor para o Keycloak (ADR 0021, gatilho de revisão).
- MFA e SES próprio (conta AWS real, ADR 0021).
- Permissões de processos (`processes:publish`, `executions:manage`): entram na 02 (P14).

## Passos

- [x] 09.1 Resolver com o mantenedor P17, P32 e P33, e o pacote `adapters/out/identity`. Pronto quando registradas.
- [x] 09.2 Claim de grupos e de cliente por configuração no `access`. Pronto quando o teste sobe com outro caminho de claim e reconhece o grupo.
- [x] 09.3 Perfil: tela `/perfil` sobre o `GET /me` e o link do provedor. Pronto quando os testes da tela cobrem carregando, erro e pessoa sem espaços.
- [x] 09.4 Renomear espaço, com `workspace:manage` conferida, a rota no BFF e a tela. Pronto quando os testes de recurso, do BFF e de tela passam.
- [x] 09.5 Excluir espaço (P32): exclusão lógica no `access` (o espaço some das listas e do `GET /workspaces/{id}`, e o `Grants` dos serviços deixa de achá-lo), a rota no BFF e a tela com a confirmação. Pronto quando os testes cobrem espaço vazio e com dados.
- [x] 09.5b Outbox do `access` e consumo no `run` (P32): `workspace.deleted.v1` na transação da exclusão, publicador gerado pelo `service-java --type=dynamodb-stream` sobre a lib `outbox`, regra do barramento até a fila do worker do `run` e cancelamento das execuções abertas do espaço, com o ADR. Pronto quando o teste de integração no Floci mostra a execução aberta cancelada depois da exclusão.
- [x] 09.6 Excluir papel, recusando papel em uso e o último papel com `roles:manage`, com a rota no BFF e a tela. Pronto quando os testes passam.
- [x] 09.7 Apresentar a dependência do cliente do Cognito (conferir se o `quarkus-amazon-services-bom` tem extensão para Cognito User Pools; senão, o módulo do AWS SDK for Java v2) e conferir no Floci `AdminCreateUser`, `AdminDisableUser`, `AdminEnableUser`, `AdminUserGlobalSignOut`, `AdminAddUserToGroup`, `AdminRemoveUserFromGroup`. Pronto quando a escolha e o resultado da conferência estão no Registro.
- [x] 09.8 Porta `IdentityAdministration` e adaptador do Cognito. Pronto quando os testes do núcleo usam um substituto simples da porta e o teste de integração com o Floci cria e desativa uma pessoa.
- [x] 09.9 Administrar pessoas e o grupo da plataforma (rotas e tela `/administracao/pessoas`). Pronto quando os testes cobrem o último administrador da plataforma.
- [x] 09.10 Desativar pessoa: desativa no provedor, encerra as sessões, marca no `access`; o BFF recusa a renovação seguinte. Pronto quando o teste de integração mostra a sessão caindo na renovação.
- [x] 09.11 Convite (P33): convidar por e-mail, com membro pendente até o primeiro login, e a tela. Pronto quando o teste de integração encontra o convite na caixa local do SES e o primeiro login vira membro.
- [x] 09.12 Telas do provedor (P17): domínio e tema no módulo `cognito`, com o contorno do Floci documentado. Pronto quando `pnpm nx run infra-local-platform:plan`, `apply` e `smoke` passam.
- [x] 09.13 BFF: conferência do conjunto das rotas novas em `access_routes.go` (cada uma entrou no passo do recurso). Pronto quando `pnpm nx test backoffice-bff` passa.
- [x] 09.14 Painel: `permission` nos itens de "Administração" e barreira nas rotas novas. Pronto quando os testes de `nav` e de barreira passam.
- [x] 09.15 Contrato (`openapi/openapi.yaml` regenerado), `README.md` do `access` atualizado, implantação e smoke ampliado. Pronto quando `pnpm nx smoke access` passa no Floci.
- [x] 09.16 E2E (P05): perfil, renomear espaço, excluir papel, convite. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [x] 09.17 Conferência pela tela, no navegador, com o Floci: cada recurso desta entrega usado pela tela. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew -Pcoverage :access-core:test :access-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew -Pcoverage :access:test :access:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p access access-core'
~/.claude/bin/heavy-run 'pnpm format:check'
pnpm nx run infra-local:local:provision
pnpm nx deploy access
pnpm nx smoke access
pnpm nx smoke backoffice-bff
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- Cada lacuna do item 1 resolvida pela tela, ou explicada como lacuna do Floci com contorno documentado.
- Nenhuma chamada própria do Cognito fora do adaptador de administração do `access` e do módulo de infraestrutura (ADR 0021, decisão 1).
- `workspace:manage` conferida no backend.

## Riscos e como voltar atrás

- **Floci sem criar conta e recuperar senha** na página de login: no ambiente local, a pessoa entra por convite ou administração; a lacuna fica no `README.md` do `access` e no guia de setup.
- **Excluir espaço com dados** (P32): a exclusão é lógica no `access`; o `Grants` dos quatro serviços deixa de achar o espaço, o que fecha os dados na hora (ADR 0033), e o `run` cancela as execuções abertas ao consumir `workspace.deleted.v1` (ADR 0024: operação só por mensagem). Os dados ficam guardados, sem expurgo, até um gatilho de retenção; o cancelamento das execuções não volta atrás.
- **Escalada de privilégio** por papel mal montado (ADR 0021): os testes de "só concede o que tem" valem também para excluir papel.
- Voltar atrás: `git revert`; pessoas desativadas são reativadas pela própria tela.

## Decisões pendentes (com recomendação)

Decididas em 17/12/2026 pela recomendação, com a delegação do mantenedor; a P32 foi realinhada aos quatro serviços. Opções e motivos no [relatório de decisões](./09-relatorio-de-decisoes.md).

- **P17** telas do provedor (**decidida**, 17/12/2026): (recomendado) domínio e tema do Cognito no Terraform; no Floci, criação por convite ou administração, com a lacuna documentada. Alternativa: só documentar e esperar a conta AWS real (gatilho do ADR 0021).
- **P32** excluir espaço com dados (**decidida e realinhada**, 17/12/2026: exclusão lógica no `access`, evento `workspace.deleted.v1` por outbox nova do `access`, consumido pelo `run`, que cancela as execuções abertas; os dados dos quatro serviços ficam retidos e fechados pelo `Grants`): a recomendação original era exclusão lógica no `access` com evento `workspace.deleted.v1`, e o `workflow` arquiva os dados do espaço ao consumir. Alternativa: só permitir excluir espaço sem dados, o que exige o `access` saber dos dados de outro serviço (contra o ADR 0009) ou um campo mantido por evento.
- **P33** convite (**decidida**, 17/12/2026): (recomendado) o `access` cria a pessoa no provedor com convite por e-mail do próprio provedor e um membro pendente, ligado no primeiro login pelo e-mail confirmado (como a migração sob demanda do ADR 0021, decisão 10). Alternativa: convite próprio com link e token no `access` (mais código, independe do provedor).
- **Candidatas da pesquisa** (`pesquisa-open-source.md`; levantadas em 01/12/2026, não reconferidas): (recomendado) **não adotar servidor de autorização agora**, porque o catálogo de 15 permissões cabe no `access`. Condicionais, só se surgir permissão por quadro ou por cartão: OpenFGA v1.23.0 (Apache-2.0, CNCF, ReBAC com condições em CEL e `ListObjects`, servidor com Postgres ou MySQL, sem DynamoDB; `quarkus-openfga-client` 3.17.0), que seria exceção ao guardrail, a justificar pelos seis itens do [ADR 0025](../../docs/adr/0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md); ou Cedar (Apache-2.0, embutido, sem servidor; cedar-java 4.11.0 via JNI e cedar-go 1.9.4; Amazon Verified Permissions aceita Cognito), a provar em Quarkus nativo e em Lambda. Nenhuma pendência nova: nada disso entra nesta entrega.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: candidatas de autorização da pesquisa anotadas (nenhum servidor agora; OpenFGA e Cedar condicionais); nenhum passo mudou.
- 17/12/2026: entrega iniciada na branch `feat/GH-12-access-management` (#12 em `In Progress`). 09.1 concluído pela delegação do mantenedor: P17 e P33 pela recomendação, P32 realinhada aos quatro serviços (exclusão lógica, outbox nova do `access` e cancelamento das execuções abertas no `run`), pacote `adapters/out/identity` na rule `services-java`; passos realinhados (rota do BFF em cada recurso, 09.5b novo). Validação: `node tools/ai/check-instructions.mjs`. Sem commit.
- 17/12/2026: 09.2 concluído: claim de grupos (`ACCESS_JWT_GROUPS_CLAIM_PATH`), claim e valor do cliente e `token_use` opcional por configuração, com o validador `AccessTokenClaims`; o teste sobe com `realm_access/roles` e reconhece o grupo (401 para client ou tipo errado). Validação: spotless e `:access:test` com cobertura (132 testes). Pendente no 09.15: conferir as aspas de `"cognito:groups"` na Lambda do Floci. Sem commit.
- 17/12/2026: 09.3 concluído: tela `/perfil` (nome, e-mail, espaços e permissões, link do provedor) sobre o `GET /me` pelo BFF (linha `GET /access/me`), item "Perfil" no menu do usuário. Validação: `pnpm nx test backoffice` (15 arquivos, 167 testes) e `pnpm nx test backoffice-bff`. Lacunas: a troca de senha no provedor fica para o 09.12; a pessoa sem espaços que não administra a plataforma é levada a `/sem-acesso` pela convenção do painel (decisão no relatório). Sem commit.
- 17/12/2026: 09.4 concluído: `PATCH /workspaces/{id}` com `workspace:manage` conferida (`Grants.renamedWorkspace`, caso de uso `RenameWorkspace`), rota no BFF e botão "Renomear espaço" na tela do espaço. Validação: `access-core` 105 testes (100%), `access` 150 testes (ramos 92,6%), BFF e painel (56 testes). Divergência: a concorrência segue a versão do item (como papéis e membros), sem `If-Match`. A gravação condicional no Floci fica para o smoke do 09.15. Sem commit.
- 17/12/2026: 09.5 concluído: `DELETE /workspaces/{id}` (204; `workspace:manage` em `Grants.deletedWorkspace`; caso de uso `DeleteWorkspace`), exclusão lógica com filtro único no repositório (item fora do índice `gsi1`), rota no BFF e botão "Excluir espaço" com confirmação. Validação: `access` 165 testes, `access-core`, BFF e painel (64 testes) verdes. A gravação única do `save` é onde a outbox do 09.5b entra. Sem commit.
- 17/12/2026: 09.5b concluído em duas metades. Lado `access`: `workspace.deleted.v1` (esquema em `packages/contracts`, ADR 0046) gravado na mesma transação da exclusão (porta `Workspaces.delete`, `WorkspaceOutbox`), tabela do `access` com stream, TTL e `gsi3`, publicador `access-consumer` (funções `publisher` e `sweep`), regra no barramento até a `run-inbox`; `access-core` 122 testes, `access` 172, `access-consumer` com cobertura verificada, `flociTest` 3 de 3, Terraform `validate`/`test`/`plan`. Lado `run`: `CancelWorkspaceRuns` e `WorkspaceDeletedRoute` cancelam as execuções abertas do espaço por caminho de sistema (ator `system`, causa `eventId`); `run-core` 224 testes, `run-worker` verde, `FlociWorkspaceDeletionTest` 2 de 2. Não implantados: o `access`, o `access-consumer` e o `run-worker` novos só sobem no 09.15 (smoke). O teste do Floci entrega o evento e o `run.cancel-requested.v1` à mão; a cadeia real (exclusão, publicador, barramento, fila, rota) fica para o smoke do 09.15. Limites: lista de execuções eventual, 30 s por mensagem, sem varredura de reconciliação. Sem commit.
- 17/12/2026: 09.6 concluído: `DELETE /workspaces/{id}/roles/{roleId}` (204; `roles:manage` em `Grants.deletedRole`; caso de uso `DeleteRole`; exclusão real condicionada à versão; `409 last_admin_role` antes de `409 role_in_use`), rota no BFF e botão "Excluir" por papel com confirmação. Validação: `access-core` e `access` com cobertura, BFF e painel (136 testes em `administracao`). Limites: a checagem de "em uso" não é atômica com a exclusão; o `UpdateRole` ainda deixa tirar `roles:manage` do último papel que o tem (fora do escopo, vai ao resumo). OpenAPI editado à mão (`quarkusBuild` fica para o 09.15). Sem commit.
- 17/12/2026: 09.7 concluído: dependência escolhida `io.quarkiverse.amazonservices:quarkus-amazon-cognito-user-pools` 3.22.1 (gerenciada pelo `quarkus-amazon-services-bom` que o `access` já importa), entra no 09.8 com locks e `verification-metadata.xml`. Conferência no Floci 2.6.0: as seis operações (`AdminCreateUser`, `AdminDisableUser`, `AdminEnableUser`, `AdminUserGlobalSignOut`, `AdminAddUserToGroup`, `AdminRemoveUserFromGroup`) funcionam; `Enabled=false` depois do disable; o e-mail de convite chega ao SES local em cerca de 15 s (o teste do 09.11 espera até 30 s). Lacunas: efeito do sign-out na renovação (09.10) e primeiro login com senha temporária (09.11). Sem commit.
- 17/12/2026: 09.8 concluído: porta `IdentityAdministration` (`create`, `deactivate`, `reactivate`, `endSessions`, `addToPlatformGroup`, `removeFromPlatformGroup`, `platformMembers`) no `access-core`, adaptador `CognitoIdentityAdministration` em `adapters/out/identity` sobre a extensão `quarkus-amazon-cognito-user-pools`, erros `identity_unavailable` (503), `identity_exists` (409) e `identity_not_found` (404), `ACCESS_COGNITO_USER_POOL_ID` e IAM mínimo no `serverless.yml`, locks e `verification-metadata.xml`. Validação: `access-core` (linhas 494/494, ramos 88/88), `access` (ramos 92,4%), `flociTest` 5 do Cognito e 2 do workspace (cria, desativa, confere `Enabled=false`, reativa, grupo, lista, sessões), `quarkusBuild`. Lacunas: `@ConfigMapping` em `adapters/out/identity` (a rule põe configuração em `config/`); teto de 1200 pessoas no grupo sem fonte. Sem commit.
- 17/12/2026: 09.9 concluído: `POST /people` (`CreatePerson`), `GET /platform-admins`, `PUT`/`DELETE /platform-admins/{personId}` (`GrantPlatformAdmin`, `RevokePlatformAdmin`, `409 last_platform_admin` pela regra `PlatformAdmins`) no `access`, quatro rotas no BFF e a página `/administracao/pessoas` (criar pessoa, busca, selo, conceder e retirar com confirmação), com o item "Pessoas" no menu e a barreira `platformAdmin` (antecipa o 09.14). Validação: `access-core` 171 testes, `access` 237 (ramos 92,4%), BFF e painel (1066 testes em `administracao perfil layout shared/api`). Pendências: pessoas criadas antes do 09.9 não têm o item de identidade (recriar no Floci, 09.17); o `flociTest` da transação do `register` fica para o 09.15; duplicação do painel em correção. Sem commit.
- 17/12/2026: 09.10 concluído: `POST /people/{personId}/deactivation` e `/reactivation` (`DeactivatePerson`, `ReactivatePerson`: marca no `access`, desativa no provedor e encerra as sessões; `409 already_inactive`/`already_active`, `409 last_platform_admin` contando só quem age), pessoa inativa recusada em toda rota com `403 person_inactive` e fora das consultas de membro, rotas no BFF, botões Desativar e Reativar com selo "Inativa". Prova no Floci (`FlociSessionRenewalTest`): depois de `deactivate` + `endSessions`, a renovação falha (`NotAuthorizedException` e `invalid_grant` no `/oauth2/token`); só o `AdminDisableUser` não derruba o refresh no Floci, por isso o `access` recusa a pessoa inativa a cada uso. BFF: 403 `person_inactive` vira sessão inválida (401, cookies apagados). `GrantPlatformAdmin` recusa pessoa inativa. Validação: `access-core` 203 testes, `access` 259, `flociTest` 13, BFF e painel verdes. Limites: pessoa anterior ao 09.9 precisa ser recriada; duas desativações simultâneas podem esvaziar o grupo. Sem commit.
- 17/12/2026: 09.11 concluído: `POST /workspaces/{id}/invitations` (`InvitePerson`, `members:manage`; `409 already_member`; pessoa nova criada no provedor, que manda o e-mail, e vínculo `pending` que não dá permissão até o primeiro login; o `IdentifyPerson` ativa os vínculos de quem tem `awaitingFirstLogin`, com gravação condicional), busca por e-mail por item `EMAIL#<minúsculas>` gravado no `register`, rota no BFF e botão "Convidar pessoa" com selo "Convite pendente". Prova no Floci (`FlociInvitationTest`): e-mail "Your temporary password" na caixa do SES, primeiro login com `NEW_PASSWORD_REQUIRED` respondido, `ResolveGrants` 403 antes e `boards:read` depois. Validação: `access-core`/`access` com cobertura, `flociTest` 14 testes, `quarkusBuild`, `go test` do BFF e `vitest` (884 testes). Limites: pessoas anteriores ao 09.11 não têm o item de e-mail (convidá-las dá `409 identity_exists`; falta backfill); vínculo pendente removido deixa a marca ligada. Sem commit.
- 17/12/2026: 09.12 concluído: o módulo `cognito` ganhou `domain_prefix` e `hosted_ui_theme_enabled` (recursos `aws_cognito_user_pool_domain` e `aws_cognito_user_pool_ui_customization` com `count`, tema `theme/hosted-ui.css`, saídas `domain` e `hosted_ui_base_url`, 5 runs novos de `terraform test`); o ambiente local liga o domínio `process-platform-local` e desliga o tema com `WORKAROUND(floci-2.6.0)`. Sondagem no Floci 2.6.0: o domínio por prefixo funciona; o tema recusa com `UnsupportedOperation`. `plan` (1 a criar, 0 destruídos), `apply` e `smoke` passam; README do módulo, ADR 0021 e a tabela de suporte do Floci em `infra/terraform/README.md` atualizados. Lacuna: sem rota no BFF para trocar ou recuperar senha (a tela de perfil leva a `/auth/login`). Sem commit.
- 17/12/2026: 09.13 e 09.14 concluídos como conferência do conjunto (rotas e barreira entraram nos passos dos recursos): as 20 rotas do `accessRoutePatterns` cobrem as rotas novas do `access` (a consulta de membro dos outros serviços fica fora de propósito); `pnpm nx test backoffice-bff` passou (exit 0); o item "Pessoas" tem `PLATFORM_ADMIN_ONLY` no `nav.ts` e a barreira está em `allowsRoute`, com o `nav.spec.ts`. Sem commit.
- 17/12/2026: 09.15 concluído: OpenAPI do `access` regenerado e docs atualizadas (`permissoes-por-rota`, `backoffice-api`, `servico-serverless`, `ordem-de-implantacao`, `setup-local`, README do `access`); implantados no Floci o `run-worker` e o `activity-worker` (mesma tag), o `access`, o `access-consumer` e o `backoffice-bff`. Bug achado e corrigido: as 10 rotas novas não estavam como eventos `httpApi` no `serverless.yml` (404 no API Gateway). `pnpm nx smoke access` verde (102 conferências: renomear, criar e excluir papel, `role_in_use`, convite com e-mail no SES e primeiro login, criar pessoa, conceder e retirar administração, desativar e reativar, excluir espaço), `smoke:workspace-deletion` verde (execução aberta cancelada em cerca de 3 s, DLQ sem mensagem), `smoke backoffice-bff` verde (65 conferências); aspas de `"cognito:groups"` intactas na Lambda. Atenção: tasks do ECS na imagem `sha-400ca53-dirty-0d54fe95fd2e`. Sem commit.
- 17/12/2026: 09.16 concluído: 4 specs e 25 testes de e2e (perfil, renomear e excluir espaço, excluir papel, convite e `/administracao/pessoas`), com o `access` simulado no navegador e conferido contra o `openapi.yaml` (o mecanismo de contrato foi estendido ao `access`); suíte completa 286 testes verdes no Chromium. O e2e achou três bugs do painel, corrigidos na causa: a recarga de sessão vencia o `router.push` ao excluir espaço, descartava o aviso ao renomear, e a linha da busca de pessoas não refletia desativar, reativar, conceder e retirar. Sem commit.
- 17/12/2026: 09.17 concluído: cada recurso da entrega usado pela tela, no navegador, com o Floci, o `access` e o BFF em modo HTTP (perfil, renomear espaço com aviso, excluir papel com `role_in_use` e `last_admin_role`, convite com e-mail no SES e primeiro login, pessoas, administração da plataforma, desativar e reativar, excluir espaço com a execução cancelada no `run` e no Temporal). A conferência achou e a entrega corrigiu: a sessão da pessoa desativada (502, agora 401 e `/entrar`), os textos "workspace" e o botão "Cancelar" do convite; a reconferência aprovou os dois primeiros e o `access` foi reimplantado para o terceiro. `last_platform_admin` não foi provocado ao vivo (o grupo tem outras pessoas; coberto por testes). Validação de fechamento: `format:check`, `sync:check`, `lint`, `typecheck`, testes dos 27 projetos, `build`, `spotlessCheck`, e2e completo e `check-instructions` verdes. Falta: a análise do Sonar, que exige o PR em rascunho. Sem commit.
