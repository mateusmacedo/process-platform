# 09. Gestão de acesso

Estado: não iniciada | Depende de: - | Itens do levantamento: 1

## Objetivo

Completar o item 1 do levantamento no que não depende do domínio de processos: perfil da pessoa, telas do provedor para criar conta e recuperar senha (com a lacuna do Floci), administração de pessoas e do grupo da plataforma pelo `access` através de uma porta, convite, renomear e excluir espaço, excluir papel, desativar pessoa e o claim de grupos por configuração. Pela rule `frontend-delivery`, cada recurso vem com a tela, um por vez.

**Quando fazer.** Não depende de 00 a 08: pode começar a qualquer momento, inclusive antes da 00, intercalada entre entregas. Só não pode ficar em andamento ao mesmo tempo que outra entrega (uma entrega por vez). Se a P03 escolher a projeção por eventos (01), os eventos de pessoa desativada e de espaço excluído desta entrega passam a ser publicados pela mesma outbox do `access`.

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

- Porta `IdentityAdministration` no `access-core` (`access/domain/port/out`), na língua do domínio: criar pessoa, desativar, reativar, encerrar sessões, incluir e retirar do grupo da plataforma, listar membros do grupo. Adaptador do Cognito em `adapters/out/identity` (pacote novo dentro de `adapters/out`, a confirmar com o mantenedor por ser camada nova; rule `services-java`, "Pacotes").
- Casos de uso novos, um por classe: `RenameWorkspace`, `DeleteWorkspace`, `DeleteRole`, `InvitePerson`, `CreatePerson`, `DeactivatePerson`, `ReactivatePerson`, `GrantPlatformAdmin`, `RevokePlatformAdmin`.
- Rotas:

| Rota                                                                 | Quem                         | Erros                                                  |
| -------------------------------------------------------------------- | ---------------------------- | ------------------------------------------------------ |
| `PATCH /workspaces/{id}`                                             | `workspace:manage`           | `409` em gravação sobre leitura velha                  |
| `DELETE /workspaces/{id}`                                            | `workspace:manage` (P32)     | `409 workspace_not_empty` (se a P32 escolher bloquear) |
| `DELETE /workspaces/{id}/roles/{roleId}`                             | `roles:manage`               | `409 role_in_use`, `409 last_admin_role`               |
| `POST /workspaces/{id}/invitations`                                  | `members:manage`             | `400 invalid_input`, `409 already_member`              |
| `POST /people`, `POST /people/{id}/deactivation`, `.../reactivation` | quem administra a plataforma | `409 already_inactive`, `403`                          |
| `PUT`, `DELETE /platform-admins/{personId}`                          | quem administra a plataforma | `409 last_platform_admin`                              |

- `GET /me` continua sendo o perfil (nome e e-mail vêm do provedor).
- Claim de grupos e de cliente lidos do ambiente.

### BFF (rotas, allowlist, o que repassa)

- Acrescentar as rotas novas em `access_routes.go`. A troca de senha e o "esqueci a senha" são páginas do provedor: o BFF só redireciona, sem chamada própria do Cognito (rule `services-bff`, "Provedor de identidade trocável").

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

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

- Nada: o painel não tem regra de acesso para retirar.

## Fora de escopo

- Troca de provedor para o Keycloak (ADR 0021, gatilho de revisão).
- MFA e SES próprio (conta AWS real, ADR 0021).
- Permissões de processos (`processes:publish`, `executions:manage`): entram na 02 (P14).

## Passos

- [ ] 09.1 Resolver com o mantenedor P17, P32 e P33, e o pacote `adapters/out/identity`. Pronto quando registradas.
- [ ] 09.2 Claim de grupos e de cliente por configuração no `access`. Pronto quando o teste sobe com outro caminho de claim e reconhece o grupo.
- [ ] 09.3 Perfil: tela `/perfil` sobre o `GET /me` e o link do provedor. Pronto quando os testes da tela cobrem carregando, erro e pessoa sem espaços.
- [ ] 09.4 Renomear espaço, com `workspace:manage` conferida, e a tela. Pronto quando os testes de recurso e de tela passam.
- [ ] 09.5 Excluir espaço (P32), com a tela e a confirmação. Pronto quando os testes cobrem espaço vazio e com dados.
- [ ] 09.6 Excluir papel, recusando papel em uso e o último papel com `roles:manage`. Pronto quando os testes passam.
- [ ] 09.7 Apresentar a dependência do cliente do Cognito (conferir se o `quarkus-amazon-services-bom` tem extensão para Cognito User Pools; senão, o módulo do AWS SDK for Java v2) e conferir no Floci `AdminCreateUser`, `AdminDisableUser`, `AdminEnableUser`, `AdminUserGlobalSignOut`, `AdminAddUserToGroup`, `AdminRemoveUserFromGroup`. Pronto quando a escolha e o resultado da conferência estão no Registro.
- [ ] 09.8 Porta `IdentityAdministration` e adaptador do Cognito. Pronto quando os testes do núcleo usam um substituto simples da porta e o teste de integração com o Floci cria e desativa uma pessoa.
- [ ] 09.9 Administrar pessoas e o grupo da plataforma (rotas e tela `/administracao/pessoas`). Pronto quando os testes cobrem o último administrador da plataforma.
- [ ] 09.10 Desativar pessoa: desativa no provedor, encerra as sessões, marca no `access`; o BFF recusa a renovação seguinte. Pronto quando o teste de integração mostra a sessão caindo na renovação.
- [ ] 09.11 Convite (P33): convidar por e-mail, com membro pendente até o primeiro login, e a tela. Pronto quando o teste de integração encontra o convite na caixa local do SES e o primeiro login vira membro.
- [ ] 09.12 Telas do provedor (P17): domínio e tema no módulo `cognito`, com o contorno do Floci documentado. Pronto quando `pnpm nx run infra-local-platform:plan`, `apply` e `smoke` passam.
- [ ] 09.13 BFF: rotas novas em `access_routes.go`. Pronto quando `pnpm nx test backoffice-bff` passa.
- [ ] 09.14 Painel: `permission` nos itens de "Administração" e barreira nas rotas novas. Pronto quando os testes de `nav` e de barreira passam.
- [ ] 09.15 Contrato (`openapi/openapi.yaml` regenerado), `README.md` do `access` atualizado, implantação e smoke ampliado. Pronto quando `pnpm nx smoke access` passa no Floci.
- [ ] 09.16 E2E (P05): perfil, renomear espaço, excluir papel, convite. Pronto quando `pnpm nx e2e backoffice-e2e` passa.
- [ ] 09.17 Conferência pela tela, no navegador, com o Floci: cada recurso desta entrega usado pela tela. Pronto quando anotado no Registro e a validação de fechamento passou.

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
- **Excluir espaço com dados no `workflow`**: excluir é operação, então o `access` não chama o `workflow` e avisa por mensagem (ADR 0024); a P32 decide entre bloquear e publicar um evento.
- **Escalada de privilégio** por papel mal montado (ADR 0021): os testes de "só concede o que tem" valem também para excluir papel.
- Voltar atrás: `git revert`; pessoas desativadas são reativadas pela própria tela.

## Decisões pendentes (com recomendação)

- **P17** telas do provedor: (recomendado) domínio e tema do Cognito no Terraform; no Floci, criação por convite ou administração, com a lacuna documentada. Alternativa: só documentar e esperar a conta AWS real (gatilho do ADR 0021).
- **P32** excluir espaço com dados: (recomendado) exclusão lógica no `access` com evento `workspace.deleted.v1`, e o `workflow` arquiva os dados do espaço ao consumir. Alternativa: só permitir excluir espaço sem dados, o que exige o `access` saber dos dados de outro serviço (contra o ADR 0009) ou um campo mantido por evento.
- **P33** convite: (recomendado) o `access` cria a pessoa no provedor com convite por e-mail do próprio provedor e um membro pendente, ligado no primeiro login pelo e-mail confirmado (como a migração sob demanda do ADR 0021, decisão 10). Alternativa: convite próprio com link e token no `access` (mais código, independe do provedor).
- **Candidatas da pesquisa** (`pesquisa-open-source.md`; levantadas em 01/12/2026, não reconferidas): (recomendado) **não adotar servidor de autorização agora**, porque o catálogo de 15 permissões cabe no `access`. Condicionais, só se surgir permissão por quadro ou por cartão: OpenFGA v1.23.0 (Apache-2.0, CNCF, ReBAC com condições em CEL e `ListObjects`, servidor com Postgres ou MySQL, sem DynamoDB; `quarkus-openfga-client` 3.17.0), que seria exceção ao guardrail, a justificar pelos seis itens do [ADR 0025](../../docs/adr/0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md); ou Cedar (Apache-2.0, embutido, sem servidor; cedar-java 4.11.0 via JNI e cedar-go 1.9.4; Amazon Verified Permissions aceita Cognito), a provar em Quarkus nativo e em Lambda. Nenhuma pendência nova: nada disso entra nesta entrega.

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: candidatas de autorização da pesquisa anotadas (nenhum servidor agora; OpenFGA e Cedar condicionais); nenhum passo mudou.
