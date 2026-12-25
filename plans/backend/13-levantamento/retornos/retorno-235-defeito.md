# Retorno do agente `defeito-235`

Situação: FINAL

Pedido: [defeito-235.md](../pedidos/defeito-235.md). As duas tarefas estão escritas. **Nada foi compilado, formatado nem testado**: o pedido proíbe. Rodei só as três checagens de texto (`check-instructions`, `check-floci-only` e `check-legacy-name`) e o `git diff --check`, todos sem achado.

Abreviações: `engine/` é `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`, e `engine-test/` é a mesma pasta em `src/test`.

## Tarefa 1: issue #235

### O enum da causa

Lido com `javap` em `temporal-serviceclient-1.42.0.jar` (cache do Gradle), classe `io.temporal.api.enums.v1.SignalExternalWorkflowExecutionFailedCause`. Os quatro primeiros têm o prefixo `SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_`:

| Valor                                   | Número          | O outro workflow encerrou ou não existe?           |
| --------------------------------------- | --------------- | -------------------------------------------------- |
| `UNSPECIFIED`                           | 0               | Não diz                                            |
| `EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND` | 1               | Sim                                                |
| `NAMESPACE_NOT_FOUND`                   | 2               | Não                                                |
| `SIGNAL_COUNT_LIMIT_EXCEEDED`           | 3               | Não: o destino está aberto e recebeu sinais demais |
| `UNRECOGNIZED`                          | sem número fixo | Não diz                                            |

O tipo da falha é o nome da causa: `SignalExternalStateMachine.notifyFailed`, no fonte do `temporal-sdk` 1.42.0, faz `setType(attributes.getCause().name())`. O stub da filha (`ChildWorkflowStubImpl`) e o externo mandam o sinal pelo mesmo `signalExternalWorkflow`, então os dois casos recebem a mesma falha.

### O que mudou em cada método

- `engine/ExchangedEvents.java:105`, `delivered(Runnable)`, novo: manda o sinal; devolve `false` só na causa de workflow não encontrado (`:29`, `CLOSED_WORKFLOW`) e relança qualquer outra falha. Substitui o `isSignalRefusal`.
- `engine/ExchangedEvents.java:93`, `tell` (as escalações): usa o `delivered`. Continua parando na primeira recusa, com as mesmas linha e medida.
- `engine/InterpreterWorkflow.java:1247`, `tellMotherPaused`, e `:1259`, `signalChildren`: usam o `delivered` no lugar do `catch (SignalExternalWorkflowException ...)`. As linhas de log (`:1248` e `:1260`) não mudaram. O import da exceção saiu.

### Decisões

1. **Quais causas contam como encerrado.** Opções: (a) manter o prefixo; (b) só a de não encontrado. Escolhida: (b). Por quê: duas causas do enum não significam encerrado, e o pedido manda estreitar nesse caso. Fonte: tabela acima.
   - **Efeito a conhecer**: vale também para as escalações. Se a mãe estourar o limite de sinais, a filha agora falha; antes, registrava "Mãe já encerrada", o que não era verdade.
2. **Onde fica a conferência.** Opções: (a) um predicado, com `catch` e relançamento nos três lugares; (b) um envio único que devolve se houve quem recebesse; (c) levar também os dois avisos para o `ExchangedEvents`. Escolhida: (b). Por quê: o relançamento fica num lugar só e se prova por teste de unidade; na (a), os ramos de relançamento do workflow ficariam sem teste. A (c) moveria mais código sem ganho, e pausa não é evento do processo, que é o assunto daquela classe.
3. **Texto fixo ou o enum.** Opções: (a) o nome em texto; (b) `.name()` da constante. Escolhida: (b). Por quê: é o que o SDK faz, e o compilador confere o nome. O workflow já importa enums desse pacote (`ParentClosePolicy`).
4. **Pausa ou retomada no teste da mãe.** Opções: (a) pausa; (b) retomada, com duas filhas. Escolhida: (b). Por quê: a mãe grava o estado antes de mandar a retomada, e segurar essa gravação põe o fim da filha exatamente entre o pedido e o sinal, sem corrida. O método é o mesmo para os dois sinais.

O **cancelamento não passa por `signalChildren`**: ele vai pelo escopo da filha (`child.scope().cancel()`), e `signalChildren` só é chamado na pausa e na retomada. Por isso não há teste de cancelamento, embora o pedido e a issue o citem.

### Testes novos

| Teste                                                                                                         | O que prova                                                                                                                             |
| ------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| `engine-test/InterpreterWorkflowChildrenTest.java:372` `theChildPausesAndGoesOnWhenTheMotherHasAlreadyClosed` | Com a mãe encerrada, a filha pausa, retoma e conclui; a linha sai uma vez, com o texto exato, e o replay do histórico dela não a repete |
| `:402` `theMotherResumesTheOtherChildWhenTheFirstHasAlreadyClosed`                                            | Com a primeira filha encerrada, a mãe registra a linha, retoma a segunda e recebe o fim dela; o replay não repete a linha               |
| `engine-test/ExchangedEventsTest.java:89` `theSignalIsSentOnceAndIsDelivered`                                 | O sinal aceito é mandado uma vez                                                                                                        |
| `:97` `theRunThatHasClosedDoesNotReceiveTheSignal`                                                            | A causa de não encontrado vira `false`                                                                                                  |
| `:104` `anotherCauseOfTheRefusedSignalIsThrownAgain`                                                          | Todas as outras causas do enum são relançadas, a mesma instância                                                                        |
| `:111` `anotherApplicationFailureIsThrownAgain`                                                               | Falha de aplicação de outro tipo é relançada                                                                                            |

Ponto frágil do segundo teste: no servidor de teste 1.42.0, encerrar a filha com `terminate` não avisa a mãe (não há método para isso em `TestWorkflowMutableState`). Se uma versão futura avisar, a mãe projetará antes o incidente da primeira filha, e a asserção do `ChildClosed` da segunda precisará pular essa projeção.

### Histórico gravado

Pela leitura, não muda: os mesmos sinais, na mesma ordem, e nenhuma atividade, temporizador ou `getVersion` tocado. Nenhum arquivo de `histories/` foi alterado. Os testes de replay não foram rodados.

A issue e o pedido dizem que outra falha "derruba a tarefa do workflow". Pelo SDK (`WorkflowExecutionHandler.applyWorkflowFailurePolicyAndRethrow`), uma `ApplicationFailure` não tratada encerra a **execução** como falha, e não só a tarefa. Já era assim, e não mudei.

### Dependências do `InterpreterWorkflow` (`java:S6539`)

Nenhuma declaração com tipo do pacote entrou ou saiu: as duas novidades são chamadas estáticas ao `ExchangedEvents`, que já é tipo de campo (`:335`). O número deve continuar em 20. Não reproduzi esse 20: minha contagem por expressão regular é aproximada e deu 22 antes e depois, com o mesmo conjunto de tipos. Quem confirma é o Sonar.

### Documentação

README do `run` e do worker, ADR 0043 e ADR 0057: nenhum afirma o tipo da exceção. Não mexi.

## Tarefa 2: requisito 11:11-009

**O teste não mostrou falta no código, pela leitura.** A leitura (`DeclarationReader.java:131-163`) e a gravação (`DeclarationWriter.java:114`) tratam a documentação e as extensões nos três tipos (erro, escalação e sinal), na definição contida e na reutilizável. Se algum teste abaixo falhar ao rodar, a linha do requisito tem de voltar aos parciais.

- Arquivo novo, `packages/process-document/src/test/java/dev/processplatform/process/document/GraphDocumentEventDefinitionTest.java`, com quatro testes, cada um nos três tipos: leitura da contida (`:60`), leitura da reutilizável (`:76`), ida e volta do documento (`:93`) e gravação num documento novo, sem o original para copiar (`:104`).
- `definitions-dialog.spec.tsx`: o teste que já existia preenchia a documentação e não conferia; agora confere (`:353`). Um teste novo (`:361`) mostra e muda a documentação sem perder as extensões.

**Decisão**: arquivo próprio ou casos no `GraphDocumentDeclarationTest`. Escolhido o arquivo próprio, porque o requisito vale para todos os tipos e o documento daquele teste só tem erro; e outras linhas da lista citam linhas dele, que se deslocariam.

**Lista**: a linha foi para os atendidos. Contagens: 103 ausentes, 57 parciais e 39 atendidos, conferidas contando as linhas. O cabeçalho dizia "outros 21 parciais, 11 vindos de ausentes"; passou a 20 e 10, porque este requisito era ausente no levantamento (commit `c414030c`).

## Para quem orquestra

1. **Validar**: `spotlessApply`, compilação e testes de `run-worker` e `process-document`; Biome e o spec do painel.
2. **Citações de linha que a mudança deslocou**, em arquivos ou linhas fora do que eu podia editar:
   - `plans/backend/13-requisitos/mensagens-sinais-erros.md`, citações do `InterpreterWorkflow.java`: 02:02-137 e 07:07-233, de 2077 para 2072; 10:10-014, de 1817 para 1812 e de 1802 para 1797; 10:10-160, de 1817 para 1812; 10:10-163, de 1802 para 1797.
   - `docs/guides/observabilidade-de-recurso-novo.md`: linha 75, de 318 para 317; linha 419, de 1249 para 1247 e de 1263 para 1259, com o trecho citado também mudado; linha 429, de 1251 para 1248 e de 1265 para 1260; linha 430, de 1226 para 1225; linha 431, de 1182 para 1181.
3. **Já desatualizadas antes desta mudança**, no mesmo guia (linha do guia: citada, linha certa agora): 285: 862, 860 e 1745, 1667; 286 e 430: 2212, 2135; 305: 1979, 1901; 310 e 383: 2118, 2040; 383: 1893, 1815, 909, 907 e 2250, 2173; 541: 624, 622 e 631, 629.

## Não conferido

- Compilação, formatação, testes, replay, cobertura e Sonar.
- O comportamento no servidor real do Temporal: li o SDK e o servidor de teste, não o servidor.
- O painel mantém os dois campos ao ler o rascunho (`model/draft-declarations.ts`, `readDefinition` sobre `readBase`), mas não há teste disso para definição de evento: o spec fica em `model/`, fora dos arquivos permitidos.

## Arquivos

- **run-worker**: `engine/ExchangedEvents.java`, `engine/InterpreterWorkflow.java`, `engine-test/ExchangedEventsTest.java` e `engine-test/InterpreterWorkflowChildrenTest.java`.
- **process-document**: `GraphDocumentEventDefinitionTest.java` (novo).
- **backoffice**: `src/app/(painel)/processos/definitions/definitions-dialog.spec.tsx`.
- **Planos**: `plans/backend/13-requisitos/mensagens-sinais-erros.md` e este retorno.

`plans/backend/13-catalogo-de-nos-bpmn.md` e `plans/backend/13-relatorio-de-decisoes.md` aparecem alterados na worktree, mas não por mim.
