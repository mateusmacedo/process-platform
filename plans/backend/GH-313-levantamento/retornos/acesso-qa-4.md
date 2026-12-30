# Retorno do qa: desativação repetida sem permissão e `AccessPeople` (pedido 4)

Nada foi compilado, formatado nem rodado. As cores abaixo saem da leitura do código.

## Testes

Caminhos sob `apps/backend/`.

### `access-core`: `RevokedPermissionReplayTest`

| Teste                                                        | Hoje  | Por quê                                                            |
| ------------------------------------------------------------ | ----- | ------------------------------------------------------------------ |
| `leavesTheProviderAloneForWhoNoLongerAdministersThePlatform` | verde | `DeactivatePerson.reapplied` sai antes sem `platformAdmin`         |
| `theLostRaceAlsoLeavesTheProviderAlone`                      | verde | a releitura do recibo devolve a repetição, e `reapplied` sai antes |
| `repeatsTheUpdatedRoleThatSomeoneElseDeleted`                | verde | a repetição confere só a permissão e devolve a resposta guardada   |

### `access`: `adapters/in/rest/SkippedProviderStepsLogTest` (novo)

| Teste                                          | Hoje     | Por quê                                                       |
| ---------------------------------------------- | -------- | ------------------------------------------------------------- |
| `logsTheSkippedStepsWithoutNamingAnyone`       | vermelho | não há linha própria do passo pulado                          |
| `doesNotLogSkippedStepsForWhoStillAdministers` | verde    | nenhuma linha tem `operation=deactivate_person` com `reason=` |

A linha que o teste espera tem `operation=deactivate_person` e `reason=`, sem nome, `@`, `personId` nem `sub-`. O texto do começo é livre. Para repetir sem a administração, o teste troca a identidade pelo `TestIdentityAssociation` (mesmo principal, sem papéis).

### `board` e `task`: `AccessPeople` (entrada 59)

| Teste                                                                                            | Hoje             | Esperado                                                                            |
| ------------------------------------------------------------------------------------------------ | ---------------- | ----------------------------------------------------------------------------------- |
| `board` `CardAssigneeAccessFailureTest.answersUnavailableWhenTheMembershipCannotBeAsked` (novo)  | vermelho (`500`) | `503 access_unavailable`, 2 perguntas, uma medida `AccessUnavailable`, nada gravado |
| `board` `…answersUnauthenticatedWhenTheAccessRefusesTheSession`                                  | vermelho (`500`) | `401 unauthenticated`, 1 pergunta, nada gravado                                     |
| `task` `TaskAssignmentAccessFailureTest.answersUnavailableWhenTheMembershipCannotBeAsked` (novo) | vermelho (`500`) | `503 access_unavailable`, 2 perguntas, uma medida                                   |
| `task` `…answersUnauthenticatedWhenTheAccessRefusesTheSession`                                   | vermelho (`500`) | `401 unauthenticated`, 1 pergunta                                                   |
| `task` `AccessFailureRoutesTest`, cenário `refused-unreadable` (novo)                            | vermelho (`500`) | `403 forbidden`, 1 pergunta                                                         |

### Testes antigos que fixavam o `500`

| Teste                                                               | Mudança                                                                                                                            | Hoje     |
| ------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- | -------- |
| `AccessPeopleTest` do `board` e do `task`: as duas falhas com causa | a falha não pode ser `IllegalStateException`; a causa continua exigida; um deles passou a `keepsAFailureWithoutResponseAsTheCause` | vermelho |
| `CardAssigneeResourceTest.answersUnavailableWhenTheAccessFails`     | `500 internal` para `503 access_unavailable`                                                                                       | vermelho |
| `BoardsResourceTest.answersUnavailableWhenTheAccessDoesNotAnswer`   | idem                                                                                                                               | vermelho |
| `MyTasksResourceTest.answersUnavailableWhenTheAccessFails`          | idem                                                                                                                               | vermelho |

Estes três de rota não apareciam na rodada do pedido 3; o comando abaixo os inclui.

## Comando para rodar

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon --continue \
  :access-core:test --tests "*RevokedPermissionReplayTest" \
  :access:test --tests "*SkippedProviderStepsLogTest" \
  :board:test --tests "*CardAssignee*Test" --tests "*AccessPeopleTest" --tests "*BoardsResourceTest" \
  :task:test --tests "*TaskAssignmentAccessFailureTest" --tests "*AccessFailureRoutesTest" --tests "*AccessPeopleTest" --tests "*MyTasksResourceTest"'
```

## Troca de código que derruba cada proteção

Nenhuma sabotagem foi aplicada.

| Troca                                                          | Quem cai                                                     |
| -------------------------------------------------------------- | ------------------------------------------------------------ |
| tirar `!actor.platformAdmin()` de `DeactivatePerson.reapplied` | os dois testes do provedor                                   |
| repetição exigir também que o alvo exista                      | `repeatsTheUpdatedRoleThatSomeoneElseDeleted`                |
| registrar a linha em toda repetição                            | `doesNotLogSkippedStepsForWhoStillAdministers`               |
| pôr pessoa ou nome na linha                                    | `logsTheSkippedStepsWithoutNamingAnyone`                     |
| `AccessPeople` sem `translated`                                | os testes de atribuição e `AccessPeopleTest`                 |
| traduzir antes do `recoverWithNull` do `404`                   | os testes de quem não participa, já existentes (não rodados) |
| `403` ilegível virar `503`                                     | cenário `refused-unreadable`                                 |

## Decisões

| Questão                               | Opções                                                                                     | Escolhida | Por quê                                                                                           | Fonte                                                         |
| ------------------------------------- | ------------------------------------------------------------------------------------------ | --------- | ------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| Repetir sem a administração pela REST | (a) trocar a identidade do teste; (b) dois métodos com estado partilhado; (c) só no núcleo | a         | o pedido manda provar pela REST, e (b) depende da ordem                                           | `pedidos/acesso-qa-4.md`; `TestIdentityAssociation` (`javap`) |
| Texto da linha do passo pulado        | (a) texto exato; (b) `operation=` e `reason=`                                              | b         | a entrada 58 não fixa o texto                                                                     | entrada 58                                                    |
| Onde pôr os testes de atribuição      | (a) nos arquivos existentes; (b) arquivos novos                                            | b         | uma rodada do Gradle estava na fila                                                               | mensagem do orquestrador                                      |
| Log e medida no `AccessPeople`        | (a) só status; (b) status e medida                                                         | b         | a indisponibilidade é a mesma da seção 6; a linha de log já é cobrada nas rotas do `AccessGrants` | `desenho-acesso.md`, seção 6                                  |
| Três testes de rota que exigiam `500` | (a) deixar quebrar; (b) ajustar                                                            | b         | fixavam o comportamento que a entrada 59 remove                                                   | entrada 59                                                    |
