# GH-97: relatório de decisões

Relatório da issue [#97](https://github.com/mateusmacedo/process-platform/issues/97), "Esperar a pausa nos testes do run-worker antes de mandar a decisão", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-97-pausa-nos-testes-do-run-worker.md](./GH-97-pausa-nos-testes-do-run-worker.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Corrigir o teste ou repetir o job (21/12/2026, 19:35)

- **Questão**: o `Checks` do PR #94 reprovou num teste que a #92 só tocou nos imports e que passa na máquina.
- **Opções**: 1) corrigir a corrida do teste antes do merge; ganha: a esteira que reprova é falha de processo, e a causa fica corrigida (rule `local-ci-first`); 2) repetir o job; perde: a corrida volta em outro PR.
- **Escolhida**: 1.
- **Por quê**: A esteira que reprova é falha de processo, e corrigir a causa evita que a corrida volte em outro PR, o que repetir o job não faria.
- **Fonte**: o log do job (execução 50913122006: `aRunWithTwoBranchesInProgressPausesOnlyAtTheSafePoint`, `InterpreterWorkflowPauseTest.java:60`) e o teste rodado sozinho na máquina (8 de 8).

### Onde corrigir (21/12/2026, 19:35)

- **Questão**: a decisão que chega antes do sinal de pausa é aceita, e isso é o comportamento certo; o teste é que precisa da pausa aplicada antes da decisão.
- **Opções**: 1) o teste esperar a query `view()` mostrar a pausa, por um auxiliar do `WorkflowRig`; ganha: muda só o teste, e a query só responde `paused` depois de o handler do sinal rodar; 2) trocar a pausa de sinal por update; perde: muda o contrato do workflow e o `run`, que manda o sinal, fora do escopo; 3) esperar o resultado da pausa (`nextResult`); perde: com um ramo em andamento, a pausa só é informada no ponto seguro, depois da decisão que o teste quer recusar.
- **Escolhida**: 1, com prazo de 10 s e falha clara se a pausa não aparecer.
- **Por quê**: Muda só o teste, e a query `view()` só responde `paused` depois de o handler do sinal rodar, enquanto trocar a pausa de sinal por update mudaria o contrato do workflow e esperar o `nextResult` só informaria a pausa depois da decisão que o teste quer recusar.
- **Fonte**: `RunView.paused` (`RunView.java:19`) e `InterpreterWorkflow.view()` (linha 591).

### Quais testes mudam (21/12/2026, 19:35)

- **Questão**: outros testes também chamam `pause()` antes de uma decisão.
- **Opções**: 1) só o que manda o update logo depois do sinal e espera a recusa da pausa; ganha: os outros não têm a corrida; 2) todos os usos de `pause()`; perde: o `refusesADecisionAndIgnoresThePauseBeforeTheGraphIsLoaded` ignora a pausa de propósito, e a espera nunca terminaria.
- **Escolhida**: 1.
- **Por quê**: Os outros usos não têm a corrida, e mudar todos quebraria o `refusesADecisionAndIgnoresThePauseBeforeTheGraphIsLoaded`, que ignora a pausa de propósito e cuja espera nunca terminaria.
- **Fonte**: os 23 usos de `pause()` nos testes do `run-worker`, um a um.

### Levar no PR #94 (21/12/2026, 19:35)

- **Questão**: a correção pode ir num PR próprio ou no PR que a esteira reprovou.
- **Opções**: 1) um commit no PR #94, que fecha também a #97; ganha: o PR passa sem novo rebase nem force push, e o teste fica no formato da #92; 2) um PR próprio antes; perde: a branch da #92 precisaria de outro rebase e de outro force push, e o arquivo de teste conflita nos imports.
- **Escolhida**: 1.
- **Por quê**: O PR passa sem novo rebase nem force push e o teste fica no formato da #92, enquanto um PR próprio exigiria outro rebase e outro force push, com conflito nos imports.
- **Fonte**: o diff da #92 no `InterpreterWorkflowPauseTest.java` (os imports).

### Pós-merge (21/12/2026, 20:07)

- A correção entrou no PR #94 (`91d4f6ffa`), e o `Checks` passou na rodada seguinte, com o `run-worker:test` verde. A #97 fechou com o `Target date` de 21/12/2026.
