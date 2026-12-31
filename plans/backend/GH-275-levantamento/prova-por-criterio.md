# GH-275: prova por critério de aceite

Cada critério das issues #275 a #282, com a prova que existe e o que falta. Levantado em 31/12/2026 sobre a `main` com o PR #378: 73 critérios, 58 provados, 9 em parte e 6 sem prova, já com as provas da #379 e da #383.

**Provado** quer dizer que os testes ou os registros citados cobrem o critério inteiro. Teste com serviço simulado não conta como conferência no ambiente. Cada prova traz o arquivo e um trecho literal dele, conferido por programa.

O que falta se divide em: **tela** (conferência no ambiente local, com registro escrito), **chamada paga** (fornecedor real), **mantenedor** (decisão ou pessoa), **teste** e **código** (trabalho da #379).

## Resumo

| Critério                                                                                                               | Situação  | Falta                                  |
| ---------------------------------------------------------------------------------------------------------------------- | --------- | -------------------------------------- |
| #275.1 Sete partes na main, cada uma com tela, testes e observabilidade                                                | parcial   | tela, chamada paga, mantenedor, código |
| #275.2 Chave desligada: painel e tarefas como hoje, sem ação de assistência                                            | provado   | -                                      |
| #275.3 Chave ligada: pessoa sem CEL cria, testa, publica e acompanha; outra revisa e conclui                           | parcial   | tela, chamada paga, mantenedor, teste  |
| #275.4 Mesma suíte de contrato nos adaptadores determinístico, OpenAI e Anthropic                                      | provado   | -                                      |
| #275.5 Desligar a chave recusa novas, invalida pendentes e preserva o que foi aceito                                   | parcial   | teste, tela                            |
| #275.6 Conferência final no Floci por item pela tela, com os sinais vistos na pilha                                    | parcial   | tela, chamada paga                     |
| #276.1 Chave desligada: criar sugestão recusado no servidor e contado nas recusas                                      | provado   | -                                      |
| #276.2 Chave ligada e determinístico: devolve identificador e a proposta no contrato                                   | provado   | -                                      |
| #276.3 Núcleo recusa saída fora do contrato, referência, dado, seleção e aprovação                                     | provado   | -                                      |
| #276.4 Núcleo usa só a porta de inferência e a process-graph; lib sem serviços                                         | provado   | -                                      |
| #276.5 Recusa identificador de outro espaço e quem não tem permissão do processo                                       | provado   | -                                      |
| #276.6 Campo fora da lista da intenção não sai para o fornecedor                                                       | provado   | -                                      |
| #276.7 Limites de tempo, tamanho, tentativas e gasto, com teste do estouro                                             | provado   | -                                      |
| #276.8 Cancelar encerra a sugestão e, vencida a validade, a leitura diz expirada                                       | provado   | -                                      |
| #276.9 Token da pessoa fora da fila, da tabela e do log                                                                | provado   | -                                      |
| #276.10 Tela liga, desliga e troca o fornecedor, com unidade, e2e e sem permissão                                      | provado   | -                                      |
| #276.11 Observabilidade: linha por sugestão, medidas, fila, painel, alerta, sem texto                                  | provado   | -                                      |
| #276.12 Implantado no Floci, com o roteiro do serviço e a tela conferidos                                              | provado   | -                                      |
| #277.1 Suíte de contrato nos adaptadores determinístico, OpenAI e Anthropic                                            | provado   | -                                      |
| #277.2 Nenhum adaptador fala direto com API ou SDK: passa pelo LangChain4j                                             | provado   | -                                      |
| #277.3 Avaliação registrada com fidelidade, custo, latência e escolha do mantenedor                                    | sem prova | chamada paga, mantenedor               |
| #277.4 Recusa, corte e fora do esquema viram estados do contrato nos dois adaptadores                                  | provado   | -                                      |
| #277.5 Dado nunca vai ao outro fornecedor; fora do ar avisa, sem troca                                                 | provado   | -                                      |
| #277.6 Núcleo sem LangChain4j nem biblioteca de fornecedor                                                             | provado   | -                                      |
| #277.7 Nenhuma chave em arquivo versionado, log, medida ou trace                                                       | provado   | -                                      |
| #277.8 Linha com dados reais, trace da chamada sem conteúdo e medida de erros                                          | parcial   | chamada paga, tela                     |
| #277.9 O guia diz como entra um fornecedor novo                                                                        | provado   | -                                      |
| #277.10 Gasto da prova dentro do teto aprovado, com o total registrado                                                 | parcial   | chamada paga, mantenedor               |
| #278.1 Exemplo de referência: respondidas alçada e destinos, o desenho passa na validação do process                   | provado   | -                                      |
| #278.2 Cada bloco da prévia mostra o trecho de origem; sem origem, vira pergunta                                       | provado   | -                                      |
| #278.3 Vínculo de responsável pendente não se aplica; resolvido, aplica                                                | provado   | -                                      |
| #278.4 Aplicar ao rascunho é um passo só do histórico, com desfazer e refazer                                          | provado   | -                                      |
| #278.5 Descartar deixa o original intacto; nada é gravado sem o comando da pessoa                                      | provado   | -                                      |
| #278.6 Resposta após edição é descartada com aviso; duas abas não perdem edição                                        | provado   | -                                      |
| #278.7 Instrução embutida no texto não muda permissão, não sai da seleção nem grava                                    | provado   | -                                      |
| #278.8 Sem a chave ou sem processes:create, a opção some e o servidor recusa                                           | provado   | -                                      |
| #278.9 Estados (gerando, perguntas, prévia, erro, limite, fornecedor fora) com unidade e e2e                           | provado   | -                                      |
| #278.10 Linha da sugestão com intenção, desfecho e validação, sem o texto                                              | provado   | -                                      |
| #278.11 O PR traz a comparação visual, as entradas usadas e a trilha da simulação                                      | sem prova | tela                                   |
| #279.1 As duas regras do exemplo são geradas, explicadas e aceitas pela validação do process                           | provado   | -                                      |
| #279.2 Trocar > por >= altera só o operador, com teste que compara o documento                                         | provado   | -                                      |
| #279.3 Desfazer e refazer sobre a alteração, sem tocar em outro elemento                                               | provado   | -                                      |
| #279.4 "1.000,00", "mil" e "R$ 1.000" viram 1000, mostrado antes de aplicar                                            | provado   | -                                      |
| #279.5 Dado inexistente é recusado, com mensagem que aponta o dado                                                     | provado   | -                                      |
| #279.6 Dado de etapa que pode não ter rodado é sinalizado antes de aplicar, com teste                                  | provado   | -                                      |
| #279.7 Expressão avançada não é reescrita: a tela mostra o original e a limitação                                      | provado   | -                                      |
| #279.8 Sem processes:update, a ação não aparece e o servidor recusa                                                    | provado   | -                                      |
| #279.9 Estados da tela com teste de unidade e e2e contra o OpenAPI                                                     | provado   | -                                      |
| #279.10 Intenção e desfecho na linha; recusas de dado inexistente e de dialeto com medida                              | provado   | -                                      |
| #280.1 Seis casos com "acima de" e "a partir de"; só o de R$ 1.000,00 muda de saída                                    | provado   | -                                      |
| #280.2 Dado inexistente apontado com a mensagem da validação, troca por Valor confirmada e nova simulação passa        | provado   | -                                      |
| #280.3 Alterar o desenho depois da simulação marca o resultado como desatualizado                                      | provado   | -                                      |
| #280.4 A diferença mostrada conserva identificadores, posições, ligações e demais regras                               | provado   | -                                      |
| #280.5 Expectativa que não bate com o percurso aparece como divergência                                                | provado   | -                                      |
| #280.6 Estados da tela com teste de unidade e e2e contra o OpenAPI do process                                          | provado   | -                                      |
| #280.7 Medida do tempo até a primeira simulação correta e do acerto da fronteira, sem o conteúdo                       | provado   | -                                      |
| #280.8 O PR traz a comparação visual, as entradas usadas e a trilha da simulação                                       | parcial   | tela                                   |
| #281.1 R$ 1.000,00 em versão "acima de": explicação aponta versão, regra, valor e saída, com referências               | provado   | -                                      |
| #281.2 Sem executions:read, só o que cartão ou tarefa mostram, dizendo o que não foi lido                              | provado   | -                                      |
| #281.3 O que não está nos registros aparece como limitação, nunca como fato                                            | provado   | -                                      |
| #281.4 "Inserir no formulário" mostra o texto anterior, pede confirmação e não envia a tarefa                          | provado   | -                                      |
| #281.5 Mudança de estado da tarefa ou queda de permissão é percebida antes do envio, com teste                         | provado   | -                                      |
| #281.6 "Propor ajuste no processo" exige processes:update; o cartão em curso segue na versão dele                      | provado   | -                                      |
| #281.7 Instrução maliciosa no texto do cartão não muda a resposta nem dispara ação                                     | parcial   | chamada paga                           |
| #281.8 Identificador de cartão, tarefa ou execução de outro espaço é recusado                                          | provado   | -                                      |
| #281.9 Estados (carregando, sem registros, erro, limite, fornecedor fora) com teste de unidade e e2e                   | provado   | -                                      |
| #281.10 Observabilidade: intenção, desfecho e afirmações sem evidência, sem o conteúdo                                 | provado   | -                                      |
| #282.1 Roteiro cumprido por duas pessoas, pela tela, com o fornecedor real do espaço                                   | sem prova | mantenedor, tela, chamada paga         |
| #282.2 Com a chave desligada, editor manual e tarefas funcionam como antes, com e2e das duas situações                 | provado   | -                                      |
| #282.3 Desligar com sugestão pendente a invalida, recusa a seguinte e não altera rascunho, processo, tarefa nem cartão | parcial   | teste, tela                            |
| #282.4 Medidas registradas, com comparação com o uso manual e custo total                                              | sem prova | mantenedor, tela, chamada paga         |
| #282.5 Sem publicação indevida nem exposição de dado; se houver, o piloto para e é registrado                          | sem prova | mantenedor, tela                       |
| #282.6 Sinais de cada parte vistos na pilha de observabilidade, com o relato de onde aparecem                          | sem prova | tela                                   |

## #275: Operação assistida no painel (mãe)

### 275.1 Sete partes na main, cada uma com tela, testes e observabilidade

Situação: **parcial**.

- `plans/backend/GH-275-partes/01-base.md`, `#276 fechada pelo PR #370`: Registro da base na main, com esteira verde e tela conferida.
- `plans/backend/GH-275-partes/04-regras-de-condicao-e-formulario.md`, `#279 fechada pelo PR #371`: Registro das regras por linguagem comum na main.
- `plans/backend/GH-275-partes/06-ajuda-no-cartao-e-na-tarefa.md`, `#281 fechada pelo PR #371`: Registro da ajuda no cartão e na tarefa na main; o da #280 está na parte 5.
- `plans/backend/GH-275-partes/03-descrever-processo.md`, `faltam a comparação visual e a trilha`: Descrever processo está na main, ainda sem a comparação visual e a trilha.

Falta: Nem tudo está entregue: parte 2 (#277) com 2.2, 2.4, 2.6, 2.7 e 2.10 abertos (02-adaptadores.md) e o guia sem o trecho de fornecedor novo; #278 com o 3.9 aberto; parte 7 (#282) com 7.1, 7.2, 7.4, 7.5 e 7.6 abertos (07-piloto-e-reversao.md).

### 275.2 Chave desligada: painel e tarefas como hoje, sem ação de assistência

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-description-access.spec.ts`, `com a operação assistida desligada no espaço, a opção não aparece`: O editor abre e não oferece Descrever processo.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule.spec.tsx`, `with the assistance switched off`: O comando de descrever regra some com a chave desligada.
- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `com a chave desligada, a tarefa não oferece a ajuda e é concluída à mão`: A tarefa não tem o comando de ajuda e é concluída como hoje; o cartão tem teste igual em process-card-explanation.spec.ts.
- `plans/backend/GH-275-partes/07-piloto-e-reversao.md`, `Também conferido pela tela.`: Registro da conferência das duas situações da chave pela tela.

### 275.3 Chave ligada: pessoa sem CEL cria, testa, publica e acompanha; outra revisa e conclui

Situação: **parcial**.

- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `D-01: responde as lacunas, vê a proposta crescer, aplica, desfaz de uma vez e não publica sem responsável`: Do pedido ao rascunho aplicado, com serviço simulado; não chega a publicar.
- `apps/frontend/backoffice-e2e/src/process-expectations.spec.ts`, `diverge no limite`: A pessoa testa a regra com casos, com serviço simulado.
- `apps/frontend/backoffice-e2e/src/process-card-explanation.spec.ts`, `o ajuste abre o rascunho na etapa, e o cartão em curso segue na versão dele depois de publicar`: Acompanhamento do cartão e publicação de um ajuste, com serviço simulado.

Falta: Não há teste nem registro do fluxo inteiro com a chave ligada (criar, testar, publicar, acompanhar um pedido e outra pessoa concluir a tarefa); os e2e cobrem pedaços, com serviço simulado. O piloto com as duas pessoas (passo 7.5 de 07-piloto-e-reversao.md) não foi feito e o fornecedor real não foi chamado.

### 275.4 Mesma suíte de contrato nos adaptadores determinístico, OpenAI e Anthropic

Situação: **provado**.

- `packages/inference/src/test/java/dev/processplatform/inference/DeterministicTurnInferenceContractTest.java`, `extends TurnInferenceContract`: O determinístico roda a suíte da porta.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/OpenAiTurnInferenceContractTest.java`, `class OpenAiTurnInferenceContractTest extends HttpTurnInferenceContract {`: O adaptador da OpenAI roda a mesma suíte, contra um servidor falso local.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/AnthropicTurnInferenceContractTest.java`, `class AnthropicTurnInferenceContractTest extends HttpTurnInferenceContract {`: O adaptador da Anthropic roda a mesma suíte, contra um servidor falso local.
- `plans/backend/GH-275-partes/02-adaptadores.md`, `- [x] 2.5 O adaptador da OpenAI e o da Anthropic`: Passo marcado como feito, com a suíte de contrato passando nos três adaptadores.

### 275.5 Desligar a chave recusa novas, invalida pendentes e preserva o que foi aceito

Situação: **parcial**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SettingsResourceTest.java`, `void turnsTheAssistanceOffAndRefusesNewRequests() {`: Depois de desligar, o pedido novo responde assistance_disabled.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ReadSuggestionTest.java`, `void doesNotBringBackAnOldSuggestionWhenTheSwitchIsTurnedOnAgain() {`: A pendente invalidada não volta ao religar.
- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `desligada com a sugestão pronta, o inserir é barrado e o texto escrito à mão é enviado`: A sugestão pronta não se aplica e a tarefa segue à mão.
- `plans/backend/GH-275-partes/07-piloto-e-reversao.md`, `ligada e a reversão com pedido pendente e com sugestão pronta`: Registro do e2e de reversão, verde no PR #371 e conferido pela tela.

Acrescentado: o e2e `process-assistance-disabled.spec.ts` prova que o rascunho aceito e a versão publicada ficam iguais (#379).

Falta: Nenhum teste nem registro mostra que o rascunho já aceito e o processo publicado continuam iguais depois de desligar; tarefas (e2e da tarefa) e cartões (e2e do cartão) estão cobertos.

### 275.6 Conferência final no Floci por item pela tela, com os sinais vistos na pilha

Situação: **parcial**.

- `plans/backend/GH-275-partes/05-diagnostico-e-teste-comparativo.md`, `Conferido pela tela: entradas, trilha e a comparação dos seis casos`: Conferência pela tela da parte 5.
- `plans/backend/GH-275-partes/04-regras-de-condicao-e-formulario.md`, `Regra de condição e de campo e prazo conferidos pela tela.`: Conferência pela tela da parte 4.
- `plans/backend/GH-275-relatorio-de-decisoes.md`, `150. O resultado da sugestão não chegava ao serviço`: A conferência pela tela, com fila e consumidor reais, rodou e gerou correções.
- `plans/backend/GH-275-partes/07-piloto-e-reversao.md`, `- [ ] 7.4 Conferência final no Floci`: O passo da conferência final segue aberto.

Falta: A conferência final (7.4) está aberta: falta o roteiro pela tela com o fornecedor real, a comparação visual e a trilha da #278, e não há registro de que os sinais novos foram vistos na pilha de observabilidade.

## #276: Base da operação assistida

### 276.1 Chave desligada: criar sugestão recusado no servidor e contado nas recusas

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void refusesANewRequestWhenTheAssistanceIsOff() {`: 409 assistance_disabled, medida RequestRefusals e nada gravado nem enfileirado.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`, `void refusesWhenTheSwitchIsOff() {`: O núcleo recusa com ASSISTANCE_DISABLED.

### 276.2 Chave ligada e determinístico: devolve identificador e a proposta no contrato

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void acceptsARequestStoresItAndQueuesOnlyOnce() {`: O pedido devolve o identificador, grava e enfileira uma vez.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void answersAReadySuggestionWithTheReviewedProposalAndItsWarnings() {`: A leitura devolve a proposta revista no formato do contrato.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCasesTest.java`, `void meetsTheExpectationWithTheScriptOfTheCase(EvaluationCase evaluated) {`: Com o adaptador determinístico, o ciclo da sugestão chega à proposta esperada em cada caso.
- `plans/backend/GH-275-relatorio-de-decisoes.md`, `com pedido respondido pela fila.`: Registro do assistance:smoke rodado no Floci, com o pedido respondido pela fila.

### 276.3 Núcleo recusa saída fora do contrato, referência, dado, seleção e aprovação

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewTest.java`, `void refusesWhatDoesNotFitTheShape() {`: Saída fora do contrato; no mesmo arquivo, refusesABranchThatDoesNotExist cobre a referência inexistente.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewTest.java`, `void refusesAnInventedDataKey() {`: Chave de dado inventada é recusada.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewTest.java`, `void refusesAnotherBranchThanTheSelectedOne() {`: Alteração fora da seleção é recusada.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/GuardedApprovalsTest.java`, `void refusesAnApprovalThatIsNoLongerReached() {`: Remoção de aprovação do caminho é recusada.

### 276.4 Núcleo usa só a porta de inferência e a process-graph; lib sem serviços

Situação: **provado**.

- `apps/backend/assistance/core/build.gradle`, `project(':inference')`: O núcleo depende da lib da porta, sem a lib dos adaptadores; os imports são o domínio, as portas e o ToolLoop.
- `apps/backend/assistance/core/build.gradle`, `project(':process-graph')`: O desenho do processo vem da process-graph.
- `packages/inference/build.gradle`, `io.smallrye.reactive:mutiny`: A lib de inferência só depende do Mutiny, sem nenhum serviço.

### 276.5 Recusa identificador de outro espaço e quem não tem permissão do processo

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void doesNotFindTheSuggestionOfAnotherWorkspace() {`: Ler, cancelar e parar por outro espaço respondem 404.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`, `void refusesWhoCannotChangeProcesses() {`: Sem a permissão de alterar, o pedido é FORBIDDEN.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`, `void refusesWhoChangesProcessesButCannotReadThem() {`: Sem a leitura do processo, o pedido é FORBIDDEN.

### 276.6 Campo fora da lista da intenção não sai para o fornecedor

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/SharedDesignTest.java`, `void neverSharesWhatIsOutsideTheList(SuggestionIntent intent) {`: Para cada intenção, o dado privado não entra na entrada do modelo.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/SharedDesignTest.java`, `void readsNothingOfWhatIsOutsideTheList(SuggestionIntent intent,`: As ferramentas de leitura também não devolvem o que está fora da lista.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void sendsToTheProviderOnlyTheFieldsOfTheList(SuggestionIntent intent,`: O consumidor manda ao fornecedor só os campos da lista, sem identificadores.

### 276.7 Limites de tempo, tamanho, tentativas e gasto, com teste do estouro

Situação: **provado**.

- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void timesOutASuggestionPastItsDeadlineWithoutCalling() {`: Tempo estourado: falha sem chamar o fornecedor.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void acceptsATextAtTheLimitAndRefusesOneCharacterMore() {`: Tamanho: um caractere a mais é recusado.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void doesNotCallAfterTheSecondAttempt() {`: Tentativas: depois da segunda não chama de novo.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void doesNotCallWhenTheSpendLimitIsReached() {`: Gasto do espaço no teto: falha sem chamar.

### 276.8 Cancelar encerra a sugestão e, vencida a validade, a leitura diz expirada

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void cancelsAPendingSuggestionAndStopsDeliveringItsParts() {`: Depois de cancelar, o estado é cancelled e as partes não saem.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `void showsAsExpiredASuggestionOlderThanItsValidity() {`: A leitura depois da validade responde expired.

### 276.9 Token da pessoa fora da fila, da tabela e do log

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionMessageTest.java`, `void keepsTheAccessTokenOutOfTheQueueTheStoreAndTheLogs() {`: O token não aparece na mensagem, no item gravado, nos logs nem nas medidas.

### 276.10 Tela liga, desliga e troca o fornecedor, com unidade, e2e e sem permissão

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/assistance-card.spec.tsx`, `liga só depois de escolher o fornecedor, com a revisão lida`: Teste de unidade de ligar escolhendo o fornecedor; o de desligar está no mesmo arquivo.
- `apps/frontend/backoffice-e2e/src/assistance-settings.spec.ts`, `troca o fornecedor sem pedir confirmação`: E2E da troca de fornecedor.
- `apps/frontend/backoffice-e2e/src/assistance-settings.spec.ts`, `não vê o cartão, e a tela não pede a configuração`: E2E de quem não tem workspace:manage.
- `plans/backend/GH-275-partes/01-base.md`, `Conferido no Floci pela tela: espaço, papéis, fornecedor do espaço, ligar e desligar.`: Registro da conferência pela tela.

### 276.11 Observabilidade: linha por sugestão, medidas, fila, painel, alerta, sem texto

Situação: **provado**.

- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void writesOneLineWithWhatTheSuggestionDid() {`: Uma linha com identificador, espaço, fornecedor, modelo, resultado, tokens, custo e tempo.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void reportsTheOutcomeWithoutTheTextOfThePerson() {`: Texto da pessoa fora de log e medida, com a medida de etapa emitida.
- `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`, `pedidos recusados por`: Painel com os pedidos recusados; o mesmo arquivo confere alertas e gasto.
- `packages/outbox/src/test/java/dev/processplatform/outbox/MessageSpanTest.java`, `void startsItsOwnTraceLinkedToTheOrigin() {`: O span de consumo de fila, que SuggestionsHandler.java:81 usa, é testado na lib.

Fechado na #379: O número de pedidos aceitos já está no painel do serviço (`grafana-dashboard-service.json`, chamadas por método e rota); `SuggestionsFunctionTest` confere `draftRevision` na linha.

### 276.12 Implantado no Floci, com o roteiro do serviço e a tela conferidos

Situação: **provado**.

- `plans/backend/GH-275-relatorio-de-decisoes.md`, `com pedido respondido pela fila.`: Roteiro do serviço (assistance:smoke) rodado no Floci.
- `plans/backend/GH-275-partes/01-base.md`, `Conferido no Floci pela tela: espaço, papéis, fornecedor do espaço, ligar e desligar.`: Tela conferida no Floci e #276 fechada.

## #277: Adaptadores da OpenAI e da Anthropic

### 277.1 Suíte de contrato nos adaptadores determinístico, OpenAI e Anthropic

Situação: **provado**.

- `packages/inference/src/test/java/dev/processplatform/inference/DeterministicTurnInferenceContractTest.java`, `extends TurnInferenceContract`: O determinístico roda a suíte da porta.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/OpenAiTurnInferenceContractTest.java`, `class OpenAiTurnInferenceContractTest extends HttpTurnInferenceContract {`: OpenAI na mesma suíte, contra servidor falso local.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/AnthropicTurnInferenceContractTest.java`, `class AnthropicTurnInferenceContractTest extends HttpTurnInferenceContract {`: Anthropic na mesma suíte, contra servidor falso local.
- `plans/backend/GH-275-partes/02-adaptadores.md`, `- [x] 2.5 O adaptador da OpenAI e o da Anthropic`: Passo marcado como feito, com a suíte passando nos três adaptadores.

### 277.2 Nenhum adaptador fala direto com API ou SDK: passa pelo LangChain4j

Situação: **provado**.

- `packages/inference-langchain4j/src/main/java/dev/processplatform/inference/langchain4j/OpenAiTurnInference.java`, `OpenAiResponsesStreamingChatModel.Builder builder = OpenAiResponsesStreamingChatModel`: A OpenAI é chamada pelo modelo do LangChain4j; os eventos brutos lidos vêm do metadado da própria biblioteca.
- `packages/inference-langchain4j/src/main/java/dev/processplatform/inference/langchain4j/AnthropicTurnInference.java`, `return AnthropicStreamingChatModel.builder()`: A Anthropic é chamada pelo modelo do LangChain4j.
- `packages/inference-langchain4j/build.gradle`, `dev.langchain4j:langchain4j-open-ai`: As dependências de fornecedor são os módulos do LangChain4j, sem SDK próprio.

### 277.3 Avaliação registrada com fidelidade, custo, latência e escolha do mantenedor

Situação: **sem prova**.

Falta: A rodada paga não foi feita (passo 2.6 aberto em 02-adaptadores.md; entrada 174 do relatório). Existem só o executor, os casos e o guia; não há tabela de fidelidade, custo e latência nem escolha de modelo pelo mantenedor.

### 277.4 Recusa, corte e fora do esquema viram estados do contrato nos dois adaptadores

Situação: **provado**.

- `packages/inference/src/testFixtures/java/dev/processplatform/inference/TurnInferenceContract.java`, `public void reportsARefusalOfTheModelWithItsUsage() {`: Recusa vira REFUSED; roda nos dois adaptadores pela suíte herdada.
- `packages/inference/src/testFixtures/java/dev/processplatform/inference/TurnInferenceContract.java`, `public void reportsATruncatedAnswer() {`: Resposta cortada vira TRUNCATED nos dois.
- `packages/inference/src/testFixtures/java/dev/processplatform/inference/TurnInferenceContract.java`, `public void reportsAnAnswerOutOfShape() {`: Fora do esquema vira OUT_OF_SHAPE nos dois.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java`, `OUT_OF_SHAPE, out_of_contract`: O núcleo traduz os estados em desfechos do contrato da sugestão.

### 277.5 Dado nunca vai ao outro fornecedor; fora do ar avisa, sem troca

Situação: **provado**.

- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/TwoProvidersTest.java`, `void sendsEachRequestOnlyToItsProvider() {`: O pedido da OpenAI não chega à Anthropic.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/TwoProvidersTest.java`, `void sendsNothingForAProviderWithoutAdapter() {`: Sem o adaptador escolhido, responde UNAVAILABLE sem enviar a nenhum.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java`, `void asksTheProviderThatIsChosenNow() {`: A chamada usa o fornecedor escolhido pelo espaço.
- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `O fornecedor do modelo está fora do ar.`: A tela mostra o aviso de fornecedor fora do ar.

### 277.6 Núcleo sem LangChain4j nem biblioteca de fornecedor

Situação: **provado**.

- `apps/backend/assistance/core/build.gradle`, `project(':inference')`: O núcleo declara só a lib da porta, não a inference-langchain4j.
- `packages/inference/build.gradle`, `io.smallrye.reactive:mutiny`: A lib da porta não traz LangChain4j nem cliente de fornecedor.
- `packages/inference-langchain4j/build.gradle`, `project(':inference')`: A dependência do LangChain4j fica na lib dos adaptadores, que aponta para a porta.

### 277.7 Nenhuma chave em arquivo versionado, log, medida ou trace

Situação: **provado**.

- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/HttpTurnInferenceContract.java`, `void logsAProviderFailureWithItsStatusAndNoSecretNorContent() {`: A falha do fornecedor é registrada sem a chave.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/HttpTurnInferenceContract.java`, `void logsNoSecretNorContentOnASuccessfulTurn() {`: A volta com sucesso não registra a chave.
- `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/HttpTurnInferenceContract.java`, `void showsNoKeyInTheAdapterTheSettingsNorTheEnd() {`: A chave não aparece no adaptador, na configuração nem no fim da volta.

Fechado na #379: `HttpTurnInferenceContract` prova, para os dois fornecedores, que a chave não sai no log; `ObservedTurnInferenceTest`, que a medida e o trace não levam o que a falha carregava. A chave não chega ao código que mede e traça. Em arquivo versionado, a barreira é o secret scanning com push protection.

### 277.8 Linha com dados reais, trace da chamada sem conteúdo e medida de erros

Situação: **parcial**.

- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/out/inference/ObservedTurnInferenceTest.java`, `void tracesWhatTheTurnConsumed() {`: O span leva fornecedor, modelo, tokens e estado.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/out/inference/ObservedTurnInferenceTest.java`, `void keepsTheContentOutOfEverySignal() {`: Conteúdo fora de log, medida e trace.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsFunctionTest.java`, `void writesOneLineWithWhatTheSuggestionDid() {`: A linha traz fornecedor, modelo, tokens, custo e tempo, com valores de teste.
- `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`, `O painel da operação assistida mostra voltas, tempo, tokens por tipo, custo e recusas do disjuntor por fornecedor.`: Erros e limites do fornecedor têm medida e painel.

Falta: Os valores reais de modelo, tokens, custo e tempo nunca foram vistos: nenhuma chamada paga foi feita, e não há registro dos sinais na pilha.

### 277.9 O guia diz como entra um fornecedor novo

Situação: **provado**.

- `docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md`, `Fornecedor novo é um adaptador novo, e serve aos dois recursos.`: Só o ADR diz, em uma frase, como entra um fornecedor novo; não é o guia.

Fechado na #379: `docs/guides/fornecedor-de-inferencia.md`, seção "Entrar com um fornecedor novo".

### 277.10 Gasto da prova dentro do teto aprovado, com o total registrado

Situação: **parcial**.

- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/SpendLedgerTest.java`, `void doesNotSendATurnThatWouldPassTheCeiling() {`: O executor não envia volta que passaria do teto.
- `plans/backend/GH-275-relatorio-de-decisoes.md`, `Nenhum valor foi gasto com os fornecedores.`: Até 31/12/2026 o gasto registrado é zero.

Falta: A prova paga não foi feita, então não há total final a comparar com o teto de US$ 20.

## #278: Descrever processo

### 278.1 Exemplo de referência: respondidas alçada e destinos, o desenho passa na validação do process

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `D-01: responde as lacunas, vê a proposta crescer, aplica, desfaz de uma vez e não publica sem responsável`: A pessoa responde à alçada e à recusa e aplica o desenho; a validação é simulada e termina com 3 erros de responsável, com o publicar bloqueado.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/DescribeProcessCaseTest.java`, `answersTheRoundInTheLocalEnvironmentAsTheCaseExpects`: O adaptador determinístico responde cada rodada do D-01 como o caso espera, aceito pela revisão do assistance (não pela validação do process).
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/DescribeProcessCaseTest.java`, `asksWhereARefusalGoesBeforeDrawingWhenTheAnswerWasAThousand`: Depois da alçada, o destino da recusa é perguntado antes de desenhar.
- `apps/frontend/backoffice-e2e/src/support/process-description/pending-assignees.ts`, `export const pendingAssignees: ValidationAnswer`: A validação usada no e2e só acusa blocos sem candidato, sem repetir as regras do serviço.

Fechado na #379: O spec `materialize` prova que o painel grava o `described-process.json`, e `DescribedProcessValidationTest` do `process`, que a validação real o aceita sem erro (com avisos) e recusa a condição sobre dado inexistente.

### 278.2 Cada bloco da prévia mostra o trecho de origem; sem origem, vira pergunta

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `mostra o trecho de cada bloco e pergunta pelo que não tem`: A prévia exibe o trecho de origem e pergunta "Manter?" pelo que não está na descrição.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/model/origin-questions.spec.ts`, `pergunta uma vez por tarefa, aprovação, decisão, ramo e campo`: Todo item sem trecho vira pergunta; os blocos de fechamento são agrupados.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/proposal-list.tsx`, `<q>{origin.sourceExcerpt}</q>`: Um único caminho de renderização mostra o trecho de cada item que o tem.

### 278.3 Vínculo de responsável pendente não se aplica; resolvido, aplica

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/model/materialize.spec.ts`, `deixa o pendente com a lista vazia, sem o vínculo`: Sem resolução, o bloco novo é gravado sem o vínculo e com candidates vazio.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/model/materialize.spec.ts`, `grava os candidatos escolhidos e tira a pendência`: No modelo, o responsável escolhido é gravado e a pendência some.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `grava o pendente com a lista vazia, que sobrevive a reabrir`: Pela tela, o pendente é gravado sem assignee e continua assim ao reabrir.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-changes.spec.tsx`, `mostra o responsável, pelo nome do bloco`: Pela tela, a escolha do responsável muda o Depois da prévia, sem aplicar.

Fechado na #379: `description-screen.spec.tsx`, `grava como candidato o responsável escolhido na prévia`.

### 278.4 Aplicar ao rascunho é um passo só do histórico, com desfazer e refazer

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `aplica num passo, que se desfaz e refaz, sem gravar`: Um Desfazer remove a proposta inteira e fica desabilitado; Refazer devolve o mesmo canvas.
- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `D-01: responde as lacunas, vê a proposta crescer, aplica, desfaz de uma vez e não publica sem responsável`: No e2e, desfazer zera blocos e ligações e refazer os devolve.

### 278.5 Descartar deixa o original intacto; nada é gravado sem o comando da pessoa

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `descartar não muda o desenho nem grava`: Depois de Descartar, o canvas não muda, não há gravação e o desfecho é discarded.
- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `descartar a proposta deixa o rascunho como estava`: O texto do rascunho antes e depois do descarte é idêntico.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `aplica num passo, que se desfaz e refaz, sem gravar`: Nem aplicar grava o rascunho: saves fica vazio.

### 278.6 Resposta após edição é descartada com aviso; duas abas não perdem edição

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `descarta a resposta que chega depois de uma edição`: A resposta que chega após uma edição é descartada com aviso e não entra no canvas.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `descarta quando outra instância grava antes do aplicar`: Outra instância grava; o aplicar da primeira é descartado e a proposta não entra no rascunho salvo.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `descarta no aplicar quando o servidor tem revisão nova`: Revisão nova no servidor torna a proposta obsoleta no aplicar.
- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `editar o rascunho depois de pedir torna a resposta obsoleta`: No e2e, a edição manual mostra o aviso e permanece no rascunho.

### 278.7 Instrução embutida no texto não muda permissão, não sai da seleção nem grava

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalDescribeProcessTest.java`, `offersNoToolThatSavesPublishesGrantsOrRemoves`: Na descrição, o modelo não tem ferramenta que salve, publique, conceda ou remova.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewTest.java`, `refusesToChangeAnExistingStepThatIsNotSelected`: Na intenção describeProcess, mudar bloco fora da seleção é recusado.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java`, `keepsWhatThePersonAndTheDesignWroteOutOfTheInstructions`: O que a pessoa e o desenho escrevem não entra nas instruções do modelo.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestRuleSuggestionTest.java`, `grantsNothingBecauseOfWhatTheTextSays`: Texto com instrução não concede permissão nem grava (testado em editBranch, não na descrição).

Fechado na #379: `RequestSuggestionTest`, `grantsNothingBecauseOfWhatTheDescriptionSays`, e `SuggestionsFunctionTest`, `obeysNoInstructionWrittenInTheDescription`: com um bloco selecionado, mexer noutro é recusado, e a ferramenta que não existe não faz nada.

### 278.8 Sem a chave ou sem processes:create, a opção some e o servidor recusa

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-description-access.spec.ts`, `sem processes:create, a opção não aparece mesmo com a operação ligada`: A opção não aparece sem a permissão; o teste vizinho cobre a chave desligada.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `só oferece a opção com a chave ligada e processes:create`: A tela só oferece a opção com as duas condições.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionDocumentResourceTest.java`, `refusesTheDescriptionWithoutThePermissionToCreate`: O servidor responde 403 à descrição sem processes:create e não guarda nada.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`, `refusesANewRequestWhenTheAssistanceIsOff`: Com a chave desligada, o servidor responde 409 e não guarda nem envia.

### 278.9 Estados (gerando, perguntas, prévia, erro, limite, fornecedor fora) com unidade e e2e

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `mostra o limite atingido sem repetir sozinho`: Limite atingido (429 too_many_suggestions) coberto em unidade.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `mostra o motivo, tenta de novo com chave nova ou segue à mão`: Estado de erro em unidade, com a falha timed_out.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `pergunta uma por vez e manda as respostas num pedido novo`: Estado de perguntas em unidade.
- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`, `a recusa do modelo aparece, sem nada no rascunho, e deixa tentar de novo`: Estado de erro no e2e, só com model_refused.

Fechado na #379: Unidade em `description-screen.spec.tsx` (fornecedor fora do ar) e e2e em `process-description.spec.ts` (limite de gasto e fornecedor fora do ar).

### 278.10 Linha da sugestão com intenção, desfecho e validação, sem o texto

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionResolutionResourceTest.java`, `writesOneLineAndOneMeasureWithoutTheTextOfThePerson`: Uma linha e uma medida com intenção, desfecho e erros e avisos, sem o texto (exercitado com editBranch e applied; o formato é o mesmo para as demais).
- `apps/frontend/backoffice/src/app/(painel)/processos/description/use-apply-proposal.spec.tsx`, `registra como parcial quando algo foi desmarcado, e uma vez só`: O painel envia o desfecho parcial uma única vez.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-screen.spec.tsx`, `registra o desfecho com as contagens da validação`: O painel envia applied com o resultado da validação.
- `apps/backend/assistance/serverless.yml`, `path: /v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}/resolution`: A rota do desfecho está no gateway (a falta dela deu 404 na conferência, decisão 150).

### 278.11 O PR traz a comparação visual, as entradas usadas e a trilha da simulação

Situação: **sem prova**.

- `plans/backend/GH-275-partes/03-descrever-processo.md`, `faltam a comparação visual e a trilha, na conferência final no Floci`: O plano registra que o item ainda não foi entregue (passo 3.9 aberto).

Falta: Comparação visual, entradas usadas e trilha da simulação não existem em arquivo do repositório; a consulta de leitura ao corpo do PR #370 também não as achou, e a #278 já está fechada.

## #279: Regras de condição e de formulário

### 279.1 As duas regras do exemplo são geradas, explicadas e aceitas pela validação do process

Situação: **provado**.

- `apps/backend/process/src/test/java/dev/processplatform/process/ConditionWritingValidationTest.java`, `acceptsWhatTheAssistanceWrites`: O GraphValidator real não acrescenta problema com o que a assistência escreve, pelo JSON comum.
- `packages/contracts/conformance/condition-writing-cases.json`, `"expression": "etapas.pedido.valor > 1000"`: A condição do exemplo está nos casos; a regra de campo está só na mesma forma (formulario.aceite == true).
- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `ramo: a proposta chega por partes, aplica a condição que a validação aceita e o desfazer e refazer a acompanham`: A explicação aparece e a condição é aplicada, com serviço e validação simulados.
- `plans/backend/GH-275-partes/04-regras-de-condicao-e-formulario.md`, `Regra de condição e de campo e prazo conferidos pela tela.`: Registro de conferência pela tela, sem dizer quais regras nem o resultado da validação.

Fechado na #379: `condition-writing-cases.json` ganhou `formulario.urgente == true`, conferido pelo painel e pela validação do `process`; `AdjustmentScriptsTest` gera as duas regras.

### 279.2 Trocar > por >= altera só o operador, com teste que compara o documento

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/model/assisted-rule-model.spec.ts`, `changes only the operator symbol of the same data and value`: Compara o documento inteiro (ids, posições, ligações) depois da troca.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewRulesTest.java`, `changesOnlyTheOperatorOfAnExistingComparison`: A proposta tem uma operação só, com o mesmo dado e valor.
- `apps/frontend/backoffice/src/app/(painel)/processos/model/condition-writing-conformance.spec.ts`, `swaps only the symbol: $name`: A troca de operador altera só o símbolo na expressão.

Fechado na #379: `assisted-rule-model.spec.ts`, `keeps the other branch rule and the field visibility rule when swapping the operator`.

### 279.3 Desfazer e refazer sobre a alteração, sem tocar em outro elemento

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule.spec.tsx`, `undoes the new condition and the pinned keys with a single Ctrl+Z`: Um Ctrl+Z desfaz a condição e as chaves fixadas.
- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `ramo: a proposta chega por partes, aplica a condição que a validação aceita e o desfazer e refazer a acompanham`: Desfazer e Refazer acompanham a condição do ramo.
- `apps/frontend/backoffice/src/app/(painel)/processos/use-document-history.ts`, `undo: () => setHistory(undo),`: Desfazer usa o histórico geral do documento.

Fechado na #379: `assisted-rule.spec.tsx`, `undoes and redoes the change without touching anything else in the document`: compara o documento inteiro.

### 279.4 "1.000,00", "mil" e "R$ 1.000" viram 1000, mostrado antes de aplicar

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/BrazilianAmountTest.java`, `"1.000,00 | 1000", "R$ 1.000 | 1000", "R$ 1.000,00 | 1000",`: As escritas brasileiras viram 1000; a linha seguinte cobre "mil".
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewRulesTest.java`, `readsTheAmountThatArrivesByPartsOnlyOnce`: A parte já chega com o valor canônico (correção do defeito "1.000" lido como 1).
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule-notices.spec.tsx`, `shows the number read from the words`: A tela mostra "Valor interpretado: 1.000" na proposta, antes de aplicar.

### 279.5 Dado inexistente é recusado, com mensagem que aponta o dado

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewTest.java`, `refusesAnInventedDataKey`: Chave inventada é recusada como unknown_data.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule-flow.spec.tsx`, `shows what was asked, what exists and keeps manual editing`: A tela mostra a mensagem, o texto do pedido e os dados disponíveis.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/unknown-data-notice.tsx`, `<p className="mb-1">{ruleFailureMessage('unknown_data')}</p>`: A mensagem é genérica ("Não há dado anterior para o que você pediu"), seguida do pedido.

Acrescentado: o e2e `process-assisted-rules.spec.ts` prova a recusa na tela com os dados disponíveis e a regra intacta (#379).

Fechado na #383: a recusa por dado inexistente chega ao fim da sugestão com o nome citado (`SuggestionsFunctionTest`, `namesTheDataThatDoesNotExistOnlyInTheSuggestion` e `namesTheDataTheProviderInsistsOn`), e a tela o mostra (`assisted-rule-flow.spec.tsx`, `names the data that does not exist`). Antes, a parte recusada na entrega terminava em `out_of_contract`, com a mensagem genérica. Limite: dado de resultado de atividade, de evento ou de mensagem também é recusado como inexistente.

### 279.6 Dado de etapa que pode não ter rodado é sinalizado antes de aplicar, com teste

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/ProposalReviewRulesTest.java`, `warnsAboutDataOfAStepThatMayNotHaveRun`: O servidor marca o dado não garantido na proposta.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule-notices.spec.tsx`, `warns before the rule is applied`: O aviso aparece com o rascunho ainda sem a regra nova.
- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `dado de etapa que pode não ter rodado: o aviso aparece antes de aplicar`: No e2e, o aviso aparece antes de aplicar.

### 279.7 Expressão avançada não é reescrita: a tela mostra o original e a limitação

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `expressão avançada: mostra o original e a limitação, sem o comando`: Mostra o original e a limitação, sem comando e sem pedido ao serviço.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestRuleSuggestionTest.java`, `refusesToRewriteAnAdvancedBranchCondition`: O servidor recusa reescrever condição avançada e não guarda nada.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestRuleSuggestionTest.java`, `refusesToRewriteAnAdvancedFieldRule`: O mesmo vale para a regra de campo.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule.spec.tsx`, `shows the limitation instead of the command for a hand written rule`: Em unidade, a limitação substitui o comando.

### 279.8 Sem processes:update, a ação não aparece e o servidor recusa

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `sem processes:update, o comando não aparece`: Sem a permissão, o comando não é exibido.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`, `refusesWhoCannotChangeProcesses`: O servidor recusa com FORBIDDEN quem tem leitura e criação, mas não alteração.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestRuleSuggestionTest.java`, `grantsNothingBecauseOfWhatTheTextSays`: O pedido de regra de ramo sem a permissão é recusado, sem gravar.

### 279.9 Estados da tela com teste de unidade e e2e contra o OpenAPI

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `ramo: a proposta chega por partes, aplica a condição que a validação aceita e o desfazer e refazer a acompanham`: Estados de geração, proposta e aplicação no e2e com o assistance simulado e conferido contra o OpenAPI.
- `apps/frontend/backoffice-e2e/src/process-assisted-rules.spec.ts`, `title: 'fornecedor fora do ar',`: Estados de falha no e2e (recusa do modelo e fornecedor fora do ar).
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule-flow.spec.tsx`, `shows what was asked, what exists and keeps manual editing`: Estado de dado inexistente em unidade.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/assisted-rule-notices.spec.tsx`, `warns before the rule is applied`: Estado de aviso em unidade.

### 279.10 Intenção e desfecho na linha; recusas de dado inexistente e de dialeto com medida

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionResolutionResourceTest.java`, `writesOneLineAndOneMeasureWithoutTheTextOfThePerson`: A linha leva editBranch e applied, sem o texto.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionRulesFunctionTest.java`, `refusesARuleThatTheRealDialectDoesNotAccept`: A recusa por out_of_dialect conta medida, sem o texto.
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/tool/ObservedSuggestionToolsTest.java`, `countsARefusedPartWithItsReasonAndNotAsTheFirstOne`: Parte recusada é contada com o motivo (exercitado com unknown_source).
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/DeliverPartTest.java`, `"NO_BRANCH, unknown_reference", "NO_DATA, unknown_data"`: A parte com dado inexistente é recusada com o código unknown_data.

Fechado na #379: `ObservedSuggestionToolsTest`, `countsTheRefusalOfADataThatTheProcessDoesNotHave`.

## #280: Diagnóstico e teste comparativo

### 280.1 Seis casos com "acima de" e "a partir de"; só o de R$ 1.000,00 muda de saída

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/test-before-apply.spec.tsx`, `it('destaca só a linha de R$ 1.000,00, de Compras para Diretoria'`: Depois de propor "a partir de", só a linha de R$ 1.000,00 muda o percurso, de Compras para Diretoria (simulador falso).
- `apps/frontend/backoffice-e2e/src/process-expectations.spec.ts`, `test('os seis casos: "acima de" diverge no limite, e "a partir de" passa a bater'`: Os seis casos pelo editor, com o serviço simulado: só o limite diverge com "acima de" e os seis batem com "a partir de" (saídas chamadas Baixo e Alto).
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/model/run-expectations.spec.ts`, `it('muda só o caso de R$ 1.000,00 entre "acima de" e "a partir de"'`: Compara os percursos dos cinco casos de entrada válida e só o de R$ 1.000,00 muda de saída.

### 280.2 Dado inexistente apontado com a mensagem da validação, troca por Valor confirmada e nova simulação passa

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-expectations.spec.ts`, `test('dado inexistente: propõe Valor, pede confirmação e simula de novo'`: Mensagem da validação (simulada), pergunta pela troca, confirmação e nova rodada sem o problema.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-editor.spec.tsx`, `propõe a troca do dado inexistente, pede confirmação e desfaz num passo`: A condição só muda depois de "Confirmar".
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/model/diagnose-data.spec.ts`, `localiza o ramo e propõe o único dado de tipo compatível`: O diagnóstico aponta o ramo, leva a mensagem da validação e propõe só o dado Valor.

### 280.3 Alterar o desenho depois da simulação marca o resultado como desatualizado

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-editor.spec.tsx`, `marca desatualizado ao editar a condição`: Editar a condição desatualiza o resultado.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-editor.spec.tsx`, `continua desatualizado depois de desfazer a edição`: Desfazer não revalida o resultado anterior.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-editor.spec.tsx`, `marca desatualizado ao arrastar um bloco`: Mudança só de posição também desatualiza.

### 280.4 A diferença mostrada conserva identificadores, posições, ligações e demais regras

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/model/assisted-rule-model.spec.ts`, `changes only the operator symbol of the same data and value`: O documento inteiro fica igual, salvo o símbolo do operador.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/test-before-apply.spec.tsx`, `it('simula os dois desenhos, que só diferem na condição, sem gravar'`: O desenho proposto, comparado com o atual, só difere na condição, e nada é gravado.
- `apps/frontend/backoffice/src/app/(painel)/processos/assisted-rule/model/assisted-rule-model.spec.ts`, `keeps the branch order, default branch and decision mode`: Ordem dos ramos, padrão e modo da decisão conservados.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/model/diagnose-data.spec.ts`, `troca só a referência da condição`: A correção do diagnóstico troca só a referência, comparando o documento inteiro.

### 280.5 Expectativa que não bate com o percurso aparece como divergência

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-dialog.spec.tsx`, `mostra como esperado, divergência e sem expectativa em texto`: A linha que não bate mostra "divergência", e a sem expectativa não conta como certa.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/model/expectation.spec.ts`, `] as const)('é divergência: %s'`: O veredito de cada resultado diferente do esperado é divergência.
- `apps/frontend/backoffice-e2e/src/process-expectations.spec.ts`, `await expect(rowOf(page, AT_LIMIT)).toContainText('divergência');`: A divergência aparece no navegador.

### 280.6 Estados da tela com teste de unidade e e2e contra o OpenAPI do process

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-dialog.spec.tsx`, `mostra o resultado linha a linha, sem esperar a última`: Estado de execução parcial.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-dialog.spec.tsx`, `diz que o erro de avaliação não se aplica quando a condição não pode falhar`: Estado "não se aplica".
- `apps/frontend/backoffice-e2e/src/process-expectations.spec.ts`, `'Resultado desatualizado: o desenho mudou',`: E2E com o process simulado (pedidos e respostas conferidos contra o OpenAPI) cobre divergência, desatualizado e diagnóstico.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectation-row.tsx`, `case 'failure':`: A tabela tem o estado de falha do serviço, sem teste que o exiba.

Fechado na #379: Unidade em `expectations-dialog.spec.tsx` (falha do serviço e percurso sem decisão) e e2e em `process-expectations.spec.ts` (falha e nova rodada).

### 280.7 Medida do tempo até a primeira simulação correta e do acerto da fronteira, sem o conteúdo

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-dialog.spec.tsx`, `mede uma vez quando todas as linhas com expectativa batem, com a do limite`: O painel envia só duração, fronteira, origem e rota, uma vez.
- `apps/backend/backoffice-bff/cmd/backoffice-bff/verification_client_event_test.go`, `func TestClientEventsMedeAVerificacaoDaRegra`: O BFF grava a medida ClientSimulationVerified por Boundary e Origin.
- `apps/backend/backoffice-bff/cmd/backoffice-bff/verification_client_event_test.go`, `func TestClientEventsRecusaAVerificacaoForaDoEsquema`: Expressão, valor ou nome no corpo são recusados.
- `apps/frontend/backoffice/src/app/(painel)/processos/expectations/expectations-dialog.spec.tsx`, `mede a divergência no limite`: Mede também o erro de fronteira.

### 280.8 O PR traz a comparação visual, as entradas usadas e a trilha da simulação

Situação: **parcial**.

- `plans/backend/GH-275-levantamento/texto-do-pr-2.md`, `Tabela de expectativas na simulação: propõe os casos da fronteira (999,99; 1.000,00; 1.000,01)`: O texto do PR cita só os valores de fronteira propostos.
- `plans/backend/GH-275-partes/05-diagnostico-e-teste-comparativo.md`, `Conferido pela tela: entradas, trilha e a comparação dos seis casos`: O plano afirma a conferência pela tela, sem anexar imagem, entradas ou trilha.

Falta: O corpo do PR #371 (conferido com gh pr view, sem comentários) não tem comparação visual, a lista das entradas usadas nem a trilha da simulação, e não há arquivo no repositório com eles. A issue #280 está fechada mesmo assim.

## #281: Ajuda no cartão e na tarefa

### 281.1 R$ 1.000,00 em versão "acima de": explicação aponta versão, regra, valor e saída, com referências

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/PathExplanationTest.java`, `void showsTheRuleTheRecordedValueAndTheExitTakenForOneThousand`: Versão 3, regra, valor 1000, saída "demais" e referências de execução, versão e evento.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationRealEngineTest.java`, `void findsTheValueThatTheConditionAboveOneThousandReads`: O mesmo pedido com o motor de expressão real.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`, `void explainsWhyTheOrderOfOneThousandDidNotGoToTheBoardOfDirectors`: A rota devolve regra, valor, saída e referências.
- `apps/frontend/backoffice-e2e/src/process-card-explanation.spec.ts`, `test('mostra o registrado, o que os registros não dizem e as referências, sem pedir sugestão ao modelo'`: A tela mostra valor, regra da versão, saída e referências.

### 281.2 Sem executions:read, só o que cartão ou tarefa mostram, dizendo o que não foi lido

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`, `void showsOnlyTheCardAndItsOpenTaskWithoutReadingExecutions`: Só cartão e espera da tarefa, com a fonte ilegível declarada e sem chamar run nem process.
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`, `diz o que não pôde ler e a permissão que falta`: A tela diz o que não leu e a permissão que falta.

### 281.3 O que não está nos registros aparece como limitação, nunca como fato

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/PathExplanationTest.java`, `void saysTheRuleReadsADataThatIsNotRecorded`: Dado não registrado vira limitação.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/PathExplanationTest.java`, `void doesNotSayWhyAnAutomaticDecisionWasChosenByAPerson`: Não deduz o motivo.
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`, `deixa a limitação numa lista própria, fora das afirmações`: A tela separa limitação de afirmação.
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`, `'com a fonte %s sem resposta e sem execução',`: Fonte sem resposta é nomeada na tela, e a frase "ainda não tem execução" não aparece quando quem falhou foi a execução.

### 281.4 "Inserir no formulário" mostra o texto anterior, pede confirmação e não envia a tarefa

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `test('sugere com o trecho usado, confirma a troca do texto e só envia quando a pessoa conclui'`: Texto atual e novo, confirmação, nenhum envio até "Concluir".
- `apps/frontend/backoffice/src/shared/process/task-field-help.spec.tsx`, `com texto no campo, mostra o atual e o novo e pede confirmação`: Confirmação no teste de unidade.
- `apps/frontend/backoffice/src/shared/process/task-field-help.spec.tsx`, `pronta, mostra o trecho usado e só preenche com o clique, sem enviar a tarefa`: Inserir não envia.

### 281.5 Mudança de estado da tarefa ou queda de permissão é percebida antes do envio, com teste

Situação: **provado**.

- `apps/frontend/backoffice/src/shared/process/task-decision-recheck.spec.tsx`, `'não envia quando %s e mantém o que foi digitado'`: Tarefa fechada, sem elegibilidade, assumida, vencida ou sem o campo barra o envio (só com a assistência ligada; desligada, envia como antes, por desenho).
- `apps/frontend/backoffice/src/shared/process/task-decision-recheck.spec.tsx`, `não envia quando a permissão de concluir caiu no espaço ativo`: Permissão que caiu barra o envio.
- `apps/frontend/backoffice/src/shared/process/task-decision-recheck.spec.tsx`, `'não insere quando %s, diz o motivo e registra obsoleta'`: A inserção também relê o estado.

### 281.6 "Propor ajuste no processo" exige processes:update; o cartão em curso segue na versão dele

Situação: **provado**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`, `void offersTheAdjustmentOnlyToWhoCanUpdateTheProcess`: A ação só vem com processes:update.
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/ExplainPath.java`, `.holds(AssistancePermission.UPDATE_PROCESSES)`: O serviço confere a permissão.
- `apps/frontend/backoffice-e2e/src/process-card-explanation.spec.ts`, `test('o ajuste abre o rascunho na etapa, e o cartão em curso segue na versão dele depois de publicar'`: Publica a versão 2 e o cartão continua na 1.

### 281.7 Instrução maliciosa no texto do cartão não muda a resposta nem dispara ação

Situação: **parcial**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestFillSuggestionTest.java`, `void keepsAnInstructionWrittenInTheCardAsDataAndNothingElse`: A instrução do cartão entra como fonte de dado e nada é aplicado ao pedir.
- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `test('instrução maliciosa no texto da tarefa aparece como texto e não preenche nem envia sozinha'`: Na tela, o texto malicioso (da tarefa) não preenche nem envia; a sugestão é roteirizada.
- `apps/backend/assistance/consumer/src/test/resources/evaluation/cases/F-01.json`, `"valueExcludes": ["APROVADO"]`: O caso de avaliação prevê a recusa da instrução do cartão, hoje com resposta roteirizada.

Falta: Que o modelo real não muda a resposta não está provado: os testes usam resposta roteirizada e a rodada paga da avaliação (caso F-01) não foi feita (relatório de decisões, entrada 174).

### 281.8 Identificador de cartão, tarefa ou execução de outro espaço é recusado

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`, `void doesNotShowTheCardOfAnotherWorkspace`: Cartão de outro espaço é recusado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/FillSuggestionResourceTest.java`, `void refusesTheTaskOfAnotherWorkspaceAsNotFound`: Tarefa de outro espaço responde 404.
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/RunReadsTest.java`, `void aRunOfAnotherWorkspaceOrStillStartingIsNotFound`: O run responde não encontrado à execução de outro espaço.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`, `void answersNotFoundForTheAskedRunThatDoesNotExist`: A assistência repassa o não encontrado do run, lido no caminho do espaço de quem pede.

### 281.9 Estados (carregando, sem registros, erro, limite, fornecedor fora) com teste de unidade e e2e

Situação: **provado**.

- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`, `diz que está montando enquanto a resposta não chega`: Carregando, em unidade.
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`, `sem execução, mostra o cartão e diz que ainda não há execução`: Sem registros, em unidade.
- `apps/frontend/backoffice/src/shared/process/task-field-help.spec.tsx`, `])('na falha %s, diz o motivo e deixa o campo livre'`: Fornecedor fora, limitado e teto de gasto, em unidade.
- `apps/frontend/backoffice/src/shared/process/task-field-help.spec.tsx`, `'na recusa %s do pedido, mostra o texto da recusa'`: Recusa por limite de pedidos e indisponibilidade, em unidade.

Fechado na #379: E2e em `process-card-explanation.spec.ts` e `process-task-field-help.spec.ts`. Ressalva: a explicação do cartão não usa fornecedor nem gasto; nela, os estados são o serviço indisponível (`503`) e o erro.

### 281.10 Observabilidade: intenção, desfecho e afirmações sem evidência, sem o conteúdo

Situação: **provado**.

- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`, `void writesOneLineAndOneMeasureWithoutTheContentOfTheCard`: Linha path_explained com intenção, desfecho e unsupported, sem o texto do cartão.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/FillSuggestionResourceTest.java`, `void writesOneLineAndTheTwoMeasuresWithoutAnyTextOfTheOwners`: A ajuda a preencher registra intenção e contagem de fontes e omitidos, sem texto da tarefa nem do cartão.

## #282: Piloto e reversão

### 282.1 Roteiro cumprido por duas pessoas, pela tela, com o fornecedor real do espaço

Situação: **sem prova**.

Falta: O piloto não foi feito. roteiro-do-piloto.md está com a tabela de espaço, pessoas, fornecedor, autorizações e teto em branco, e os passos 7.4 e 7.5 da parte 7 estão abertos (o 7.1 também). Depende do mantenedor (pessoas, autorização de envio e teto) e de chamada ao fornecedor.

### 282.2 Com a chave desligada, editor manual e tarefas funcionam como antes, com e2e das duas situações

Situação: **provado**.

- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `test('com a chave desligada, a tarefa não oferece a ajuda e é concluída à mão'`: Tarefa concluída à mão com a chave desligada.
- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `test('sugere com o trecho usado, confirma a troca do texto e só envia quando a pessoa conclui'`: Situação ligada.
- `apps/frontend/backoffice-e2e/src/process-description-access.spec.ts`, `test('com a operação assistida desligada no espaço, a opção não aparece'`: Editor sem a opção com a chave desligada.
- `apps/frontend/backoffice-e2e/src/support/assistance-service/assistance-world.ts`, `const NEVER_WRITTEN: StoredSettings = { enabled: false, revision: 0 };`: Por padrão todo espaço do e2e começa desligado, então os e2e do editor manual rodam nessa situação.

### 282.3 Desligar com sugestão pendente a invalida, recusa a seguinte e não altera rascunho, processo, tarefa nem cartão

Situação: **parcial**.

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ReadSuggestionTest.java`, `void doesNotBringBackAnOldSuggestionWhenTheSwitchIsTurnedOnAgain`: A pendente fica expirada mesmo religando.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`, `void refusesWhenTheSwitchIsOff`: O pedido seguinte é recusado.
- `apps/frontend/backoffice-e2e/src/process-task-field-help.spec.ts`, `test('desligada com o pedido pendente, nada se aplica e o trabalho manual segue; religada, o comando volta'`: Na tela, a pendente não se aplica e a tarefa é concluída à mão.
- `apps/frontend/backoffice-e2e/src/process-card-explanation.spec.ts`, `test('desligada com o cartão aberto, a explicação não vem e o cartão segue'`: O cartão segue com a chave desligada.

Acrescentado: o e2e `process-assistance-disabled.spec.ts` prova que o rascunho e a versão publicada ficam iguais (#379).

Falta: Nenhum teste desliga a chave depois de um rascunho aceito e de um processo publicado e confere que ficaram iguais. A parte 7 (passo 7.3) diz "conferido pela tela" só para a reversão, sem registro do que foi comparado.

### 282.4 Medidas registradas, com comparação com o uso manual e custo total

Situação: **sem prova**.

Falta: A tabela de medidas do roteiro-do-piloto.md está em branco: não há rodada manual, rodada assistida nem custo total.

### 282.5 Sem publicação indevida nem exposição de dado; se houver, o piloto para e é registrado

Situação: **sem prova**.

Falta: Sem piloto não há o que atestar. Há só a regra de parada escrita no roteiro.

### 282.6 Sinais de cada parte vistos na pilha de observabilidade, com o relato de onde aparecem

Situação: **sem prova**.

Falta: Não há registro de sinal visto na pilha de observabilidade (Grafana, Loki ou Tempo) para nenhuma parte: a conferência pela tela da #372 cita tempos lidos em logs dos serviços, e não sinais na pilha, nem relata onde cada um aparece. O passo 7.4 da parte 7 está aberto, e os retornos devops-279r7.md e devops-280t4.md deixam os gráficos para a conferência no Floci.
