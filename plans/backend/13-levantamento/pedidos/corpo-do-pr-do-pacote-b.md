## Resumo

Segunda parte da entrega 13 (eventos de borda), com a tela das interfaces e operações que faltava na parte 1 e o registro dos erros que só o navegador vê.

- **Tela dos serviços e dos contratos (#185)**: as abas de mensagens e de operações do diálogo Definições, a escolha da operação na tarefa de serviço e o aviso levando à aba certa.
- **Núcleo da borda (#189, #190, #192 e #193)**: a borda de tempo com data ou duração, a borda de erro, de escalação, de sinal e de mensagem em todo tipo de atividade que a admite, interrompendo ou não; o caminho da borda no interpretador, a validação e a simulação. Catálogo de nós na versão 10 e semântica 5.
- **Compatibilidade**: na semântica 5 a borda de tempo dispara pelo relógio; a versão publicada antes continua com a borda oferecida à pessoa, sem disparo automático. O hash das versões já publicadas não muda.
- **A borda que a pessoa registra**: na semântica 5, a pessoa também registra o erro e a escalação que têm definição; sinal, mensagem e tempo só acontecem pelo gatilho.
- **Execução da borda (#189, #190, #192 e #193)**: um relógio por borda e ativação, que atravessa a pausa, o incidente, a tarefa reaberta e a migração sem mudar de instante; o disparo que interrompe cancela a atividade em curso e retira as tarefas, os itens e a execução filha; o fato `run.boundary-triggered.v1`, com a borda, o gatilho e o que foi cancelado; as bordas armadas na leitura da execução.
- **Tempo que se repete (#191)**: o ciclo do ISO 8601 (`R5/P1D`), de 1 minuto para cima. Cada ocorrência conta do começo da contagem e leva o número dela no fato e na leitura; as que venceram com o worker parado disparam todas, em ordem. A repetição que não se calcula abre o incidente `timer-not-evaluated`, e a atividade segue sem a borda.
- **Recomeço do histórico**: a execução longa recomeça o próprio histórico no motor, num ponto seguro e sem projetar nada de novo, atrás do marcador `history-renewal`. Se algo impede o recomeço até perto do limite, as bordas que se repetem param no incidente `history-limit`; os prazos e as bordas que interrompem seguem. O sinal da mãe para a filha vai pelo id do workflow, porque a filha também pode ter recomeçado.
- **Telas da borda**: no editor, prender, mover e configurar o evento, com o erro da validação no campo certo; na simulação, vencer o tempo de cada borda ou acionar a que cabe à pessoa; na execução, a seção "Eventos de borda ativos", a marca no diagrama e o texto na linha do tempo; nas intervenções, tentar repetir de novo ou seguir sem o evento de borda.
- **Erros que só o navegador vê**: a tela que quebra, o erro de script e o pedido sem resposta vão ao BFF em `POST /panel-api/v1/client-events`, que grava a linha `client_event` e conta em `ClientEvents`, sem a mensagem do erro nem quem é a pessoa; a falha do servidor mostra o código do atendimento, com o botão de copiar.
- **Observabilidade**: as medidas `BoundaryTriggered` (por gatilho e se interrompeu) e `TimerFireDelay` (atraso do relógio), com um gráfico de cada uma no painel "Execução"; linhas do worker para a data já passada, o tempo não calculado, o vencimento depois da saída e a atividade cancelada cujo efeito pode ter ocorrido; gráfico "Erros vistos só pelo navegador" no dashboard Tempo real e BFF.
- **Documentação**: ADR 0060 novo (eventos de borda); ADR 0057 e os guias revisados; desenho da importação de contratos; plano e relatório de decisões.

## Plano de teste

- [x] `packages/process-graph`, `packages/process-document`, `process-core` e `process`: testes do núcleo e da API
- [x] BFF: `go vet` e `go test`; painel: testes ligados às telas alteradas; tipos do painel e do e2e
- [x] `run`, `run-core`, `run-persistence`, `run-worker`, `outbox` e `contracts`, com seis históricos novos na conferência de repetição, dois deles do tempo que se repete e do recomeço do histórico
- [x] `terraform validate` e `terraform test` do módulo da pilha de observabilidade
- [x] Specs novos do e2e escritos; rodam na esteira
- [ ] Esteira do GitHub e análise do Sonar no último commit
- [ ] Conferência no ambiente local (Floci), uma vez, no fim da entrega

Closes #185
Closes #189
Closes #190
Closes #191
Closes #192
Closes #193
