# Retorno: prova de ponta a ponta das fatias da jarvis

Data: 27/12/2026. Arquivo de dados: `tmp/bpmn-13/fatias-jarvis.py`. Saídas do programa: `tmp/bpmn-13/prova-das-fatias.md` e `tmp/bpmn-13/provas-fatias.json`. O programa roda até o fim: 27 issues, 41 elementos.

**A condição de fim do pedido não foi atingida.** Além das faltas do ambiente local, o programa imprime 14 faltas "sem prova", e o `.md` e o `.json` saem com "None." nas linhas delas, em 8 issues (#192, #193, #198, #208, #210, #217, #218 e #221). Nenhuma foi calada com `SEM`. Não publicar o texto dessas 8 sem resolver.

Nada de código, GitHub ou validação foi tocado.

## Sem prova

Caminhos: `E/` é `apps/frontend/backoffice-e2e/src/`; `P/` é `apps/frontend/backoffice/src/app/(painel)/processos/`.

O programa só lê `.ts` e `.java`. Onde a única prova de tela é um teste de componente `.spec.tsx`, a parte fica aqui, com a citação.

| Issue | Elemento                       | Parte             | O que existe e o que falta                                                                                                                                                                                                             |
| ----- | ------------------------------ | ----------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #192  | Borda de escalação             | Simulada          | `E/process-escalations.spec.ts:85` só informa a escalação do processo chamado, sem afirmar a borda que captura. O teste de ciclo do `SimulationTest` é de temporizador. Falta um caso em que a simulação captura a escalação na borda. |
| #193  | Borda de mensagem              | Simulada          | `P/simulation-delivery.spec.ts:50` só calcula quem recebe a mensagem; `P/simulation-event-answers.spec.tsx:236` entrega pela tela a mensagem de uma borda, em `.tsx`. Falta caso no `SimulationTest` (ou e2e) em que a borda dispara.  |
| #193  | Borda de sinal                 | Montada pela tela | Nenhum e2e adiciona sinal a um evento de borda. `E/process-boundary-messages.spec.ts:150` é só execução. Falta o e2e que escolhe o sinal na borda.                                                                                     |
| #198  | Início com várias saídas       | Montada pela tela | Só o modelo: `P/model/connections.spec.ts:317` (e `block-specs.spec.ts:106`). Falta o e2e que puxa duas ligações do Início.                                                                                                            |
| #198  | Início com várias saídas       | Simulada          | Nenhum caso no `SimulationTest` nem no e2e.                                                                                                                                                                                            |
| #208  | Lançar escalação no fluxo      | Montada pela tela | Nenhum e2e configura a escalação no "Lançar evento"; o `.tsx` que a lança (`P/properties/event-definitions.spec.tsx:623`) monta um Fim.                                                                                                |
| #210  | Captura intermediária de sinal | Simulada          | `E/process-signals.spec.ts:89` entrega o sinal a uma borda, e `aProcessWithEveryEventIsSimulatedToTheEnd` não entrega o sinal à espera `ws`. Falta caso que entrega o sinal ao "Aguardar evento".                                      |
| #217  | Fim de mensagem                | Montada pela tela | Só `.tsx`: `P/properties/event-definitions.spec.tsx:499` escolhe a mensagem no Fim. Nenhum e2e.                                                                                                                                        |
| #217  | Fim de mensagem                | Simulada          | Nenhum caso com mensagem no Fim.                                                                                                                                                                                                       |
| #218  | Fim de erro                    | Simulada          | `E/process-errors.spec.ts:177` é falha de atividade, não o Fim.                                                                                                                                                                        |
| #218  | Fim de escalação               | Simulada          | Só a escalação do processo chamado (`E/process-escalations.spec.ts:85`, resposta do serviço simulada) e o "Lançar evento" no `SimulationTest`.                                                                                         |
| #218  | Fim de sinal                   | Montada pela tela | Só `.tsx`: `P/properties/event-definitions.spec.tsx:640` cria o sinal no Fim. Nenhum e2e.                                                                                                                                              |
| #218  | Fim de sinal                   | Simulada          | Nenhum caso com sinal no Fim.                                                                                                                                                                                                          |
| #221  | Conclusão com vários caminhos  | Simulada          | `SimulationTest` só termina caminho único ou por término. Falta um caso com paralelo que chega a dois Fins.                                                                                                                            |

## Sem rodada

Nenhum caso da jarvis usa estes elementos. A forma mais curta de incluir cada um:

| Issue | Elemento                        | Como incluir num caso que já existe                                                                                                                                                                                                                                       |
| ----- | ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #182  | Tarefa de envio                 | A friday já rodou: "8.6 e 8.7: a mensagem com cliente e itens chega, aparece na tarefa seguinte e segue remontada". Na jarvis: tarefa de envio antes do Fim de `Quem manda` (`1-mensagens-e-sinais.spec.ts:144`).                                                         |
| #182  | Tarefa de recebimento           | O mesmo caso "8.6 e 8.7" da friday.                                                                                                                                                                                                                                       |
| #185  | Interface e operação declaradas | A friday já rodou: "P7: a operação do contrato consulta e reserva no serviço" e "P7: a operação SOAP leva objeto e lista". São interfaces vindas de contrato importado.                                                                                                   |
| #185  | Operação escolhida no bloco     | Os mesmos casos P7 (`friday/5-contrato-importado.spec.ts` usa `operationRef`).                                                                                                                                                                                            |
| #198  | Mais de um Início no processo   | "o tempo, o sinal e a mensagem criam o cartão e a execução" tem três Inícios, todos por evento (`3-inicios-decisao-e-chamada.spec.ts:66`), e nenhum sem gatilho escolhido pelo vínculo. Incluir um Início sem gatilho nesse processo, com um vínculo manual ou de coluna. |
| #198  | Início com várias saídas        | Em "a execução com vários caminhos só termina no último" (`6-tudo-num-processo.spec.ts:81`), sair do Início com duas ligações.                                                                                                                                            |

**Pergunta:** posso citar os casos da friday para as quatro linhas da #182 e da #185? O programa aceita o título; o pedido lista só os casos da jarvis, por isso não citei.

## Faltas do ambiente local (casos citados com último resultado FALHOU)

- "o tempo, o sinal e a mensagem criam o cartão e a execução, uma vez por ocorrência" (#199, #200, #201)
- "a coluna cheia guarda a ocorrência, e o cartão nasce quando abre vaga" (#199)
- "a coluna cheia recebe o cartão acima do limite quando a pessoa escolheu assim" (#199)
- "dois processos que se iniciam por sinal param no limite da cadeia" (#200)
- "o término retira os itens do \"para cada\" e a tarefa avulsa, e a tela conta o que saiu" (#216)

## Dúvidas e decisões

1. **Elementos por fatia** (o texto das issues não os numera). Cada elemento ficou numa fatia só: o Fim de erro, de escalação e de sinal na #218; as bordas na #192 e na #193; o lançamento intermediário de escalação na #208. Na #183, chave e prazo de retenção viraram um elemento. A correlação por predicado (várias esperas) da #184 ficou dentro da assinatura, sem elemento próprio.
2. **#221**: tela e validação marcadas como "não se aplica" (a conclusão é regra de execução, sem nada a configurar). Confirmar antes de marcar a caixa.
3. **Simulação pelo e2e**: nos casos de `E/`, a resposta do serviço de simulação é simulada no navegador; eles provam a tela, e não a regra. É a única prova de simulação em #181, #193 (borda de sinal) e #200.
4. **#181, sinal externo**: a prova de "Simulada" é a mesma do sinal interno (`E/process-signals.spec.ts:89`), porque a simulação não distingue a origem.
5. **#215**: a prova de "Montada pela tela" (`E/process-flow-events.spec.ts:56`) monta marco, tempo, mensagem e término; não monta sinal, erro nem escalação. A de "Validada" (`:174`) cobre só a espera sem evento.
6. **#189**: "Montada pela tela" das duas modalidades usa o mesmo teste (`E/process-editor-acceptance.spec.ts:199`); a validação não cobre "em toda atividade", só os dois modos.
7. **`.tsx`**: o programa não lê teste de componente. A #217 e o Fim de sinal da #218 têm prova de tela só ali (e a #208, só a configuração no Fim). Se valer como prova, o programa precisa aceitar `.tsx`.
8. **Suíte de conformidade**: citei só os casos do `EndEventCases` (#216, Fim de sinal da #218 e #221). Nas demais partes, "Executada pelo motor" se apoia no worker, no interpretador e na fila.
