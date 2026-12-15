# access

API de domínio da autorização, em Java 21 com Quarkus ([ADR 0021](../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md)). Recebe o access token como `Bearer`, não conhece cookie nem tela, e é dona das pessoas, dos workspaces, dos papéis e das permissões. Quem fala com ela em nome do painel é o [`backoffice-bff`](../backoffice-bff/README.md).

Ela responde a duas perguntas: **quem é a pessoa por trás do token** e **o que ela pode fazer em cada workspace**. A administração de pessoas pelo provedor vem numa próxima entrega.

## Rotas

Toda rota, menos `/health`, exige o access token; sem token válido, a resposta é `401`.

| Rota                                         | O que faz                                                                                                                                                                                                                                                                                                        |
| -------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /me`                                    | `{ "id", "name", "email", "platformAdmin", "workspaces" }`, com os workspaces de que a pessoa participa, por nome e sem paginação; quem administra a plataforma participa de todos e recebe todos, com as permissões de administrador. No primeiro acesso, registra a pessoa.                                    |
| `GET /people?query=&cursor=`                 | Busca pessoas por trecho do nome ou do e-mail, sem diferenciar maiúsculas: `{ "items": [{ "id", "name", "email" }], "nextCursor" }`, até 20 por página. Só quem administra a plataforma ou tem `members:manage` em algum workspace.                                                                              |
| `GET /permissions`                           | O catálogo fixo das 17 permissões (`workspace:manage`, `roles:manage`, `members:manage`, `boards:read` e as demais).                                                                                                                                                                                             |
| `GET /workspaces?cursor=`                    | Lista os workspaces por nome, sem diferenciar maiúsculas: `{ "items": [{ "id", "name", "permissions" }], "nextCursor" }`, até 20 por página. Quem administra a plataforma percorre todos; os demais recebem numa página só, sem `nextCursor`, aqueles de que participam, e um `cursor` enviado por eles é `400`. |
| `POST /workspaces`                           | Cria um workspace com o papel inicial `Administrador`. Só quem administra a plataforma. Responde `201`.                                                                                                                                                                                                          |
| `GET /workspaces/{id}`                       | O workspace com as permissões de quem chama, os papéis e os membros (cada um com `personId`, `name`, `email` e `roles`).                                                                                                                                                                                         |
| `POST /workspaces/{id}/roles`                | Cria um papel (`name` e `permissions`). Exige `roles:manage`. Responde `201`.                                                                                                                                                                                                                                    |
| `PUT /workspaces/{id}/roles/{roleId}`        | Altera o nome e as permissões de um papel. Exige `roles:manage`.                                                                                                                                                                                                                                                 |
| `GET /workspaces/{id}/members/{personId}`    | O membro (`personId`, `name`, `email` e `roles`), para qualquer membro; a pessoa que não participa do workspace é `404` (`Membro não encontrado`). É por ela que outro serviço confere se uma pessoa participa do workspace.                                                                                     |
| `PUT /workspaces/{id}/members/{personId}`    | Inclui a pessoa como membro ou troca os papéis dela (`roles`). Exige `members:manage`.                                                                                                                                                                                                                           |
| `DELETE /workspaces/{id}/members/{personId}` | Remove o membro. Exige `members:manage`. Responde `204`.                                                                                                                                                                                                                                                         |
| `/health`                                    | Saúde do serviço (`/health/live` e `/health/ready`), pelo `quarkus-smallrye-health`.                                                                                                                                                                                                                             |

- `id` é o **ID interno** da pessoa. É ele que os dados de negócio guardam; o `sub` do provedor é só o vínculo, e muda se o provedor mudar.
- `name` e `email` vêm do endereço de perfil (`userinfo`) do provedor e são atualizados quando mudam lá.
- `platformAdmin` é `true` para quem está no grupo `platform-admins` do provedor. Quem administra a plataforma tem todas as permissões em qualquer workspace.
- Em `/people` e nos membros, `name` e `email` são os do último login da pessoa; só aparece na busca quem já entrou ao menos uma vez, porque é aí que o `access` registra a pessoa. A busca vazia ou acima de 100 caracteres é `400`, e o `nextCursor` é opaco: volte com ele em `cursor` para a página seguinte, e um cursor que não foi o serviço que escreveu é `400`.
- `workspaces` (em `/me`) e `items` (em `GET /workspaces`) trazem, para cada workspace, `id`, `name` e as `permissions` que a pessoa tem nele, a união dos papéis dela.
- O `/me` não pagina: a sessão de quem entra lê só ele, e a de quem administra a plataforma cresce com o número de workspaces. O `nextCursor` de `GET /workspaces` segue a regra do de `/people`.

Regras do domínio:

- A participação e a permissão são conferidas antes de buscar o workspace, a pessoa ou o membro do caminho: quem não as tem recebe `403`, exista o que o caminho aponta ou não, para não descobrir o que existe na plataforma. Assim, quem não participa do workspace recebe `403`, e o workspace inexistente também; só quem administra a plataforma recebe `404` do inexistente. Qualquer membro vê os papéis e os membros.
- A delegação é restrita: ninguém cria, altera, atribui ou retira um papel com permissão que não tem.
- Papel tem ao menos uma permissão, membro tem ao menos um papel, e o nome do workspace ou do papel tem de 1 a 80 caracteres.
- Gravar sobre uma leitura que ficou velha (outra pessoa alterou o papel ou o membro no meio) responde `409`; basta repetir.

## Erros

O corpo de erro é o comum dos serviços (`AGENTS.md` de `apps/backend`): `{"error":{"code","message","requestId"}}`. Na entrada inválida (`400`, `invalid_input`), ele traz também `fields`, com o `name` e a `message` de cada campo recusado. Os códigos são `invalid_input` (400), `forbidden` (403), `not_found` (404), `conflict` (409) e `internal` (500).

## Contrato

O contrato OpenAPI é gerado das rotas no build e fica versionado em [`openapi/openapi.yaml`](./openapi/openapi.yaml): uma mudança de rota aparece no diff.

O `serverless.yml` publica o endereço da API no SSM, em `access/api/base-url`, e o id dela em `access/api/id` ([ADR 0004](../../../docs/adr/0004-serverless-e-terraform.md)). Quem consome hoje são o `backoffice-bff` e o `board` (o `GET /me` e o `GET /workspaces/{id}/members/{personId}`), que por isso são implantados depois do `access`.

## Estrutura

São dois projetos Gradle, que viram dois projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`:

- `access-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O modelo fica em `domain/model` (as regras de permissão estão em `Grants`), as portas `People`, `Workspaces`, `Roles` e `Memberships` em `domain/port/out`, e os casos de uso, um por classe, em `application/service`. As portas devolvem `Uni`, do Mutiny ([ADR 0022](../../../docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md)).
- `access` (`src/`): a aplicação Quarkus. Os recursos JAX-RS e a tradução de erro ficam em `adapters/in/rest`, os adaptadores das portas sobre o DynamoDB em `adapters/out/persistence`, e a montagem dos casos de uso em `config/UseCases`.

Bibliotecas, cada uma atrás do seu ponto de entrada:

| Para                                              | Biblioteca                                                         |
| ------------------------------------------------- | ------------------------------------------------------------------ |
| Validar o access token e ler o perfil             | `quarkus-oidc`                                                     |
| Validar a entrada                                 | `quarkus-hibernate-validator`                                      |
| Gerar o contrato OpenAPI                          | `quarkus-smallrye-openapi`                                         |
| Ler e gravar no DynamoDB, de forma não bloqueante | `quarkus-amazon-dynamodb-enhanced`, com o cliente assíncrono Netty |
| Testar com identidade simulada                    | `quarkus-test-security-oidc`                                       |

## Dados

A tabela é do Terraform, na camada de dados (`infra-local-data`), e chega ao serviço pelo SSM (`access/table/name` e `access/table/arn`).

| Item                   | `pk`                       | `sk`              | `gsi1pk`      | `gsi1sk`           |
| ---------------------- | -------------------------- | ----------------- | ------------- | ------------------ |
| Pessoa                 | `PERSON#<id>`              | `PROFILE`         |               |                    |
| Vínculo com o provedor | `IDENTITY#<emissor>#<sub>` | `LINK`            |               |                    |
| Workspace              | `WORKSPACE#<id>`           | `META`            | `WORKSPACES`  | `NAME#<nome>#<id>` |
| Papel                  | `WORKSPACE#<id>`           | `ROLE#<id>`       |               |                    |
| Membro                 | `WORKSPACE#<id>`           | `MEMBER#<pessoa>` | `PERSON#<id>` | `WORKSPACE#<id>`   |

- A pessoa e o vínculo entram na mesma transação, cada um só se ainda não existir. Duas primeiras chamadas simultâneas da mesma pessoa terminam com um registro só.
- O workspace e o papel `Administrador` também entram juntos, numa transação.
- O índice `gsi1` responde ao que a partição não responde: todos os workspaces e os workspaces de uma pessoa. No workspace, o `<nome>` do `gsi1sk` é o nome sem espaços nas pontas e em minúsculas, para a consulta já sair por nome sem diferenciar maiúsculas, com o id desempatando; o `nextCursor` de `GET /workspaces` leva só esse `gsi1sk`, de onde saem os outros atributos da chave. Ele é atualizado logo depois da escrita, e não junto dela: um workspace ou membro recém-criado pode levar um instante para aparecer nessas listas.
- A busca de pessoas varre os itens `PROFILE` (`Scan` com filtro), uma página por vez, até completar a página da resposta ou somar 10 leituras; o `nextCursor` é a chave do último item lido. Trecho do nome ou do e-mail não cabe numa chave do DynamoDB. Quando o cadastro crescer a ponto de a varredura pesar, o caminho é um índice de busca.
- Papel e membro têm `version`, conferida pelo cliente do DynamoDB a cada gravação; é ela que transforma a gravação sobre leitura velha em `409`.

## Trocar de provedor de identidade

O que muda de um provedor para outro fica no `application.properties` e nas variáveis de ambiente, nunca no código:

| Configuração                                   | Cognito (hoje)        | O que mudaria no Keycloak              |
| ---------------------------------------------- | --------------------- | -------------------------------------- |
| `ACCESS_JWT_ISSUER`, `ACCESS_OIDC_URL`         | Emissor do user pool  | Endereço do realm                      |
| `ACCESS_OIDC_USERINFO_URL`                     | `.../oauth2/userInfo` | `.../protocol/openid-connect/userinfo` |
| `quarkus.oidc.roles.role-claim-path`           | `"cognito:groups"`    | `realm_access/roles`                   |
| `quarkus.oidc.token.required-claims.client_id` | Claim `client_id`     | Claim `azp`                            |
| `quarkus.oidc.token.required-claims.token_use` | `access`              | Sai: só o Cognito emite esse claim     |

`ACCESS_OIDC_URL` é o endereço pelo qual o serviço alcança o emissor. Na Lambda do Floci ele usa o nome que o DNS do Floci resolve (`localhost.floci.io`), e o emissor conferido nos tokens continua sendo o do SSM.

## Comandos

```bash
pnpm nx run-many -t test -p access access-core
pnpm nx run-many -t spotlessCheck -p access access-core
pnpm nx build access     # zip JVM, para o Floci
pnpm nx deploy access    # deploy no Floci
pnpm nx smoke access     # percorre /me e o ciclo de um workspace com um token real do Cognito do Floci
```

O `deploy` e o `smoke` precisam do Floci no ar, com a plataforma e a camada de dados aplicadas (`pnpm nx run infra-local:local:provision`).

## Dependências

Dependência nova regenera os locks e os checksums do `gradle/verification-metadata.xml`. Os comandos estão na rule `services-java` de `apps/backend`.
