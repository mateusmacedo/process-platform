package dev.processplatform.outbox;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * As medidas dos serviços em linhas EMF (Embedded Metric Format da
 * CloudWatch), uma por medida, no stdout: o namespace {@value #NAMESPACE}, a
 * dimensão {@code Service} (o serviço dono da aplicação), a mesma com a
 * dimensão {@code Application} e, fora das dimensões, as propriedades da
 * medida, que ficam só no log.
 *
 * <p>
 * WHY: dois conjuntos de dimensões, e não um: o do serviço soma as aplicações
 * dele, como sempre somou, e o da aplicação separa a API, o consumidor e o
 * worker, que caem no mesmo {@code Service}.
 *
 * <p>
 * WHY: a linha sai pela categoria {@value #CATEGORY}, que o
 * {@code application.properties} de cada aplicação liga a um handler de
 * console só com a mensagem ({@code %s%n}) e sem o JSON do log; assim a
 * CloudWatch lê a linha crua como métrica, sem biblioteca nova (P31).
 */
public final class MetricLines {

  public static final String NAMESPACE = "ProcessPlatform";
  public static final String CATEGORY = "dev.processplatform.metrics";
  /** Duração do pedido de movimento de cartão na API do {@code board}. */
  public static final String CARD_MOVE_LATENCY = "CardMoveLatency";
  /** Do fato do marco até o cartão atualizado pelo consumidor. */
  public static final String MILESTONE_TO_CARD_DELAY = "MilestoneToCardDelay";
  /** Do fato ({@code occurredAt}) até o consumidor receber a mensagem. */
  public static final String MESSAGE_AGE = "MessageAge";
  /** Itens da outbox pendentes além do prazo, achados pela varredura. */
  public static final String OUTBOX_PENDING = "OutboxPending";
  /** Da abertura da tarefa humana até a decisão. */
  public static final String HUMAN_WAIT_TIME = "HumanWaitTime";
  /** Revisões gravadas da execução até o encerramento. */
  public static final String RUN_TRANSITIONS = "RunTransitions";
  /** Execuções que receberam o sinal difundido, por difusão. */
  public static final String SIGNAL_BROADCAST_REACH = "SignalBroadcastReach";
  /** Sinal difundido que a execução não aplicou, com o motivo. */
  public static final String SIGNAL_DISCARDED = "SignalDiscarded";
  /** Escalação que não teve destino na mãe ou na filha, com o motivo. */
  public static final String ESCALATION_DISCARDED = "EscalationDiscarded";
  /** Erro BPMN lançado por uma etapa. */
  public static final String ERROR_THROWN = "ErrorThrown";
  /** Erro BPMN que uma borda capturou. */
  public static final String ERROR_CAUGHT = "ErrorCaught";
  /** Efeito recusado porque o workspace foi excluído. */
  public static final String DELETED_WORKSPACE_REFUSALS = "DeletedWorkspaceRefusals";
  /** Consulta da situação do workspace que ficou sem resposta. */
  public static final String WORKSPACE_STATUS_UNAVAILABLE = "WorkspaceStatusUnavailable";
  /** Pedido que ficou sem resposta porque o access não deu as permissões. */
  public static final String ACCESS_UNAVAILABLE = "AccessUnavailable";
  /** Erro BPMN que a execução filha entregou à mãe. */
  public static final String ERROR_PROPAGATED = "ErrorPropagated";
  /** Erro BPMN sem captura, que abriu um incidente. */
  public static final String ERROR_UNHANDLED = "ErrorUnhandled";
  /** Escalação lançada por uma etapa. */
  public static final String ESCALATION_THROWN = "EscalationThrown";
  /** Escalação que uma borda capturou. */
  public static final String ESCALATION_CAUGHT = "EscalationCaught";
  /** Escalação sem captura na execução raiz, que segue. */
  public static final String ESCALATION_UNRESOLVED = "EscalationUnresolved";
  /** Escalação que a execução filha entregou à mãe. */
  public static final String ESCALATION_PROPAGATED = "EscalationPropagated";
  /** Sinal lançado por uma etapa. */
  public static final String SIGNAL_THROWN = "SignalThrown";
  /** Sinal que uma borda capturou. */
  public static final String SIGNAL_CAUGHT = "SignalCaught";
  /** Mensagem do processo enviada por uma etapa. */
  public static final String MESSAGE_SENT = "MessageSent";
  /** Mensagem do processo que uma borda recebeu. */
  public static final String MESSAGE_CAUGHT = "MessageCaught";
  /** Evento de borda que disparou, por qualquer gatilho. */
  public static final String BOUNDARY_TRIGGERED = "BoundaryTriggered";
  /** Do instante previsto do relógio até o disparo dele. */
  public static final String TIMER_FIRE_DELAY = "TimerFireDelay";
  /** Nível que um Fim de término encerrou: o processo ou um subprocesso. */
  public static final String SCOPE_TERMINATED = "ScopeTerminated";
  /** Corrida de um gateway de eventos, com o tipo do primeiro a ocorrer. */
  public static final String EVENT_RACE_DECIDED = "EventRaceDecided";
  /** Ocorrência do evento de um Início, com o gatilho e o resultado. */
  public static final String START_OCCURRENCES = "StartOccurrences";
  /** Esperas que receberam a mensagem do processo, com o resultado. */
  public static final String MESSAGE_DELIVERIES = "MessageDeliveries";
  /** Mensagem do processo que a execução não aplicou, com o motivo. */
  public static final String MESSAGE_DISCARDED = "MessageDiscarded";
  /** De guardar a mensagem sem ninguém a esperar até entregá-la. */
  public static final String MESSAGE_RETENTION_TIME = "MessageRetentionTime";
  /** Mensagem guardada que venceu sem ninguém a esperar. */
  public static final String MESSAGE_EXPIRED = "MessageExpired";
  /** Resposta de marco que a execução não aplicou, com o motivo. */
  public static final String MILESTONE_ANSWER_DISCARDED = "MilestoneAnswerDiscarded";
  /** Vencimento de espera por vaga que a execução não aplicou. */
  public static final String CAPACITY_EXPIRY_DISCARDED = "CapacityExpiryDiscarded";
  /** Pedido que a API respondeu com erro, com o código da resposta. */
  public static final String REQUEST_REFUSALS = "RequestRefusals";
  /** Campos barrados pela conferência que passaram por uma exceção. */
  public static final String FIELD_CHECK_OVERRIDES = "FieldCheckOverrides";

  /** Repetição respondida com o resultado guardado, sem gravar de novo. */
  public static final String REPLAYED_REQUESTS = "ReplayedRequests";
  /** Veredito respondido sem conseguir guardar ou liberar a reserva dele. */
  public static final String UNKEPT_VERDICTS = "UnkeptFieldVerdicts";
  /** Pedido recusado porque outra tentativa com a mesma chave não terminou. */
  public static final String REQUESTS_IN_PROGRESS = "RequestsInProgress";
  /** Gravação que se repetiu porque outro pedido a disputou. */
  public static final String WRITE_DISPUTES = "WriteDisputes";
  /** Tarefa criada: 1 na que ninguém pode assumir e 0 nas outras. */
  public static final String UNASSIGNED_TASKS = "UnassignedTasks";
  /** Instâncias que a origem deu à etapa que se repete, na chegada. */
  public static final String REPETITION_INSTANCES = "RepetitionInstances";

  static final String SERVICE = "Service";
  static final String APPLICATION = "Application";
  private static final String APPLICATION_NAME = "quarkus.application.name";
  private static final String UNKNOWN = "unknown";
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Logger LOG = Logger.getLogger(CATEGORY);

  /** A unidade da medida, com o nome que o EMF aceita. */
  public enum Unit {
    MILLISECONDS("Milliseconds"),
    COUNT("Count");

    private final String value;

    Unit(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final String sourceApplication;
  private final String serviceName;
  private final Clock clock;
  private final Consumer<String> sink;

  public MetricLines(String application, Clock clock, Consumer<String> sink) {
    this.sourceApplication = Objects.requireNonNull(application,
        "application");
    this.serviceName = serviceOf(application);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.sink = Objects.requireNonNull(sink, "sink");
  }

  /**
   * As linhas da aplicação em curso, com o nome de
   * {@code quarkus.application.name}, no log da categoria {@value #CATEGORY}.
   */
  public static MetricLines ofThisApplication() {
    String application = ConfigProvider.getConfig()
        .getOptionalValue(APPLICATION_NAME, String.class).orElse(UNKNOWN);
    return new MetricLines(application, Clock.systemUTC(), LOG::info);
  }

  /**
   * O serviço dono da aplicação: o nome até o primeiro hífen, pela convenção
   * {@code <serviço>-<nome>} das aplicações de um serviço Java
   * ({@code board-consumer}, {@code run-worker}).
   */
  static String serviceOf(String application) {
    int hyphen = application.indexOf('-');
    if (hyphen <= 0) {
      return application;
    }
    return application.substring(0, hyphen);
  }

  public void milliseconds(String metric, Duration value,
      Map<String, String> properties) {
    long millis = Math.max(0, value.toMillis());
    sink.accept(line(metric, Unit.MILLISECONDS, millis, properties));
  }

  public void count(String metric, long value,
      Map<String, String> properties) {
    sink.accept(line(metric, Unit.COUNT, value, properties));
  }

  String line(String metric, Unit unit, long value,
      Map<String, String> properties) {
    ObjectNode root = JSON.createObjectNode();
    ObjectNode directive = root.putObject("_aws")
        .put("Timestamp", clock.millis()).putArray("CloudWatchMetrics")
        .addObject().put("Namespace", NAMESPACE);
    ArrayNode dimensions = directive.putArray("Dimensions");
    dimensions.addArray().add(SERVICE);
    dimensions.addArray().add(SERVICE).add(APPLICATION);
    directive.putArray("Metrics").addObject().put("Name", metric)
        .put("Unit", unit.value());
    root.put(SERVICE, serviceName).put(APPLICATION, sourceApplication);
    for (Map.Entry<String, String> property : properties.entrySet()) {
      if (!root.has(property.getKey()) && !property.getKey().equals(metric)) {
        root.put(property.getKey(), property.getValue());
      }
    }
    root.put(metric, value);
    return root.toString();
  }
}
