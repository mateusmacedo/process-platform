# ADR 0021: Identidade com Cognito, BFF em Go e serviço access

- **Status**: Aceito
- **Data**: 2026-11-29

## Contexto

O painel nasceu com uma sessão fixa: usuário "Usuário", sem permissões (`apps/frontend/backoffice/src/core/session`, que hoje lê a sessão do BFF). Por isso, vários recursos ficavam simulados ou nem existiam. A caixa de tarefas não tinha identidade, workspace, papéis nem grupos, e os responsáveis dos cards eram texto livre. O backend proposto revalida permissão e workspace em cada comando, e nada disso funciona sem uma identidade real.

Restrições já em vigor:

- O Cognito é fundação de identidade e, pela regra do [ADR 0004](./0004-serverless-e-terraform.md), pertence ao Terraform, na camada L1 platform ([ADR 0009](./0009-camadas-e-ordem-de-implantacao.md)).
- O token de sessão do painel fica fora do alcance do JavaScript do navegador, num cookie `HttpOnly`, `Secure` e `SameSite` (`apps/frontend/backoffice/AGENTS.md`). Nenhum segredo entra em `NEXT_PUBLIC_*`.
- O Floci é o único ambiente AWS local ([ADR 0002](./0002-floci-ambiente-aws-local.md)).
- O painel chama a API pela **própria origem**, em `/panel-api/*` (`usePanelApi`, com o `fetch` em `src/shared/api`; [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). Com o token num cookie `HttpOnly`, alguma peça precisa trocar o cookie pelo `Bearer` em cada chamada, e essa peça é o BFF.
- Uma API não deve ser moldada pelas necessidades de uma tela: o que é específico de um frontend precisa de um intermediário.
- O provedor de identidade precisa poder ser trocado, do Cognito para o Keycloak, sem reescrever o BFF nem o serviço de autorização.

Uma sonda no Floci 2.4.0 (2026-11-29) confirmou o que funciona e o que diverge da AWS (os smokes da plataforma e do `backoffice-bff` conferem de novo o cadastro, o login com PKCE, a renovação e o sair; na versão fixada, a 2.7.0, passou o da plataforma):

- Funcionam a política de senha, o cadastro, a confirmação por código, o login com e-mail e senha, o "esqueci a senha", os grupos no claim `cognito:groups`, o JWKS com RS256, a renovação pelo `/oauth2/token`, a revogação e o usuário desativado.
- O Floci publica o `/.well-known/openid-configuration` do pool, com o emissor, o JWKS e os endereços de autorização e de token. O emissor (`iss`) é `http://localhost:4566/<id do pool>`.
- O código do e-mail fica na caixa local do SES (`GET /_aws/ses`).
- O fluxo de código com PKCE funciona de ponta a ponta: página de entrar com proteção CSRF, código de uso único, `userInfo`, renovação, `/oauth2/revoke` e o sair. A página de login **só tem o formulário de entrar**, sem criar conta nem recuperar senha, e a descoberta não publica `end_session_endpoint` nem `revocation_endpoint`.
- **Diverge da AWS:** o Floci aceita chamada sem `SECRET_HASH` num client com segredo e responde `UserNotFoundException` mesmo com `prevent_user_existence_errors` ligado. As duas diferenças só afetam quem chama a API de login do Cognito direto.

O que muda de um provedor para o outro, e por isso não pode ficar fixo no código:

- **Claims do token.** O Cognito põe os grupos numa lista plana em `cognito:groups` e o cliente em `client_id`, e só ele emite `token_use`. O Keycloak, por padrão, põe os papéis aninhados em `realm_access.roles`, com o nome configurável por mapper.
- **Cadastro e recuperação de senha por API.** `SignUp`, `ConfirmSignUp` e `ForgotPassword` são chamadas próprias do Cognito, sem equivalente direto no Keycloak.
- **Administração de usuários e grupos.** Cada provedor tem a própria API.

O fluxo OAuth com código de autorização e PKCE é o mesmo nos dois.

## Decisão

1. **O Cognito é o provedor de identidade de hoje, e é trocável.** O módulo `infra/terraform/modules/cognito` cuida de autenticação, confirmação, recuperação de senha e emissão do JWT, e guarda só os grupos básicos da plataforma (hoje, `platform-admins`). O contrato vai pelo SSM: `platform/cognito-user-pool/{id,arn,issuer,jwks-uri,oauth-base-url}`, `backoffice/cognito-client/{id,secret-arn}` e `backoffice/panel/base-url`. O segredo do app client fica no Secrets Manager. O app client não tem nenhum fluxo de senha por API ligado. Só três pontos conhecem o provedor: esse módulo, o adaptador de login do BFF e o adaptador de administração do `access`.
2. **Todo frontend fala com as APIs por um BFF, e o do painel é um serviço em Go.** O `backoffice-bff` nasce do gerador `service-go` (tipo `http`) e fica atrás do API Gateway. Ele é o client confidencial do provedor: guarda o segredo e grava os tokens em cookies `HttpOnly`, `Secure` e `SameSite=Lax`. O navegador nunca recebe token nem segredo.
3. **O login é OAuth com código de autorização e PKCE.** O BFF redireciona para a página do provedor, recebe o código no retorno, troca o código pelos tokens e grava os cookies. Ele descobre os endereços pelo `/.well-known/openid-configuration` do emissor. Entrar, criar conta, confirmar o e-mail e recuperar a senha são **páginas do provedor**, com a marca aplicada por tema. O painel tem o botão de entrar, o retorno e o sair; perfil, permissões e gestão de usuários continuam sendo telas dele. No BFF, entrar, renovar e sair ficam atrás de uma interface, porque o encerramento de sessão varia entre provedores. O BFF sabe quem está logado pelo **ID token**, que ele verifica localmente; o access token é opaco para ele e segue para a API de domínio.
4. **O BFF só cuida de sessão, tradução e composição.** Ele troca o cookie pelo `Bearer` do usuário, adapta e junta respostas para o painel e repassa os erros da API. Regra de negócio, decisão de permissão e dado de negócio ficam nas APIs de domínio, que não ganham rota nem campo por causa de uma tela. O limite é **obrigatório** e está na rule `services-bff` de `apps/backend`.
5. **O serviço `access`, em Quarkus, é dono da autorização.** É uma API de domínio: recebe o `Bearer` e não conhece cookie nem tela. É dono de workspaces, membros, papéis e permissões e responde `GET /me`. Os **papéis são configuráveis por workspace**: quem administra o workspace cria papéis e escolhe as permissões de cada um, a partir de um catálogo fixo de permissões. Ninguém concede uma permissão que não tem. É dono também do **diretório do workspace** (grupos, cargos, unidades e atributos de membro), que diz quem responde por um trabalho e não dá permissão ([ADR 0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md)). Os grupos do diretório não são grupos do provedor, que continua guardando só os básicos da plataforma (item 1). Nasce do gerador `service-java` do `tools/serverless`.
6. **A validação do JWT vem de configuração.** O emissor e o endereço do JWKS são lidos do ambiente. Também são configuração o **caminho** do claim de grupos (`cognito:groups` hoje; `realm_access.roles` no padrão do Keycloak), o claim que identifica o cliente (`client_id` hoje) e a checagem de `token_use`, que é opcional. A assinatura e a expiração são conferidas sempre.
7. **No `access-core`, o provedor é uma porta.** A administração de usuários e grupos entra no núcleo como uma interface na língua do domínio (criar pessoa, desativar, listar membros de um grupo), sem tipos do Cognito. O adaptador do Cognito fica na aplicação Quarkus.
8. **O `access` identifica cada pessoa por um ID interno.** O par emissor e `sub` é só o vínculo com o provedor. Nenhum dado de negócio usa o `sub` como chave, porque ele muda na troca de provedor.
9. **A autorização acontece na API, a cada uso.** Permissões seguem o formato `<recurso>:<ação>` (como `quotes:read`). O menu do painel filtra por elas só por conveniência.
10. **Se a troca de provedor acontecer, a migração das pessoas é sob demanda.** Cada pessoa passa para o provedor novo quando fizer o próximo login depois da troca. Não há migração em lote. No primeiro login no provedor novo, o `access` liga o novo par emissor e `sub` ao mesmo ID interno da pessoa, pelo e-mail confirmado.

Alternativas que ficaram de fora:

- Telas próprias de entrar, criar conta e recuperar senha no painel, com `USER_PASSWORD_AUTH`: teriam o visual do painel, mas cada fluxo usaria uma chamada própria do Cognito e exigiria outro adaptador, com outro comportamento, no Keycloak.
- Permissões só pelos grupos do token, sem serviço: workspaces e papéis por recurso ficariam sem dono, e uma revogação só valeria na renovação do token.
- Serviço `access` em TypeScript: dispensaria o gerador novo, mas a proposta de backend põe autorização e comandos em Quarkus. Prevaleceu a escolha alinhada a ela.
- BFF no servidor do Next: dispensaria um serviço, mas prenderia a sessão ao framework do painel e espalharia a composição entre telas e rotas.
- Só o API Gateway, com authorizer JWT: valida o token e roteia, mas não faz o login com o segredo do client, não grava cookie e não compõe respostas. O token teria de ficar no navegador.

## Consequências

- **Ganhos**:
  - Identidade real, de ponta a ponta, no ambiente local.
  - A caixa de tarefas, os responsáveis e as permissões do menu passam a usar pessoas e papéis de verdade.
  - O token nunca chega ao navegador.
  - As APIs de domínio servem qualquer cliente (outro frontend, integração, fila) sem carregar formato de tela.
  - Trocar o provedor passa a ser configuração, dois adaptadores (o login do BFF e a administração do `access`) e o módulo de infraestrutura. Federação com provedor externo vira configuração do provedor.
  - O `pnpm nx run infra-local-platform:smoke` confere o Cognito a cada provisionamento, e o `pnpm nx smoke backoffice-bff` confere o login, a renovação e o sair pelo BFF.
- **Custos e riscos**:
  - São três peças novas para manter: o módulo, o serviço `backoffice-bff` e o serviço `access`.
  - As telas de entrar e de criar conta têm o visual do provedor, ajustado por tema (o CSS do módulo `cognito`, aplicado na conta AWS real), e não o do painel.
  - Uma sessão revogada no provedor só cai no BFF na renovação seguinte, em até a validade do ID token.
  - Papel configurável abre espaço para escalada de privilégio por papel mal montado; a regra de só conceder o que se tem e os testes dela são a defesa.
  - O BFF pode acumular regra de negócio se o limite não for cobrado em revisão. Hoje a cobrança é a rule `services-bff`; ainda não há checagem automática.
  - O painel alcança o BFF pela própria origem (`/auth/*`, `/access/*` e `/panel-api/*`; [ADR 0023](./0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md) e [ADR 0045](./0045-tempo-real-do-painel-por-sse-no-bff.md), do tempo real), sem CORS: no ambiente local, por rewrites do servidor do Next (`BFF_URL`); fora dele, a borda (L5) precisa rotear esses caminhos para o BFF.
  - A página de login do Floci não tem criar conta nem recuperar senha: no ambiente local, a conta que administra a plataforma nasce no apply do env `backoffice`, e as outras pessoas são criadas pela administração (`admin-create-user`).
  - O Floci 2.6.0 aceita o domínio do user pool (prefixo do Cognito), mas recusa o tema da página de login (`SetUICustomization` responde `UnsupportedOperation`): no ambiente local o domínio existe e o tema fica desligado (`WORKAROUND(floci-2.6.0)` em `infra/terraform/envs/local/platform/identity.tf`).
  - Os endereços de sair e de revogar do Cognito não vêm da descoberta: chegam ao BFF por configuração (`OIDC_LOGOUT_URL` e `OIDC_REVOCATION_URL`), montada a partir de `platform/cognito-user-pool/oauth-base-url`.
  - A migração sob demanda mantém os dois provedores no ar até a última pessoa ativa migrar, ou até uma data de corte. Quem não fizer login até o corte redefine a senha. O ID interno evita a migração dos dados de negócio.
  - O Keycloak seria operado pelo time (container, banco e atualizações), e fora do Floci no ambiente local.
- **Gatilho de revisão**:
  - Decisão de trocar para o Keycloak: ADR próprio, com a operação e o custo medidos, o mecanismo da migração sob demanda (como o provedor novo confere a senha no primeiro login) e a data de corte.
  - Conta AWS real: MFA, envio de e-mail pelo SES próprio, o tema da página de login e o domínio próprio dela (o módulo usa hoje o prefixo do Cognito, sem DNS).
  - Latência do `/me` medida como gargalo: as permissões passam a viajar num claim do token.
  - Primeira regra de negócio encontrada num BFF: o limite passa a ter checagem automática (por exemplo, o `pre-deploy` recusar recurso de dado no `serverless.yml` de um BFF).
