# ADR 0063: Início por evento, decisão por evento e dados na chamada

- **Status**: Aceito
- **Data**: 2026-12-26

## Contexto

Uma execução só começava por um cartão: a pessoa o punha na coluna do vínculo, ou a iniciava à mão. O Início já oferecia "Por mensagem" e "Por agendamento", que a publicação conferia e que nunca iniciavam nada. O processo tinha um Início só. No meio do fluxo, esperar pelo que viesse primeiro, uma resposta ou um prazo, pedia um arranjo de caminhos paralelos. E o processo chamado por outro começava sem os dados de quem o chamou.

## Decisão

**O vínculo do quadro ativa o Início por evento.** O vínculo passa a ter dois gatilhos: a coluna, como antes, e o evento do processo. O vínculo por evento fixa a versão do processo e a coluna em que o cartão nasce; publicar uma versão nova não muda o que está ativo até alguém atualizar o vínculo. O vínculo de coluna continua como era.

- Cada ocorrência cria **um cartão e uma execução**. O cartão continua sendo onde a pessoa vê e acompanha o trabalho, e as tarefas, os marcos e o responsável seguem como são.
- Um processo tem no máximo um vínculo por evento ativo no workspace, e uma mensagem inicia um processo só. Quem garante é a gravação, por uma reserva com condição, e a recusa diz qual vínculo e qual quadro já usam o nome. O sinal não tem dono: inicia todos que o escutam.
- A ocorrência recusada aparece no vínculo, com o motivo e o instante da última. O quadro conta as que ele recusa (versão que não vale mais, coluna removida ou bloqueada); o `run` guarda, na inscrição de cada Início, a que ele não chega a pedir (versão do processo desativada, cadeia longa demais). Ela não volta: corrigido o vínculo, vale a próxima.
- Na coluna cheia vale a política que o vínculo já tinha para os marcos: criar acima do limite ou esperar vaga. Os marcos, que têm um cartão parado, passam na frente da ocorrência.
- O cartão nasce no tipo padrão do quadro, porque o evento não traz os campos obrigatórios de um tipo do catálogo.
- O quadro com vínculo por evento em uso não é excluído: a pessoa remove o vínculo antes.

**O `run` detecta, e o `board` cria.** O `run-worker` consome os fatos do vínculo (`binding.activated.v1` e `binding.removed.v1`), guarda as inscrições e, na ocorrência, pede o cartão com `card.start-requested.v1`. O `board` cria o cartão, reserva a execução e a pede pelo `run.start-requested.v1`, com o Início e os dados. O identificador da execução é derivado da ocorrência: a repetição não cria outro cartão nem outra execução.

**O limite da cadeia vale entre processos.** Dois processos que se iniciam por sinal ou mensagem podem formar um laço. A execução iniciada pelo evento de outra leva a profundidade da origem mais 1, e o `run` recusa a ocorrência acima do máximo de 5, o mesmo das automações ([ADR 0047](./0047-automacoes-configuraveis-no-quadro.md)). O quadro confere de novo, para o pedido que chegar a ele acima do máximo. O envelope passa a aceitar a profundidade sem uma automação; a automação continua pedindo profundidade.

**A tela lê, e não calcula.** O próximo disparo, a última ocorrência e o motivo de um Início que não dispara vêm do `run`, em `GET /v1/workspaces/{workspaceId}/boards/{boardId}/start-subscriptions` (permissão `executions:read`), e aparecem no vínculo, em "Configurar quadro". Quem dispara é o serviço, e uma conta igual no navegador poderia dizer outra hora. Logo depois de ativar, a inscrição pode ainda não ter chegado, e a tela diz isso, com o botão de ler de novo.

**Tempo no Início.** Data ou repetição, em ISO 8601, com o fuso da base IANA escrito na definição, porque o início é um horário de parede; sem fuso, vale UTC. A expressão é calculada uma vez, na ativação. Cada inscrição tem o próprio relógio no motor. As ocorrências perdidas numa parada disparam na volta, em ordem, uma execução por ocorrência. A data que já passou quando o vínculo é ativado dispara uma vez; a repetição já terminada não dispara. Duração não é aceita: não há de onde contá-la.

**Mensagem que serve a uma execução aberta e também a um Início.** Recebe a execução cuja correlação casa. Sem ela, o Início cria uma. Quando mais de uma execução serve, a mensagem não abre outra, porque isso só aumentaria a dúvida. Sem Início, a mensagem fica guardada pelo prazo do [ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md).

**Duas mensagens iguais ao mesmo tempo.** Quando a mensagem do Início traz as chaves de correlação que o processo declara, a ocorrência reserva cada chave, com o resumo do valor e nunca o valor. Quem grava primeiro abre a execução; a outra mensagem fica guardada para ela. A reserva vale enquanto a execução está aberta. Se o quadro recusou o cartão, e a execução nunca nasceu, a reserva dura 30 dias, o mesmo tempo em que a ocorrência é lembrada: até lá, o pedido ainda pode voltar da fila de mensagens mortas do quadro.

**Vários Inícios.** Cada um é uma porta de entrada, e a execução passa por um só. Quem inicia sem evento (a pessoa, o vínculo de coluna) escolhe entre os Inícios sem gatilho quando há mais de um. O subprocesso desenhado no próprio bloco continua com um Início só, sem gatilho. O processo chamado por outro começa pelo Início sem gatilho dele, que precisa ser um só; os Inícios por evento que ele tiver são ignorados na chamada. O Início do formato antigo, com "Por mensagem" ou "Por agendamento" e sem definição de evento, conta como Início sem gatilho: a versão já publicada não muda de comportamento.

**Decisão por evento.** Um bloco próprio, ligado a duas ou mais esperas, cada uma por um evento diferente: "Aguardar evento", "Temporizador" ou "Receber mensagem". As mensagens da decisão vêm todas por "Aguardar evento" ou todas por "Receber mensagem". A primeira que ocorre leva o caminho, e as outras são retiradas, com o motivo. O prazo é um Temporizador ligado ao bloco, e não o campo de prazo de uma das esperas, para não haver dois relógios na mesma corrida. A espera resolvida por uma pessoa também conta como ocorrida.

**Dados na chamada.** O que o bloco Subprocesso declara como entrada chega à execução filha, que lê o dado pelo mesmo nome que leria num subprocesso desenhado dentro. A publicação avisa quando a filha lê uma entrada que a chamada não manda. A saída do bloco também lê essas entradas, o que antes só valia no subprocesso embutido. O processo chamado não declara as entradas dele: essa declaração é da parte de dados, em outra etapa.

**Nenhum dado do evento** vai para log, medida ou título de cartão.

Alternativas que ficaram de fora:

- Execução sem cartão: serviria a processos só de sistema, mas mudaria o núcleo da execução, as tarefas e a tela, e o processo interno é acompanhado no quadro.
- Ativar na publicação, como fazem outros motores: o quadro e a coluna do cartão ainda teriam de vir de algum lugar, e o `process` não publica mensagens.
- Agendamentos nativos do motor para o tempo: não expressam mês nem ano da repetição ISO 8601.
- Várias definições no "Aguardar evento", com uma saída por definição: economizaria blocos, mas esconderia no meio de um bloco a decisão que o desenho precisa mostrar.

## Consequências

- O início do processo deixa de depender de uma pessoa, e o quadro mostra de onde veio cada cartão.
- São dois saltos no barramento entre a ocorrência e a execução. O log de cada um leva a ocorrência, o vínculo e a execução.
- O vínculo com a ativação parada na fila de mensagens mortas não inicia nada: o runbook da fila diz como reprocessar.
- O valor `event` no `run.start-requested.v1` obriga a implantar quem consome antes de quem produz.
- A chave cuja execução o quadro recusou fica presa por até 30 dias para novas mensagens. A saída, nesse caso, é a pessoa abrir a execução pelo cartão.
- Ficam para as próximas etapas: Início condicional, vários gatilhos no mesmo Início, processo sem Início, gateway que inicia o processo e conversa entre execuções.
