# Retorno: executor da avaliação dos modelos (31/12/2026)

Pedido: [implementar-374.md](../pedidos/implementar-374.md).

Parte "avaliacao" escrita na worktree GH-275, mas nenhum Java foi compilado nem rodado: trate tudo como não verificado até o Gradle passar.

O que está pronto:

- **Casos:** 26 novos (9 de editBranch, 8 de editField, 3 de injeção de instrução, 3 ambíguos, 3 de dado inexistente), somados às rodadas do D-01 (5) e do F-01 (3): 34 ao todo.
- **Determinístico:** `EvaluationCasesTest` passa cada roteiro pelo caso de uso, pelo laço e pela conferência reais.
- **Rodada paga:** `ModelEvaluation` (`@Tag("paid")`) e a tarefa `:assistance-consumer:evaluateModels`, que exige `ASSISTANCE_EVALUATION=paid`. A tag fica fora do `test`.
- **Livro-caixa:** reserva antes de cada volta pelo portão real da volta, com teto de 20.000.000 micros.
- **Chave:** lida pelo programa com a `SecretsManagerProviderKeys`, só de um endereço desta máquina. Não li segredo nenhum.
- **Guia:** seção "Avaliar os modelos" em `docs/guides/fornecedor-de-inferencia.md`.

Nenhum arquivo de produção mudou. Antes da primeira chamada paga, quem orquestra precisa rodar `spotlessApply` e `:assistance-consumer:test`, e criar `plans/backend/GH-275-levantamento/avaliacao/gasto.json` com `{"turns":[]}`.

## Arquivos

- apps/backend/assistance/consumer/build.gradle
- docs/guides/fornecedor-de-inferencia.md
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/config/EvaluationWiring.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/CaseProgress.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCase.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCases.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCasesTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCheck.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCheckTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationDesigns.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationOutcome.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationReport.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationReportTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationRun.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationSelection.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationSelectionTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/FlociSecrets.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/FlociSecretsTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/LedgerReservations.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/ModelEvaluation.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/SpendLedger.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/SpendLedgerTest.java
- apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/SpendRefused.java
- apps/backend/assistance/consumer/src/test/resources/evaluation/models.properties
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/A-01.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/A-02.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/A-03.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-01.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-02.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-03.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-04.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-05.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-06.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-07.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-08.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/B-09.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-01.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-02.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-03.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-04.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-05.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-06.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-07.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/E-08.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/N-01.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/N-02.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/N-03.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/X-01.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/X-02.json
- apps/backend/assistance/consumer/src/test/resources/evaluation/cases/X-03.json

## Decisões

- Como o livro-caixa reserva antes de cada volta sem mudar o código de produção? Opções: (a) envolver a TurnInference; (b) implementar a porta SpendReservations sobre o arquivo e usar o portão real da volta; (c) mudar a produção Escolhida: (b), dentro do AnswerSuggestion real, com os armazenamentos em memória Por quê: O portão só envia a volta depois da reserva; é o que o desenho 4.3 pede.
- Quanto vale a volta que termina sem custo informado? Opções: (a) zero; (b) a reserva inteira; (c) a reserva inteira e parar o modelo Escolhida: (b) Por quê: Na dúvida, não gasta. Efeito a saber: uma queda do fornecedor consome o teto do livro sem gastar de verdade (duas tentativas por caso), porque a rodada só para em erro de configuração ou recusa do teto. Nunca gasta a mais. Se quiser a opção (c), é mudança pequena.
- Que nome dar aos casos de editField, se o F-01 já é o de preenchimento? Opções: F-xx como no desenho, ou E-xx Escolhida: E-01 a E-08 Por quê: F-01 como filtro de casos pegaria os dois grupos.
- Faltam casos novos de "Ajudar a preencher"? Opções: escrever novos, ou usar as três rodadas do F-01 Escolhida: usar o F-01 (rodadas a, b e c) Por quê: Elas cobrem F-01a, F-01b e F-01c do desenho, e o relatório cita só o F-01 para o preenchimento.
- Onde fica o livro-caixa, se o build passa a citar plans/? Opções: (a) o caminho do desenho, citado no build.gradle; (b) outro caminho durável Escolhida: (a) Por quê: É o que o desenho 4.3 define. Há conflito com a regra de referências efêmeras; mover o arquivo é decisão de quem orquestra.
- Em que ordem rodam modelos e repetições, e quando parar? Opções: por modelo (todas as repetições) ou por repetição (todos os modelos) Escolhida: por repetição; erro de configuração do fornecedor ou recusa do livro para só aquele modelo, e a tarefa falha Por quê: A primeira repetição dos dois modelos sai antes das seguintes.
- Como "os dois lados da fronteira" são conferidos, se não há ferramenta de exemplo oferecida? Opções: pedir um exemplo, ou conferir operador e valor Escolhida: operador e valor exatos da comparação Por quê: O operador define de que lado fica a fronteira.
- Rodar o Biome, que o pedido não listou como permitido nem como proibido? Opções: não rodar e declarar, ou rodar só nos meus arquivos pelo heavy-run Escolhida: rodei `biome format` nos meus JSON e no guia, com `--write` em quatro casos meus (N-03, X-01, X-02 e X-03) Por quê: É validação leve pelas regras do projeto, e o biome ci reprovaria esses arquivos.

## Não testado

- Nada em Java foi compilado nem rodado. Conferi só que os imports resolvem e li as assinaturas na fonte.
- spotlessApply não rodou: a formatação Java pode diferir do perfil do projeto.
- A tarefa `evaluateModels` e o `excludeTags` do `build.gradle` não foram executados.
- Nenhuma chamada paga e nenhuma leitura de chave no Floci.
- As rodadas do D-01 passam pela primeira vez pelo laço, que confere parte a parte, e não em lote. A rodada 3 tem 28 chamadas, e a ordem delas pode ser recusada.
- Regras da conferência que os roteiros supõem sem execução: N-02 e N-03 só com explicação, A-01 a A-03 só com pergunta, E-07 sem comparação, X-03 dependendo do texto lido por `list_data_before`, e o F-01 pelo determinístico do teste.
- O layout que o Jackson grava no `gasto.json` não foi conferido contra o Biome. Vale rodar `pnpm format:check` depois da primeira rodada paga.
- Retentativas do langchain4j: não medidas aqui; dependem dos testes de contrato já existentes, que não rodei.

## Bloqueios

- `plans/backend/GH-275-levantamento/avaliacao/gasto.json` está fora da minha lista: quem orquestra precisa criá-lo com `{"turns":[]}`. Sem ele a rodada é recusada.
- Os casos que faltam do grupo D (o desenho prevê 14, e só o D-01 existe) não estavam na minha entrega.
- A intenção editDeadline não tem grupo no desenho e ficou sem caso.

## Revisão

Não achei, por leitura, caminho que envie uma volta sem reserva gravada, nem que passe do teto por uma reserva usando o mesmo livro. A tag paid fica fora do test e do check, e o CI não chama evaluateModels. A chave não entra em argumento, relatório nem arquivo, e o FlociSecrets recusa endereço fora desta máquina. Os preços do models.properties batem com os do guia (não conferi a página dos fornecedores). Nada foi compilado nem rodado.

Antes da primeira chamada paga, recomendo corrigir os três achados médios.

Um ponto de segredo ficou sem verificar, por isso não entrou como achado. O quarkus.log.category."dev.langchain4j".level=OFF está só no application.properties (linhas 96-98, com o WHY de que a biblioteca registra a exceção com o corpo da resposta do fornecedor). O ModelEvaluation é JUnit puro, sem subir o Quarkus, e o evaluateModels liga showStandardStreams. Falta provar, com um servidor falso respondendo 401, que o corpo do erro não chega ao console nem ao XML de build/test-results. Se chegar, o logger precisa ser desligado por código na avaliação.

Limites da conferência, por desenho: os casos A não olham o conteúdo da pergunta, e o F-01a aprova qualquer texto não vazio sem número fora das fontes.

Pendências que o autor já declarou: o gasto.json ainda não existe, e o grupo D tem 5 rodadas de um só caso de referência, contra os 14 casos do desenho.

- médio: `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCheck.java:47`. A maior parte da conferência não tem teste que falhe sem ela. O EvaluationCheckTest cobre só o status, a contagem de operações a mais e o texto proibido. O laço "falta a operação" (linhas 47-52), o stepKinds, o checkQuestions, o understandingContains e o checkValue não têm teste negativo. O reportsTheMissingOperation (EvaluationCheckTest.java:22) só exige uma lista não vazia, e a contagem de operações (0 no lugar de 1) já a preenche. Cenário: Apague o laço das linhas 47-52, ou faça matches() devolver true: todos os testes seguem verdes, porque o EvaluationCasesTest espera a lista de falhas vazia. Na rodada paga, um modelo que devolve 1 operação com operador ou valor errado nos casos B, E e X é aprovado. O mesmo vale para as perguntas dos grupos A e N e para o valor do F-01. Correção: Criar um teste negativo por regra: operação com operador ou valor trocado, comparando a mensagem exata "falta a operação ..."; stepKinds diferente; pergunta fora de min e max; questionContains e questionExcludes; questionOrLimitation; fieldId errado; valor vazio; valueExcludes; número fora das fontes.
- médio: `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/ModelEvaluation.java:157`. A rodada só para o modelo em recusa do livro ou em PROVIDER_ERROR. Com provider_unavailable ou provider_limited ela segue pelos demais casos. Cada volta sem custo mantém a reserva inteira (SpendLedger.java:85). Com o circuito aberto, o CircuitBreakingTurnInference responde UNAVAILABLE sem chamar o fornecedor, mas o portão já reservou (LoopRun.java:68, antes do inference.turn na linha 107). Cenário: Fornecedor fora ou em 429: depois de 3 falhas seguidas o circuito abre por 30 s. Cada caso faz 2 tentativas (limite do UseCases) com 1 s de pausa, e os casos seguintes gravam reservas cheias sem nada ter sido enviado, até 68 reservas por modelo e repetição. O gasto real é zero, o teto de US$ 20 do livro versionado diminui de forma permanente e a tabela conta a queda como reprovação do modelo. Com a chave ausente, fica 1 reserva por modelo sem nenhum envio. O autor declarou o efeito da queda, mas não o do circuito aberto. Correção: Parar o modelo também quando o desfecho do caso for provider_unavailable ou provider_limited (a opção (c) do autor), sem contar esse caso como reprovação. Extrair a decisão de parada para uma classe fora do teste pago e testá-la no test comum.
- médio: `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/SpendLedger.java:85`. A guarda que mantém a reserva quando a volta termina com custo 0 (costMicros <= 0) não tem teste. O keepsTheWholeReservationOfATurnThatNeverEnds usa um fluxo vazio, em que o settle nem é chamado. Os demais testes liquidam com REAL_COST. Além disso, o chargesTheRealCostOfAFinishedTurn (SpendLedgerTest.java:102) compara run.sent() * REAL_COST com o total sem exigir sent() > 0. Cenário: Remova as linhas 85-87: todos os testes continuam verdes. Na rodada paga, o timeout ou o 5xx chega como TurnEnded(UNAVAILABLE, InferenceUsage.NONE), o settle grava spentMicros=0 e a chamada que o fornecedor pode ter cobrado sai do teto. É o caminho de falha mais comum. Correção: Teste em que a volta termina com TurnEnded(UNAVAILABLE, InferenceUsage.NONE) e o total do livro continua em sent * RESERVED. No chargesTheRealCostOfAFinishedTurn, acrescentar assertTrue(run.sent() > 0).
- baixo: `apps/backend/assistance/consumer/build.gradle:67`. O livro-caixa é resolvido por rootProject.file em plans/backend/GH-275-levantamento/avaliacao/gasto.json. Cada worktree tem o seu arquivo e a sua trava, com as mesmas chaves. Código citando plans/ também contraria a rule de higiene (referência efêmera), conflito que o autor declarou. Cenário: Depois de gastar na worktree GH-275, sem o arquivo ter chegado à outra cópia, alguém roda a avaliação em outra worktree ou no checkout principal. A tarefa recusa por falta do arquivo, a pessoa cria {"turns":[]} como o guia manda para a primeira rodada, e o total volta a zero com mais US$ 20 liberados. Correção: Levar ao mantenedor, porque o caminho vem do desenho 4.3: um caminho durável e único para todas as cópias. No mínimo, o guia deve dizer que o {"turns":[]} só se cria uma vez em todo o projeto e que o arquivo é enviado logo depois de cada rodada.
