# GH-93: relatório de decisões

Relatório da issue [#93](https://github.com/mateusmacedo/process-platform/issues/93), "Trocar as APIs depreciadas do Java pelos equivalentes sem mudar o comportamento", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-93-apis-depreciadas.md](./GH-93-apis-depreciadas.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                 | Escolha                                                                                                                                                                                           |
| ---------------- | ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                             | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                        |
| 21/12/2026 16:58 | 14 arquivos Java trocam API depreciada junto do formato | Separar numa issue própria, com os equivalentes corretos. Opções: 1) separar (recomendada); 2) corrigir e levar junto na #92; 3) commitar como está, com o `DynamoAutomations` apagando atributos |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                   | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 1, com #75, #76, #77, #87 e #86                                               |

## Escolhidas pelo caminho recomendado

### O equivalente do `ignoreNulls(true)` (21/12/2026, 18:10)

- **Questão**: o `DynamoPeople` foi para `SCALAR_ONLY`, e o `DynamoAutomations` perdeu a opção.
- **Opções**: 1) `MAPS_ONLY` nos dois; ganha: o comportamento da `main`, que o próprio SDK declara equivalente; 2) manter o `SCALAR_ONLY` no `DynamoPeople`; perde: o SDK monta a atualização por caminho aninhado e recusa quando o mapa ainda não existe no item; 3) deixar o `DynamoAutomations` sem a opção; perde: o avanço do disparo apaga os atributos da automação.
- **Escolhida**: 1.
- **Por quê**: O `MAPS_ONLY` mantém o comportamento da `main`, que o próprio SDK declara equivalente, enquanto o `SCALAR_ONLY` no `DynamoPeople` é recusado quando o mapa ainda não existe no item e deixar o `DynamoAutomations` sem a opção apagaria os atributos da automação.
- **Fonte**: o javadoc de `IgnoreNullsMode` e de `UpdateItemEnhancedRequest.Builder.ignoreNulls` no `dynamodb-enhanced` 2.54.13.

### O prazo da conferência de saúde do Temporal (21/12/2026, 18:10)

- **Questão**: o mantenedor tirou o `setHealthCheckTimeout(2 s)`, depreciado, e o `WHY` que dizia que ele mantinha o `/health` rápido.
- **Opções**: 1) aceitar a remoção, sem substituto; ganha: o comportamento é o da `main`, porque o `healthCheck()` da prontidão usa o `healthCheckAttemptTimeout` (5 s por padrão), e o valor tirado só valia para o `newConnectedServiceStubs`, que o worker não usa; 2) o `newConnectedServiceStubs` com prazo, como o SDK indica; perde: a conexão deixa de ser preguiçosa, e o worker não sobe com o Temporal fora do ar (o `NOTE` da classe); 3) pôr um prazo de 2 s na prontidão; perde: muda o comportamento, fora do escopo desta issue.
- **Escolhida**: 1. O prazo de 2 s que o `WHY` prometia nunca valeu; fica como achado.
- **Por quê**: O comportamento é o da `main`, porque o `healthCheck()` da prontidão usa o `healthCheckAttemptTimeout` e o valor tirado só valia para o `newConnectedServiceStubs`, que o worker não usa, enquanto as outras opções tirariam a conexão preguiçosa ou mudariam o comportamento, fora do escopo.
- **Fonte**: `ChannelManager.java:335` e `ServiceStubsOptions.java:943` do `temporal-serviceclient` 1.42.0, e o `TemporalReadiness`.

### O stubbing do `OutboxFactsTest` (22/12/2026, 00:08)

- **Questão**: na esteira do PR do lote, o `OutboxFactsTest.goesOnWhenTheAdmissionIsDisputedOrApplied` falhou. A troca do mantenedor chamava `thenReturn` três vezes sobre o mesmo `OngoingStubbing`, e no Mockito cada chamada solta substitui a resposta anterior, em vez de enfileirá-la.
- **Opções**: 1) encadear as três respostas (`when(...).thenReturn(a).thenReturn(b).thenReturn(c)`); ganha: a sequência do teste original, sem o varargs genérico que a troca queria evitar; 2) voltar ao `thenReturn(a, b, c)`; perde: o aviso de varargs genérico volta.
- **Escolhida**: 1. As outras cinco trocas de stubbing da issue já encadeiam ou reatribuem o resultado (`stubbing = stubbing.thenReturn(...)`).
- **Por quê**: Encadear as três respostas mantém a sequência do teste original sem o varargs genérico que a troca queria evitar, enquanto voltar ao `thenReturn(a, b, c)` traria o aviso de volta.
- **Fonte**: a saída do `board-consumer:test` e o `OutboxFactsTest` rodado sozinho (11 testes) depois da correção.

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
