# GH-77: relatório de decisões

Relatório da issue [#77](https://github.com/mateusmacedo/process-platform/issues/77), "Limitar a concorrência das leituras de versões no CalledVersions", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-77-concorrencia-do-called-versions.md](./GH-77-concorrencia-do-called-versions.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Onde fica a constante do limite (21/12/2026, 20:36)

- **Questão**: o `CalledVersions` precisa do número do teto, e o `UsedConnections` já tem `CONCURRENCY = 4`.
- **Opções**: 1) constante própria do `CalledVersions`, com `WHY:` acima; ganha: segue a convenção em vigor, em que cada classe declara a sua (`IdentifyPerson`, `ListMyWorkspaces`, `ViewWorkspace`, `CardTrees`, `CopyCard`, `CancelWorkspaceRuns` e `UsedConnections`), e não acopla as duas classes; perde: o valor 4 fica repetido; 2) reusar `UsedConnections.CONCURRENCY`; ganha: um valor só; perde: acopla o `CalledVersions` a uma classe de outro assunto, cujo `WHY:` fala só de conexões; 3) extrair uma constante comum do `process-core`; ganha: valor único e nome neutro; perde: abstração nova para dois usos, sem precedente no repositório.
- **Escolhida**: 1.
- **Por quê**: "o mesmo limite" da issue fixa o valor (4), e não o símbolo; o teste lê `CalledVersions.CONCURRENCY`, então trocar a origem do número depois muda só a declaração.
- **Fonte**: issue #77; `UsedConnections.java:21-28`; mapa da issue (decisão 1); nenhuma rule escrita cobre o caso, é escolha local.

### Como o teste segura as leituras (21/12/2026, 20:36)

- **Questão**: o teste precisa deixar as leituras pendentes para contar quantas estão abertas, como o `UsedConnectionsTest` faz com o `HeldConnections`.
- **Opções**: 1) extrair um helper `HeldReads` e usá-lo também no `UsedConnectionsTest`; ganha: sem bloco quase igual em dois arquivos; perde: mexe num teste existente, fora do pedido; 2) um `HeldVersions` dentro do `CalledVersionsTest`, sem tocar o `UsedConnectionsTest`; ganha: diff mínimo; perde: cerca de 30 linhas parecidas com as do `HeldConnections`; 3) helper novo usado só pelo `CalledVersionsTest`; ganha: não toca teste existente; perde: arquivo novo para um uso, e a semelhança com o `HeldConnections` continua.
- **Escolhida**: 2.
- **Por quê**: as instruções de quem orquestrou a entrega de quem orquestra (apoiado na crítica do mapa) pede a opção de menor diff, sem mexer no `UsedConnectionsTest`; o risco de duplicação que a opção 1 evitaria não existe, porque o `sonar-project.properties` deixa `**/src/test/**` fora da análise (`sonar.exclusions`, linha 20) e o `HeldVersions` ainda difere do `HeldConnections` (cancelamento, falha da primeira).
- **Fonte**: instruções de quem orquestrou a entrega da tarefa; crítica do mapa (seção 3, último parágrafo); `sonar-project.properties:14,20`; `UsedConnectionsTest.java:25-50`.

### Trocar as duas linhas ou extrair a leitura em lote (21/12/2026, 20:36)

- **Questão**: as duas leituras repetem `reads` e `Uni.join().all(reads).andFailFast()`; o teto pode entrar nas duas linhas ou num método comum.
- **Opções**: 1) trocar as duas linhas por `Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()`; ganha: diff mínimo, igual ao `UsedConnections`; perde: o teto aparece em dois pontos; 2) extrair um método `readAll(...)` que monta as leituras e junta; ganha: um ponto só para o teto; perde: refatoração do que o pedido não cita, e o `deeper` e o `of` usam resultados diferentes sobre a mesma lista.
- **Escolhida**: 1.
- **Por quê**: o escopo da issue é aplicar o limite nas duas leituras, e o teste cobre as duas, então um desvio entre elas falha; a extração fica como possibilidade, não como entrega. A linha do `deeper` passa de 80 colunas com o `.flatMap(...)`, e o `spotlessApply` desce o `flatMap` para a linha seguinte e reindenta o corpo da lambda (8 linhas a mais no diff, sem mudança de lógica).
- **Fonte**: issue #77 (escopo); mapa da issue (item 1); `CalledVersions.java:40,64`.

### Como o teste prova o fail-fast (21/12/2026, 20:40)

- **Questão**: "a primeira falha continua encerrando a leitura" pede mais do que ver a falha chegar ao assinante.
- **Opções**: 1) só conferir que o assinante recebe a falha; ganha: simples; perde: passa também com a leitura sem fail-fast, que espera todas e junta as falhas; 2) conferir a mesma exceção (não uma `CompositeException`), nenhum item emitido, `reads == CONCURRENCY` (as outras 46 nunca começaram) e as 3 leituras abertas canceladas; ganha: prova o fail-fast e guarda o limite na falha; perde: o `HeldVersions` conta cancelamentos.
- **Escolhida**: 2.
- **Por quê**: o cancelamento é o que distingue `andFailFast` de `andCollectFailures`; no Mutiny 3.3.0, o `DefaultUniEmitter` chama o `onTermination` no cancelamento, mas também depois do `complete` (o `onItem` do assinante roda antes do `terminate`), então o `HeldVersions` tira a leitura da fila pendente antes de completá-la e só conta como cancelada a que o `onTermination` ainda encontra na fila; e decrementa as abertas antes de completar, para a leitura seguinte, assinada dentro do `complete`, não inflar o máximo.
- **Fonte**: `UniJoinAll.java` (`onFailure`, modo `FAIL_FAST`, e `trySubscribe`) e `DefaultUniEmitter.java` (`complete`, `terminate` e `cancel`) do Mutiny 3.3.0, lidos no `mutiny-3.3.0-sources.jar` do cache do Gradle; `UniEmitter.onTermination` (Javadoc).

### Teste parametrizado ou métodos separados (21/12/2026, 20:40)

- **Questão**: o limite e a falha valem para `of` e `ofAllLevels`, quatro casos com o mesmo corpo.
- **Opções**: 1) `@ParameterizedTest` com `@MethodSource` de `Named` (uma leitura por nome); ganha: um corpo por comportamento, e o nome da leitura aparece no relatório do teste; perde: o `Named` e uma interface pequena para as duas assinaturas; 2) `@ParameterizedTest` com um enum privado e `@EnumSource`; ganha: sem `Named`; perde: um enum com corpo por constante só para escolher o método; 3) quatro métodos `@Test`; ganha: sem indireção; perde: dois pares de corpos iguais.
- **Escolhida**: 1.
- **Por quê**: a rule `services-java` pede um comportamento por teste, e os dois métodos têm a mesma assinatura (`Versions`, `WorkspaceId`, `Graph`); o `@MethodSource` já é o padrão do repositório para argumento que não cabe em texto (os testes do `run` e do `board`), e os `@CsvSource` do `process-core` só passam texto.
- **Fonte**: `.agents/rules/services-java.md` (Testes); `CommandsPermissionTest.java:69-70`, `PermissionMatrixTest.java:129` e `ErrorMapperTest.java:99` do `run`; `FieldRulesTest.java:29-30` do `process-core`.

### Escopo cortado: o teste de falha do UsedConnections (21/12/2026, 20:36)

- **Questão**: o `UsedConnections` também não tem teste de `andFailFast`.
- **Opções**: 1) incluir na entrega; perde: mexe no `UsedConnectionsTest`, que as instruções de quem orquestrou a entrega manda não tocar, e a issue trata só do `CalledVersions`; 2) reportar como achado do Escoteiro.
- **Escolhida**: 2.
- **Por quê**: o `AGENTS.md` da raiz manda reportar, e não incluir, a melhoria encontrada pelo caminho.
- **Fonte**: mapa da issue (risco 5); `AGENTS.md` da raiz ("Precedência e escopo").

### Como validar (21/12/2026, 20:40)

- **Questão**: a regra pede uma validação por agente, no fim, e o teste novo deveria falhar antes da mudança; e quais testes entram.
- **Opções**: 1) uma rodada só, no fim, com `spotlessApply` e os testes das classes que mudaram mais os dois que passam pelo `CalledVersions` (`SimulateProcessTest`, pelo `ofAllLevels`, e `AnalysisTest`, pelo `of`, na validação com subprocesso); ganha: cumpre a regra e confere os chamadores existentes; perde: não há execução do `CalledVersionsTest` contra o código sem o teto; 2) uma rodada antes da mudança para ver o teste vermelho, e outra depois; perde: duas rodadas de Gradle e a regra de uma por agente; 3) incluir também o `UsedConnectionsTest` e o `PublicationTest`, como o mapa sugeria; perde: o `UsedConnectionsTest` não muda nesta entrega, e o `PublicationTest` não tem subprocesso.
- **Escolhida**: 1; a falha do teste sem o teto sai da leitura do código: sem `usingConcurrencyOf`, o `UniJoinAll` assina as 50 leituras de uma vez (`concurrency == -1` em `triggerSubscriptions`) e o `mostOpen` seria 50.
- **Por quê**: a rule `agent-orchestration` limita o agente a uma validação, uma única vez, só dos arquivos que mudou; a esteira inteira é de quem orquestra; o `grep` de `CalledProcess` e `SUBPROCESS` nos testes do `process-core` mostra os chamadores do `CalledVersions` que valem como regressão.
- **Fonte**: rule `agent-orchestration` (Validação); instruções de quem orquestrou a entrega da tarefa; `UniJoinAll.java`; `AnalysisTest.java:45` e `SimulateProcessTest.java:76-80`; conselho do revisor sobre tirar o `UsedConnectionsTest` do comando.
- **Resultado** (21/12/2026, 20:46): `./gradlew --no-daemon --max-workers=2 :process-core:spotlessApply :process-core:test --tests "*CalledVersionsTest" --tests "*SimulateProcessTest" --tests "*AnalysisTest"`, pela trava e pelo `heavy-run`: `BUILD SUCCESSFUL` em 21 s; `CalledVersionsTest` 4 testes, `SimulateProcessTest` 10 e `AnalysisTest` 7, sem falha. No mesmo comando, `pnpm exec biome format --write` nos dois documentos: "No fixes applied".

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
