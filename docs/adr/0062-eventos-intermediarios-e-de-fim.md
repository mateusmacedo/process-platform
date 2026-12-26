# ADR 0062: Eventos intermediários e de fim

- **Status**: Aceito
- **Data**: 2026-12-26

## Contexto

A mensagem, o sinal, a escalação e o erro já funcionavam no meio do fluxo e no Fim ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), e o tempo, na borda das atividades ([ADR 0060](./0060-eventos-de-borda.md)). Faltavam três coisas. O tempo no meio do fluxo tinha um formato próprio, sem repetição nem expressão. O "Lançar evento" sem gatilho era aceito com um aviso de que não lançava nada. E nenhum Fim encerrava o processo: cada um terminava só o próprio caminho.

## Decisão

**O tempo se escreve de um jeito só.** O temporizador e a espera por evento aceitam a mesma definição de tempo da borda: data, duração ou repetição, em ISO 8601 ou por expressão, calculada uma vez, quando o caminho chega ao bloco. O formato antigo dos dois continua lido e executado; os dois formatos no mesmo bloco são recusados.

- **Repetição no fluxo**: vence uma vez, na próxima ocorrência depois da chegada, porque o caminho segue e não volta a esperar. Na borda que não interrompe, ela dispara a cada ocorrência.
- **Data que já passou, ou repetição sem ocorrência futura**: vence em seguida.
- **Tempo que não se calcula**: a etapa abre para uma pessoa, com o motivo na trilha e um aviso no log, sem a expressão nem os valores. Na borda, a atividade segue sem o relógio; aqui, o caminho ficaria preso.

**O lançamento sem gatilho é o marco.** O "Lançar evento" sem definição registra o "Marco do quadro" e segue no mesmo passo. A espera sem evento nenhum é recusada: esperaria para sempre.

**O fim de término encerra o nível dele.** Saem na hora as etapas, os itens do "para cada", os subprocessos, os caminhos que ainda iam chegar a um bloco e as execuções filhas, que seguem o `cancelPropagation` do bloco ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)).

- Nada é compensado, e nenhuma borda captura o término.
- Dentro de um subprocesso, o nível de fora segue pela saída normal. A execução mãe não é afetada pelo término da filha.
- Na raiz, a execução termina com o desfecho daquele Fim. A causa do encerramento continua `completed`, com o membro opcional `termination`, para quem consome `run.closed.v1` não mudar de comportamento.
- No mesmo Fim, a ordem é mensagem, sinal, escalação, término e, por último, o erro, que o nível de fora trata.

**A execução cumpre o término sem compensar.** A atividade em curso recebe o pedido de cancelamento, e a execução não espera a resposta: o efeito externo pode ter ocorrido, e a linha do tempo e o log dizem isso. A execução filha que encerra junto recebe um pedido próprio, e não o cancelamento do motor, que a faria abrir as tarefas de compensação. A execução mãe grava o fechamento e só então espera as filhas. O que saiu leva o motivo `terminated`, e o fato `run.scope-terminated.v1` diz o nível, o Fim e as contagens.

**O desfecho é o do último Fim alcançado.** Com caminhos paralelos em Fins diferentes, a execução acaba quando não sobra caminho, com o desfecho do último. O de término decide na hora.

**Processo com Início precisa de Fim.** A publicação recusa o nível que tem Início e não tem Fim. O Fim implícito, no nível sem Início e sem Fim, não existe, porque o Início é obrigatório.

**Semântica 6.** O tempo por definição no fluxo e o término valem para a versão publicada a partir dela. A publicada antes mantém o comportamento e o hash.

Alternativas que ficaram de fora:

- Causa própria para o encerramento por término: o quadro move o cartão quando a causa é `completed`, e a causa nova o deixaria parado.
- Motivo de retirada `path_ended` para o que o término tirou: a etapa não chegou ao fim do caminho dela, e a linha do tempo precisa dizer quem a encerrou.
- Compensar no término: a especificação o proíbe (10.4).
- Recusar o passo quando o tempo não se calcula: a falha travaria a etapa anterior, que não tem culpa.

## Consequências

- **Ganhos**: um formato de tempo para o fluxo e para a borda; o processo pode ser encerrado de dentro; a mesma regra na simulação e na execução.
- **Custos e riscos**: mais uma semântica viva no interpretador; o efeito externo da atividade que o término cancelou pode já ter ocorrido, e a execução só registra isso; o rascunho com a espera sem evento deixa de publicar.
- **Gatilho de revisão**: o início implícito, que traria o fim implícito; vários gatilhos no mesmo bloco; o primeiro processo que precise compensar antes de encerrar.
