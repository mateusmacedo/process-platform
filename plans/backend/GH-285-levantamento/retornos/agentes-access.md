# Retorno: cadastro de agentes no `access` (#286, passos 1.3, 1.4 e 1.7)

Estado: código, testes, OpenAPI e documentação escritos. **Nada foi compilado nem executado em Java.**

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
| Nome único                                                                | `AgentRegistrationTest.refusesTheNameOfAnotherAgentIgnoringCase`, `DynamoAgentsTest.refusesANameAlreadyReserved` e `refusesTheNameTakenByTheRename`                                                                                                                         |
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

| Questão                                 | Opções                                                                                                    | Escolhida e por quê                                                                                                         | Fonte                                    |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------- |
| Pacotes da lib                          | plana; camadas do núcleo                                                                                  | `domain/model`, `domain/port/out` e o adaptador no pacote da lib                                                            | rule `services-java`, "Pacotes"          |
| Erro de nome repetido                   | `group_name_taken`; código novo `agent_name_taken`                                                        | `group_name_taken`, porque o contrato pede o mesmo erro do agrupamento. **Conferir com o painel**: a mensagem é a de agente | `contrato-agentes.md`, regra 1           |
| Corrida da supervisora                  | marca no item do vínculo; item à parte                                                                    | marca no vínculo, sem mudar a revisão do membro; a remoção confere a marca e responde 412                                   | técnica do papel atribuído (#327)        |
| Ordem na remoção                        | ler agentes antes ou depois do vínculo                                                                    | depois: a marca lida é anterior à lista, e o cadastro no meio é recusado                                                    | `RemoveMember`                           |
| Título do perfil                        | guardar no agente; ler do catálogo                                                                        | guardado, porque a versão é imutável                                                                                        | ADR 0067                                 |
| Ordem do recorte                        | a do pedido; a do perfil                                                                                  | a do perfil, para a resposta ser estável                                                                                    | `AgentScope`                             |
| Limite das listas do pedido             | sem limite; 30 itens                                                                                      | 30, para recusar corpo abusivo na borda. **Não está no contrato**                                                           | `AgentRequest`                           |
| Fornecedor inválido                     | enum no corpo; texto validado no domínio                                                                  | texto, para o 400 apontar o campo `provider`                                                                                | `ModelProvider.fromCode`                 |
| Nome dos schemas aninhados              | `Profile`; `ProfileChoice` e `ProfileResponse`                                                            | os segundos, porque dois `Profile` colidiriam no OpenAPI                                                                    | `AgentRequest`, `AgentProfilesResponse`  |
| Asserção de `DynamoMembershipsTest`     | manter; atualizar                                                                                         | atualizada: a condição da remoção agora inclui a marca (mudança de comportamento pedida pela regra 6)                       | `removesAMembershipOnlyIfItDidNotChange` |
| Campo recusado no erro                  | devolver só a mensagem; `AccessError` com `field`                                                         | `field` no `AccessError`, que o `ErrorMapper` põe em `fields`                                                               | formato de erro dos serviços             |
| Resposta da corrida remover x cadastrar | 409; 412                                                                                                  | 412, como registro mudado desde a leitura                                                                                   | contrato de revisão                      |
| `AgentAdmissions`                       | repetir a conferência nos dois casos de uso; classe compartilhada em `application/service`, sem `execute` | a classe. **Desvio da rule `services-java`** ("um caso de uso por classe"): conferir                                        | `AgentAdmissions`                        |
| `/agent-profiles` e a conta desativada  | só `@Authenticated`; passar pelo `Caller`                                                                 | só `@Authenticated`, como `/permissions` (catálogo igual para todos). Quem está desativada ainda o lê                       | `PermissionsResource`, contrato          |
| 401 no OpenAPI                          | anotação de classe; o automático                                                                          | o automático, como os vizinhos                                                                                              | `WorkspaceGroupsResource`                |

O passo de reprodução em `tmp/repro` do `construcao-comum.md` não se aplica: é recurso novo, sem defeito a reproduzir.

## Observabilidade

- `directory_agent_changed agentId change profile provider` e `directory_agent_operators_switched enabled` pelo `DirectoryLog`.
- A recusa `supervisor_in_use` entra em `RequestRefusals` e no `mdc.code` pelo caminho comum (teste acima).
- Nenhum painel em `infra/` nem guia lista os códigos de recusa: nada a acrescentar.

## Fora da minha lista ou não feito

- `docs/guides/permissoes-por-rota.md` tem a tabela rota x permissão e não recebeu as 7 operações novas: está fora da minha lista.
- Os smokes do `access` (`scripts/`) seguem sem `If-Match` (apontado na rodada anterior) e não cobrem as rotas de agente.
- Sem `flociTest` para as transações de agente.
- Sem caso de JSON inválido no catálogo de teste (o Biome recusaria o arquivo): os ramos de `IOException` ficam descobertos.
- A desativação da conta da supervisora entre a conferência e a gravação não é barrada; o contrato mantém a desativação sempre possível.

- O `@Startup` do catálogo só é provado por reflexão da anotação: prova fraca.
- Ramos sem teste, atenção na cobertura: ação desconhecida em `AgentItem` e em `ReceiptImages`; marca recusada no `replace`; renomear para nome já tomado, no núcleo.
- A condição da marca no DynamoDB só é conferida como texto: ninguém a avalia sem o Floci.
- Catálogo no build nativo: o `process` usa `quarkus.native.resources.includes`; a imagem do `access` é JVM (`Dockerfile`), então não precisou.
- `access-consumer`: nenhuma referência a `Membership`, `AccessError` ou `RemoveMember` em `consumer/src`.

## O que rodou

`check-idempotency`, `check-if-match`, `check-openapi-success`, `check-gateway-routes`, `check-instructions`, `check-floci-only`, `check-legacy-name` (todos ok), Biome (pelo `heavy-run`) e um roteiro próprio de imports faltando ou sem uso nos `.java` alterados (nada apontado). Nada de Gradle, `javac`, Docker ou git que grave.
