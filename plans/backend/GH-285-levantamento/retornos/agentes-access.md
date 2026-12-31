# Retorno: cadastro de agentes no `access` (#286, passos 1.3, 1.4 e 1.7)

Estado: código, testes, OpenAPI e documentação escritos, já com a segunda rodada (seção abaixo). **Nada foi compilado nem executado em Java.**

## Segunda rodada

- **`supervisorStatus`** (`active`, `pending`, `inactive`, `absent`) no resumo e no cadastro, inclusive nas respostas de `POST` e `PUT` e na repetição pelo recibo. Calculado na leitura: `SupervisorStatus` (a regra de quem pode supervisionar, num lugar só), `SupervisedAgent` e `Supervisions`, usada também pelo `AgentAdmissions`. Não muda a revisão nem o `ETag`.
- **`agent_name_taken`** (409) no nome repetido.
- **Testes novos**: `SupervisionTest` (as quatro situações e a lista vazia), `AgentChangesTest.refusesToRenameToTheNameOfAnotherAgent`, `DynamoAgentsTest.refusesASupervisorWhoLeftBeforeTheReplacement` e `failsOnAnActionThatTheCodeDoesNotKnow`, `ReceiptImagesTest.refusesTheImageOfAnAgentWithAnUnknownAction`, `ClasspathAgentProfilesTest.refusesAnEntryThatIsNotJson` (`@TempDir`), `WorkspaceAgentsResourceTest.showsTheStatusOfTheSupervisorInTheListAndInTheRecord` e a linha nova do `ErrorMapperTest`.
- **Lib**: construtor de pacote que recebe de onde ler os recursos, para o teste do JSON inválido.
- **`docs/guides/permissoes-por-rota.md`**: as sete operações e o `supervisor_in_use` na remoção do membro.
- **`smoke-local.sh`**: catálogo, cadastro, nome repetido, remoção da supervisora, edição, revisão velha, listagem e 403 de quem só participa, chave. O bloco vem antes da remoção de membro que já existia: o `204` dela, depois de trocada a supervisora, prova a condição da marca no DynamoDB. Só a sintaxe foi conferida (`bash -n`).

Decisões da rodada:

| Questão                    | Opções                                               | Escolhida e por quê                                                                                                                                                                               |
| -------------------------- | ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Leitura em lote de pessoas | método novo na porta `People`; leituras concorrentes | `People` não tem leitura em lote e o pedido era procurar antes de criar: uma leitura por supervisora distinta, no máximo 4 ao mesmo tempo, como no `ViewWorkspace`. Os vínculos são lidos uma vez |
| Precedência das situações  | -                                                    | `absent`, depois `pending`, depois `inactive`                                                                                                                                                     |

## Antes de dar por pronto (quem orquestra)

1. **Regenerar os locks**: a lib nova traz `jackson-databind` como dependência de execução, e o lock é estrito.
   `./gradlew resolveAndLockAll --write-locks` (`agent-profiles`, `access-core`, `access`, `access-consumer`), a variante `-Pruntime=container` onde houver e o `verification-metadata.xml` (comandos na rule `services-java`). Não escrevi lock à mão.
2. `spotlessApply` em `agent-profiles`, `access-core` e `access`.
3. Compilar e testar os quatro projetos, com cobertura.
4. O teste que gera o OpenAPI reescreve `openapi/openapi.yaml`: conferir o diff. As quatro rotas novas foram escritas à mão no formato do gerador.

## Arquivos por projeto

**`packages/agent-profiles` (lib nova)**: modelo (`AgentProfile`, `AgentData`, `AgentCapability`, `AgentAction`, `AgentDataType`, `AgentReturnReason`), porta `AgentProfiles`, `ClasspathAgentProfiles`, `build.gradle` (índice do catálogo no build), `project.json` (`implicitDependencies: contracts`), `README.md`, testes e catálogos quebrados em `src/test/resources`. Apaguei com `trash` o esqueleto `Greeter`.

**`access-core`**: modelo do agente e da chave (`Agent`, `AgentId`, `AgentStatus`, `ModelProvider`, `AgentScope`, `AgentRegistration`, `AgentProfileChoice`, `AgentOperators`), portas `Agents` e `AgentOperatorsSettings`, casos de uso `CreateAgent`, `UpdateAgent`, `ListAgents`, `ViewAgent`, `ViewAgentOperators`, `SwitchAgentOperators` e `AgentAdmissions`; alterados `AccessError` (`supervisor_in_use`, campo recusado), `Membership` (`supervisionMark`), `RemoveMember`, `build.gradle`.

**`access`**: persistência (`DynamoAgents`, `DynamoAgentOperatorsSettings`, itens `Agent*` e `SupervisionMarkItem`; alterados `AccessTable`, `MembershipItem`, `DynamoMemberships`, `ReceiptImages`); REST (`AgentProfilesResource`, `WorkspaceAgentsResource`, `WorkspaceAgentOperatorsResource` e corpos; alterados `ErrorMapper`, `DirectoryLog`); `UseCases`, `build.gradle`, `openapi/openapi.yaml`, `README.md`, `AGENTS.md`.

## Critérios e o teste de cada um (testes ainda não executados)

| Critério                                                                  | Teste                                                                                                                                                                                                                                                                       |
| ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Catálogo lido; quebrado impede a partida                                  | `ClasspathAgentProfilesTest`, `AgentCatalogStartupTest` (confere o `@Startup`)                                                                                                                                                                                              |
| Perfis expostos sem instruções nem motivos                                | `WorkspaceAgentsResourceTest.publishesTheProfilesWithoutTheInstructionsToTheModel`                                                                                                                                                                                          |
| Nome único (`agent_name_taken`)                                           | `AgentRegistrationTest.refusesTheNameOfAnotherAgentIgnoringCase`, `DynamoAgentsTest.refusesANameAlreadyReserved` e `refusesTheNameTakenByTheRename`                                                                                                                         |
| Supervisora: não membro, desconhecida, convite pendente, conta desativada | `AgentRegistrationTest.refusesASupervisor*`, `refusesAnUnknownPersonAsSupervisor`                                                                                                                                                                                           |
| Perfil ou versão inexistente; cada recorte inválido; citação sem a fonte  | `AgentRegistrationTest.namesTheRefusedField` (parametrizado)                                                                                                                                                                                                                |
| Guarda a versão escolhida                                                 | `registersAnActiveAgentWithTheScopeInTheOrderOfTheProfile`; o recibo, em `ReceiptImagesTest.keepsAnAgentWholeWithItsRevision`                                                                                                                                               |
| `409 supervisor_in_use` com os nomes, e a medida                          | `SupervisorRemovalTest`, `WorkspaceAgentsResourceTest.refusesRemovingTheSupervisorAndCountsTheRefusal`                                                                                                                                                                      |
| Corrida remover x cadastrar                                               | `SupervisorRemovalTest.refusesARemovalThatRacesTheRegistrationOfAnAgent`, `ConcurrentEditTest.keepsTheSupervisorWhoGotAnAgentWhileBeingRemoved`, `DynamoAgentsTest.refusesASupervisorWhoLeftBeforeTheWrite`, `DynamoMembershipsTest.removesAMembershipOnlyIfItDidNotChange` |
| Outro workspace é 404; excluído nega tudo                                 | `AgentChangesTest.hidesTheAgentOfAnotherWorkspace`, `deniesEverythingInADeletedWorkspace`                                                                                                                                                                                   |
| Chave não bloqueia o cadastro e o mantém desligada                        | `AgentOperatorsTest`                                                                                                                                                                                                                                                        |
| Agente não é membro                                                       | `WorkspaceAgentsResourceTest.doesNotCountTheAgentAsAMember`; `/me` e resolução seguem lendo só o prefixo `MEMBER#`                                                                                                                                                          |
| 403 sem `workspace:manage`                                                | `PermissionMatrixTest` (7 linhas novas), `AgentChangesTest.showsTheFullRegistrationOnlyToWhoAdministers`                                                                                                                                                                    |
| Idempotência, `If-Match` (428, 412), `ETag`                               | `repeatsTheFirstAnswerForTheSameKey`, `ConcurrentEditTest`, `Dynamo*Test`                                                                                                                                                                                                   |
| Sem token é 401 nas rotas novas                                           | `AgentRoutesAuthenticationTest`                                                                                                                                                                                                                                             |
| Logs sem nome nem pessoa                                                  | `logsTheChangesOfAnAgentWithoutNameNorPerson`, `switchesTheAgentsOfTheWorkspace`                                                                                                                                                                                            |

## Decisões

| Questão                                 | Opções                                                                                                    | Escolhida e por quê                                                                                   | Fonte                                    |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ---------------------------------------- |
| Pacotes da lib                          | plana; camadas do núcleo                                                                                  | `domain/model`, `domain/port/out` e o adaptador no pacote da lib                                      | rule `services-java`, "Pacotes"          |
| Erro de nome repetido                   | `group_name_taken`; código novo `agent_name_taken`                                                        | trocado na segunda rodada por `agent_name_taken`, por decisão de quem orquestra                       | `contrato-agentes.md`, regra 1           |
| Corrida da supervisora                  | marca no item do vínculo; item à parte                                                                    | marca no vínculo, sem mudar a revisão do membro; a remoção confere a marca e responde 412             | técnica do papel atribuído (#327)        |
| Ordem na remoção                        | ler agentes antes ou depois do vínculo                                                                    | depois: a marca lida é anterior à lista, e o cadastro no meio é recusado                              | `RemoveMember`                           |
| Título do perfil                        | guardar no agente; ler do catálogo                                                                        | guardado, porque a versão é imutável                                                                  | ADR 0067                                 |
| Ordem do recorte                        | a do pedido; a do perfil                                                                                  | a do perfil, para a resposta ser estável                                                              | `AgentScope`                             |
| Limite das listas do pedido             | sem limite; 30 itens                                                                                      | 30, para recusar corpo abusivo na borda. **Não está no contrato**                                     | `AgentRequest`                           |
| Fornecedor inválido                     | enum no corpo; texto validado no domínio                                                                  | texto, para o 400 apontar o campo `provider`                                                          | `ModelProvider.fromCode`                 |
| Nome dos schemas aninhados              | `Profile`; `ProfileChoice` e `ProfileResponse`                                                            | os segundos, porque dois `Profile` colidiriam no OpenAPI                                              | `AgentRequest`, `AgentProfilesResponse`  |
| Asserção de `DynamoMembershipsTest`     | manter; atualizar                                                                                         | atualizada: a condição da remoção agora inclui a marca (mudança de comportamento pedida pela regra 6) | `removesAMembershipOnlyIfItDidNotChange` |
| Campo recusado no erro                  | devolver só a mensagem; `AccessError` com `field`                                                         | `field` no `AccessError`, que o `ErrorMapper` põe em `fields`                                         | formato de erro dos serviços             |
| Resposta da corrida remover x cadastrar | 409; 412                                                                                                  | 412, como registro mudado desde a leitura                                                             | contrato de revisão                      |
| `AgentAdmissions`                       | repetir a conferência nos dois casos de uso; classe compartilhada em `application/service`, sem `execute` | a classe. **Desvio da rule `services-java`** ("um caso de uso por classe"): conferir                  | `AgentAdmissions`                        |
| `/agent-profiles` e a conta desativada  | só `@Authenticated`; passar pelo `Caller`                                                                 | só `@Authenticated`, como `/permissions` (catálogo igual para todos). Quem está desativada ainda o lê | `PermissionsResource`, contrato          |
| 401 no OpenAPI                          | anotação de classe; o automático                                                                          | o automático, como os vizinhos                                                                        | `WorkspaceGroupsResource`                |

O passo de reprodução em `tmp/repro` do `construcao-comum.md` não se aplica: é recurso novo, sem defeito a reproduzir.

## Observabilidade

- `directory_agent_changed agentId change profile provider` e `directory_agent_operators_switched enabled` pelo `DirectoryLog`.
- A recusa `supervisor_in_use` entra em `RequestRefusals` e no `mdc.code` pelo caminho comum (teste acima).
- Nenhum painel em `infra/` nem guia lista os códigos de recusa: nada a acrescentar.

## Fora da minha lista ou não feito

- Sem `flociTest` para as transações de agente.
- A desativação da conta da supervisora entre a conferência e a gravação não é barrada; o contrato mantém a desativação sempre possível.

- O `@Startup` do catálogo só é provado por reflexão da anotação: prova fraca.
- Sem JSON inválido versionado: o caso é escrito pelo próprio teste.
- A condição da marca no DynamoDB só é conferida como texto nos testes; o smoke a exercita no Floci, mas não foi rodado.
- Os códigos `pending`, `inactive` e `absent` não são conferidos como texto, nem pelo REST; o ramo de vínculo ativo sem pessoa não tem teste.
- `Supervisions` é outra classe compartilhada em `application/service` sem `execute`, como o `AgentAdmissions`.
- `POST` e `PUT` leem a situação depois de gravar: se essa leitura falhar, a gravação já aconteceu, e a repetição com a mesma chave responde pelo recibo.
- `keyed.run(...).flatMap(...)` em `CreateAgent` e `UpdateAgent` perdeu o tipo do `return` como alvo; se o compilador reclamar da inferência, dar nome ao `Uni<Replayable<Agent>>`.
- Catálogo no build nativo: o `process` usa `quarkus.native.resources.includes`; a imagem do `access` é JVM (`Dockerfile`), então não precisou.
- `access-consumer`: nenhuma referência a `Membership`, `AccessError` ou `RemoveMember` em `consumer/src`.

## O que rodou

`check-idempotency`, `check-if-match`, `check-openapi-success`, `check-gateway-routes`, `check-instructions`, `check-floci-only`, `check-legacy-name` (todos ok), Biome (pelo `heavy-run`) e um roteiro próprio de imports faltando ou sem uso nos `.java` alterados (nada apontado). Nada de Gradle, `javac`, Docker ou git que grave.
