package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.MessageVerdict;

/**
 * O que a execução leva de um histórico do workflow para o seguinte quando
 * recomeça ({@link HistoryRenewal}, ADR 0029): o número da continuação, a
 * partir de 1, o estado do interpretador e, por dono, o que cada colaborador
 * do {@link InterpreterWorkflow} guarda e não se refaz do plano e do estado.
 *
 * <p>
 * NOTE: o que falta aqui de propósito está em "O recomeço do histórico", no
 * README do {@code run-worker}: o que se refaz ao começar e o que impede o
 * recomeço. {@code thrown} são as escalações que a filha já entregou à mãe, que
 * o resultado dela repete.
 *
 * <p>
 * WHY: o vencimento de cada espera e de cada relógio vai como instante, para o
 * prazo não recomeçar com o histórico.
 */
public record RunContinuation(int number, RunState state, Pause pause,
    boolean parking, Counters counters, Applied applied, List<Waiting> waiting,
    List<String> compensable, List<ArmedClock> clocks, Incidents incidents,
    Unchecked unchecked, List<RunView.EscalationView> thrown, AdHoc adHoc) {

  public RunContinuation {
    waiting = List.copyOf(waiting);
    compensable = List.copyOf(compensable);
    clocks = List.copyOf(clocks);
    thrown = List.copyOf(thrown);
    adHoc = adHoc == null ? AdHoc.NONE : adHoc;
  }

  /** A pausa pedida, e se ela já chegou ao ponto seguro e foi informada. */
  public record Pause(boolean requested, boolean reported) {
  }

  /**
   * Os contadores que entram nas causas e nos ids. WHY: a causa é a chave da
   * gravação na projeção; o contador que voltasse a zero repetiria uma causa, e
   * a projeção descartaria o passo novo como repetido.
   */
  public record Counters(int milestones, int releases, int receptions,
      int boundaryExpiries, int interventions) {
  }

  /**
   * O que já foi aplicado e pode chegar de novo: as respostas de marco, os
   * vencimentos de vaga, os sinais difundidos e os pedidos com resposta (a
   * decisão, o sinal de uma espera e a resolução), pelo id da entrega, e as
   * mensagens, com a resposta que cada uma teve. Vão as mais novas; com
   * {@code archived}, há mais antigas no arquivo das entregas aplicadas, e o
   * componente falta nas continuações anteriores a ele.
   */
  public record Applied(List<String> answers, List<String> expiries,
      List<String> broadcasts, List<String> requests,
      Map<String, MessageVerdict.Accepted> messages,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean archived) {

    public Applied {
      answers = List.copyOf(answers);
      expiries = List.copyOf(expiries);
      broadcasts = List.copyOf(broadcasts);
      requests = List.copyOf(requests);
    }
  }

  /**
   * A etapa despachada, o que ela espera e quando vence, se vence; na que
   * espera o tempo, também quando o relógio dela armou.
   */
  public record Waiting(String token, String kind,
      @JsonInclude(JsonInclude.Include.NON_NULL) Instant dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) Instant armedAt) {

    /** A etapa que não espera o tempo. */
    Waiting(String token, String kind, Instant dueAt) {
      this(token, kind, dueAt, null);
    }
  }

  /** O relógio armado de uma borda e, na de ciclo, a ocorrência dele. */
  public record ArmedClock(String token, String exception, String step,
      Instant dueAt, Instant armedAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) BoundaryCycleView cycle,
      boolean repeats) {
  }

  /**
   * Quantos incidentes a execução já abriu, os abertos, na ordem, e a tentativa
   * de cada atividade que uma pessoa mandou repetir.
   */
  public record Incidents(int count, List<OpenIncident> open,
      Map<String, Integer> attempts) {

    public Incidents {
      open = List.copyOf(open);
    }
  }

  /**
   * O incidente aberto, pela ficha e pelo endereço da etapa dele: o do relógio
   * de uma borda vale para a atividade, que pode ter reaberto em outra ficha.
   */
  public record OpenIncident(String id, Incident.Cause cause, String token,
      String step, boolean acceptsFailure) {
  }

  /**
   * Os campos sem a conferência da API (ADR 0054), pelo endereço da etapa: os
   * das concluídas e os das voltas de um "para cada" ou de um Laço em curso.
   */
  public record Unchecked(Map<String, List<String>> marked,
      Map<String, List<String>> collecting) {
  }

  /**
   * Quantas tarefas avulsas a execução já abriu e as abertas, na ordem; falta
   * no histórico gravado antes delas.
   */
  public record AdHoc(int opened, List<OpenAdHoc> open) {

    static final AdHoc NONE = new AdHoc(0, List.of());

    public AdHoc {
      open = List.copyOf(open);
    }
  }

  /** A tarefa avulsa aberta, pela ativação e pelo nome do pedido. */
  public record OpenAdHoc(String activation, String name) {
  }
}
