package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O que um passo da execução produz, na ordem em que acontece (ADR 0039):
 * tarefas abertas, decisões tomadas com a regra que as escolheu, esperas,
 * exceções, marcos do quadro, fins e erros por nó. Em ordem, os efeitos são
 * também a trilha da execução.
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa e {@code name} o nome dela na
 * tela; o que pode faltar ({@code note}, {@code condition}) fica
 * {@code null}.
 */
public sealed interface RunEffect {

  /** Quem resolveu a etapa. */
  enum ResolvedBy {
    PERSON,
    ACTIVITY,
    DEADLINE,
    MESSAGE,
    SIGNAL,
    ENGINE
  }

  /**
   * A execução começou num Início do processo principal: {@code step} e
   * {@code name}, o que quem a iniciou escolheu ou cujo evento ocorreu.
   * {@code trigger} falta no Início sem gatilho, e {@code eventName}, o nome da
   * mensagem ou do sinal, também no tempo.
   */
  record ProcessStarted(String step, String name, EventDefinition.Type trigger,
      String eventName) implements RunEffect {

    /** Ninguém escolheu o Início: valeu o único sem gatilho. */
    public ProcessStarted() {
      this(null, null, null, null);
    }
  }

  /**
   * Uma ficha parou numa etapa que pede ação: uma tarefa aberta para uma
   * pessoa ou uma espera (atividade, mensagem ou tempo).
   */
  record StepOpened(String step, String token, NodeKind kind, String name,
      RunStep.Waiting waiting) implements RunEffect {
  }

  /**
   * A etapa foi resolvida: concluída ou com as saídas escolhidas, com os
   * valores preenchidos como a trilha os mostra.
   */
  record StepResolved(String step, String name, ResolvedBy by,
      List<ExitTaken> exits, List<Entry> entries, String note)
      implements
        RunEffect {

    public StepResolved {
      exits = List.copyOf(exits);
      entries = List.copyOf(entries);
    }
  }

  /**
   * A decisão seguiu sozinha pelas condições: cada saída traz a condição que
   * a escolheu, ou nenhuma quando valeu o caminho padrão.
   */
  record DecisionTaken(String step, String name, List<ExitTaken> exits,
      boolean byDefault) implements RunEffect {

    public DecisionTaken {
      exits = List.copyOf(exits);
    }
  }

  /**
   * A regra não decidiu, e a escolha ficou com uma pessoa (ADR 0019), com o
   * motivo.
   */
  record DecisionLeftToPerson(String step, String name, String reason)
      implements
        RunEffect {
  }

  /**
   * Uma exceção presa à etapa foi acionada. {@code origin} é quem a acionou, e
   * falta ({@code null}) nas semânticas em que o prazo dela também passa por
   * aqui.
   */
  record ExceptionRaised(String step, String name, String exception,
      String exceptionName, boolean interrupting, String note,
      ResolvedBy origin) implements RunEffect {

    /** A exceção acionada sem dizer por quem. */
    public ExceptionRaised(String step, String name, String exception,
        String exceptionName, boolean interrupting, String note) {
      this(step, name, exception, exceptionName, interrupting, note, null);
    }
  }

  /** Um efeito do erro do BPMN: lançado, capturado, sem captura ou entregue. */
  sealed interface ErrorEffect extends RunEffect {
  }

  /** Um efeito da escalação: lançada, capturada, sem captura ou entregue. */
  sealed interface EscalationEffect extends RunEffect {
  }

  /** De onde o erro saiu. */
  enum ErrorOrigin {
    EVENT,
    ACTIVITY,
    CHILD
  }

  /** A etapa lançou um erro do BPMN. */
  record ErrorThrown(String step, String name, String errorCode,
      String errorName, ErrorOrigin origin) implements ErrorEffect {
  }

  /**
   * A borda {@code exception} da etapa capturou o erro: a atividade é
   * interrompida e a execução segue pela borda.
   */
  record ErrorCaught(String step, String name, String exception,
      String exceptionName, String errorCode) implements ErrorEffect {
  }

  /**
   * Nenhuma borda capturou o erro: a ficha {@code token} fica falha, ou a da
   * atividade segue pendente, à espera de uma pessoa.
   */
  record ErrorUnresolved(String step, String name, String token,
      String errorCode, String errorName, ErrorOrigin origin)
      implements
        ErrorEffect {
  }

  /**
   * O erro sem captura numa execução filha: as fichas dela são encerradas e o
   * erro sobe, com a carga, para a etapa que a chamou.
   */
  record ErrorPropagated(String errorCode, String errorName,
      Map<String, Object> values) implements ErrorEffect {

    public ErrorPropagated {
      values = ordered(values);
    }
  }

  /** De onde a escalação veio: de um evento ou da execução filha. */
  enum EscalationOrigin {
    EVENT,
    CHILD
  }

  /** Uma escalação lançada na etapa. */
  record EscalationThrown(String step, String name, String escalationCode,
      String escalationName,
      EscalationOrigin origin) implements EscalationEffect {
  }

  /**
   * A borda {@code exception} da etapa capturou a escalação;
   * {@code interrupting} diz se a atividade saiu.
   */
  record EscalationCaught(String step, String name, String exception,
      String exceptionName, String escalationCode, boolean interrupting)
      implements
        EscalationEffect {
  }

  /** Nenhuma borda capturou a escalação: ela fica só na trilha. */
  record EscalationUnresolved(String step, String name, String escalationCode,
      String escalationName,
      EscalationOrigin origin) implements EscalationEffect {
  }

  /**
   * A escalação sem captura numa execução filha, que segue: quem executa a
   * entrega à etapa que a chamou ({@link RunEvent.ChildEscalated}).
   */
  record EscalationPropagated(String escalationCode, String escalationName,
      Map<String, Object> values) implements EscalationEffect {

    public EscalationPropagated {
      values = ordered(values);
    }
  }

  /**
   * O fim ou o evento intermediário difundiu um sinal. As capturas da própria
   * execução já o recebem no passo; quem executa a versão o entrega às outras
   * execuções inscritas.
   */
  record SignalThrown(String step, String name, String signalName,
      Map<String, Object> values) implements RunEffect {

    public SignalThrown {
      values = ordered(values);
    }
  }

  /** A borda da atividade capturou o sinal. */
  record SignalCaught(String step, String name, String exception,
      String exceptionName, String signalName, boolean interrupting)
      implements
        RunEffect {
  }

  /**
   * A ativação passou a escutar o sinal; {@code signalName} é {@code null} na
   * captura de qualquer sinal.
   */
  record SubscriptionOpened(String step, String token, String signalName)
      implements
        RunEffect {
  }

  /** A ativação deixou de escutar o sinal. */
  record SubscriptionClosed(String step, String token, String signalName)
      implements
        RunEffect {
  }

  /** O que um passo faz com as mensagens do BPMN, do envio ao recebimento. */
  sealed interface MessageEffect extends RunEffect {
  }

  /**
   * O fim, o evento intermediário ou a tarefa de envio enviou uma mensagem.
   * Quem executa a versão a publica para fora desta execução: a mensagem é uma
   * comunicação entre participantes, e o interpretador não a entrega às esperas
   * da própria execução. {@code retention} é o prazo em que ela fica guardada
   * sem ninguém a esperar ({@link MessageRetention}), {@code null} sem um.
   */
  record MessageSent(String step, String name, String messageName,
      Map<String, Object> values, String retention) implements MessageEffect {

    public MessageSent {
      values = ordered(values);
    }

    /** A mensagem que não é guardada. */
    public MessageSent(String step, String name, String messageName,
        Map<String, Object> values) {
      this(step, name, messageName, values, null);
    }
  }

  /**
   * A borda {@code exception} da atividade recebeu a mensagem na ativação
   * {@code token}. {@code cancelledActivities} são as fichas das atividades do
   * catálogo em curso que a borda que interrompe tirou: o efeito delas fora da
   * plataforma pode já ter ocorrido.
   */
  record MessageCaught(String step, String token, String name,
      String exception, String exceptionName, String messageName,
      boolean interrupting, List<String> cancelledActivities)
      implements
        MessageEffect {

    public MessageCaught {
      cancelledActivities = List.copyOf(cancelledActivities);
    }
  }

  /**
   * A carga recebida não bate com a estrutura da mensagem: os {@code fields}
   * ficaram de fora, e a etapa seguiu com os que servem.
   */
  record MessageMismatched(String step, String name, String messageName,
      List<String> fields) implements MessageEffect {

    public MessageMismatched {
      fields = List.copyOf(fields);
    }
  }

  /**
   * A ativação passou a esperar a mensagem; {@code exception} é a borda que a
   * espera, ou {@code null} quando é a própria etapa.
   */
  record MessageWaitOpened(String step, String token, String exception,
      String messageName) implements MessageEffect {
  }

  /**
   * A ativação deixou de esperar a mensagem, porque a recebeu ou porque a etapa
   * saiu por outro caminho.
   */
  record MessageWaitClosed(String step, String token, String exception,
      String messageName) implements MessageEffect {
  }

  /**
   * De onde veio o valor de uma chave de correlação: da mensagem enviada, da
   * recebida ou dos dados do processo.
   */
  enum KeyOrigin {
    SENT,
    RECEIVED,
    CONTEXT
  }

  /**
   * O que um passo faz com as chaves de correlação. Só leva nomes: o valor de
   * uma chave fica no estado ({@link RunState#keys}).
   */
  sealed interface CorrelationEffect extends RunEffect {
  }

  /**
   * A chave ganhou ou trocou de valor, e passa a dizer quais mensagens são
   * desta execução.
   *
   * <p>
   * NOTE: em {@link KeyOrigin#CONTEXT}, a mudança é dos dados do processo, e
   * não de uma mensagem numa etapa: {@code messageName} é {@code null}, e
   * {@code step} e {@code name} só dizem o subprocesso cuja versão chamada a
   * simulação percorre.
   */
  record CorrelationUpdated(String step, String name, String messageName,
      RunKeyOwner owner, String key, String keyName, KeyOrigin origin)
      implements
        CorrelationEffect {
  }

  /**
   * A mensagem que a etapa enviou leva outro valor em chaves já preenchidas,
   * que guardam o que tinham.
   */
  record CorrelationMismatched(String step, String name, String messageName,
      List<String> keys) implements CorrelationEffect {

    public CorrelationMismatched {
      keys = List.copyOf(keys);
    }
  }

  /**
   * Faltou o valor de propriedades das chaves da mensagem: a enviada não o
   * trouxe, ou a espera abriu sem ele e só recebe a que for endereçada a ela.
   */
  record CorrelationNotEvaluated(String step, String name, String messageName,
      List<String> properties) implements CorrelationEffect {

    public CorrelationNotEvaluated {
      properties = List.copyOf(properties);
    }
  }

  /** A execução entrou no canvas do subprocesso, com as entradas. */
  record SubprocessEntered(String step, String name,
      Map<String, Object> inputs) implements RunEffect {

    public SubprocessEntered {
      inputs = ordered(inputs);
    }
  }

  /** O subprocesso terminou, com as saídas calculadas. */
  record SubprocessFinished(String step, String name,
      Map<String, Object> outputs) implements RunEffect {

    public SubprocessFinished {
      outputs = ordered(outputs);
    }
  }

  /** A execução chegou a uma etapa com marco do quadro. */
  record MilestoneReached(String step, String name, String milestone)
      implements
        RunEffect {
  }

  /** O que um passo faz com o relógio dos eventos de borda. */
  sealed interface BoundaryEffect extends RunEffect {
  }

  /**
   * A atividade começou, e o relógio da borda {@code exception} armou na
   * ativação {@code token}. Quem executa a versão conta o tempo e devolve o
   * vencimento com o {@link RunEvent.DeadlineReached} da borda. No ciclo, sai
   * um por ocorrência, com o número dela no {@code timer}.
   */
  record BoundaryTimerArmed(String step, String token, String exception,
      String exceptionName, RunTimer timer) implements BoundaryEffect {

    public BoundaryTimerArmed {
      Objects.requireNonNull(timer, "timer");
    }
  }

  /**
   * A mesma ativação passou da ficha {@code previousToken} para a
   * {@code token}: o relógio da borda continua, com o vencimento que já tinha.
   */
  record BoundaryTimerCarried(String step, String token, String exception,
      String previousToken) implements BoundaryEffect {
  }

  /**
   * O gatilho da borda aconteceu, sem ninguém a acionar.
   * {@code cancelledActivities} é como no {@link MessageCaught}, e
   * {@code cancelledItems} são os itens do "para cada" que não terminaram.
   * {@code occurrence} é o número da ocorrência do ciclo, a partir de 1, e
   * falta ({@code null}) no tempo que não se repete.
   *
   * <p>
   * INVARIANT: no ciclo que continua, o {@link BoundaryTimerArmed} da
   * ocorrência seguinte vem depois deste no mesmo passo.
   */
  record BoundaryTriggered(String step, String token, String name,
      String exception, String exceptionName, EventDefinition.Type trigger,
      boolean interrupting, List<String> cancelledActivities,
      int cancelledItems, Integer occurrence) implements BoundaryEffect {

    public BoundaryTriggered {
      cancelledActivities = List.copyOf(cancelledActivities);
    }

    /** O disparo que não se repete. */
    public BoundaryTriggered(String step, String token, String name,
        String exception, String exceptionName, EventDefinition.Type trigger,
        boolean interrupting, List<String> cancelledActivities,
        int cancelledItems) {
      this(step, token, name, exception, exceptionName, trigger, interrupting,
          cancelledActivities, cancelledItems, null);
    }
  }

  /**
   * O fim de término {@code step} encerrou o nível {@code scope}, o subprocesso
   * dele ou, na raiz ({@code null}), a execução. Saíram as atividades em curso,
   * as etapas (o "para cada" uma vez, sem os subprocessos), os itens que não
   * terminaram e os caminhos que ainda não tinham chegado à etapa seguinte.
   */
  record ScopeTerminated(String scope, String step, String name,
      List<String> cancelledActivities, int cancelledSteps,
      int cancelledItems, int droppedArrivals) implements RunEffect {

    public ScopeTerminated {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(name, "name");
      cancelledActivities = List.copyOf(cancelledActivities);
    }
  }

  /**
   * A decisão por evento {@code step} seguiu por {@code winner}, o destino cuja
   * espera terminou primeiro, na ficha {@code token}. As esperas {@code lost}
   * fecharam sem acontecer (BPMN 13.3.4).
   */
  record EventRaceDecided(String step, String name, String winner,
      String winnerName, String token, List<LostWait> lost)
      implements
        RunEffect {

    public EventRaceDecided {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(winner, "winner");
      Objects.requireNonNull(winnerName, "winnerName");
      Objects.requireNonNull(token, "token");
      lost = List.copyOf(lost);
    }
  }

  /** Uma espera que perdeu a corrida: a etapa, a ficha dela e o nome. */
  record LostWait(String step, String token, String name) {

    public LostWait {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(token, "token");
      Objects.requireNonNull(name, "name");
    }
  }

  /** Um caminho terminou, num Fim ou sem continuação. */
  record PathEnded(String step, String name, RunStep.Outcome outcome)
      implements
        RunEffect {
  }

  /** Não sobrou ficha: a execução terminou com o desfecho. */
  record ProcessFinished(RunStep.Outcome outcome) implements RunEffect {
  }

  /**
   * A ficha passou por um Laço: {@code pass} é a passagem contada, de 1 em
   * diante; até {@code maxPasses} ela segue por "Repetir", e na seguinte
   * ({@code exhausted}) segue por "Limite atingido" e o contador volta a zero.
   */
  record LoopPassed(String step, String name, int pass, int maxPasses,
      boolean exhausted) implements RunEffect {
  }

  /**
   * O ciclo sem Laço passou do máximo de voltas: a ficha {@code token} para na
   * Convergência em que a volta entra, à espera de uma pessoa.
   */
  record CycleStopped(String step, String name, String token, int maxPasses)
      implements
        RunEffect {
  }

  /**
   * O script falhou e nenhuma borda captura o erro dele: a ficha {@code token}
   * para na etapa, com o código e o motivo, à espera de uma pessoa.
   */
  record ScriptStopped(String step, String name, String token,
      String errorCode, String reason) implements RunEffect {
  }

  /**
   * Um problema na etapa, como uma entrada de subprocesso que não pôde ser
   * calculada ou o script que falhou.
   */
  record NodeProblem(String step, String name, String code, String message)
      implements
        RunEffect {
  }

  /** O que acontece com a tarefa humana ou a aprovação que se repete. */
  sealed interface RepetitionEffect extends RunEffect {
  }

  /** A repetição começou, com quantas instâncias a origem manda abrir. */
  record RepetitionStarted(String step, String name, StepRepetition.Mode mode,
      int instances) implements RepetitionEffect {
  }

  /**
   * A repetição acabou: quantas instâncias abriram, quantas responderam e
   * quantas terminaram sem resposta. {@code withdrawn} são as fichas ainda
   * abertas, que saem com o fim.
   */
  record RepetitionEnded(String step, String name, StepRepetition.Mode mode,
      int created, int completed, int terminated, RepetitionEnding ending,
      List<String> withdrawn) implements RepetitionEffect {

    public RepetitionEnded {
      withdrawn = List.copyOf(withdrawn);
    }
  }

  /**
   * A condição de conclusão não se calculou e valeu falso; sai uma vez por
   * repetição.
   */
  record RepetitionProblem(String step, String name, String expression,
      String message) implements RepetitionEffect {
  }

  /**
   * A origem não deu as instâncias: a ficha {@code token} para na etapa, à
   * espera de uma pessoa. {@code origin} é {@code null} na repetição que está
   * incompleta no desenho.
   */
  record RepetitionStopped(String step, String name, String token,
      StepRepetition.Origin origin, String message)
      implements
        RepetitionEffect {
  }

  /** Uma saída seguida, com a condição que a escolheu, quando houve. */
  record ExitTaken(String id, String name, String condition) {

    public ExitTaken {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
    }
  }

  /** Um valor preenchido, como a trilha o mostra. */
  record Entry(String label, String text) {

    public Entry {
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(text, "text");
    }
  }

  private static Map<String, Object> ordered(Map<String, Object> values) {
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
