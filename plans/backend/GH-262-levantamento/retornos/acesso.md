# Retorno do agente `acesso`: o `access` sem o `userInfo`

## Alterações que não são minhas

Depois da minha primeira validação verde, a partir das 11:58 de 28/12, outra mão editou a minha lista (provavelmente quem orquestra): só e-mail com `email_verified` no `profileOf`, `Profile.withEmailOr` usado em `Person.syncedWith`, respostas `404` e `503` no `GET /me` e no OpenAPI, ajustes em `RefreshProfileTest`, `CognitoIdentityAdministrationTest`, README e `application.properties`. Não reverti nem revisei a fundo. As decisões delas não estão na lista abaixo.

## O que mudou

- Porta nova `IdentityProfiles` no núcleo. O `CognitoIdentityAdministration` a implementa com `AdminGetUser` pelo `sub`, com o mesmo prazo e a mesma tradução de falha.
- `IdentifyPerson.execute(identity)`: pessoa conhecida não chama o provedor; pessoa desconhecida lê o perfil e é cadastrada. A recusa da desativada vem antes de tudo, e a ativação dos convites não mudou.
- `RefreshProfile`, caso de uso novo, usado só pelo `GET /me`.
- `userInfo` retirado: `application.properties`, `serverless.yml`, `Caller` e README. Nenhuma ocorrência resta em `src/main`, `serverless.yml`, `scripts` e README.
- IAM: `cognito-idp:AdminGetUser` na role, no mesmo ARN.
- Observabilidade: o trace da chamada vem de `quarkus.cognito-user-pools.telemetry.enabled=true`, que já estava ligado. A falha é logada uma vez pelo adaptador (`operation=profileOf`), inclusive `identity_not_found`. O adaptador não emite medida própria nas operações vizinhas, então não criei uma; as recusas `503` e `404` seguem a medida `RequestRefusals`, por código, que já existe (`RefusalCounter`). O `/me` que responde `200` com o perfil gravado fica só com a linha `WARN` do adaptador e o span. Há teste de que a linha não leva e-mail.

## Arquivos (`git status --short -- apps/backend/access`, em `apps/backend/access/`)

```text
M  README.md
M  core/src/main/java/dev/processplatform/access/core/application/service/IdentifyPerson.java
A  core/src/main/java/dev/processplatform/access/core/application/service/RefreshProfile.java
M  core/src/main/java/dev/processplatform/access/core/domain/model/Person.java
M  core/src/main/java/dev/processplatform/access/core/domain/model/Profile.java
A  core/src/main/java/dev/processplatform/access/core/domain/port/out/IdentityProfiles.java
M  core/src/test/java/dev/processplatform/access/core/application/service/CreatePersonTest.java
M  core/src/test/java/dev/processplatform/access/core/application/service/IdentifyPersonInvitationTest.java
M  core/src/test/java/dev/processplatform/access/core/application/service/IdentifyPersonTest.java
A  core/src/test/java/dev/processplatform/access/core/application/service/InMemoryIdentityProfiles.java
A  core/src/test/java/dev/processplatform/access/core/application/service/RefreshProfileTest.java
M  openapi/openapi.yaml
M  scripts/smoke-local.sh
M  serverless.yml
M  src/main/java/dev/processplatform/access/adapters/in/rest/Caller.java
M  src/main/java/dev/processplatform/access/adapters/in/rest/MeResource.java
M  src/main/java/dev/processplatform/access/adapters/out/identity/CognitoIdentityAdministration.java
M  src/main/java/dev/processplatform/access/config/UseCases.java
M  src/main/resources/application.properties
M  src/test/java/dev/processplatform/access/adapters/in/rest/AccessSeeds.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/FakeIdentityProvider.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/MeResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/OtherClaimPathProfile.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/OtherClaimPathTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/PeopleResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/PermissionMatrixTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/PersonDeactivationResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/PlatformAdminsResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/TracingTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceDeletionTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceGroupsResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceInvitationsResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceMemberAttributesTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceMembersTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceRoleDeletionTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceRoleUpdateTest.java
M  src/test/java/dev/processplatform/access/adapters/in/rest/WorkspacesResourceTest.java
M  src/test/java/dev/processplatform/access/adapters/out/identity/CognitoIdentityAdministrationTest.java
M  src/test/java/dev/processplatform/access/adapters/out/identity/FlociCognitoIdentityAdministrationTest.java
M  src/test/java/dev/processplatform/access/adapters/out/identity/InMemoryIdentityAdministration.java
M  src/test/java/dev/processplatform/access/adapters/out/persistence/FlociInvitationTest.java
```

## Decisões

1. **Como o `/me` sincroniza sem ler o provedor duas vezes no primeiro acesso.**
   Opções: o `/me` chamar `IdentifyPerson` e depois sincronizar (lê duas vezes no cadastro); extrair a ativação de convites para um colaborador; o `IdentifyPerson` expor um método de pacote que recebe a atualização da pessoa conhecida.
   Escolhida: o método de pacote `identify(identity, update)`. Porquê: mantém a ordem antiga (recusa, atualização, convites), uma leitura do banco e uma do provedor, sem classe a mais.
2. **Falha recuperada no `/me` de pessoa conhecida.**
   Opções: só `identity_unavailable`; também `identity_not_found`.
   Escolhida: as duas. Porquê: nas duas o provedor não deu o perfil, e o gravado serve. Outras falhas (gravação, por exemplo) continuam subindo.
3. **Log de `identity_not_found`.**
   Opções: seguir sem log, como as demais operações; logar só na leitura do perfil.
   Escolhida: logar em `profileOf`. Porquê: provedor que não conhece quem acabou de entrar é anomalia, e a recuperação da decisão 2 ficaria invisível. A mensagem do SDK não vai junto.
4. **Uma classe de adaptador ou duas.**
   Opções: classe nova; a mesma implementar as duas portas.
   Escolhida: a mesma. Porquê: ela é o único lugar com o Cognito e já tem cliente e tradução.
5. **Onde semear o perfil nos testes.**
   O pedido cita o `FakeIdentityProvider`, mas ele é só o servidor de chaves do `OtherClaimPath`. Os testes com `@TestSecurity` usam o `InMemoryIdentityAdministration`, que passou a implementar a porta nova, semeado por `seeds.atTheProvider(...)`.
6. **Provedor falso para identidade não semeada.**
   Opções: devolver perfil vazio; `identity_not_found`.
   Escolhida: `identity_not_found`, como o Cognito.

## Afirmações e testes que mudaram

- `CognitoIdentityAdministrationTest`: as contagens de operações passaram de 7 para 8 e de 5 para 6, porque `profileOf` entrou na lista.
- `IdentifyPersonTest`: os testes de sincronização de perfil (`updatesTheStoredProfile...`, `keepsTheStoredProfile...`, `doesNotSync...Deactivated`, `keepsThePersonActiveState...`) saíram dali; os casos estão no `RefreshProfileTest`, porque a sincronização mudou de caso de uso.
- `scripts/smoke-local.sh`: o access token de antes da desativação passa a dar `403` em `GET /me`, e não `401`.
- `IdentifyPersonTest.rejectsMissingArguments`: perdeu o caso do perfil nulo, porque o argumento deixou de existir.
- `TracingTest`: só a preparação (semeia o perfil, que antes entrava vazio).

## Consequências para quem orquestra

- **Token revogado**: o `access` só confere assinatura e claims. Depois de desativar ou encerrar sessões, o token vale até vencer. A pessoa desativada segue recusada (`403`). É o efeito aceito na decisão 19.
- **Status novos**: pessoa desconhecida com o provedor fora recebe `503 identity_unavailable` em qualquer rota, e identidade que o pool não conhece, `404 identity_not_found`. Antes era `401`. O `GET /me` documenta os dois (acrescentado fora de mim); as outras rotas não.
- **Nome e e-mail** só mudam no `access` pelo `GET /me`.
- **Fora da minha lista, para atualizar**:
  - `docs/adr/0033`, linha 54: diz que o tenant de máquina existe porque o tenant padrão "exige o perfil da pessoa". Isso deixou de valer. O token de máquina segue recusado em `/me` pela conferência do client (`MachineTokenTest` passa).
  - `docs/adr/0021`, linha 24, e `infra/terraform/README.md`, linha 116: citam o `userInfo` ao descrever o fluxo e a prova no Floci. Conferir se o texto ainda faz sentido.

## Validação

- Última rodada, sobre o estado com as alterações de fora (terminou 12:08): `:access-core:test` e `:access:test` com `BUILD SUCCESSFUL`. O `spotlessApply` dessa rodada foi encerrado por sinal (`143`); em seguida o `spotlessCheck` dos dois projetos passou.
- Antes disso, sobre o meu código: 337 testes no núcleo e 373 na aplicação, sem falha e sem pulado.

## O que não foi testado

- **Risco principal**: `AdminGetUser` pelo `sub` no Floci. Todo primeiro acesso depende disso; se o Floci não achar pelo `sub`, o login local responde `404`. Há o teste `readsTheProfileOfThePersonBySub` no `FlociCognitoIdentityAdministrationTest`, só compilado.
- O mesmo para o `email_verified`: se o Floci não marcar o atributo como o código espera, o e-mail sai vazio.
- Demais testes `floci` e o `smoke-local.sh` (só `bash -n`).
- Cobertura não medida (sem `-Pcoverage`).
- IAM na AWS e a recusa do escopo pelo `userInfo`: sem conta.
- `lint`, `typecheck` e checagens de texto do repositório.
