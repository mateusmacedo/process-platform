# Entrega 13: roteiro da conferência final no Floci

Uma vez só, com o código todo na `main` (rule `local-ci-first`). Este arquivo tem a parte da sessão jarvis (partes 1 a 5, 7, 11, 12 e a importação de contratos). A da sessão friday entra na mesma subida do ambiente.

Cada processo abaixo é montado pela tela, validado, simulado, publicado e executado. É a prova do critério que ficou aberto nas issues #179 a #185, #189 a #193, #208 a #211, #215 a #221, #198 a #201, #162, #167 e #186.

## 1. Antes

- [x] Avisar a outra sessão. Nenhuma validação pesada durante a conferência. **Prova:** As duas sessões combinaram a vez pela trava de validação: um roteiro por vez.
- [x] `main` verde e Sonar em A (`bash tools/sonar/check-quality-gate.sh main`). **Prova:** Conferido às 13:47, no commit `f3888b023`.
- [x] Subir o ambiente na ordem do [guia](../../../docs/guides/ordem-de-implantacao.md#ambiente-local-floci), com a pilha de observabilidade. Depois do deploy do `run-worker`, o `promote`. **Prova:** Ambiente no ar às 14:05; os serviços `run`, `run-consumer`, `run-worker` e `activity-worker` foram trocados às 15:56, com as duas correções do dia.
- [x] Criar pela tela: duas pessoas, um grupo, dois quadros e as conexões `http` que os processos usam. **Prova:** As pessoas, o grupo, os quadros e as conexões foram criados pelo painel e pelas rotas que ele usa.

## 2. Processos

### P1. Erro, escalação e borda (#179, #180, #185, #189, #192)

Subprocesso com uma chamada HTTP que responde 409, um lançamento de erro e um de escalação. Bordas: erro com código, erro sem código, escalação que não interrompe.

- [x] O 409 vai à borda do código dele; o erro sem código vai à borda geral. **Prova:** Roteiros "o 409 do produto sem estoque segue pela borda do erro da operação" e "o erro do subprocesso vai à borda dele", com código e sem código.
- [x] A escalação que não interrompe abre um caminho a mais, e o subprocesso continua. **Prova:** Roteiro "a escalação que não interrompe abre um caminho a mais".
- [x] O erro sem captura encerra a execução com o desfecho e a origem na tela. **Prova:** Roteiro "o erro sem captura encerra a execução, e a tela diz a origem".
- [x] A versão publicada mostra a operação do bloco. **Prova:** Roteiro "a coleção do Postman importada pela tela guia o bloco, é publicada e chama o serviço": na tela da execução, a região "Operação do serviço" traz a operação, "(escolhida no desenho)".

### P2. Mensagem e sinal entre execuções (#181, #182, #183, #184, #193, #209, #210)

Dois processos. O primeiro envia mensagem com dados e lança um sinal; o segundo espera a mensagem por chave, por contexto e por predicado, e tem borda de mensagem e de sinal.

- [x] Duas execuções abertas: a mensagem chega só à que a correlação aponta. **Prova:** Roteiros "a mensagem de fora chega só à execução do pedido dela" e "a primeira mensagem preenche a chave, e a segunda chega só a quem tem o mesmo número".
- [x] A mensagem que chega antes da espera fica guardada e é entregue depois. O painel mostra o tempo guardado. **Prova:** Roteiro "a mensagem que chega antes da espera fica guardada e é entregue depois"; o quadro "Tempo que a mensagem ficou guardada" trouxe dado.
- [x] O sinal alcança as duas execuções. **Prova:** Roteiro "uma execução manda a mensagem e o sinal, e as outras recebem".
- [x] A entrada externa entrega mensagem e sinal pelo token de máquina. **Prova:** Roteiros "a mensagem de fora chega só à execução do pedido dela" e "o sinal de fora solta a execução que espera por ele".
- [x] O corpo da mensagem não aparece em log. **Prova:** Busca pela marca posta no corpo, em todos os serviços: nenhuma linha.

### P3. Tempo (#190, #191, #211)

Borda por data, por duração e por repetição, com e sem interrupção; temporizador e espera no meio do fluxo com as três formas.

- [x] Cada uma dispara na hora, com o atraso no gráfico "Atraso do disparo por tempo". **Prova:** Borda por data e por duração, com interrupção, e por repetição, sem ela; no meio do fluxo, as três formas. O gráfico trouxe dado.
- [x] A repetição para quando a atividade termina. **Prova:** Roteiro "a borda por tempo repetido avisa sem interromper e para com a atividade".
- [x] O histórico recomeça no Temporal real, e a execução segue. Consulta: `ExecutionStatus != 'ContinuedAsNew'`. **Prova:** Roteiro "a mãe que espera a filha atravessa o recomeço do histórico dela", com a contagem lida do Temporal.
- [x] A mãe que espera as filhas atravessa o recomeço. **Prova:** O mesmo roteiro.
- [x] O tempo que não se calcula deixa a etapa para uma pessoa, com o motivo. **Prova:** Roteiro "o tempo que não se calcula deixa a etapa para uma pessoa, e o log diz qual, sem o valor".

### P4. Marco e fins (#208, #215 a #221)

Marco no meio do fluxo; Fim com mensagem, erro, escalação, sinal e término, na raiz e dentro de um subprocesso; "para cada" e tarefa avulsa abertos na hora do término.

- [x] O marco move o cartão. **Prova:** Roteiro "o marco no meio do fluxo leva o cartão para a coluna dele".
- [x] O término na raiz fecha a execução, retira as tarefas abertas e a avulsa, e a tela diz o que saiu. **Prova:** Roteiros "o término na raiz fecha a execução e retira as tarefas abertas" e "o término retira os itens do "para cada" e a tarefa avulsa, e a tela conta o que saiu".
- [x] O término dentro do subprocesso deixa o nível de fora seguir. **Prova:** Roteiro "o término dentro do subprocesso deixa o nível de fora seguir".
- [x] A execução com vários caminhos só termina no último. **Prova:** Roteiro "a execução com vários caminhos só termina no último".
- [x] O roteiro da #215, no corpo da issue. **Prova:** "o processo com todos os eventos do meio do fluxo roda, sem valor em log e sem mensagem nas filas de falha" e "o ciclo que já acabou deixa o fluxo seguir na hora, e o log avisa"; as demais linhas da seção 4.11, nos roteiros de P2 a P6.

### P5. Inícios por evento (#198, #199, #200, #201)

Um processo com quatro Inícios: sem gatilho, por tempo (repetição de um minuto), por sinal e por mensagem. Vínculo por evento num quadro.

- [x] A pessoa escolhe o Início sem gatilho ao iniciar pelo cartão. **Prova:** "o vínculo por tempo mostra a próxima vez, e a pessoa começa pelo Início que escolheu".
- [x] O tempo, o sinal e a mensagem criam o cartão e a execução, uma vez por ocorrência. **Prova:** Roteiro "o tempo, o sinal e a mensagem criam o cartão e a execução, uma vez por ocorrência": a mensagem repetida com a mesma chave não cria outro.
- [x] Os dados da mensagem chegam à execução. **Prova:** O mesmo roteiro lê o número e o cliente na execução.
- [x] O vínculo, em "Configurar quadro", mostra a próxima vez do tempo e a última vez de cada Início, lidas do `run`; logo depois de ativar, diz que o serviço ainda não recebeu a versão, e "Ler de novo" a traz. **Prova:** A última vez de cada Início, no mesmo roteiro; a próxima e o "Ler de novo", em "o vínculo por tempo mostra a próxima vez, e a pessoa começa pelo Início que escolheu".
- [x] Com a coluna cheia: a política "criar acima do limite" cria; a "esperar vaga" guarda, e o cartão nasce quando abre vaga. **Prova:** Roteiros "a coluna cheia recebe o cartão acima do limite quando a pessoa escolheu assim" e "a coluna cheia guarda a ocorrência, e o cartão nasce quando abre vaga".
- [x] Um segundo vínculo com a mesma mensagem é recusado, com o nome do quadro que já a usa. **Prova:** Roteiro "a mensagem que já inicia outro processo é recusada, com o nome do quadro".
- [x] Remover o vínculo para o relógio e os avisos. **Prova:** O roteiro dos quatro Inícios remove o vínculo, manda outra mensagem e nenhum cartão nasce.
- [x] O quadro com vínculo por evento em uso não é excluído. **Prova:** O mesmo roteiro recebe a recusa 409.
- [x] Dois processos que se iniciam por sinal param no limite da cadeia, com a recusa e o motivo dela no vínculo. **Prova:** Roteiro "dois processos que se iniciam por sinal param no limite da cadeia".
- [x] `FlociWaitingOccurrencesTest`. **Prova:** Passou no ambiente local em 27/12/2026, 1 de 1, no `flociTest` do `board-consumer`.

### P6. Decisão por evento e dados na chamada (#162, #167)

Decisão entre uma mensagem e um tempo; subprocesso chamado que recebe duas entradas e devolve uma saída que lê a entrada.

- [x] A mensagem primeiro: segue por ela, e o tempo não dispara. O tempo primeiro: a mensagem atrasada não reabre o caminho. **Prova:** Roteiros "a decisão por evento segue pela mensagem que chega antes do tempo" e "a mensagem atrasada não reabre a decisão que o tempo já tomou".
- [x] A execução filha lê as entradas, e a saída volta para a mãe. **Prova:** Roteiro "o processo chamado lê as entradas, e a saída volta para quem chamou".

### P7. Contrato importado (#186)

O roteiro da seção 8.3 do [desenho](../13-partes/01b-importacao-de-contratos.md), com o serviço de teste.

- [x] OpenAPI, exemplo de JSON e coleção do Postman, pela tela. **Prova:** Roteiros "a coleção do Postman importada pela tela guia o bloco", "o exemplo de JSON vira a mensagem, sem os valores dele" e "o contrato em OpenAPI 3 importado pela tela guia o bloco, é publicado e chama o serviço".
- [x] WSDL 1.1 e Swagger 2.0, pela tela. **Prova:** Roteiros "a operação SOAP leva objeto e lista", que importa o `estoque.wsdl`, e "o contrato em Swagger 2.0 importado pela tela guia o bloco, é publicado e chama o serviço".
- [x] Caminho feliz, 409 na borda e reimportação com um campo novo. **Prova:** Roteiros "a operação do contrato consulta e reserva no serviço", "o 409 do produto sem estoque segue pela borda" e "o arquivo novo atualiza o contrato e mantém a operação que o bloco usa".
- [x] O corpo do arquivo, a credencial e o texto do `Fault` não aparecem em log. **Prova:** Os roteiros do contrato e da operação SOAP procuram a credencial, o valor e o texto do `Fault` no log e na linha do tempo: nenhuma ocorrência.
- [x] Por último, o executável nativo: trocar o código e o runtime (`provided.al2023`) da função `process` no Floci pelo pacote montado, repetir a importação do OpenAPI, do Swagger 2.0 e do WSDL pela tela e voltar para a JVM pelo pacote e pelo runtime guardados antes da troca, com o `CodeSha256` igual ao de antes (sem mudança no pacote local, o `pnpm nx deploy process` não reimplanta). O pacote e a medida da montagem estão no [relatório](../13-relatorio-de-decisoes.md). **Prova:** Conferido em 27/12/2026, das 19:08 às 19:19: com o executável nativo na função `process`, o painel importou o OpenAPI 3, o Swagger 2.0, o WSDL, a coleção do Postman e o exemplo de JSON, e a reimportação manteve a operação (seis casos). As quatro partidas levaram cerca de 0,1 s, sem aviso nem erro no log. A volta para a JVM foi às 19:20, com o `CodeSha256` igual ao de antes, e a reimportação passou de novo. Ficam sem prova o `arm64`, o desligamento por sinal e a AWS real.

## 3. O que se vê na observabilidade

- [x] Painel "Execução": erros, escalações, sinais, mensagens por resultado, tempo guardado, bordas por gatilho, atraso do tempo, términos por nível e os gráficos novos dos inícios e da decisão por evento. **Prova:** Dos 67 quadros dos painéis, 60 com dado, 7 sem ocorrência e nenhum com erro na consulta.
- [x] Painel "Quadro": o que os inícios por evento registram. **Prova:** Conferido na mesma leitura dos painéis.
- [x] Um trace por processo, do cartão até a última etapa, com o link da mensagem. **Prova:** Conferido no Tempo, do cartão ao `activity-worker`, com o link da mensagem.
- [x] O erro do navegador (`client_event`) chega ao log. **Prova:** Conferido às 14:42, no log do BFF.
- [x] A pilha reiniciada mantém os dados (EFS), e o vigia do disco está de pé na tarefa do Collector. **Prova:** Conferido em 27/12/2026: Tempo, Loki e Prometheus parados às 19:05 e de volta às 19:07, em tarefas novas. A janela das 16:00 às 19:00 é igual antes e depois: 58.534 linhas de log, 2.160 amostras da medida `up` e dois traces conhecidos. O vigia do disco está saudável na tarefa nova do Collector, com 68% de uso; a parada em 93% não foi provocada.
- [x] Nenhum valor de mensagem, de expressão nem de tarefa em log ou medida: busca por uma marca posta nos dados. **Prova:** Busca pelas marcas e pelas credenciais em 3 horas de log, e nos rótulos das medidas: nenhuma ocorrência.

## 4. Depois

- [x] O que falhar é lido por inteiro e corrigido numa rodada só. **Prova:** os defeitos do produto achados na conferência foram para o ambiente numa reimplantação só, às 15:58, e para a `main` num PR só (#253). Cada um está no [relatório](../13-relatorio-de-decisoes.md), com a causa.

Os passos abaixo acontecem depois de este arquivo entrar na `main`. A prova de cada um fica na issue da entrega (#151):

- Cada critério marcado na issue, com a prova.
- Containers do projeto parados com `docker stop`, sem remover container, volume nem imagem.
- Status update do Project, issue da entrega e milestone fechadas.
