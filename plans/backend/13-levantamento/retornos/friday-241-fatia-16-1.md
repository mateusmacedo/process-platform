# Retorno da fatia 16.1 (issue #241): cadastro de parceiros do espaço

Situação: FINAL

Agente `fatia-16-1`, 25/12/2026. Código e testes escritos nas cinco camadas. **Nada foi compilado, formatado nem testado**, porque o pedido proíbe validação.

**Bloqueio para fechar a fatia:** as cinco rotas não existem no API Gateway enquanto o `apps/backend/process/serverless.yml` não as declarar. O arquivo está fora da minha lista e não o editei (item 1 de "Mudanças necessárias fora da lista"). Sem isso, o `GatewayRoutesParityTest` falha depois que o `openapi.yaml` for regerado, e a tela não funciona no Floci.

## O que foi feito

- **Núcleo do `process`:** agregado `Partner` (id, tipo, nome, descrição, extensões, datas e revisão), `PartnerId`, `PartnerType`, `PartnerExtensions`, `PartnerChanges`, a porta `Partners` e os casos de uso `CreatePartner`, `ChangePartner`, `ListPartners`, `ViewPartner` e `RemovePartner`, com `PartnerLookup`.
- **Aplicação do `process`:** `PartnersResource` com as cinco rotas, pedidos e respostas, `DynamoPartners` e `PartnerItems`, as partições em `ProcessTable` e a ligação em `UseCases`. O nome é reservado na mesma transação do parceiro, com escrita condicional.
- **BFF:** as cinco rotas em `process_routes.go`.
- **Painel:** `/administracao/parceiros` (lista, filtro por tipo, criar, editar nome e descrição, remover), o cliente `partner-*`, o item de menu depois de Conexões e a rota.
- **E2E:** `partners.spec.ts` com seis casos e o `process` simulado dos parceiros.

## Arquivos, por projeto

**process-core** (todos novos), em `apps/backend/process/core/src/`:

- `main/.../domain/model/`: `Partner.java`, `PartnerId.java`, `PartnerType.java`, `PartnerExtensions.java`, `PartnerChanges.java`
- `main/.../domain/port/out/Partners.java`
- `main/.../application/service/`: `CreatePartner.java`, `ChangePartner.java`, `ListPartners.java`, `ViewPartner.java`, `RemovePartner.java`, `PartnerLookup.java`
- `testFixtures/.../application/service/InMemoryPartners.java`
- `test/.../domain/model/`: `PartnerTest.java`, `PartnerExtensionsTest.java`; `test/.../application/service/PartnersTest.java`

**process**, em `apps/backend/process/src/`:

- novos em `main/.../adapters/in/rest/`: `PartnersResource.java`, `PartnerResponse.java`, `PartnersResponse.java`, `CreatePartnerRequest.java`, `ChangePartnerRequest.java`, `PartnerIfMatch.java`
- novos em `main/.../adapters/out/persistence/`: `DynamoPartners.java`, `PartnerItems.java`
- alterados, só acréscimo: `main/.../adapters/out/persistence/ProcessTable.java`, `main/.../config/UseCases.java`
- testes novos: `PartnersResourceTest.java`, `DynamoPartnersTest.java`, `InMemoryPartners.java` (o bean `@Mock`)
- testes que já existiam e mudaram: `PermissionMatrixTest.java`, `OpenApiResponsesTest.java`

**backoffice-bff:** `cmd/backoffice-bff/process_routes.go` e `process_routes_test.go` (acréscimo).

**backoffice**, em `apps/frontend/backoffice/src/`:

- nova pasta `app/(painel)/administracao/parceiros/`: `page.tsx`, `partners-screen.tsx`, `partner-table.tsx`, `partner-form-dialog.tsx`, `partner-form-fields.tsx`, `partner-remove-dialog.tsx`, `partner-draft.ts`, `partner-type-labels.ts`, `partner-api-default.ts`, `use-partner-list.ts`, `partners-test-kit.tsx` e os specs `page`, `partners-screen`, `partner-form-dialog` e `partner-draft`
- novos em `shared/api/`: `partner-api.ts`, `partner-contract.ts`, `partner-contract-readers.ts`, `partner-errors.ts`, `partner-api-fake.ts` e os specs `partner-api`, `partner-errors` e `partner-api-fake`
- alterados em `layout/`: `nav.ts`, `routes.ts`, `nav.spec.ts`, `nav-platform-admin.spec.ts`, `nav-routes.spec.ts`, `routes.spec.ts`, `default-layout.spec.tsx`
- `shared/api/process-errors.ts` não mudou: o molde põe o texto do erro de conexão em `connection-errors.ts`, e o do parceiro ficou em `partner-errors.ts`

**backoffice-e2e**, em `apps/frontend/backoffice-e2e/src/`:

- novos: `partners.spec.ts`, `support/partners-screen.ts`, `support/partner-seeds.ts`, `support/process-service/partners.ts`, `support/process-service/partner-handlers.ts`
- alterados: `support/process-service/fake-process-service.ts`, `support/process-service/world.ts`, `support/panel-api-routes.ts`, `panel-api-routes.spec.ts`

### Três arquivos no limite da lista, para você conferir

- `PermissionMatrixTest.java` e `OpenApiResponsesTest.java` já existiam e não estão citados na lista. Mudei pela regra "se um teste existente precisa mudar, mude e explique". Os motivos estão em "Testes que já existiam e mudaram".
- `InMemoryPartners.java` do núcleo foi para `core/src/testFixtures`, e não `core/src/test`, porque é lá que está o `InMemoryConnections.java` e a aplicação não enxerga o `src/test` do núcleo.

## Mudanças necessárias fora da lista (não editadas)

1. **`apps/backend/process/serverless.yml`, obrigatória.** Depois do bloco `delete` de `/connections/{connectionId}` (linhas 194 a 196):

   ```yaml
         - httpApi:
             path: /v1/workspaces/{workspaceId}/partners
             method: get
         - httpApi:
             path: /v1/workspaces/{workspaceId}/partners
             method: post
         - httpApi:
             path: /v1/workspaces/{workspaceId}/partners/{partnerId}
             method: get
         - httpApi:
             path: /v1/workspaces/{workspaceId}/partners/{partnerId}
             method: patch
         - httpApi:
             path: /v1/workspaces/{workspaceId}/partners/{partnerId}
             method: delete
   ```

2. **`apps/backend/process/openapi/openapi.yaml`, obrigatória:** regerar. Até lá falham o `TestProcessRoutesSeguemOContratoDoProcess` do BFF, o `OpenApiResponsesTest` e o e2e.
3. **Documentação, com o texto proposto:**
   - `apps/backend/process/README.md`, tabela de rotas, depois da linha 33:
     - `` `GET /partners`, `POST /partners` `` | `` `processes:read` ou `workspace:manage` (`GET`); `workspace:manage` (`POST`) `` | Os parceiros por tipo e nome (`items`), com o filtro `?type=entity` ou `role`; o `POST` cadastra uma empresa ou um papel, e o nome repetido no mesmo tipo volta `409 conflict`.
     - `` `GET /partners/{partnerId}` `` | `` `processes:read` ou `workspace:manage` `` | O parceiro (o `ETag` é a `revision`).
     - `` `PATCH /partners/{partnerId}` `` | `` `workspace:manage` `` | Altera nome, descrição e extensões, com `If-Match`; campo ausente fica, `null` tira a descrição ou as extensões, e o tipo não muda.
     - `` `DELETE /partners/{partnerId}` `` | `` `workspace:manage` `` | Tira o parceiro e a reserva do nome (`204`), com `If-Match`.
   - `apps/backend/process/README.md`, tabela de dados, depois da linha 116:
     - Parceiro | `WS#<ws>#PARTNER#<id>` | `PARTNER` | `WS#<ws>#PARTNERS` | `TYPE#<tipo>#NAME#<nome>#<id>`
     - Nome do parceiro | `WS#<ws>#PARTNERNAME#<tipo>#<nome>` | `NAME` | (vazio) | (vazio)
   - `docs/guides/permissoes-por-rota.md`, depois da linha 117: as cinco rotas, com as mesmas permissões e observações das de conexão (sem cliente de máquina).
   - `docs/guides/backoffice-api.md`, tabela da linha 40: "Parceiros | Serviço `process`, cliente `partner-api.ts`: lista (com filtro por tipo), cria, altera e remove as empresas e os papéis do workspace ativo; a escrita pede `workspace:manage`, e a leitura aceita também `processes:read`". Na linha 104, acrescentar `/partners...` às rotas da fixture `processes`.
   - `apps/backend/backoffice-bff/README.md`, linha 65: acrescentar "`GET` e `POST /partners`; `GET`, `PATCH` e `DELETE /partners/{partnerId}` (os parceiros do workspace)".
   - `apps/frontend/backoffice/README.md`, linhas 19 e 269: a rota `/administracao/parceiros` (Administração › Parceiros) e a pasta `parceiros/`.
   - `apps/frontend/backoffice/AGENTS.md`, lista de itens do grupo "Administração": "Parceiros" (`workspace:manage`).
   - `apps/frontend/backoffice-e2e/AGENTS.md`, depois do item "Conexões": "Parceiros (`process-service/partners.ts` e `partner-handlers.ts`): o estado fica em `processes.partners`, vazio no começo de cada teste. Semeie com `processes.partners.seed(...)` antes do `goto` (`STATIONERY_COMPANY` e `BANK_ROLE`, em `src/support/partner-seeds.ts`) e leia com `list(tipo?)`, `get(id)` e `named({ type, name })`. O falso aplica `If-Match` (`428`, `404` e `412`, nessa ordem), nome obrigatório e único por tipo (`409 conflict`) e o tipo que não muda. Não confere permissão. Exemplo: `src/partners.spec.ts`."
   - `docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md`, linha 19: incluir "e parceiros do workspace" no que o `process` possui (o desenho, seção 4.9, já pede a revisão nesta fatia).
   - `apps/backend/process/src/main/resources/META-INF/openapi.yaml`, descrição do `ETag`: "na definição, na conexão ou no parceiro".
4. **Melhorias opcionais, que mexem em arquivo do molde:**
   - um método `partner(header)` em `IfMatch.java`, que dispensa o `PartnerIfMatch.java`;
   - mover `TextField` e `TextAreaField` de `conexoes/connection-form-inputs.tsx` para `shared/ui`, porque agora duas páginas os usam;
   - zerar o `InMemoryPartners` no `ResourceTestBase`, no lugar das duas classes que hoje o fazem.

**Terraform:** nada a mudar. O `gsi1` da tabela do `process` (`infra/terraform/envs/local/data/main.tf:130`) usa `gsi1pk` e `gsi1sk`, com projeção `ALL` por padrão (`infra/terraform/modules/dynamodb-table/variables.tf:24`).

## Decisões

1. **Código do nome repetido.** _Precisa do mantenedor, só para ciência._
   - Opções: A, `conflict`, como o desenho (a tela sabe pelo código, mas ele é genérico); B, `partner_name_taken`, como `connection_name_taken` (mais específico, mas pede editar `ProcessError.java` e `ErrorMapper.java`, fora da lista).
   - Escolhida: A. Por quê: é o que o desenho e a issue dizem, e a B não cabe na lista. Pelo mesmo motivo, o parceiro que não existe volta `not_found`.
   - Fonte: `16-colaboracao.md:927`; `ProcessError.java:16`.
2. **Quem lê.**
   - Opções: A, `processes:read` ou `workspace:manage`, como as conexões; B, só `processes:read`, no texto literal da D30 (quem só administra o espaço abriria a página e receberia `403`).
   - Escolhida: A. Por quê: a tela pede só `workspace:manage` e precisa ler a lista.
   - Fonte: `ConnectionLookup.java:30`; `16-colaboracao.md:464`.
3. **Limites de tamanho.** _Precisa do mantenedor: o desenho não os define._
   - Opções: A, nome até 80, descrição até 2.000 e extensões até 10.000 caracteres; B, só o nome com limite (um corpo grande passa dos 400 KB do item do DynamoDB e vira `500`).
   - Escolhida: A. Por quê: o 80 é o da conexão; os outros dois são escolha minha, para a recusa ser `400`.
   - Fonte: `ConnectionSettings.java:34`; `Comment.java:21` (2.000 em comentário).
4. **Gravação das extensões.**
   - Opções: A, texto JSON num atributo (guarda a ordem, o tipo do número e o nulo); B, mapa do DynamoDB (consultável, mas perde a ordem e para em 32 níveis).
   - Escolhida: A. Por quê: o critério de aceite é voltar igual, e nada consulta esse valor. O número decimal volta como `double`.
   - Nome no contrato: `extensionElements`, o do `BaseElement` (`packages/process-graph/.../BaseElement.java:22`). O `Partner` não implementa essa interface porque o `id()` dele é `PartnerId`.
5. **Extensões na tela.** _Precisa do mantenedor._
   - Opções: A, a tela não mostra nem altera; B, mostrar só para leitura; C, editor de pares.
   - Escolhida: A. Por quê: o pedido e o desenho (seção 4.10) falam em nome e descrição. A alteração pela tela preserva as extensões, com teste. Quem quiser vê-las ou mudá-las usa a API.
6. **Como a página recebe a API.**
   - Opções: A, a tela recebe `api` com um padrão (`partner-api-default.ts`), como as páginas de espaços e pessoas; B, chave `partners` no `PanelApi`, como as conexões (muda `panel-api.ts` e os kits de teste que listam todas as chaves, fora da lista).
   - Escolhida: A. Quando a 16.2 precisar dos parceiros no editor de processos, a B deve entrar.
   - Fonte: `administracao/access-api-default.ts`; `espacos/workspaces-screen.tsx:27`.
7. **Remoção em disputa.**
   - Opções: A, `412` quando outro pedido já tirou ou mudou o parceiro; B, a leitura extra da conexão para distinguir o `404`.
   - Escolhida: A. Por quê: a leitura extra existe por causa do `connection_in_use`, que o parceiro ainda não tem. Volta a fazer sentido com o uso gravado (16.2). O pedido comum sobre parceiro inexistente continua em `404`.
8. **`If-Match`.** `PartnerIfMatch.java` lê o cabeçalho por `IfMatch.draft` e confere o número com a mensagem do parceiro, porque `IfMatch.java` está fora da lista.
9. **Sem paginação na tela.** O serviço devolve todos os parceiros de uma vez, como as conexões; o "Carregar mais" do molde ficou de fora.
10. **Tipo no `PATCH`.** Quem manda outro tipo recebe `400`, como na conexão, em vez de o serviço ignorar o campo.

## O que a tela mostra

- Filtro "Filtrar por tipo" (Todos os tipos, Empresa, Papel), tabela com Nome, Tipo, Descrição e ações, e "Novo parceiro".
- Carregando: esqueleto da tabela. Vazio: "Nenhum parceiro cadastrado." ou, com filtro, "Nenhum parceiro deste tipo.", com a ação de criar. Erro: `ErrorState` com "Tentar de novo".
- Nome repetido: motivo no campo e aviso na janela. O motivo some quando a pessoa muda o nome ou o tipo.

## Prova de cada requisito (escrita, ainda não executada)

Caminhos curtos: PT = `PartnerTest.java`, PS = `PartnersTest.java`, DP = `DynamoPartnersTest.java`, PR = `PartnersResourceTest.java`, E2E = `partners.spec.ts`.

| Requisito                                 | Código                                                                 | Teste                                     |
| ----------------------------------------- | ---------------------------------------------------------------------- | ----------------------------------------- |
| 04:04-064 PartnerEntity                   | `PartnerType.java:12`; `partner-form-fields.tsx:46`                    | PT:45; PS:126; PR:118; E2E:49 e 124       |
| 04:04-065 herança de BaseElement (entity) | `Partner.java:20`; `PartnerExtensions.java`; `PartnerItems.java`       | DP:131; PR:91; E2E:75                     |
| 04:04-066 PartnerEntity.name              | `Partner.java:91`; `DynamoPartners.java`; `partner-form-fields.tsx:83` | PT:68; PS:107 e 194; PR:190; E2E:75 e 102 |
| 04:04-068 PartnerRole                     | `PartnerType.java:13`; `partner-form-fields.tsx:46`                    | PT:45; PS:126; PR:118; E2E:49             |
| 04:04-069 herança de BaseElement (role)   | os mesmos do 065                                                       | PT:45 (os dois tipos); DP:145; PR:111     |
| 04:04-070 PartnerRole.name                | os mesmos do 066                                                       | PT:74 e 85; PS:116; E2E:49                |

O e2e renomeia uma empresa; o papel passa pelo mesmo código, mas não tem e2e de renomear próprio. O `participantRef` das duas tabelas não faz parte destes seis requisitos: é da 16.2.

## Contrato esperado no OpenAPI

- O contrato deste serviço não tem `operationId`. As operações são:
  - `GET /v1/workspaces/{workspaceId}/partners`, com a consulta `type` (texto, opcional): 200, 400, 403, 500
  - `POST` no mesmo caminho: 201 (com `ETag` e `Location`), 400, 403, 409, 500
  - `GET .../partners/{partnerId}`: 200 (com `ETag`), 400, 403, 404, 500
  - `PATCH .../partners/{partnerId}`: 200 (com `ETag`), 400, 403, 404, 409, 412, 428, 500
  - `DELETE .../partners/{partnerId}`: 204, 400, 403, 404, 412, 428, 500
- Marca esperada: `Partners Resource`. O 401 vem do gerador, como nas conexões.
- Esquemas: `PartnerResponse`, `PartnersResponse`, `CreatePartnerRequest` e `ChangePartnerRequest`. O `extensionElements` deve sair `type: object` com `additionalProperties: {}`, anulável nos dois pedidos e não anulável na resposta. **Confira este ponto ao regerar:** não há no contrato atual um mapa livre anulável para comparar.

## Testes que já existiam e mudaram

- `PermissionMatrixTest`: cinco linhas novas, porque operação sem linha quebra o teste.
- `OpenApiResponsesTest`: cinco casos novos, porque toda operação do contrato precisa de um; ele também esvazia o `InMemoryPartners` a cada teste, e a contagem do Javadoc mudou.
- `nav.spec.ts` e `nav-platform-admin.spec.ts`: a lista do grupo "Administração" ganhou o item. `nav-routes.spec.ts`, `routes.spec.ts` e `default-layout.spec.tsx`: casos novos da rota.
- `process_routes_test.go` e `panel-api-routes.spec.ts`: casos novos.

## Observabilidade

Nenhuma linha de log nova. Conferido na leitura: o BFF registra a rota por `r.Pattern` (`runtime.go:200`), e o `process`, pelo modelo da rota da lib `rest-errors` (`RequestRoutes.java:19`). Não achei lista de rotas conhecidas a atualizar. Ver as rotas no dashboard "Serviço" fica para a conferência no Floci.

## O que não foi testado

Nada foi executado: compilação Java e Go, tipos e build do painel, testes, formatação, lint, e2e e Floci.

## O que não foi conferido

- A cobertura acima de 90% e a duplicação no Sonar: só escrevi com isso em vista.
- A ordem dos imports e as quebras de linha: o `spotlessApply` e o `pnpm format` devem ajustar algumas.
- As skills de React e de código limpo não foram abertas, e do guia de página nova li só o checklist: segui o código de Conexões e o `AGENTS.md` do painel. A tela não assina o tempo real, que não tem recurso de parceiro; ela relê a lista quando a pessoa volta à aba, como Conexões.
- O build nativo do `process`.

## Comandos de validação, um por vez

Antes: aplicar o item 1 (`serverless.yml`).

```bash
./gradlew --no-daemon --max-workers=2 :process-core:spotlessApply
./gradlew --no-daemon --max-workers=2 :process:spotlessApply
./gradlew --no-daemon --max-workers=2 :process-core:test --tests '*Partner*'
./gradlew --no-daemon --max-workers=2 :process:testClasses
# regerar apps/backend/process/openapi/openapi.yaml pelo build do process
./gradlew --no-daemon --max-workers=2 :process:test --tests '*Partner*' --tests '*PermissionMatrixTest' --tests '*OpenApi*' --tests '*GatewayRoutesParityTest'
gofmt -l apps/backend/backoffice-bff
(cd apps/backend/backoffice-bff && go vet ./... && go test ./cmd/backoffice-bff -run 'TestProcessRoutes')
pnpm format
pnpm nx test backoffice -- partner src/layout
pnpm nx build backoffice
pnpm nx e2e backoffice-e2e -- src/partners.spec.ts src/panel-api-routes.spec.ts
```

Os de Java, Go, Vitest, build e e2e vão pelo `heavy-run`; os pesados, pela trava. Os nomes dos projetos Gradle foram conferidos no `settings.gradle`; a passagem de argumentos ao Vitest, não.
