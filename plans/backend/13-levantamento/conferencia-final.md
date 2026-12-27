# Entrega 13: roteiro da conferência final no Floci

Uma vez só, com o código todo na `main` (rule `local-ci-first`). Este arquivo tem a parte da sessão jarvis (partes 1 a 5, 7, 11, 12 e a importação de contratos). A da sessão friday entra na mesma subida do ambiente.

Cada processo abaixo é montado pela tela, validado, simulado, publicado e executado. É a prova do critério que ficou aberto nas issues #179 a #185, #189 a #193, #208 a #211, #215 a #221, #198 a #201, #162, #167 e #186.

## 1. Antes

- [ ] Avisar a outra sessão. Nenhuma validação pesada durante a conferência.
- [ ] `main` verde e Sonar em A (`bash tools/sonar/check-quality-gate.sh main`).
- [ ] Subir o ambiente na ordem do [guia](../../../docs/guides/ordem-de-implantacao.md#ambiente-local-floci), com a pilha de observabilidade. Depois do deploy do `run-worker`, o `promote`.
- [ ] Criar pela tela: duas pessoas, um grupo, dois quadros e as conexões `http` que os processos usam.

## 2. Processos

### P1. Erro, escalação e borda (#179, #180, #185, #189, #192)

Subprocesso com uma chamada HTTP que responde 409, um lançamento de erro e um de escalação. Bordas: erro com código, erro sem código, escalação que não interrompe.

- [ ] O 409 vai à borda do código dele; o erro sem código vai à borda geral.
- [ ] A escalação que não interrompe abre um caminho a mais, e o subprocesso continua.
- [ ] O erro sem captura encerra a execução com o desfecho e a origem na tela.
- [ ] A versão publicada mostra a operação do bloco.

### P2. Mensagem e sinal entre execuções (#181, #182, #183, #184, #193, #209, #210)

Dois processos. O primeiro envia mensagem com dados e lança um sinal; o segundo espera a mensagem por chave, por contexto e por predicado, e tem borda de mensagem e de sinal.

- [ ] Duas execuções abertas: a mensagem chega só à que a correlação aponta.
- [ ] A mensagem que chega antes da espera fica guardada e é entregue depois. O painel mostra o tempo guardado.
- [ ] O sinal alcança as duas execuções.
- [ ] A entrada externa entrega mensagem e sinal pelo token de máquina.
- [ ] O corpo da mensagem não aparece em log.

### P3. Tempo (#190, #191, #211)

Borda por data, por duração e por repetição, com e sem interrupção; temporizador e espera no meio do fluxo com as três formas.

- [ ] Cada uma dispara na hora, com o atraso no gráfico "Atraso do disparo por tempo".
- [ ] A repetição para quando a atividade termina.
- [ ] O histórico recomeça no Temporal real, e a execução segue. Consulta: `ExecutionStatus != 'ContinuedAsNew'`.
- [ ] A mãe que espera as filhas atravessa o recomeço.
- [ ] O tempo que não se calcula deixa a etapa para uma pessoa, com o motivo.

### P4. Marco e fins (#208, #215 a #221)

Marco no meio do fluxo; Fim com mensagem, erro, escalação, sinal e término, na raiz e dentro de um subprocesso; "para cada" e tarefa avulsa abertos na hora do término.

- [ ] O marco move o cartão.
- [ ] O término na raiz fecha a execução, retira as tarefas abertas e a avulsa, e a tela diz o que saiu.
- [ ] O término dentro do subprocesso deixa o nível de fora seguir.
- [ ] A execução com vários caminhos só termina no último.
- [ ] O roteiro da #215, no corpo da issue.

### P5. Inícios por evento (#198, #199, #200, #201)

Um processo com quatro Inícios: sem gatilho, por tempo (repetição de um minuto), por sinal e por mensagem. Vínculo por evento num quadro.

- [ ] A pessoa escolhe o Início sem gatilho ao iniciar pelo cartão.
- [ ] O tempo, o sinal e a mensagem criam o cartão e a execução, uma vez por ocorrência.
- [ ] Os dados da mensagem chegam à execução.
- [ ] O vínculo, em "Configurar quadro", mostra a próxima vez do tempo e a última vez de cada Início, lidas do `run`; logo depois de ativar, diz que o serviço ainda não recebeu a versão, e "Ler de novo" a traz.
- [ ] Com a coluna cheia: a política "criar acima do limite" cria; a "esperar vaga" guarda, e o cartão nasce quando abre vaga.
- [ ] Um segundo vínculo com a mesma mensagem é recusado, com o nome do quadro que já a usa.
- [ ] Remover o vínculo para o relógio e os avisos.
- [ ] O quadro com vínculo por evento em uso não é excluído.
- [ ] Dois processos que se iniciam por sinal param no limite da cadeia, com a recusa contada no vínculo.
- [ ] `FlociWaitingOccurrencesTest`.

### P6. Decisão por evento e dados na chamada (#162, #167)

Decisão entre uma mensagem e um tempo; subprocesso chamado que recebe duas entradas e devolve uma saída que lê a entrada.

- [ ] A mensagem primeiro: segue por ela, e o tempo não dispara. O tempo primeiro: a mensagem atrasada não reabre o caminho.
- [ ] A execução filha lê as entradas, e a saída volta para a mãe.

### P7. Contrato importado (#186)

O roteiro da seção 8.3 do [desenho](../13-partes/01b-importacao-de-contratos.md), com o serviço de teste.

- [ ] OpenAPI, exemplo de JSON e coleção do Postman, pela tela.
- [ ] WSDL 1.1 e Swagger 2.0, pela tela.
- [ ] Caminho feliz, 409 na borda e reimportação com um campo novo.
- [ ] O corpo do arquivo, a credencial e o texto do `Fault` não aparecem em log.
- [ ] WSDL 1.1 e Swagger 2.0, pela tela.
- [ ] Por último, o executável nativo: trocar o código e o runtime (`provided.al2023`) da função `process` no Floci pelo pacote montado, repetir a importação do OpenAPI, do Swagger 2.0 e do WSDL pela tela e voltar para a JVM com `pnpm nx deploy process`. O pacote e a medida da montagem estão no [relatório](../13-relatorio-de-decisoes.md).

## 3. O que se vê na observabilidade

- [ ] Painel "Execução": erros, escalações, sinais, mensagens por resultado, tempo guardado, bordas por gatilho, atraso do tempo, términos por nível e os gráficos novos dos inícios e da decisão por evento.
- [ ] Painel "Quadro": o que os inícios por evento registram.
- [ ] Um trace por processo, do cartão até a última etapa, com o link da mensagem.
- [ ] O erro do navegador (`client_event`) chega ao log.
- [ ] A pilha reiniciada mantém os dados (EFS), e o painel "Pilha" mostra o disco.
- [ ] Nenhum valor de mensagem, de expressão nem de tarefa em log ou medida: busca por uma marca posta nos dados.

## 4. Depois

- [ ] Cada critério marcado na issue, com a prova.
- [ ] Containers do projeto parados com `docker stop`, sem remover container, volume nem imagem.
- [ ] Status update do Project, issue da entrega e milestone fechadas.
- [ ] O que falhar é lido por inteiro e corrigido numa rodada só.
