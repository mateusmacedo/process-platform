# ADR 0060: Eventos de borda

- **Status**: Aceito
- **Data**: 2026-12-25

## Contexto

O evento de borda é o que acontece enquanto uma atividade está em curso: o prazo que venceu, o erro que ela lançou, a mensagem que chegou. Ele já existia, com quatro limites. O prazo desenhado nele nunca vencia: nada armava o relógio, e só uma pessoa o acionava. Só quatro das oito atividades o aceitavam. Num "para cada", a borda acionada pela pessoa tirava só o item dela, e não a atividade. E a etapa que espera uma execução filha recusava a borda.

O erro, a escalação, o sinal e a mensagem já disparam a borda pelo [ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md). Faltavam o tempo, as demais atividades e uma regra só para o que a interrupção tira.

## Decisão

**Toda atividade aceita borda.** A regra sai da categoria do tipo no catálogo de nós, e não de uma lista: tarefa simples, humana, automatizada, aprovação, envio, recebimento, subprocesso e "para cada".

**Interromper vale para a atividade inteira.** Saem a ficha, o que está dentro dela, todos os itens do "para cada" e a etapa que espera a execução filha, que segue o `cancelPropagation` do bloco ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). Sem interromper, a atividade continua e um caminho a mais se abre. Concluir a atividade não espera esse caminho, e depois de concluída ela não aceita disparo novo.

**O tempo dispara sozinho.**

- **O que se escreve**: uma data (`timeDate`), uma duração (`timeDuration`) ou uma repetição (`timeCycle`) em ISO 8601, literal ou por expressão que resulta em ISO 8601. Data sem fuso vale em UTC, e meses e anos contam no calendário em UTC.
- **Quando conta**: a partir do começo da ativação. A expressão é calculada uma vez, com os dados do que veio antes da atividade. Reatribuição, incidente que reabre a etapa e pausa não reiniciam a contagem. Na pausa, o relógio corre, e o que ele abre fica no portão.
- **Data que já passou**: dispara em seguida.
- **Repetição**: o ciclo do ISO 8601 (`R/PT1H`, `R5/P1D`), com início ou fim opcionais. O número depois do `R` é o total de ocorrências; sem ele, o ciclo só acaba com a atividade. O menor intervalo é de 1 minuto. A borda que não interrompe dispara a cada ocorrência, e a que interrompe, só na primeira: a publicação avisa.
- **Atraso**: cada ocorrência conta do começo da contagem, e não do disparo anterior. As que venceram com o worker parado disparam todas, em ordem, cada uma com o seu número.
- **"Para cada"**: um relógio por ativação do bloco, e não por item.
- **Data ou duração que não se calcula**: o relógio não arma, a atividade segue e o motivo fica na trilha. No meio do fluxo, a etapa abre para uma pessoa ([ADR 0062](./0062-eventos-intermediarios-e-de-fim.md)).
- **Repetição que não se calcula**: a que vem de expressão e resulta fora do ISO 8601, sem nenhuma ocorrência ou com intervalo menor que 1 minuto abre o incidente `timer-not-evaluated`, e a atividade segue sem a borda. O incidente só aceita seguir adiante: o relógio arma ao abrir a atividade, e não há como armá-lo de novo.
- **Histórico longo**: a execução recomeça o próprio histórico e segue da ocorrência em que estava ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)). Se algo impede o recomeço até perto do limite, as bordas que se repetem param no incidente `history-limit`; os prazos e as bordas que interrompem seguem.
- **Migração**: a execução migrada leva o vencimento de cada borda; o que já corria não recomeça, e o que já disparou não dispara de novo ([ADR 0049](./0049-migracao-de-execucoes-entre-versoes.md)).

**O interpretador não lê a hora.** Ele diz o que está armado e entrega o tempo já calculado; o workflow transforma em instante, espera e devolve o vencimento. A simulação usa o mesmo interpretador, e quem simula faz o relógio vencer.

**A pessoa registra o que é dela.** Na tarefa, ela aciona a borda de erro e a de escalação, com ou sem definição: "sem estoque" e "fora da minha alçada" são resultados do trabalho de quem faz. A de tempo é do relógio, e a de sinal ou mensagem é do gatilho dela. A linha do tempo diz se a origem foi a pessoa ou a atividade.

**A publicação confere.** Recusa a borda sem evento, a definição de tempo sem data, duração nem repetição, fora do ISO 8601, com repetição que nunca acontece ou com intervalo menor que 1 minuto, e duas bordas da mesma atividade para a mesma declaração quando uma das duas interrompe: quem dispararia dependeria da ordem do desenho. Avisa, sem bloquear, quando o caminho de uma borda que não interrompe volta ao fluxo principal.

**Semântica 5.** O relógio, a interrupção da atividade inteira e o que a pessoa registra valem para a versão publicada a partir dela. A publicada antes mantém o comportamento e o hash: a borda de tempo dela continua oferecida à pessoa.

Alternativas que ficaram de fora:

- **Borda por item do "para cada"**: o prazo de cada item é o da atividade que o item executa.
- **Relógio que recomeça a cada nova tentativa**: um incidente reaberto várias vezes nunca venceria.
- **Recusar o caminho não interruptivo que volta ao fluxo principal**: a especificação o permite, e repetir pode ser o que o desenho quer.
- **Efeito próprio de desarme**: a atividade termina por muitos caminhos, e a lista do que está armado cobre todos.
- **Só o gatilho aciona a borda com definição**: nenhum desenho novo teria borda que a pessoa registre na tarefa.

## Consequências

- **Ganhos**: o prazo desenhado acontece; a mesma regra de interrupção para qualquer gatilho; simulação e execução com o mesmo relógio.
- **Custos e riscos**: mais uma semântica viva no interpretador; a espera do workflow recomeça quando muda o vencimento mais próximo, e cada recomeço põe um temporizador no histórico ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)); o efeito externo de uma atividade interrompida pode já ter ocorrido, e a execução só registra isso.
- **Gatilho de revisão**: a borda com vários gatilhos; o primeiro processo que precise de prazo por item no "para cada".
