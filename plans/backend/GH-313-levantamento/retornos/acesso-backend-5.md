# Retorno do backend: a etapa espera o acesso voltar (`run/worker`, entradas 29 e 62)

Nada foi compilado, formatado nem rodado: o Gradle é de quem orquestra.

## Arquivos

Em `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`:

| Arquivo                             | Mudança                                                                                                    |
| ----------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| `DirectoryFailures.java` (novo)     | classifica a falha em `AccessUnavailable` (rede, prazo, `401`, `429`, `5xx`) ou `AccessAnswered` (o resto) |
| `DirectoryConsultation.java` (novo) | a consulta no workflow: 5 tentativas, espera, linhas e medida                                              |
| `EngineActivities.java`             | `resolveCandidates` lança a falha tipada, sem log                                                          |
| `RunActivityCalls.java`             | a consulta passa à `DirectoryConsultation`; saem `DIRECTORY_OPTIONS` e o seu stub                          |
| `WorkflowMeasures.java`             | `accessUnavailable(reason)`                                                                                |
| `CandidateDirectory.java`           | Javadoc que ficaria falso                                                                                  |

O `build.gradle` não mudou.

## Como a espera funciona

1. A primeira consulta usa 5 tentativas, mas `AccessUnavailable` não repete nela (`setDoNotRetry`).
2. Sem resposta do `access`, o workflow registra a linha e a medida e chama a mesma atividade por um segundo stub, sem limite de tentativas, com o intervalo de `ACTIVITY_OPTIONS` (1 s, dobrando, teto de 1 min). Quem repete é o motor, e o histórico não cresce com a queda.
3. Recusa durante a espera (`AccessAnswered`) volta às 5 tentativas contadas. Se o `access` cair no meio delas, volta a esperar, sem nova linha nem medida.
4. O cancelamento do workflow chega como `ActivityFailure` com `CanceledFailure` e é relançado.

## O que ver em log e medida

| Sinal                                                                                                                       | Quando                                                        |
| --------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| `WARN` `Access unavailable service=run-worker reason=<status_401\|status_429\|status_5xx\|timeout\|network> action=waiting` | uma vez, ao começar a espera                                  |
| medida `AccessUnavailable`, propriedade `reason`                                                                            | uma vez, junto da linha                                       |
| `INFO` `Access answered again service=run-worker waitedMs=<n>`                                                              | quando a espera acaba, inclusive se acabar em recusa esgotada |

- As chaves de workspace e operação devem sair pelo `CorrelatedLines`. O teste cobra isso, e não foi rodado.
- A linha do fim não sai quando a execução é cancelada durante a espera.
- Uma espera que nunca acaba deixa só a linha e a medida do começo: o alerta do devops (entrada 29) precisa partir delas.

## Decisões

| Questão                               | Opções                                                                                   | Escolhida | Por quê                                                                                                                                                                              |
| ------------------------------------- | ---------------------------------------------------------------------------------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Quem repete durante a espera          | (a) laço no workflow com `Workflow.sleep`; (b) segundo stub sem limite de tentativas     | b         | (a) cresce o histórico a cada tentativa; (b) é a proposta 4.2, item 2 (`acesso-backend-4.md`)                                                                                        |
| Linha e medida                        | (a) na atividade; (b) no workflow                                                        | b         | entrada 62, questão 1. Desvio do item 1 da 4.2                                                                                                                                       |
| `401` e `429`                         | recusa; espera                                                                           | espera    | entrada 62, questão 2                                                                                                                                                                |
| `Workflow.getVersion` (`access-wait`) | (a) sem marcador, como propunha a 4.2; (b) com marcador, só no ramo da indisponibilidade | b         | na troca, um worker antigo pode abrir a etapa depois de uma falha já tipada; sem marcador, o novo divergiria no replay. Segue o padrão de `ProjectionBatches.java:51`. Desvio da 4.2 |
| Recusa durante a espera               | (a) repetir sem limite; (b) voltar às 5 tentativas                                       | b         | o pedido mantém as 5 tentativas para as outras falhas                                                                                                                                |
| Onde fica a lógica do workflow        | (a) `RunActivityCalls`; (b) classe própria                                               | b         | a classe já reúne todas as chamadas; a espera tem estado e sinais próprios                                                                                                           |
| `AccessFailures` da `rest-errors`     | (a) declarar a lib no `run-worker`; (b) classificação própria                            | b         | a tabela do worker difere em `401` e `429`, e o `build.gradle` fica intacto                                                                                                          |

## Replay

- Histórico antigo não traz o tipo `AccessUnavailable`: segue pelo caminho de hoje, sem comando novo. O `candidate-directory-unreachable.json` grava `java.lang.IllegalStateException`.
- Execução que estava nas 5 tentativas na hora da troca passa a esperar, se a falha final vier de um worker novo.

## Consequências e riscos (pela leitura do código, não testados)

- **Voltar o worker à versão anterior com execuções em espera**: o código antigo não conhece a segunda atividade gravada, e essas execuções devem falhar por não determinismo até o worker novo voltar.
- **A execução fica parada durante a espera**: `candidates().open` é chamado de forma síncrona (`InterpreterWorkflow.java:2835`). Sinais e updates da mesma execução, inclusive o `terminate` da migração e decisões de ramos paralelos, devem esperar o `access` voltar. É o custo aceito na entrada 29 (“a etapa demora”), mas alcança mais que a etapa.
- **Oscilação**: recusa e queda alternadas criam uma atividade a cada volta, e o histórico cresce nesse caso.
- **Corpo ilegível**: se o cliente REST entregar erro de leitura como `ProcessingException`, ele conta como `network` e a etapa espera. Não conferido.
- O SDK do Temporal pode registrar um aviso próprio a cada tentativa que falha, como já acontece com as outras atividades. Não conferido.

## Para rodar

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :run-worker:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :run-worker:test'
```

## Pendências e outros papéis

- Compilação e testes.
- Documentação (`run/worker/README.md`, fora do meu limite): a seção “Candidatos achados no diretório” diz “A atividade tenta 5 vezes e desiste”, e a tabela de logs não tem as duas linhas novas. Conferir também o ADR 0058.
- Devops: alerta sobre `AccessUnavailable` do `run-worker`.
- Qa (sugestão): recusa no meio da espera e replay de um histórico com o marcador `access-wait`.
