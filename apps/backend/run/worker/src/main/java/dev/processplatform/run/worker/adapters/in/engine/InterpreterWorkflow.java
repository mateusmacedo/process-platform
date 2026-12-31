package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.CancelPropagation;
import dev.processplatform.process.graph.domain.model.ExpiryPolicy;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunError;
import dev.processplatform.process.graph.domain.model.RunEscalation;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.CaughtByCaller;
import dev.processplatform.process.graph.domain.model.RunSubscription;
import dev.processplatform.process.graph.domain.model.RunSubscriptions;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;
import dev.processplatform.process.graph.domain.model.TaskBrief;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.api.enums.v1.ParentClosePolicy;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.CanceledFailure;
import io.temporal.failure.ChildWorkflowFailure;
import io.temporal.failure.TemporalFailure;
import io.temporal.workflow.Async;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.ChildWorkflowCancellationType;
import io.temporal.workflow.ChildWorkflowOptions;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;

/**
 * O workflow interpretador do grafo (ADR 0029 e ADR 0039): carrega o grafo da
 * versão por atividade, move o interpretador puro com as decisões que chegam
 * pelo update e projeta cada passo por atividade, com as mensagens
 * (ADR 0040). A CEL roda aqui dentro, pela porta {@code ExpressionEngine}
 * (ADR 0029), e os 18 tipos de nó seguem a semântica da simulação.
 *
 * <p>
 * NOTE: o cancelamento interrompe a espera e encerra a projeção como
 * cancelada antes de o workflow terminar cancelado.
 *
 * <p>
 * NOTE: as decisões, as respostas aos marcos, a pausa e a retomada entram numa
 * fila e são aplicadas uma de cada vez, na ordem em que chegaram, pelo laço
 * principal. O marco ligado a uma coluna divide os efeitos do passo: o
 * workflow projeta até o marco e estaciona o resto do passo, e o laço segue
 * atendendo a fila e os vencimentos dos outros ramos enquanto o
 * {@code board} não responde (a espera por vaga pode durar horas,
 * ADR 0042). A resposta casa com a espera mais antiga daquele marco e
 * projeta o resto com o estado de agora. O histórico gravado antes disso
 * espera a resposta dentro do passo, travando o laço.
 *
 * <p>
 * NOTE: a pausa tem duas fases (ADR 0043). No pedido, as decisões passam a
 * ser recusadas; o trabalho em curso continua (a resposta de um marco pedido
 * antes, o vencimento de prazos e os sinais): o passo é aplicado e as etapas
 * que ele fecha são projetadas, mas o que ele abriria fica retido num
 * portão, com o mecanismo de estacionar do marco. A pausa só é informada
 * ({@code run.paused.v1}) no ponto seguro, sem marco esperando resposta; até
 * lá, a execução fica "pausa solicitada". A retomada informa a execução em
 * andamento e solta o portão, na ordem em que os efeitos entraram. O
 * cancelamento descarta o que está estacionado e o que está no portão; o
 * encerramento da projeção fecha as ativações, e o {@code run.closed.v1}
 * desfaz a espera no {@code board}. No histórico gravado antes do
 * {@link #PAUSE_GATES}, a pausa é informada no pedido, a resposta do marco é
 * projetada na hora, nada vence na pausa e o sinal espera a retomada.
 *
 * <p>
 * NOTE: com a fila vazia, o laço espera também o vencimento mais próximo das
 * etapas despachadas com prazo; no vencimento, a etapa segue o caminho de
 * vencimento ({@code DeadlineReached}) e a tarefa sai como vencida. O que
 * já está na fila vem antes do vencimento: a decisão que chegou e foi aceita
 * resolve a etapa, e o prazo dela deixa de valer. Na pausa, o prazo segue
 * correndo e vence, e o caminho de vencimento fica no portão.
 *
 * <p>
 * NOTE: na semântica da versão a partir da 2 (ADR 0043), o temporizador não
 * abre tarefa: espera o relógio pelo mesmo mecanismo do prazo e, no
 * vencimento, conclui como a decisão da própria ativação. Na semântica 1, e
 * no histórico gravado antes do {@link #REAL_TIMERS}, ele segue como tarefa
 * de pessoa.
 *
 * <p>
 * NOTE: na mesma semântica, a espera por evento não abre tarefa: espera o
 * sinal, que chega pelo update {@code signal} e entra na fila como as
 * decisões, e vence pelo prazo dela, como o temporizador. A entrega e o
 * vencimento concluem como a decisão da própria ativação, com a saída
 * tomada. O sinal que chega com a execução pausada é aplicado na hora, e o
 * que ele abriria fica no portão; o que fica a caminho quando a execução é
 * encerrada sai como recusa. Na semântica 1, e no histórico gravado antes do
 * {@link #SIGNALS}, a espera segue como tarefa de pessoa.
 *
 * <p>
 * NOTE: a decisão aceita que fica na fila quando outro passo encerra a
 * execução, ou quando ela é cancelada, sai como recusa {@code run_closed}, como
 * o sinal e a resolução. No histórico gravado antes do
 * {@link #DECISION_REJECTIONS}, ela segue sem resposta.
 *
 * <p>
 * NOTE: a tarefa humana e a aprovação com a política de vencimento
 * {@code open-incident} (ADR 0043) não seguem o caminho de vencimento: a
 * tarefa sai como vencida e a etapa para num incidente, na mesma ativação,
 * até uma pessoa resolver pelo update {@code resolveIncident}; com
 * {@code reassign}, a tarefa sai como vencida e a etapa reabre como ativação
 * nova com o responsável da política. O vencimento da espera por vaga
 * ({@code capacityWaitExpired}) abre um incidente em cada marco estacionado
 * à espera daquela vaga, que deixa de contar para o ponto seguro da pausa.
 * As resoluções reabrem a etapa ({@code retry}, {@code reassign}; no marco, o
 * pedido de marco de novo), seguem sem os valores ({@code skip}; no marco, o
 * resto estacionado) ou concluem com eles ({@code confirm}). No histórico
 * gravado antes do {@link #INCIDENTS}, nada disso acontece.
 *
 * <p>
 * NOTE: na semântica a partir da 2 (ADR 0043), o subprocesso que chama uma
 * versão publicada inicia um workflow filho deste mesmo tipo, com o id
 * {@code <runId>.<ativação>}, gravado antes como execução própria; a etapa
 * espera numa ativação {@code child} e, quando a filha conclui, aplica as
 * saídas com o que ela oferece. A filha que falha ou é cancelada abre um
 * incidente {@code child-failed}. A propagação do cancelamento vem do bloco
 * ({@code cancel}: a mãe cancelada cancela a filha e só fecha depois dela;
 * {@code let-finish}: a filha segue). A pausa da mãe vai às filhas, e o ponto
 * seguro exige todas pausadas; a retomada as retoma. A filha além de
 * {@link SubprocessCalls#MAX_DEPTH} níveis falha no início. No histórico
 * gravado antes do {@link #CHILD_RUNS}, o subprocesso segue embutido.
 *
 * <p>
 * NOTE: a execução guarda, na ordem em que concluíram, as etapas que uma
 * pessoa concluiu (a decisão de concluir ou escolher e a confirmação de um
 * incidente) e que têm o que desfazer (ADR 0043). No cancelamento, depois de
 * as filhas canceladas junto fecharem (cada uma compensa na própria
 * execução), ela abre a tarefa que desfaz cada uma, da última para a
 * primeira e uma de cada vez, como o {@code Saga} sequencial, e só grava o
 * cancelamento quando a última é concluída. Desde o início do cancelamento,
 * só a decisão da compensação aberta vale. No histórico gravado antes do
 * {@link #COMPENSATION}, o cancelamento fecha na hora.
 *
 * <p>
 * NOTE: na semântica a partir da 3 (ADR 0044), a tarefa automatizada e o
 * envio de mensagem com atividade do catálogo não abrem tarefa: o workflow
 * calcula a entrada pelas expressões do bloco, lê a conexão no
 * {@code process} e agenda a atividade pelo nome versionado na fila do
 * worker Go, com a chave do efeito da tentativa; a etapa espera numa
 * ativação {@code activity}, e o fim entra na fila do laço. O resultado
 * conclui a etapa com os valores da saída; a falha abre o incidente
 * {@code activity-failed} ou {@code uncertain-effect}, cujo {@code retry}
 * reabre a etapa com a tentativa seguinte. No histórico gravado antes do
 * {@link #ACTIVITIES}, e nas semânticas anteriores, a etapa segue como
 * tarefa de pessoa.
 *
 * <p>
 * NOTE: nas versões com eventos de erro, a falha definitiva da atividade
 * lança o erro no interpretador antes do incidente, para a borda da etapa (ou,
 * na filha, a mãe) o tratar; o erro sem captura vira o incidente
 * {@code unhandled-error}, e a resolução {@code fail} registra o efeito
 * incerto como falha. No histórico gravado antes do {@link #BPMN_ERRORS}, a
 * falha abre o incidente na hora.
 *
 * <p>
 * NOTE: nas versões com eventos de escalação, a filha entrega à mãe cada
 * escalação que não captura no momento do lançamento, pelo sinal
 * {@code childEscalated}, e segue; a mãe a aplica na etapa que a chamou, e a
 * borda que interrompe retira a etapa e a filha, pela política do bloco. O
 * resultado da filha repete as escalações, para a mãe aplicar, antes do fim
 * dela, a que o sinal ainda não trouxe. No histórico gravado antes do
 * {@link #BPMN_ESCALATIONS}, a escalação não é projetada nem entregue.
 *
 * <p>
 * NOTE: nas versões com eventos de sinal, a execução projeta os sinais que
 * escuta a cada passo em que eles mudam, e o sinal lançado vai à outbox para o
 * worker difundi-lo às outras execuções. O sinal difundido chega pelo sinal
 * {@code signalBroadcast}, aplicado uma vez por {@code deliveryId} à execução
 * inteira, num passo só. No histórico gravado antes do {@link #BPMN_SIGNALS},
 * nada disso é projetado.
 *
 * <p>
 * NOTE: nas versões com eventos de mensagem, a etapa que espera uma mensagem
 * declarada, sem tarefa, e a borda que a espera entram na projeção com quem
 * espera o quê, e a mensagem enviada vai à outbox, para fora desta execução. A
 * que chega vem pelo update {@code message}, endereçada a uma ativação: ele a
 * confere contra o estado, responde com os campos da carga que não servem e a
 * põe na fila; o laço a aplica, também na pausa, como o sinal. A borda que
 * interrompe cancela a atividade em curso e registra que o efeito dela pode ter
 * ocorrido. No histórico gravado antes do {@link #BPMN_MESSAGES}, nada disso é
 * projetado.
 *
 * <p>
 * NOTE: nas mesmas versões, a execução projeta o valor das chaves de correlação
 * quando ele muda e, depois da projeção que grava uma espera, procura a
 * mensagem que chegou antes dela; a que serve chega pelo mesmo update. A que
 * leva outro valor numa chave que a execução já tem é recusada, também quando a
 * chave é a de uma mensagem que ainda está na fila. No histórico gravado antes
 * do {@link #BPMN_CORRELATION}, a chave não é projetada nem a guardada é
 * procurada.
 *
 * <p>
 * NOTE: na semântica em que a borda por tempo dispara, o relógio de cada uma
 * arma com a atividade, soma no vencimento mais próximo e volta ao
 * interpretador com a borda; ele continua na pausa, no incidente e na
 * reatribuição. A execução projeta as bordas armadas quando elas mudam, e a que
 * interrompe cancela a atividade em curso, por qualquer gatilho. No histórico
 * gravado antes do {@link #BPMN_BOUNDARIES} e do {@link #BPMN_BOUNDARY_TIMERS},
 * nada disso acontece.
 *
 * <p>
 * NOTE: na semântica com Fim de término, o passo que chega a um cancela as
 * atividades em curso do nível e encerra as filhas pelo sinal
 * {@code terminate}, sem compensar; e a etapa que espera um tempo vence pelo
 * da definição de evento. No histórico gravado antes do {@link #BPMN_TERMINATE}
 * e do {@link #BPMN_INTERMEDIATE_TIMERS}, nada disso acontece.
 *
 * <p>
 * INVARIANT: nada aqui lê o relógio do sistema, gera número aleatório ou faz
 * I/O fora das atividades; o replay de um histórico gravado tem de dar o
 * mesmo resultado. O vencimento de uma etapa usa o relógio do workflow
 * ({@code Workflow.currentTimeMillis}), que o replay repete.
 */
public class InterpreterWorkflow implements RunWorkflow {

  private static final String MILESTONE_PREFIX = "milestone-";
  static final String INTERRUPTED = "interrupted";
  static final String PATH_ENDED = "path_ended";
  static final String EXPIRED = "expired";
  static final String TERMINATED = "terminated";
  private static final String EXPIRY_PREFIX = "/expired-";

  // WHY: o temporizador do prazo muda os comandos do workflow; o histórico
  // gravado antes dele (sem o marcador) segue sem temporizador no replay.
  static final String DEADLINE_TIMERS = "deadline-timers";
  private static final int WITH_DEADLINE_TIMERS = 1;

  // WHY: estacionar o resto do passo no marco muda os comandos do workflow;
  // o histórico gravado antes dele (sem o marcador) segue esperando a
  // resposta dentro do passo no replay.
  static final String MILESTONE_PARKING = "milestone-parking";
  private static final int WITH_MILESTONE_PARKING = 1;

  // WHY: o temporizador que espera o relógio, sem tarefa, muda os comandos do
  // workflow; o histórico gravado antes dele (sem o marcador) segue abrindo o
  // temporizador como tarefa de pessoa no replay.
  static final String REAL_TIMERS = "real-timers";
  private static final int WITH_REAL_TIMERS = 1;

  // WHY: a espera por evento que espera o sinal, sem tarefa, muda os comandos
  // do workflow; o histórico gravado antes dela (sem o marcador) segue
  // abrindo a espera como tarefa de pessoa no replay.
  static final String SIGNALS = "signals";
  private static final int WITH_SIGNALS = 1;

  // WHY: a pausa em duas fases, com o portão, muda os comandos do workflow; o
  // histórico gravado antes dela (sem o marcador) segue informando a pausa no
  // pedido, sem vencer prazo na pausa e com o sinal retido até a retomada, no
  // replay.
  static final String PAUSE_GATES = "pause-gates";
  private static final int WITH_PAUSE_GATES = 1;
  private static final String RELEASE_PREFIX = "/released-";

  // WHY: o incidente (o vencimento com política, a espera por vaga vencida e
  // as resoluções) muda os comandos do workflow; o histórico gravado antes
  // dele (sem o marcador) segue o caminho de vencimento e espera o marco em
  // silêncio no replay.
  static final String INCIDENTS = "incidents";
  private static final int WITH_INCIDENTS = 1;

  // WHY: a execução filha (o workflow filho, a gravação dela e os sinais de
  // pausa) muda os comandos do workflow; o histórico gravado antes dela (sem
  // o marcador) segue com o subprocesso embutido no replay.
  static final String CHILD_RUNS = "child-runs";
  private static final int WITH_CHILD_RUNS = 1;
  static final String TOO_DEEP = "A execução filha passa do limite de "
      + SubprocessCalls.MAX_DEPTH + " níveis de subprocesso.";
  private static final String CHILD_STARTED = "/started";
  private static final String CHILD_CLOSED = "/child-closed-";
  private static final String CHILDREN_CANCELLED = "/children-cancelled";
  private static final SearchAttributeKey<String> WORKSPACE = SearchAttributeKey
      .forKeyword("workspaceId");

  // WHY: a compensação no cancelamento (as tarefas que desfazem as etapas
  // concluídas) muda os comandos do workflow; o histórico gravado antes dela
  // (sem o marcador) segue gravando o cancelamento na hora no replay.
  static final String COMPENSATION = "compensation";
  private static final int WITH_COMPENSATION = 1;
  private static final String COMPENSATION_PREFIX = "compensation-";
  private static final String COMPENSATING = "/compensating";
  static final String BEING_CANCELLED = "A execução está sendo cancelada.";

  // WHY: a atividade executada pelo worker Go (a leitura da conexão, o
  // agendamento na fila dele e o incidente da falha) muda os comandos do
  // workflow; o histórico gravado antes dela (sem o marcador) segue abrindo a
  // etapa como tarefa de pessoa no replay.
  static final String ACTIVITIES = "activities";
  private static final int WITH_ACTIVITIES = 1;
  private static final String ACTIVITY_ENDED = "/activity-ended-";
  private static final String NOT_STARTED = "A execução ainda não começou.";
  private static final String ALREADY_CLOSED = "A execução já foi encerrada.";

  // WHY: a recusa da decisão que fica na fila quando outro passo encerra a
  // execução muda os comandos do workflow; o histórico gravado antes dela
  // (sem o marcador) segue sem responder a essa decisão no replay.
  static final String DECISION_REJECTIONS = "decision-rejections";
  private static final int WITH_DECISION_REJECTIONS = 1;

  // WHY: lançar o erro da falha no interpretador antes do incidente muda os
  // comandos do workflow; o histórico gravado antes dele (sem o marcador)
  // segue abrindo o incidente no replay.
  static final String BPMN_ERRORS = "bpmn-errors";
  private static final int WITH_BPMN_ERRORS = 1;

  // WHY: entregar a escalação à mãe e projetar os fatos dela mudam os
  // comandos do workflow; o histórico gravado antes (sem o marcador) segue
  // sem eles no replay.
  static final String BPMN_ESCALATIONS = "bpmn-escalations";
  private static final int WITH_BPMN_ESCALATIONS = 1;
  private static final String CHILD_ESCALATED = "/child-escalated-";

  // WHY: projetar a escuta e os fatos dos sinais muda os comandos do
  // workflow; o histórico gravado antes (sem o marcador) segue sem eles no
  // replay.
  static final String BPMN_SIGNALS = "bpmn-signals";
  private static final int WITH_BPMN_SIGNALS = 1;
  private static final String SIGNAL_RECEIVED = "/signal-received-";

  // WHY: projetar a espera, o envio e o recebimento das mensagens muda os
  // comandos do workflow; o histórico gravado antes (sem o marcador) segue
  // sem eles no replay.
  static final String BPMN_MESSAGES = "bpmn-messages";
  private static final int WITH_BPMN_MESSAGES = 1;

  // WHY: projetar as chaves de correlação e procurar a mensagem guardada antes
  // de a espera abrir mudam os comandos do workflow; o histórico gravado antes
  // (sem o marcador) segue sem eles no replay.
  static final String BPMN_CORRELATION = "bpmn-correlation";
  private static final int WITH_BPMN_CORRELATION = 1;

  // WHY: projetar o começo e o fim da etapa que se repete muda os comandos do
  // workflow; o histórico gravado antes (sem o marcador) segue sem eles no
  // replay.
  static final String BPMN_MULTI_INSTANCE = "bpmn-multi-instance";
  private static final int WITH_BPMN_MULTI_INSTANCE = 1;
  private static final String NOT_AWAITED = "A etapa não espera essa mensagem.";
  private static final String NOW_PAUSED = "A execução está pausada.";

  /**
   * WHY: este motivo não é recusa de pedido nenhum, e quem entrega falha: a
   * mensagem volta à fila e chega de novo com a execução já começada.
   */
  static final String STARTING = "run_starting";

  // WHY: projetar as bordas armadas e cancelar a atividade em curso que
  // qualquer uma interrompe mudam os comandos do workflow; o histórico gravado
  // antes (sem o marcador) segue sem eles no replay.
  static final String BPMN_BOUNDARIES = "bpmn-boundaries";
  private static final int WITH_BPMN_BOUNDARIES = 1;

  // WHY: o temporizador do tempo da borda muda os comandos do workflow; o
  // histórico gravado antes dele (sem o marcador) segue sem armar o relógio no
  // replay.
  static final String BPMN_BOUNDARY_TIMERS = "bpmn-boundary-timers";
  private static final int WITH_BPMN_BOUNDARY_TIMERS = 1;
  private static final String BOUNDARY_EXPIRED = "/boundary-expired-";

  // WHY: o relógio da etapa que espera o tempo da definição de evento dela
  // muda os comandos do workflow; o marcador só é consultado quando a etapa tem
  // uma, e o histórico gravado sem ele segue abrindo a etapa como tarefa.
  static final String BPMN_INTERMEDIATE_TIMERS = "bpmn-intermediate-timers";
  private static final int WITH_BPMN_INTERMEDIATE_TIMERS = 1;

  // WHY: o Fim de término cancela as atividades em curso do nível, pede às
  // filhas que encerrem e projeta o fato dele, o que muda os comandos do
  // workflow; o marcador só é consultado no passo que chega a um, e o histórico
  // gravado sem ele não o ganha.
  static final String BPMN_TERMINATE = "bpmn-terminate";
  private static final int WITH_BPMN_TERMINATE = 1;

  // WHY: projetar a corrida de um gateway de eventos e o motivo de quem a
  // perdeu muda os comandos do workflow; o marcador só é consultado no passo
  // que decide uma, e o histórico gravado sem ele não o ganha.
  static final String BPMN_EVENT_GATEWAYS = "bpmn-event-gateways";
  private static final int WITH_BPMN_EVENT_GATEWAYS = 1;

  // WHY: recomeçar o histórico, ou parar as bordas que se repetem quando não
  // dá, muda os comandos do workflow; o marcador só é consultado depois que o
  // Temporal sugere o recomeço, e o histórico gravado sem a sugestão não o
  // ganha.
  static final String HISTORY_RENEWAL = "history-renewal";
  private static final int WITH_HISTORY_RENEWAL = 1;
  private static final String RENEWED = "/renewed";

  private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);
  private final RunInterpreter interpreter = new RunInterpreter();
  private final Incidents openIncidents = new Incidents(log);

  private final Deque<Pending> queue = new ArrayDeque<>();
  private final List<MilestoneAnswer> answers = new ArrayList<>();
  private final Set<String> answered = new LinkedHashSet<>();
  private final Map<String, Dispatched> dispatched = new LinkedHashMap<>();
  private final List<Parked> parked = new ArrayList<>();
  private final Set<String> signalled = new HashSet<>();
  private final List<SignalInput> held = new ArrayList<>();
  private final List<List<RunEffect>> gate = new ArrayList<>();
  private final Set<String> expiries = new LinkedHashSet<>();
  private final Map<String, OpenChild> children = new LinkedHashMap<>();
  private final Set<String> pausedChildren = new HashSet<>();
  private final List<String> compensable = new ArrayList<>();
  private final Set<String> undone = new HashSet<>();
  private final Set<String> broadcasts = new LinkedHashSet<>();
  private final Set<String> requests = new LinkedHashSet<>();
  private final ExchangedEvents events = new ExchangedEvents(log);
  private final DeliveryArchive archive = new DeliveryArchive(log,
      new WorkflowMeasures(), answered, expiries, broadcasts, requests,
      events.messages().answered());

  private RunInput input;
  private String operation;
  private RunActivityCalls calls;
  private RunLevel plan;
  private RunState state;
  private boolean paused;
  private boolean pausedAtSafePoint;
  private boolean parking;
  private int milestones;
  private int releases;
  private int compensations;
  private int receptions;
  private int boundaryExpiries;
  private List<RunSubscription> subscribed = List.of();
  private boolean cancelling;
  private String undoing;
  private String failure;
  private RunView.ErrorView propagated;

  /** O que espera na fila do laço principal. */
  private sealed interface Pending {
  }

  private record Decided(DecisionInput decision) implements Pending {
  }

  private record Paused() implements Pending {
  }

  private record Resumed() implements Pending {
  }

  private record Answered(MilestoneAnswer answer) implements Pending {
  }

  private record Signaled(SignalInput signal) implements Pending {
  }

  private record Resolving(ResolutionInput resolution) implements Pending {
  }

  private record CapacityExpired(CapacityExpiryInput expiry)
      implements
        Pending {
  }

  /**
   * A execução filha da ativação fechou: com a visão dela, quando o workflow
   * filho terminou, ou com a falha (o cancelamento é um
   * {@code CanceledFailure}).
   */
  private record ChildEnded(String activation, RunView view,
      RuntimeException failure) implements Pending {
  }

  private record ChildPaused(String childRunId) implements Pending {
  }

  private record ChildThrew(ChildEscalation escalation) implements Pending {
  }

  private record Broadcasted(SignalBroadcast broadcast) implements Pending {
  }

  private record Addressed(AddressedMessage message) implements Pending {
  }

  private record AdHocAsked(AdHocOpening asked) implements Pending {
  }

  private record AdHocGivenUp(AdHocCancellation asked) implements Pending {
  }

  /** A mãe chegou a um Fim de término e manda esta execução encerrar. */
  private record TerminatedByCaller(String callerRunId) implements Pending {
  }

  /**
   * A atividade do worker Go da ativação concluiu, com os valores da saída e
   * o resumo do efeito.
   */
  private record ActivityDone(String activation, Map<String, Object> output,
      String summary) implements Pending {
  }

  /**
   * A atividade do worker Go da ativação parou, com a origem do incidente e
   * o motivo.
   */
  private record ActivityStopped(String activation, Incident.Cause cause,
      Incident.Detail detail) implements Pending {
  }

  /**
   * Uma execução filha em curso: a ativação da etapa que a espera, o id
   * dela, a política de cancelamento, o escopo em que nasceu, a promessa do
   * fim e o stub, para os sinais de pausa e retomada.
   */
  private record OpenChild(String activation, String childRunId,
      RunOpenStep step, CancelPropagation policy, CancellationScope scope,
      Promise<RunView> result, RunWorkflow stub) {
  }

  /**
   * Uma etapa despachada: para uma pessoa ({@code TASK}), o temporizador que
   * espera o relógio ({@code TIMER}), a espera por evento que espera o
   * sinal ({@code SIGNAL}), a que espera a mensagem declarada
   * ({@code MESSAGE}) ou a atividade do worker Go ({@code ACTIVITY}),
   * com o instante em que vence, calculado uma vez, no despacho; falta
   * ({@code null}) na etapa sem prazo e na atividade, que tem o prazo dela.
   */
  private record Dispatched(RunOpenStep step, Instant dueAt, Wait kind) {
  }

  private enum Wait {
    TASK,
    TIMER,
    SIGNAL,
    MESSAGE,
    ACTIVITY;

    /** A espera por evento, que sai resolvida pelo evento ou pelo prazo. */
    boolean forEvent() {
      return this == SIGNAL || this == MESSAGE;
    }
  }

  @Override
  public RunView run(RunInput input) {
    this.input = input;
    this.operation = input.correlationId();
    events.identify(input);
    openIncidents.identify(input);
    this.calls = new RunActivityCalls(input);
    archive.identify(operation, calls);
    restoreApplied();
    try {
      if (!started()) {
        return view();
      }
      while (goesOn()) {
        renewHistory();
        Runnable expiry = awaitWork();
        if (expiry == null) {
          handle(queue.removeFirst());
        } else {
          expiry.run();
        }
      }
      abandonParked();
      events.terminations().awaitChildren();
      archive.awaitConsultations();
      answerPending();
      Workflow.await(Workflow::isEveryHandlerFinished);
      return view();
    } catch (TemporalFailure interrupted) {
      if (!CancellationScope.current().isCancelRequested()) {
        throw interrupted;
      }
      Workflow.newDetachedCancellationScope(() -> {
        if (awaitsCarriedState()) {
          restoreState();
        }
        cancelling = true;
        closeChildrenOnCancel();
        compensate();
        calls.close(EngineResult.CANCELLED, events.terminations().reason());
        events.terminations().awaitChildren();
        archive.awaitConsultations();
        answerPending();
      }).run();
      throw interrupted;
    }
  }

  /**
   * Se a execução segue: em andamento ou com o fim dela por projetar, até a mãe
   * encerrá-la.
   */
  private boolean goesOn() {
    return !cancelling && (isRunning() || closingParked());
  }

  /** Responde ou registra o que ainda esperava quando a execução encerrou. */
  private void answerPending() {
    rejectPendingSignals();
    rejectPendingResolutions();
    rejectPendingDecisions();
    rejectPendingAdHoc();
    discardPendingEvents();
  }

  /**
   * Se este histórico continua outro e ainda não tem o estado que veio dele.
   *
   * <p>
   * WHY: o pedido que chega logo no começo roda antes do {@link #run}, e o
   * estado só vale com o plano carregado. Recusá-lo aqui perderia uma decisão
   * ou uma mensagem que a execução espera.
   */
  private boolean awaitsCarriedState() {
    return state == null && failure == null && !cancelling
        && HistoryRenewal.continuesAnother();
  }

  private void awaitCarriedState() {
    if (awaitsCarriedState()) {
      Workflow.await(() -> !awaitsCarriedState());
    }
  }

  /**
   * Se o pedido vai para a fila. O que passou sem conferência, por ter chegado
   * antes do estado do histórico anterior ou depois de a execução arquivar
   * pedidos, é conferido agora; o que a execução já recebeu fica de fora, com a
   * resposta de antes.
   *
   * <p>
   * INVARIANT: o id é marcado antes da consulta ao arquivo, para outra entrega
   * dele não passar enquanto ela roda, e desmarcado quando o pedido é recusado.
   */
  private boolean admits(String request, Runnable check) {
    boolean unchecked = awaitsCarriedState();
    awaitCarriedState();
    if (receivedBefore(request) || !requests.add(request)
        || archive.find(AppliedDelivery.Kind.REQUEST, request) != null) {
      events.renewal().repeated(request);
      return false;
    }
    if (unchecked || archive.hasOlder()) {
      try {
        check.run();
      } catch (ApplicationFailure refused) {
        requests.remove(request);
        throw refused;
      }
    }
    return true;
  }

  /**
   * Se o validador deixa o pedido para o tratador conferir: antes do estado do
   * histórico anterior, na repetição que a memória reconhece e depois de a
   * execução arquivar pedidos, porque o validador não chama atividade.
   */
  private boolean checkedLater(String request) {
    return awaitsCarriedState() || receivedBefore(request)
        || archive.hasOlder();
  }

  /**
   * Se um histórico anterior da execução já recebeu o pedido.
   *
   * <p>
   * WHY: o Temporal reconhece a repetição de um update pelo id só dentro do
   * mesmo histórico. Sem isto, a decisão reentregue pela fila depois do
   * recomeço seria recusada, porque a etapa dela já saiu.
   */
  private boolean receivedBefore(String request) {
    return input != null && input.continuation() != null
        && input.continuation().applied().requests().contains(request);
  }

  @Override
  public void validateDecide(DecisionInput decision) {
    if (!checkedLater(decision.eventId())) {
      requireDecidable(decision);
    }
  }

  private void requireDecidable(DecisionInput decision) {
    if (cancelling) {
      validateDuringCancellation(decision);
      return;
    }
    if (events.adHoc().owns(decision.activationId())) {
      validateAdHocDecision(decision);
      return;
    }
    if (state == null) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED, NOT_STARTED);
    }
    if (state.status() != RunState.Status.RUNNING) {
      throw refusal(Decisions.RUN_CLOSED, ALREADY_CLOSED);
    }
    if (paused) {
      throw refusal(Decisions.RUN_PAUSED, NOW_PAUSED);
    }
    InterpreterResult result = interpreter.apply(plan, state,
        Decisions.eventOf(decision));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      throw refusal(Decisions.reasonOf(refused), refused.message());
    }
  }

  private void validateAdHocDecision(DecisionInput decision) {
    if (paused) {
      throw refusal(Decisions.RUN_PAUSED, NOW_PAUSED);
    }
    events.adHoc().requireDecidable(decision);
  }

  @Override
  public void decide(DecisionInput decision) {
    if (admits(decision.eventId(), () -> requireDecidable(decision))) {
      queue.addLast(new Decided(decision));
    }
  }

  /**
   * No cancelamento (ADR 0043), só a decisão da compensação aberta vale, e
   * ela só conclui, sem valores; a de uma compensação já concluída sai como
   * etapa resolvida, e a das outras tarefas, como execução encerrada.
   */
  private void validateDuringCancellation(DecisionInput decision) {
    String activation = decision.activationId();
    if (undone.contains(activation)) {
      throw refusal(Decisions.STEP_ALREADY_RESOLVED,
          "A compensação já foi concluída.");
    }
    if (!activation.equals(undoing)) {
      throw refusal(Decisions.RUN_CLOSED, BEING_CANCELLED);
    }
    boolean withoutValues = decision.values() == null
        || decision.values().isEmpty();
    if (!DecisionInput.COMPLETE.equals(decision.action()) || !withoutValues) {
      throw refusal(Decisions.INVALID_DECISION,
          "A compensação só se conclui, sem campos.");
    }
  }

  /**
   * Recusa o sinal da execução encerrada e o da ativação que não espera
   * aquele sinal: a que saiu, a que não é espera por sinal, a que aguarda
   * outro evento e a que já tem um sinal a caminho. A execução pausada
   * aceita o sinal ({@link #deliver}).
   */
  @Override
  public void validateSignal(SignalInput signal) {
    if (!checkedLater(signal.signalId())) {
      requireAwaited(signal);
    }
  }

  private void requireAwaited(SignalInput signal) {
    if (state == null) {
      throw refusal(SignalInput.ACTIVATION_NOT_WAITING, NOT_STARTED);
    }
    if (state.status() != RunState.Status.RUNNING) {
      throw refusal(SignalInput.RUN_CLOSED, ALREADY_CLOSED);
    }
    if (!awaitsSignal(signal)) {
      throw refusal(SignalInput.ACTIVATION_NOT_WAITING,
          "A etapa não espera esse sinal.");
    }
  }

  @Override
  public void signal(SignalInput signal) {
    if (admits(signal.signalId(), () -> requireAwaited(signal))) {
      signalled.add(signal.activationId());
      queue.addLast(new Signaled(signal));
    }
  }

  /**
   * Recusa a mensagem da execução encerrada ou em cancelamento e a da
   * ativação que não a espera. A já recebida passa, para ter a mesma resposta.
   */
  @Override
  public void validateMessage(AddressedMessage message) {
    if (!awaitsCarriedState() && !archive.hasOlder()
        && !events.messages().knows(message)) {
      rehearsed(message);
    }
  }

  /**
   * Aceita a mensagem e a põe na fila; a repetida só recebe a resposta que a
   * primeira teve.
   */
  @Override
  public MessageVerdict.Accepted message(AddressedMessage message) {
    awaitCarriedState();
    recallFromArchive(message);
    if (events.messages().knows(message)) {
      return events.messages().repeated(message);
    }
    MessageVerdict.Accepted verdict = events.messages().accept(message,
        rehearsed(message));
    queue.addLast(new Addressed(message));
    return verdict;
  }

  /** Traz do arquivo a resposta da mensagem que a memória não tem. */
  private void recallFromArchive(AddressedMessage message) {
    String key = message.deliveryKey();
    archive.awaitTurn(AppliedDelivery.Kind.MESSAGE, key);
    if (events.messages().knows(message)) {
      return;
    }
    AppliedDelivery kept = archive.find(AppliedDelivery.Kind.MESSAGE, key);
    if (kept != null) {
      events.messages().remember(message, kept.verdict());
    }
  }

  /**
   * O passo que a mensagem dá depois das outras que esperam na fila, sem
   * aplicá-lo.
   */
  private InterpreterResult.Accepted rehearsed(AddressedMessage message) {
    if (cancelling || state != null && !isRunning()) {
      throw refusal(message, MessageVerdict.Rejected.Reason.RUN_CLOSED,
          ALREADY_CLOSED);
    }
    Optional<InterpreterResult> step = state == null
        ? Optional.empty()
        : events.messages().rehearse(message, plan, state, interpreter);
    if (step.isEmpty()) {
      throw refusal(message,
          MessageVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING, NOT_AWAITED);
    }
    return switch (step.get()) {
      case InterpreterResult.Accepted accepted -> accepted;
      case InterpreterResult.Refused(var refused) -> throw refusal(message,
          MessageExchange.reasonOf(refused), refused.message());
    };
  }

  private ApplicationFailure refusal(AddressedMessage message,
      MessageVerdict.Rejected.Reason reason, String text) {
    events.messages().refuse(message, reason, text);
    return refusal(reason.value(), text);
  }

  /**
   * Recusa a resolução da execução encerrada ou pausada, a do incidente que
   * não está aberto (ou já tem resolução a caminho), a que a origem dele não
   * aceita e a que o interpretador recusa na etapa da tarefa vencida.
   */
  @Override
  public void validateResolveIncident(ResolutionInput resolution) {
    if (!checkedLater(resolution.deliveryId())) {
      requireResolvable(resolution);
    }
  }

  private void requireResolvable(ResolutionInput resolution) {
    if (state == null) {
      throw refusal(ResolutionInput.INCIDENT_RESOLVED, NOT_STARTED);
    }
    if (!isRunning() && !closingParked()) {
      throw refusal(ResolutionInput.RUN_CLOSED, ALREADY_CLOSED);
    }
    if (paused) {
      throw refusal(ResolutionInput.RUN_PAUSED, NOW_PAUSED);
    }
    String id = resolution.incidentId();
    if (!openIncidents.awaitsResolution(id)) {
      throw refusal(ResolutionInput.INCIDENT_RESOLVED,
          "O incidente não está aberto.");
    }
    if (!openIncidents.allows(id, resolution.kind())) {
      throw refusal(ResolutionInput.INVALID_RESOLUTION,
          "O incidente não aceita essa resolução.");
    }
    RunOpenStep step = openIncidents.stepOf(id);
    if (step == null) {
      return;
    }
    InterpreterResult result = interpreter.apply(plan, state,
        Incidents.eventOf(step, resolution));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      throw refusal(ResolutionInput.INVALID_RESOLUTION, refused.message());
    }
  }

  @Override
  public void resolveIncident(ResolutionInput resolution) {
    if (admits(resolution.deliveryId(),
        () -> requireResolvable(resolution))) {
      openIncidents.resolutionQueued(resolution.incidentId());
      queue.addLast(new Resolving(resolution));
    }
  }

  /** Recusa o pedido de tarefa avulsa da execução que não está ativa. */
  @Override
  public void validateOpenAdHocActivity(AdHocOpening asked) {
    if (!checkedLater(asked.requestId())) {
      requireActive();
    }
  }

  @Override
  public void openAdHocActivity(AdHocOpening asked) {
    if (admits(asked.requestId(), this::requireActive)) {
      queue.addLast(new AdHocAsked(asked));
    }
  }

  /**
   * Recusa o cancelamento na execução que não está ativa e o da tarefa avulsa
   * que já não está aberta.
   */
  @Override
  public void validateCancelAdHocActivity(AdHocCancellation asked) {
    if (!checkedLater(asked.requestId())) {
      requireCancellable(asked);
    }
  }

  private void requireCancellable(AdHocCancellation asked) {
    requireActive();
    events.adHoc().requireOpen(asked.activationId());
  }

  @Override
  public void cancelAdHocActivity(AdHocCancellation asked) {
    if (admits(asked.requestId(), () -> requireCancellable(asked))) {
      queue.addLast(new AdHocGivenUp(asked));
    }
  }

  private void requireActive() {
    if (state == null && failure == null) {
      throw refusal(STARTING, NOT_STARTED);
    }
    if (cancelling || !isRunning() && !closingParked()) {
      throw refusal(AdHocVerdict.Rejected.Reason.RUN_CLOSED.value(),
          ALREADY_CLOSED);
    }
    if (paused) {
      throw refusal(AdHocVerdict.Rejected.Reason.RUN_PAUSED.value(),
          NOW_PAUSED);
    }
  }

  @Override
  public void capacityWaitExpired(CapacityExpiryInput expiry) {
    awaitCarriedState();
    if (!expiries.add(expiry.eventId()) || archive.find(
        AppliedDelivery.Kind.CAPACITY_EXPIRY, expiry.eventId()) != null) {
      events.discard(expiry, WorkflowMeasures.REPEATED);
      return;
    }
    queue.addLast(new CapacityExpired(expiry));
  }

  @Override
  public void milestoneAnswered(MilestoneAnswer answer) {
    awaitCarriedState();
    if (!answered.add(answer.eventId()) || archive.find(
        AppliedDelivery.Kind.MILESTONE_ANSWER, answer.eventId()) != null) {
      events.discard(answer, WorkflowMeasures.REPEATED);
      return;
    }
    if (parking) {
      queue.addLast(new Answered(answer));
    } else {
      answers.add(answer);
    }
  }

  /**
   * Pede a pausa da execução em andamento e da filha que ainda não carregou
   * a versão, que a mãe pausa logo depois de iniciá-la; a fila a aplica
   * depois do início. A raiz ignora a pausa antes do grafo.
   */
  @Override
  public void pause() {
    awaitCarriedState();
    if ((isActive() || childAwaitingStart()) && !paused) {
      paused = true;
      queue.addLast(new Paused());
    }
  }

  /**
   * Retoma a execução pausada em andamento, a filha que ainda não carregou a
   * versão e também a que tem o fim no portão, que só se encerra na soltura.
   */
  @Override
  public void resume() {
    awaitCarriedState();
    if (paused && (isActive() || childAwaitingStart() || !gate.isEmpty())) {
      paused = false;
      queue.addLast(new Resumed());
      for (SignalInput signal : held) {
        queue.addLast(new Signaled(signal));
      }
      held.clear();
    }
  }

  @Override
  public void childPaused(String childRunId) {
    queue.addLast(new ChildPaused(childRunId));
  }

  @Override
  public void childEscalated(ChildEscalation escalation) {
    queue.addLast(new ChildThrew(escalation));
  }

  /**
   * NOTE: a filha que ainda não carregou a versão também encerra; o pedido
   * espera na fila o começo dela.
   */
  @Override
  public void terminate(String callerRunId) {
    awaitCarriedState();
    boolean open = failure == null && (state == null || goesOn());
    if (events.terminations().accepts(callerRunId, open)) {
      queue.addLast(new TerminatedByCaller(callerRunId));
    }
  }

  @Override
  public void signalBroadcast(SignalBroadcast broadcast) {
    awaitCarriedState();
    if (!broadcasts.add(broadcast.deliveryId()) || archive.find(
        AppliedDelivery.Kind.SIGNAL_BROADCAST,
        broadcast.deliveryId()) != null) {
      events.discard(broadcast, WorkflowMeasures.REPEATED);
      return;
    }
    queue.addLast(new Broadcasted(broadcast));
  }

  @Override
  public RunView view() {
    if (failure != null) {
      return endedAs(RunView.FAILED, failure);
    }
    String byCaller = events.terminations().reason();
    if (byCaller != null) {
      return endedAs(RunView.CANCELLED, byCaller);
    }
    if (state == null) {
      return new RunView(RunView.STARTING, paused, null, null, null, Map.of(),
          List.of(), null, null, List.of());
    }
    boolean completed = state.status() == RunState.Status.COMPLETED
        && !events.adHoc().holdsTheEnd();
    RunStep.Outcome outcome = events.adHoc().holdsTheEnd()
        ? null
        : state.outcome();
    return new RunView(completed ? RunView.COMPLETED : RunView.RUNNING,
        paused, outcome == null ? null : outcome.kind(),
        outcome == null ? null : outcome.label(), null, dataOf(state),
        openSteps(), RunInterpreter.offeredBy(plan, state), propagated,
        events.thrown());
  }

  /** A execução que encerrou sem chegar ao Fim, com o motivo. */
  private static RunView endedAs(String status, String reason) {
    return new RunView(status, false, null, null, reason, Map.of(), List.of(),
        null, null, List.of());
  }

  /** Os valores que cada etapa gravou, pela chave dela. */
  static Map<String, Map<String, Object>> dataOf(RunState state) {
    Map<String, Map<String, Object>> data = new LinkedHashMap<>();
    state.data().forEach((key, step) -> data.put(key, step.values()));
    return data;
  }

  /**
   * Carrega o grafo e dá o primeiro passo; sem a versão, ou com ela
   * ilegível, encerra com falha e o motivo, como a filha além do limite de
   * níveis.
   */
  private boolean started() {
    if (input.continuation() != null) {
      return restoreState();
    }
    if (input.levels() > SubprocessCalls.MAX_DEPTH) {
      return fail(TOO_DEEP);
    }
    if (!loadedPlan()) {
      return false;
    }
    InterpreterResult first = RunBeginning.firstStep(interpreter, plan, input);
    if (first instanceof InterpreterResult.Refused(var refused)) {
      return fail(refused.message());
    }
    begin((InterpreterResult.Accepted) first);
    return true;
  }

  /** Projeta o primeiro passo, depois do que a filha recebeu da chamada. */
  private void begin(InterpreterResult.Accepted accepted) {
    adopt(accepted);
    List<EffectView> opening = new ArrayList<>(
        RunBeginning.tellInputs(log, input));
    opening.addAll(closedSteps(accepted, null));
    projectEffects(opening, input.cause(), accepted.effects());
  }

  private boolean loadedPlan() {
    try {
      plan = RunDocuments.planOfRun(calls.loadVersions(),
          InterpreterWorkflow::childRunsOn);
    } catch (RunDocuments.InvalidVersion invalid) {
      return fail(invalid.getMessage());
    }
    if (isChild() && errorsOn()) {
      plan = plan.asCalled(input.caughtByCaller());
    }
    plan = RunBeginning.received(plan, input);
    return true;
  }

  /**
   * Repõe, antes de carregar o plano, o que veio do histórico anterior e não
   * depende dele: a pausa, que a consulta mostra, os contadores e o que já foi
   * aplicado.
   */
  private void restoreApplied() {
    HistoryRenewal.carriedBy(input, carried -> {
      paused = carried.pause().requested();
      pausedAtSafePoint = carried.pause().reported();
      parking = carried.parking();
      milestones = carried.counters().milestones();
      releases = carried.counters().releases();
      receptions = carried.counters().receptions();
      boundaryExpiries = carried.counters().boundaryExpiries();
      answered.addAll(carried.applied().answers());
      expiries.addAll(carried.applied().expiries());
      broadcasts.addAll(carried.applied().broadcasts());
      requests.addAll(carried.applied().requests());
      archive.restore(carried.applied().archived());
      events.adHoc().restore(carried.adHoc());
    });
  }

  /**
   * Carrega o plano e segue do estado que veio do histórico anterior, sem
   * refazer nada do começo: o fato do início, as tarefas, as inscrições e os
   * marcos já saíram lá. Antes de seguir, dá a vez aos pedidos que esperavam o
   * estado.
   */
  private boolean restoreState() {
    if (!loadedPlan()) {
      return false;
    }
    HistoryRenewal.carriedBy(input, carried -> {
      state = carried.state();
      Map<String, RunOpenStep> open = openByToken();
      carried.waiting().forEach(sent -> dispatched.put(sent.token(),
          new Dispatched(open.get(sent.token()), sent.dueAt(),
              Wait.valueOf(sent.kind()))));
      events.stepClocks().restore(carried.waiting());
      carried.compensable().forEach(this::remember);
      openIncidents.restore(carried.incidents(),
          interpreter.openSteps(plan, state));
      events.renewal().restore(carried, plan);
    });
    subscribed = RunSubscriptions.of(plan, state);
    Workflow.await(Workflow::isEveryHandlerFinished);
    return true;
  }

  /**
   * Recomeça o histórico, quando o Temporal sugere e nada impede. Com algo que
   * impeça, a execução segue neste histórico; perto do limite dele, as bordas
   * que se repetem param num incidente.
   *
   * <p>
   * NOTE: só entre dois passos, com a fila vazia; o que chega na tarefa que
   * recomeça faz o Temporal recusá-la, e ela roda de novo com o que chegou.
   */
  private void renewHistory() {
    if (!isRunning() || !queue.isEmpty() || !renewalSuggested()
        || !renewalOn()) {
      return;
    }
    String obstacle = renewalObstacle();
    if (obstacle != null) {
      events.renewal().waitFor(obstacle);
      holdCyclesNearLimit(obstacle);
      return;
    }
    String limitIncident = openIncidents.onHistoryLimit();
    if (limitIncident == null) {
      if (archive.isDue()) {
        archive.archiveOldest();
        renewHistory();
        return;
      }
      events.renewal().renew(nextInput());
      return;
    }
    project(new ArrayList<>(List.of(
        openIncidents.settle(limitIncident, ResolutionInput.RETRY))),
        input.runId() + "/" + limitIncident + RENEWED);
    renewHistory();
  }

  /**
   * NOTE: é de pacote, e não privado, para o teste sugerir o recomeço sem
   * encher o histórico, como {@link #historyNearlyFull}.
   */
  boolean renewalSuggested() {
    return Workflow.getInfo().isContinueAsNewSuggested();
  }

  boolean historyNearlyFull() {
    return HistoryRenewal.isNearlyFull();
  }

  private static boolean renewalOn() {
    return Workflow.getVersion(HISTORY_RENEWAL, Workflow.DEFAULT_VERSION,
        WITH_HISTORY_RENEWAL) >= WITH_HISTORY_RENEWAL;
  }

  /**
   * O que impede o recomeço agora; {@code null} no ponto seguro. A espera por
   * pessoa, por evento ou pelo tempo não impede, nem a pausa sozinha.
   *
   * <p>
   * WHY: a filha e a atividade respondem por promessa, que é do histórico em
   * que nasceu; o passo que espera o marco ou a retomada guarda efeitos por
   * projetar.
   */
  private String renewalObstacle() {
    if (!children.isEmpty() || events.terminations().awaitsChildren()) {
      return HistoryRenewal.CHILD_OPEN;
    }
    if (dispatched.values().stream()
        .anyMatch(sent -> sent.kind() == Wait.ACTIVITY)) {
      return HistoryRenewal.ACTIVITY_OPEN;
    }
    if (!parked.isEmpty() || !answers.isEmpty()) {
      return HistoryRenewal.MILESTONE_OPEN;
    }
    if (!gate.isEmpty() || !held.isEmpty()) {
      return HistoryRenewal.STEP_RETAINED;
    }
    if (!Workflow.isEveryHandlerFinished()
        || CancellationScope.current().isCancelRequested()) {
      return HistoryRenewal.REQUEST_OPEN;
    }
    return HistoryRenewal.fits(nextInput())
        ? null
        : HistoryRenewal.STATE_TOO_LARGE;
  }

  private void holdCyclesNearLimit(String obstacle) {
    if (!historyNearlyFull()) {
      return;
    }
    List<EffectView> opened = events.clocks().holdCycles(obstacle, state,
        interpreter.openSteps(plan, state), openIncidents);
    if (!opened.isEmpty()) {
      project(new ArrayList<>(opened),
          input.runId() + "/" + openIncidents.onHistoryLimit());
    }
  }

  /** A entrada do histórico seguinte, com tudo o que esta execução guarda. */
  private RunInput nextInput() {
    return events.renewal().inputOf(input, state, draft -> {
      draft.flags(paused, pausedAtSafePoint, parking)
          .counted(milestones, releases, receptions, boundaryExpiries, calls,
              state)
          .applied(answered, expiries, broadcasts).received(requests)
          .archived(archive.hasOlder()).stopped(openIncidents)
          .asked(events.adHoc());
      dispatched.values().forEach(sent -> draft.waits(sent.step().token(),
          sent.kind().name(), sent.dueAt(),
          events.stepClocks().armedAt(sent.step().token())));
      compensable.forEach(draft::undoes);
    });
  }

  /**
   * Se o subprocesso que chama uma versão publicada vira execução filha no
   * histórico; o {@link RunDocuments} só consulta quando a versão pode ter
   * filha.
   */
  private static boolean childRunsOn() {
    return Workflow.getVersion(CHILD_RUNS, Workflow.DEFAULT_VERSION,
        WITH_CHILD_RUNS) >= WITH_CHILD_RUNS;
  }

  private boolean childAwaitingStart() {
    return state == null && failure == null && isChild();
  }

  private static boolean isChild() {
    return Workflow.getInfo().getParentWorkflowId().isPresent();
  }

  /**
   * Se a execução lança os erros do processo; o marcador só é consultado nas
   * semânticas que têm eventos de erro, para os demais históricos não o
   * ganharem.
   */
  private boolean errorsOn() {
    return plan.semantics().runsErrorEvents()
        && Workflow.getVersion(BPMN_ERRORS, Workflow.DEFAULT_VERSION,
            WITH_BPMN_ERRORS) >= WITH_BPMN_ERRORS;
  }

  /**
   * Se a execução projeta e entrega as escalações; o marcador só é consultado
   * quando há uma, para os demais históricos não o ganharem.
   */
  private boolean escalationsOn() {
    return plan.semantics().runsEscalationEvents()
        && Workflow.getVersion(BPMN_ESCALATIONS, Workflow.DEFAULT_VERSION,
            WITH_BPMN_ESCALATIONS) >= WITH_BPMN_ESCALATIONS;
  }

  /**
   * Se a execução escuta e projeta os sinais; o marcador só é consultado
   * quando há o que fazer com um, para os demais históricos não o ganharem.
   */
  private boolean signalEventsOn() {
    return plan.semantics().runsSignalEvents()
        && Workflow.getVersion(BPMN_SIGNALS, Workflow.DEFAULT_VERSION,
            WITH_BPMN_SIGNALS) >= WITH_BPMN_SIGNALS;
  }

  /**
   * Se a execução projeta as mensagens; o marcador só é consultado quando há o
   * que fazer com uma, para os demais históricos não o ganharem.
   */
  private boolean messageEventsOn() {
    return plan.semantics().runsMessageEvents()
        && Workflow.getVersion(BPMN_MESSAGES, Workflow.DEFAULT_VERSION,
            WITH_BPMN_MESSAGES) >= WITH_BPMN_MESSAGES;
  }

  /**
   * Se a execução projeta as chaves de correlação e procura as mensagens
   * guardadas; o marcador só é consultado quando há uma chave ou uma espera
   * nova, para os demais históricos não o ganharem.
   */
  private boolean correlationOn() {
    return plan.semantics().correlatesMessages()
        && Workflow.getVersion(BPMN_CORRELATION, Workflow.DEFAULT_VERSION,
            WITH_BPMN_CORRELATION) >= WITH_BPMN_CORRELATION;
  }

  /**
   * Se a execução projeta a repetição da tarefa humana e da aprovação; o
   * marcador só é consultado quando há uma, para os demais históricos não o
   * ganharem.
   */
  private boolean repetitionsOn() {
    return plan.semantics().repeatsAttendedSteps()
        && Workflow.getVersion(BPMN_MULTI_INSTANCE, Workflow.DEFAULT_VERSION,
            WITH_BPMN_MULTI_INSTANCE) >= WITH_BPMN_MULTI_INSTANCE;
  }

  /**
   * Se a execução projeta as bordas armadas e cancela a atividade em curso que
   * qualquer uma interrompe; o marcador só é consultado quando há uma, para os
   * demais históricos não o ganharem.
   */
  private boolean boundariesOn() {
    return plan.semantics().boundaryEndsWholeActivity()
        && Workflow.getVersion(BPMN_BOUNDARIES, Workflow.DEFAULT_VERSION,
            WITH_BPMN_BOUNDARIES) >= WITH_BPMN_BOUNDARIES;
  }

  /**
   * Se as bordas por tempo vencem pelo relógio do workflow; o marcador só é
   * consultado quando uma arma, o que já depende da semântica.
   */
  private static boolean boundaryTimersOn() {
    return Workflow.getVersion(BPMN_BOUNDARY_TIMERS, Workflow.DEFAULT_VERSION,
        WITH_BPMN_BOUNDARY_TIMERS) >= WITH_BPMN_BOUNDARY_TIMERS;
  }

  private static boolean intermediateTimersOn() {
    return Workflow.getVersion(BPMN_INTERMEDIATE_TIMERS,
        Workflow.DEFAULT_VERSION,
        WITH_BPMN_INTERMEDIATE_TIMERS) >= WITH_BPMN_INTERMEDIATE_TIMERS;
  }

  /**
   * Se o Fim de término cancela as atividades e as filhas do nível e vai para a
   * projeção; o marcador só é consultado quando o passo chega a um, para os
   * demais históricos não o ganharem.
   */
  private boolean terminationsOn() {
    return plan.semantics().runsTerminateEvents()
        && Workflow.getVersion(BPMN_TERMINATE, Workflow.DEFAULT_VERSION,
            WITH_BPMN_TERMINATE) >= WITH_BPMN_TERMINATE;
  }

  /** Se a corrida de um gateway de eventos vai para a projeção. */
  private static boolean eventGatewaysOn() {
    return Workflow.getVersion(BPMN_EVENT_GATEWAYS, Workflow.DEFAULT_VERSION,
        WITH_BPMN_EVENT_GATEWAYS) >= WITH_BPMN_EVENT_GATEWAYS;
  }

  private boolean fail(String reason) {
    failure = reason;
    calls.close(EngineResult.FAILED, reason);
    return false;
  }

  /**
   * Espera o que fazer: o que chegou na fila ou, com a fila vazia, o
   * vencimento mais próximo, o da etapa ou o da borda dela. Devolve o que o
   * vencimento faz, ou {@code null} quando há o que tirar da fila.
   */
  private Runnable awaitWork() {
    boolean run = deadlinesRun();
    Dispatched nearest = run ? nearestDue() : null;
    Instant stepDue = nearest == null ? null : nearest.dueAt();
    boolean boundaryFirst = run
        && events.clocks().expireBefore(state, stepDue);
    Instant due = boundaryFirst ? events.clocks().nearestDue(state) : stepDue;
    if (due == null || !deadlineTimersOn()) {
      Workflow.await(() -> !queue.isEmpty());
      return null;
    }
    Duration left = Duration.between(now(), due);
    if (left.isPositive()) {
      Workflow.await(left, () -> !queue.isEmpty());
    }
    if (!queue.isEmpty()) {
      return null;
    }
    return boundaryFirst ? this::expireBoundary : () -> expire(nearest);
  }

  /**
   * Vence a borda por tempo mais próxima: o interpretador diz se ela tira a
   * atividade ou abre um caminho a mais. Na pausa, o que o caminho dela abre
   * fica no portão.
   *
   * <p>
   * WHY: a causa leva um número, porque é a chave da gravação, e a mesma ficha
   * pode ter mais de uma borda que vence.
   */
  private void expireBoundary() {
    RunEvent.DeadlineReached expiry = events.clocks().expiry(state);
    InterpreterResult result = interpreter.apply(plan, state, expiry);
    if (result instanceof InterpreterResult.Refused(var refused)) {
      events.clocks().refuse(expiry, refused);
      return;
    }
    advance((InterpreterResult.Accepted) result,
        input.runId() + BOUNDARY_EXPIRED + (++boundaryExpiries), null);
    reportPauseAtSafePoint();
  }

  /** A etapa despachada que vence primeiro; no empate, a mais antiga. */
  private Dispatched nearestDue() {
    Dispatched nearest = null;
    for (Dispatched sent : dispatched.values()) {
      boolean sooner = sent.dueAt() != null && (nearest == null
          || sent.dueAt().isBefore(nearest.dueAt()));
      if (sooner) {
        nearest = sent;
      }
    }
    return nearest;
  }

  /**
   * Se os prazos vencem agora: fora da pausa e, com o portão, também nela; no
   * histórico anterior ao {@link #PAUSE_GATES}, nada vence na pausa.
   */
  private boolean deadlinesRun() {
    return !paused || pauseGatesOn();
  }

  private static boolean deadlineTimersOn() {
    return Workflow.getVersion(DEADLINE_TIMERS, Workflow.DEFAULT_VERSION,
        WITH_DEADLINE_TIMERS) >= WITH_DEADLINE_TIMERS;
  }

  private static Instant now() {
    return Instant.ofEpochMilli(Workflow.currentTimeMillis());
  }

  /**
   * Vence a etapa: ela segue o caminho de vencimento, como se o prazo fosse
   * uma decisão. Se o interpretador recusar, a etapa fica sem prazo, para o
   * laço não tentar de novo sem fim.
   */
  private void expire(Dispatched due) {
    if (expiresByPolicy(due)) {
      return;
    }
    RunOpenStep step = due.step();
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.DeadlineReached(step.step(), step.token(), null));
    if (result instanceof InterpreterResult.Accepted accepted) {
      advance(accepted, input.runId() + EXPIRY_PREFIX + step.token(), null);
      return;
    }
    log.warn("Prazo recusado pelo interpretador; a etapa fica sem prazo"
        + " run={} etapa={} ficha={}", input.runId(), step.step(),
        step.token());
    dispatched.put(step.token(), new Dispatched(step, null, due.kind()));
  }

  /**
   * Vence a tarefa pela política dela (ADR 0043): abrir um incidente ou
   * reabrir com o responsável da política. Devolve falso na política do
   * caminho de vencimento, em outra etapa e no histórico anterior ao
   * {@link #INCIDENTS}.
   */
  private boolean expiresByPolicy(Dispatched due) {
    if (due.kind() != Wait.TASK) {
      return false;
    }
    ExpiryPolicy policy = stepOf(due.step())
        .map(RunStep::expiryPolicy).orElse(ExpiryPolicy.EXPIRED_PATH);
    if (policy == ExpiryPolicy.EXPIRED_PATH || !incidentsOn()) {
      return false;
    }
    if (policy == ExpiryPolicy.OPEN_INCIDENT) {
      openTaskIncident(due.step());
    } else {
      reassignOnExpiry(due);
    }
    return true;
  }

  private static boolean incidentsOn() {
    return Workflow.getVersion(INCIDENTS, Workflow.DEFAULT_VERSION,
        WITH_INCIDENTS) >= WITH_INCIDENTS;
  }

  private Optional<RunStep> stepOf(RunOpenStep step) {
    return plan.stepAt(step.step());
  }

  /**
   * A tarefa vencida sai como vencida, e a etapa para num incidente na mesma
   * ativação; a ficha fica no interpretador até a resolução.
   */
  private void openTaskIncident(RunOpenStep step) {
    dispatched.remove(step.token());
    String id = openIncidents.openOnExpiredTask(step);
    List<EffectView> views = new ArrayList<>();
    views.add(expired(step));
    views.add(EffectViews.taskIncident(step, id));
    project(views, input.runId() + EXPIRY_PREFIX + step.token());
  }

  /**
   * A tarefa vencida sai como vencida, e a etapa reabre como ativação nova,
   * com o responsável da política (ou o da etapa, sem um válido) e o mesmo
   * prazo relativo; na pausa, a tarefa nova fica no portão. Se o
   * interpretador recusar, a etapa fica sem prazo, como no vencimento.
   */
  private void reassignOnExpiry(Dispatched due) {
    RunOpenStep step = due.step();
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.Reopen(step.step(), step.token()));
    if (!(result instanceof InterpreterResult.Accepted accepted)) {
      log.warn("Reatribuição recusada pelo interpretador; a etapa fica sem"
          + " prazo run={} etapa={} ficha={}", input.runId(), step.step(),
          step.token());
      dispatched.put(step.token(), new Dispatched(step, null, due.kind()));
      return;
    }
    dispatched.remove(step.token());
    openIncidents.reassignByPolicy(reopenedToken(accepted), step,
        stepOf(step).map(RunStep::expiryAssignee).orElse(null),
        input.cardAssignee());
    adopt(accepted);
    List<EffectView> start = new ArrayList<>();
    start.add(expired(step));
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, input.runId() + EXPIRY_PREFIX + step.token(),
        accepted.effects());
  }

  private static EffectView expired(RunOpenStep step) {
    return new EffectView.StepWithdrawn(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()), EXPIRED);
  }

  /**
   * A ficha nova da etapa reaberta: o primeiro efeito da reabertura é a etapa
   * aberta de novo ({@code RunEvent.Reopen}); depois dele, só os relógios das
   * bordas, que passam para ela.
   */
  private static String reopenedToken(InterpreterResult.Accepted accepted) {
    return ((RunEffect.StepOpened) accepted.effects().get(0)).token();
  }

  /**
   * Abre um incidente em cada marco estacionado à espera daquela vaga; o
   * marco parado deixa de contar para o ponto seguro da pausa.
   */
  private void capacityExpired(CapacityExpiryInput expiry) {
    List<Parked> waiting = new ArrayList<>();
    for (Parked candidate : parked) {
      if (candidate.milestone().equals(expiry.milestone())
          && !openIncidents.holds(candidate)) {
        waiting.add(candidate);
      }
    }
    if (waiting.isEmpty() || !incidentsOn()) {
      log.warn("Vaga vencida sem marco à espera; o processo não muda run={}"
          + " marco={} evento={}", input.runId(), expiry.milestone(),
          expiry.eventId());
      return;
    }
    List<EffectView> views = new ArrayList<>();
    for (Parked stopped : waiting) {
      String id = openIncidents.openOnMilestone(stopped);
      views.add(new EffectView.IncidentOpened(stopped.activation(), id,
          stopped.step(), stopped.stepName(), EffectViews.CAPACITY_EXPIRED,
          stopped.milestone(), null, null));
    }
    project(views, expiry.eventId());
    reportPauseAtSafePoint();
  }

  /**
   * Aplica a resolução ao incidente; a do incidente que já não está aberto,
   * porque a etapa saiu por outro caminho antes, sai como recusa.
   */
  private void resolve(ResolutionInput resolution) {
    String id = resolution.incidentId();
    openIncidents.resolutionArrived(id);
    Parked stopped = openIncidents.parkedOf(id);
    if (stopped != null) {
      openIncidents.close(id);
      resolveMilestone(id, stopped, resolution);
      return;
    }
    if (openIncidents.isOnClock(id)) {
      resolveClock(id, resolution);
      return;
    }
    RunOpenStep step = openIncidents.stepOf(id);
    if (step == null) {
      calls.rejectResolution(resolution, ResolutionInput.INCIDENT_RESOLVED,
          null);
      return;
    }
    resolveTask(id, step, resolution);
  }

  /**
   * No relógio de uma borda, a atividade não muda: o {@code skip} fecha o
   * incidente da repetição que não se calcula, e o {@code retry} do limite do
   * histórico confere de novo se dá para recomeçar, o que o laço faz em
   * seguida. O que ainda impede volta o incidente a aberto, com o motivo.
   */
  private void resolveClock(String id, ResolutionInput resolution) {
    String obstacle = id.equals(openIncidents.onHistoryLimit())
        ? renewalObstacle()
        : null;
    if (obstacle != null) {
      openIncidents.reopen(id);
      calls.rejectResolution(resolution, ResolutionInput.INVALID_RESOLUTION,
          HistoryRenewal.refusalOf(obstacle));
      return;
    }
    project(new ArrayList<>(List.of(
        openIncidents.settle(id, resolution.kind()))),
        resolution.deliveryId());
  }

  /**
   * Na etapa parada: reabre como ativação nova (com o responsável escolhido,
   * no {@code reassign}), segue sem os valores, conclui com eles, confirma o
   * erro sem captura ou registra o efeito incerto como falha. A recusa do
   * interpretador volta o incidente a aberto.
   */
  private void resolveTask(String id, RunOpenStep step,
      ResolutionInput resolution) {
    InterpreterResult result = interpreter.apply(plan, state,
        Incidents.eventOf(step, resolution));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      openIncidents.reopen(id);
      calls.rejectResolution(resolution, ResolutionInput.INVALID_RESOLUTION,
          refused.message());
      return;
    }
    InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) result;
    if (ResolutionInput.FAIL.equals(resolution.kind()) && !handled(accepted)) {
      failWithoutCapture(id, step, resolution);
      return;
    }
    boolean completesStep = ResolutionInput.CONFIRM.equals(resolution.kind())
        && openIncidents.causeOf(id) != Incident.Cause.UNHANDLED_ERROR;
    if (ResolutionInput.RETRY.equals(resolution.kind())
        && openIncidents.countsAttempts(id)) {
      openIncidents.retried(id, reopenedToken(accepted));
    }
    openIncidents.close(id);
    if (ResolutionInput.REASSIGN.equals(resolution.kind())) {
      openIncidents.reassignByResolution(reopenedToken(accepted), resolution);
    }
    if (completesStep) {
      remember(step.step());
    }
    adopt(accepted);
    if (completesStep || endsStep(resolution)) {
      calls.keepUnchecked(resolution, step, state);
    }
    List<EffectView> start = new ArrayList<>();
    start.add(new EffectView.IncidentResolved(step.token(), id,
        resolution.kind()));
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, resolution.deliveryId(), accepted.effects());
  }

  /**
   * O efeito incerto registrado como falha que nenhuma borda captura: o
   * incidente incerto sai, e a etapa para no {@code activity-failed}.
   */
  private void failWithoutCapture(String id, RunOpenStep step,
      ResolutionInput resolution) {
    openIncidents.close(id);
    String next = openIncidents.openOnStep(Incident.Cause.ACTIVITY_FAILED,
        step);
    Incident.Detail detail = ActivityFailures.registeredAsFailure();
    String origin = Incident.Cause.ACTIVITY_FAILED.value();
    String code = detail.code().orElse(null);
    Incidents.about(next, step.token(),
        () -> log.warn("Efeito incerto registrado como falha; a etapa para num"
            + " incidente run={} ativação={} origem={} código={} operação={}",
            input.runId(), step.token(), origin, code, operation));
    project(List.of(
        new EffectView.IncidentResolved(step.token(), id, resolution.kind()),
        EffectViews.activityIncident(step, next, Incident.Cause.ACTIVITY_FAILED,
            detail, false)),
        resolution.deliveryId());
  }

  /**
   * Na espera por vaga vencida: o {@code retry} pede o marco de novo, com
   * ativação nova, e estaciona o mesmo resto; o {@code skip} projeta o resto
   * estacionado, como a resposta do marco.
   */
  private void resolveMilestone(String id, Parked stopped,
      ResolutionInput resolution) {
    parked.remove(stopped);
    EffectView resolved = new EffectView.IncidentResolved(
        stopped.activation(), id, resolution.kind());
    if (ResolutionInput.SKIP.equals(resolution.kind())) {
      projectEffects(new ArrayList<>(List.of(resolved)),
          resolution.deliveryId(), stopped.rest());
      reportPauseAtSafePoint();
      return;
    }
    String activation = MILESTONE_PREFIX + (++milestones);
    parked.add(new Parked(activation, stopped.milestone(), stopped.step(),
        stopped.stepName(), resolution.deliveryId(), stopped.rest()));
    project(List.of(resolved, new EffectView.MilestoneReached(activation,
        stopped.step(), stopped.stepName(), stopped.milestone())),
        resolution.deliveryId());
  }

  /**
   * A resolução que esperava na fila quando a execução foi encerrada sai como
   * recusa da execução encerrada, como o sinal.
   */
  private void rejectPendingResolutions() {
    List<ResolutionInput> pending = new ArrayList<>();
    for (Pending waiting : queue) {
      if (waiting instanceof Resolving(var resolution)) {
        pending.add(resolution);
      }
    }
    queue.removeIf(Resolving.class::isInstance);
    for (ResolutionInput resolution : pending) {
      calls.rejectResolution(resolution, ResolutionInput.RUN_CLOSED, null);
    }
  }

  /**
   * A decisão aceita que esperava na fila quando outro passo encerrou a
   * execução, ou quando ela foi cancelada, sai como recusa da execução
   * encerrada, como o sinal e a resolução. O marcador só é consultado com decisão na fila, para o
   * histórico sem ela não ganhar o marcador.
   */
  private void rejectPendingDecisions() {
    List<DecisionInput> pending = new ArrayList<>();
    for (Pending waiting : queue) {
      if (waiting instanceof Decided(var decision)) {
        pending.add(decision);
      }
    }
    if (pending.isEmpty() || !decisionRejectionsOn()) {
      return;
    }
    queue.removeIf(Decided.class::isInstance);
    for (DecisionInput decision : pending) {
      calls.rejectDecision(decision, Decisions.RUN_CLOSED, null);
    }
  }

  /**
   * O pedido de tarefa avulsa aceito que esperava na fila quando a execução
   * foi encerrada sai como recusa da execução encerrada, como a decisão.
   */
  private void rejectPendingAdHoc() {
    List<Pending> pending = new ArrayList<>(queue);
    queue.removeIf(AdHocAsked.class::isInstance);
    queue.removeIf(AdHocGivenUp.class::isInstance);
    for (Pending waiting : pending) {
      if (waiting instanceof AdHocAsked(var asked)) {
        calls.rejectAdHoc(asked, AdHocVerdict.Rejected.Reason.RUN_CLOSED);
      } else if (waiting instanceof AdHocGivenUp(var asked)) {
        calls.rejectAdHoc(asked, AdHocVerdict.Rejected.Reason.RUN_CLOSED);
      }
    }
  }

  /**
   * O sinal difundido, a escalação da filha e a mensagem que esperavam na fila
   * quando a execução foi encerrada não têm quem os receba, e o pedido da mãe
   * para encerrar não muda nada; a mensagem, que tinha sido aceita, sai como
   * recusa.
   */
  private void discardPendingEvents() {
    List<AddressedMessage> unanswered = new ArrayList<>();
    for (Pending waiting : queue) {
      if (waiting instanceof Broadcasted(var broadcast)) {
        events.discard(broadcast, WorkflowMeasures.RUN_CLOSED);
      } else if (waiting instanceof ChildThrew(var raised)) {
        events.discard(raised, WorkflowMeasures.RUN_CLOSED);
      } else if (waiting instanceof Addressed(var message)) {
        unanswered.add(message);
      } else if (waiting instanceof TerminatedByCaller(var caller)) {
        events.terminations().ignore(caller);
      }
    }
    queue.removeIf(Broadcasted.class::isInstance);
    queue.removeIf(ChildThrew.class::isInstance);
    queue.removeIf(Addressed.class::isInstance);
    queue.removeIf(TerminatedByCaller.class::isInstance);
    for (AddressedMessage message : unanswered) {
      reject(message, MessageVerdict.Rejected.Reason.RUN_CLOSED,
          ALREADY_CLOSED);
    }
  }

  private void reject(AddressedMessage message,
      MessageVerdict.Rejected.Reason reason, String text) {
    events.messages().refuse(message, reason, text);
    calls.rejectMessage(message, reason);
  }

  private static boolean decisionRejectionsOn() {
    return Workflow.getVersion(DECISION_REJECTIONS, Workflow.DEFAULT_VERSION,
        WITH_DECISION_REJECTIONS) >= WITH_DECISION_REJECTIONS;
  }

  private void handle(Pending pending) {
    switch (pending) {
      case Decided(var decision) -> apply(decision);
      case Paused() -> pauseRequested();
      case Resumed() -> resumed();
      case Answered(var answer) -> answered(answer);
      case Signaled(var signal) -> deliver(signal);
      case Resolving(var resolution) -> resolve(resolution);
      case CapacityExpired(var expiry) -> capacityExpired(expiry);
      case ChildThrew(var escalation) -> childThrew(escalation);
      case Broadcasted(var broadcast) -> receive(broadcast);
      case Addressed(var message) -> receive(message);
      case AdHocAsked(var asked) ->
        project(List.of(events.adHoc().open(asked)), asked.deliveryId());
      case AdHocGivenUp(var asked) -> cancelAdHoc(asked);
      case ChildEnded(var activation, var view, var fault) ->
        childEnded(activation, view, fault);
      case ChildPaused(var childRunId) -> childPausedAtSafePoint(childRunId);
      case ActivityDone(var activation, var output, var summary) ->
        activityDone(activation, output, summary);
      case ActivityStopped(var activation, var cause, var detail) ->
        activityStopped(activation, cause, detail);
      case TerminatedByCaller(var caller) -> endByCaller(caller);
    }
  }

  /**
   * Encerra esta execução a pedido da mãe, que chegou a um Fim de término, pelo
   * caminho do cancelamento e sem compensar: cancela as atividades em curso,
   * encerra as filhas do mesmo jeito e grava o encerramento com o motivo. Vale
   * também na pausa.
   */
  private void endByCaller(String callerRunId) {
    events.terminations().endedBy(callerRunId, paused, compensable.size());
    cancelling = true;
    for (Dispatched sent : dispatched.values()) {
      events.terminations().cancel(calls, sent.step(), plan, callerRunId);
    }
    for (OpenChild child : List.copyOf(children.values())) {
      endChild(child);
    }
    events.terminations().tellChildren();
    children.values()
        .removeIf(child -> child.policy() != CancelPropagation.CANCEL);
    closeChildrenOnCancel();
    calls.close(EngineResult.CANCELLED, events.terminations().reason());
  }

  /**
   * Encerra a filha do nível que um Fim de término encerrou: a de
   * {@code cancel} recebe o pedido e é esperada; a de {@code let-finish} segue
   * sozinha.
   *
   * <p>
   * WHY: o pedido é um sinal, e não o cancelamento do Temporal, porque a filha
   * cancelada abre as tarefas que desfazem as etapas, e o término não compensa.
   */
  private void endChild(OpenChild child) {
    if (child.policy() == CancelPropagation.CANCEL) {
      events.terminations().awaits(child.result());
      tellChild(child, stub -> stub.terminate(input.runId()));
    } else {
      events.terminations().releases();
    }
  }

  /**
   * O pedido de pausa: com o portão, a pausa só é informada no ponto seguro;
   * no histórico anterior ao {@link #PAUSE_GATES}, é informada no pedido.
   */
  private void pauseRequested() {
    if (pauseGatesOn()) {
      signalChildren(RunWorkflow::pause);
      reportPauseAtSafePoint();
    } else {
      calls.reportState(EngineResult.PAUSED);
    }
  }

  /**
   * Informa a pausa ({@code run.paused.v1}) uma vez, quando a pausa pedida
   * chega ao ponto seguro; até lá, a execução fica "pausa solicitada". A
   * filha avisa a mãe, que espera todas as filhas pausadas.
   */
  private void reportPauseAtSafePoint() {
    if (paused && !pausedAtSafePoint && atSafePoint() && pauseGatesOn()) {
      pausedAtSafePoint = true;
      calls.reportState(EngineResult.PAUSED);
      Workflow.getInfo().getParentWorkflowId()
          .ifPresent(this::tellMotherPaused);
    }
  }

  /**
   * O ponto seguro da pausa: nenhum marco pedido esperando a resposta (o
   * marco parado num incidente já não espera o {@code board}), nenhuma
   * atividade do worker Go em curso e todas as filhas em curso pausadas.
   */
  private boolean atSafePoint() {
    for (Parked waiting : parked) {
      if (!openIncidents.holds(waiting)) {
        return false;
      }
    }
    for (Dispatched sent : dispatched.values()) {
      if (sent.kind() == Wait.ACTIVITY) {
        return false;
      }
    }
    for (OpenChild child : children.values()) {
      if (!pausedChildren.contains(child.childRunId())) {
        return false;
      }
    }
    return true;
  }

  /** A filha em curso chegou ao ponto seguro da pausa que a mãe pediu. */
  private void childPausedAtSafePoint(String childRunId) {
    if (paused && isOpenChild(childRunId)) {
      pausedChildren.add(childRunId);
    }
    reportPauseAtSafePoint();
  }

  private boolean isOpenChild(String childRunId) {
    for (OpenChild child : children.values()) {
      if (child.childRunId().equals(childRunId)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Avisa a mãe de que esta filha chegou ao ponto seguro; a mãe que já fechou
   * recusa o sinal, e não há o que fazer.
   */
  private void tellMotherPaused(String motherId) {
    RunWorkflow mother = Workflow.newExternalWorkflowStub(RunWorkflow.class,
        motherId);
    if (!ExchangedEvents.delivered(() -> mother.childPaused(input.runId()))) {
      log.info("Mãe já encerrada; o aviso da pausa da filha fica sem destino"
          + " run={} mãe={}", input.runId(), motherId);
    }
  }

  /** Manda o sinal a cada filha em curso. */
  private void signalChildren(Consumer<RunWorkflow> signal) {
    for (OpenChild child : List.copyOf(children.values())) {
      tellChild(child, signal);
    }
  }

  /**
   * Manda o sinal à filha; a que fechou antes recusa o sinal, e o fim dela
   * chega à mãe pela promessa.
   */
  private void tellChild(OpenChild child, Consumer<RunWorkflow> signal) {
    if (!ExchangedEvents
        .delivered(() -> signal.accept(currentHistoryOf(child)))) {
      ExchangedEvents.aboutChild(child.childRunId(),
          () -> log.info("Filha já encerrada; o sinal fica sem destino"
              + " run={} filha={}", input.runId(), child.childRunId()));
    }
  }

  /**
   * A filha pelo {@code workflowId}, depois de ela começar.
   *
   * <p>
   * WHY: o stub dela guarda o primeiro histórico; quando a filha recomeça o
   * dela, o sinal por ele só alcançaria o que já fechou.
   */
  private static RunWorkflow currentHistoryOf(OpenChild child) {
    Workflow.getWorkflowExecution(child.stub()).get();
    return Workflow.newExternalWorkflowStub(RunWorkflow.class,
        child.childRunId());
  }

  /**
   * A retomada: informa a execução em andamento ({@code run.resumed.v1}) e só
   * depois solta o portão, para o que ele guardava ser despachado com a
   * execução já ativa.
   */
  private void resumed() {
    pausedAtSafePoint = false;
    calls.reportState(EngineResult.RUNNING);
    pausedChildren.clear();
    signalChildren(RunWorkflow::resume);
    releaseGate();
  }

  /**
   * Projeta o que ficou no portão, na ordem em que entrou, com o estado de
   * agora, como a resposta do marco projeta o resto estacionado; cada item
   * tem a causa própria da soltura.
   */
  private void releaseGate() {
    List<List<RunEffect>> releasing = new ArrayList<>(gate);
    gate.clear();
    for (List<RunEffect> retained : releasing) {
      String cause = input.runId() + RELEASE_PREFIX + (++releases);
      projectEffects(new ArrayList<>(), cause, retained);
    }
  }

  /**
   * A resposta do marco; na pausa pedida, a que solta o último marco à
   * espera leva a execução ao ponto seguro.
   */
  private void answered(MilestoneAnswer answer) {
    settle(answer);
    reportPauseAtSafePoint();
  }

  /**
   * Se o que um passo abriria fica no portão: na pausa pedida e, até a
   * retomada soltá-lo, enquanto ele guardar algo, para o que entrou antes
   * sair antes.
   */
  private boolean gating() {
    return !gate.isEmpty() || paused && pauseGatesOn();
  }

  /**
   * Se a pausa segue em duas fases, com o portão; só é consultado com a pausa
   * pedida, para o histórico sem pausa não ganhar o marcador.
   *
   * <p>
   * NOTE: é de pacote, e não privado, para o teste do histórico gravado antes
   * do marcador responder falso.
   */
  boolean pauseGatesOn() {
    return Workflow.getVersion(PAUSE_GATES, Workflow.DEFAULT_VERSION,
        WITH_PAUSE_GATES) >= WITH_PAUSE_GATES;
  }

  /**
   * Aplica o sinal à espera dele, também na pausa (o que ele abriria fica no
   * portão); no histórico anterior ao {@link #PAUSE_GATES}, a pausa retém o
   * sinal para a retomada. O sinal que a espera não aceita mais, porque outro
   * passo que veio antes a fechou, sai como recusa.
   */
  private void deliver(SignalInput signal) {
    if (paused && !pauseGatesOn()) {
      held.add(signal);
      return;
    }
    signalled.remove(signal.activationId());
    Dispatched sent = dispatched.get(signal.activationId());
    InterpreterResult result = sent == null
        ? null
        : interpreter.apply(plan, state, new RunEvent.MessageReceived(
            sent.step().step(), sent.step().token()));
    if (result instanceof InterpreterResult.Accepted accepted) {
      advance(accepted, signal.deliveryId(), null);
      return;
    }
    reject(signal, SignalInput.ACTIVATION_NOT_WAITING);
  }

  /**
   * Entrega o sinal difundido à execução inteira, num passo só: quem o recebe,
   * e em que ordem, é regra do interpretador. Sem ninguém à escuta, ele
   * recusa, e nada muda.
   */
  private void receive(SignalBroadcast broadcast) {
    if (!isRunning()) {
      events.discard(broadcast, WorkflowMeasures.RUN_CLOSED);
      return;
    }
    if (!signalEventsOn()) {
      events.discard(broadcast, WorkflowMeasures.EVENTS_OFF);
      return;
    }
    InterpreterResult result = interpreter.receive(plan, state,
        new RunSignal(broadcast.signalName(), broadcast.values()));
    if (result instanceof InterpreterResult.Accepted accepted) {
      advance(accepted, input.runId() + SIGNAL_RECEIVED + (++receptions),
          null);
    } else {
      events.discard(broadcast, WorkflowMeasures.NOT_LISTENING);
    }
    reportPauseAtSafePoint();
  }

  /**
   * Aplica a mensagem à ativação que ela endereça; a que a ativação não espera
   * mais, porque outro passo que veio antes a fechou ou mudou uma chave de
   * correlação, sai como recusa.
   */
  private void receive(AddressedMessage message) {
    events.messages().leftQueue(message);
    InterpreterResult step = MessageExchange.arrivalOf(message, plan, state)
        .map(event -> interpreter.apply(plan, state, event)).orElse(null);
    if (!(step instanceof InterpreterResult.Accepted accepted)) {
      reject(message, step);
      return;
    }
    events.messages().warnMismatch(message, accepted);
    events.messages().tellPayloadLeftOut(message, accepted, plan);
    List<EffectView> start = cancelledActivities(message, accepted);
    adopt(accepted);
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, message.deliveryId(), accepted.effects());
    reportPauseAtSafePoint();
  }

  private void reject(AddressedMessage message, InterpreterResult step) {
    if (!isRunning()) {
      reject(message, MessageVerdict.Rejected.Reason.RUN_CLOSED,
          ALREADY_CLOSED);
    } else if (step instanceof InterpreterResult.Refused(var refused)) {
      reject(message, MessageExchange.reasonOf(refused), refused.message());
    } else {
      reject(message, MessageVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING,
          NOT_AWAITED);
    }
  }

  /**
   * Cancela as atividades em curso que a borda tirou ao receber a mensagem; a
   * que ainda não tinha saído do workflow não teve efeito, e não é avisada.
   */
  private List<EffectView> cancelledActivities(AddressedMessage message,
      InterpreterResult.Accepted accepted) {
    List<EffectView> cancelled = new ArrayList<>();
    for (String activation : MessageExchange.cancelledIn(accepted)) {
      Dispatched running = dispatched.get(activation);
      if (running != null && calls.cancelActivity(activation)) {
        cancelled.add(events.messages().cancelled(message, running.step(), plan,
            accepted.effects()));
      }
    }
    return cancelled;
  }

  /**
   * A etapa espera um sinal com esse evento e ainda não tem outro a caminho;
   * sem evento no desenho, qualquer evento serve.
   */
  private boolean awaitsSignal(SignalInput signal) {
    Dispatched sent = dispatched.get(signal.activationId());
    if (sent == null || sent.kind() != Wait.SIGNAL
        || signalled.contains(signal.activationId())) {
      return false;
    }
    String awaited = sent.step().eventName();
    return awaited == null || awaited.equals(signal.eventName());
  }

  /**
   * Aplica a decisão aceita; a que a etapa não espera mais, porque outra
   * decisão a resolveu antes, sai como recusa.
   */
  private void apply(DecisionInput decision) {
    if (events.adHoc().owns(decision.activationId())) {
      concludeAdHoc(decision);
      return;
    }
    InterpreterResult result = interpreter.apply(plan, state,
        Decisions.eventOf(decision));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      String reason = Decisions.reasonOf(refused);
      String message = Decisions.INVALID_DECISION.equals(reason)
          ? refused.message()
          : null;
      calls.rejectDecision(decision, reason, message);
      return;
    }
    if (!DecisionInput.RAISE.equals(decision.action())) {
      remember(decision.step());
    }
    markUnchecked(decision, ((InterpreterResult.Accepted) result).state());
    advance((InterpreterResult.Accepted) result, decision.eventId(),
        decision);
  }

  private void concludeAdHoc(DecisionInput decision) {
    EffectView concluded = events.adHoc().conclude(decision.activationId());
    if (concluded == null) {
      calls.rejectDecision(decision, Decisions.STEP_ALREADY_RESOLVED, null);
      return;
    }
    leaveAdHoc(concluded, decision.eventId());
  }

  private void cancelAdHoc(AdHocCancellation asked) {
    EffectView cancelled = events.adHoc().cancel(asked.activationId());
    if (cancelled == null) {
      calls.rejectAdHoc(asked,
          AdHocVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING);
      return;
    }
    leaveAdHoc(cancelled, asked.deliveryId());
  }

  /** Projeta a saída da avulsa e, com a última, o fim que ela segurava. */
  private void leaveAdHoc(EffectView gone, String cause) {
    projectEffects(new ArrayList<>(List.of(gone)), cause,
        events.adHoc().takeEnd());
  }

  private void markUnchecked(DecisionInput decision, RunState decided) {
    Dispatched sent = dispatched.get(decision.activationId());
    if (sent != null) {
      calls.keepUnchecked(decision, sent.step(), decided);
    }
  }

  /**
   * Guarda a etapa que uma pessoa concluiu, na ordem em que concluiu, quando
   * ela tem o que desfazer (ADR 0043).
   */
  private void remember(String step) {
    if (plan.stepAt(step).orElseThrow().compensation() != null) {
      compensable.add(step);
    }
  }

  /**
   * Desfaz as etapas concluídas que têm o que desfazer (ADR 0043), da última
   * para a primeira e uma de cada vez, como o {@code Saga} sequencial: abre a
   * tarefa de uma, espera a conclusão dela e só então abre a seguinte, na
   * mesma projeção que fecha a anterior. A execução que já tinha terminado,
   * e só esperava os handlers, não compensa, nem a que a mãe encerrou.
   */
  private void compensate() {
    if (events.terminations().reason() != null) {
      return;
    }
    if (!isActive() || compensable.isEmpty() || !compensationOn()) {
      return;
    }
    List<EffectView> views = new ArrayList<>();
    String cause = input.runId() + COMPENSATING;
    for (int index = compensable.size() - 1; index >= 0; index--) {
      String done = compensable.get(index);
      RunStep drawn = plan.stepAt(done).orElseThrow();
      undoing = COMPENSATION_PREFIX + (++compensations);
      views.add(EffectViews.compensationStarted(undoing, done,
          EffectViews.nameOr(drawn.name(), done), drawn.compensation(),
          drawn.compensationAssignee(), input.cardAssignee()));
      project(views, cause);
      cause = awaitCompensation(undoing).eventId();
      undone.add(undoing);
      views = new ArrayList<>(List.of(
          new EffectView.CompensationCompleted(undoing, done)));
    }
    undoing = null;
    project(views, cause);
  }

  private static boolean compensationOn() {
    return Workflow.getVersion(COMPENSATION, Workflow.DEFAULT_VERSION,
        WITH_COMPENSATION) >= WITH_COMPENSATION;
  }

  /** Espera a decisão da compensação aberta e a tira da fila. */
  private DecisionInput awaitCompensation(String activation) {
    Workflow.await(() -> compensationDecision(activation) != null);
    DecisionInput decision = compensationDecision(activation);
    queue.remove(new Decided(decision));
    return decision;
  }

  private DecisionInput compensationDecision(String activation) {
    for (Pending waiting : queue) {
      if (waiting instanceof Decided(var decision)
          && activation.equals(decision.activationId())) {
        return decision;
      }
    }
    return null;
  }

  /**
   * Projeta o passo: primeiro as etapas que saíram (a da decisão, com as
   * saídas que ela tomou), depois os efeitos na ordem.
   */
  private void advance(InterpreterResult.Accepted accepted, String cause,
      DecisionInput decision) {
    adopt(accepted);
    projectEffects(new ArrayList<>(closedSteps(accepted, decision)), cause,
        accepted.effects());
  }

  /**
   * Passa ao estado do passo aceito, acompanha os relógios das bordas, avisa do
   * tempo que não se calculou e guarda as escalações que ele entrega à mãe. É o
   * único ponto que faz isso, porque os efeitos estacionados no marco ou
   * retidos no portão são projetados de novo depois.
   */
  private void adopt(InterpreterResult.Accepted accepted) {
    new CaughtErrors(log, input.runId(), operation).warn(accepted.effects(),
        plan, this::openBefore);
    state = events.clocks().follow(accepted, plan,
        InterpreterWorkflow::boundaryTimersOn);
    for (RunEffect effect : accepted.effects()) {
      if (effect instanceof RunEffect.EscalationPropagated(String code, String name, Map<String, Object> values)
          && escalationsOn()) {
        events.raise(new RunView.EscalationView(code, name, values));
      } else if (effect instanceof RunEffect.NodeProblem problem) {
        events.stepClocks().warnNotEvaluated(problem, plan);
      }
    }
  }

  /** As etapas abertas antes do passo; no primeiro, ainda não há estado. */
  private List<RunOpenStep> openBefore() {
    return state == null ? List.of() : interpreter.openSteps(plan, state);
  }

  /**
   * Projeta os efeitos do passo e só então entrega à mãe as escalações dele,
   * para a filha que a borda da mãe cancela já ter registrado o lançamento.
   */
  private void projectEffects(List<EffectView> start, String cause,
      List<RunEffect> effects) {
    projectSegments(start, cause, effects);
    events.tellMother();
  }

  /**
   * A escalação que a filha em curso mandou; a que o resultado dela já
   * entregou e a da filha cuja etapa já saiu não mudam nada.
   *
   * <p>
   * NOTE: a repetição é vista antes da falta da filha, para a escalação que o
   * resultado trouxe e a mãe aplicou não ser contada como perdida.
   */
  private void childThrew(ChildEscalation raised) {
    if (!events.accept(raised)) {
      events.discard(raised, WorkflowMeasures.REPEATED);
      return;
    }
    OpenChild child = openChild(raised.childRunId());
    if (child == null) {
      events.discard(raised, WorkflowMeasures.NO_CHILD_WAITING);
      return;
    }
    escalate(child, raised);
    reportPauseAtSafePoint();
  }

  /**
   * Aplica a escalação na etapa que chamou a filha: a borda a captura, ou ela
   * sobe ou fica registrada como não resolvida.
   */
  private void escalate(OpenChild child, ChildEscalation told) {
    if (!escalationsOn()) {
      events.discard(told, WorkflowMeasures.EVENTS_OFF);
      return;
    }
    RunOpenStep step = child.step();
    RunView.EscalationView raised = told.escalation();
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.ChildEscalated(step.step(), step.token(),
            new RunEscalation(raised.code(), raised.name(), raised.values())));
    if (!(result instanceof InterpreterResult.Accepted accepted)) {
      events.refuse(told);
      return;
    }
    adopt(accepted);
    projectEffects(new ArrayList<>(closedSteps(accepted, null)),
        input.runId() + CHILD_ESCALATED + child.activation() + "-"
            + told.sequence(),
        accepted.effects());
  }

  /**
   * Aplica, na ordem, as escalações do resultado da filha que o sinal ainda
   * não trouxe, antes do fim dela; as que sobram depois de uma borda
   * interruptiva tirar a etapa não têm quem as receba.
   */
  private void escalateMissed(OpenChild child, RunView view) {
    if (view == null) {
      return;
    }
    for (ChildEscalation missed : events.missing(child.childRunId(),
        view.escalations())) {
      if (children.containsKey(child.activation())) {
        escalate(child, missed);
      } else {
        events.discard(missed, WorkflowMeasures.NO_CHILD_WAITING);
      }
    }
  }

  private OpenChild openChild(String childRunId) {
    for (OpenChild child : children.values()) {
      if (child.childRunId().equals(childRunId)) {
        return child;
      }
    }
    return null;
  }

  /**
   * Projeta os efeitos na ordem, com o estado de cada etapa de agora: no
   * marco ligado, até ele, estacionando o resto ({@link #settle}; o histórico
   * anterior espera ali mesmo); com o portão fechado, só as etapas fechadas,
   * retendo os efeitos até a retomada ({@link #releaseGate}); e, com tarefa
   * avulsa aberta, até o fim do processo ({@link #heldByAdHoc}).
   */
  private void projectSegments(List<EffectView> start, String cause,
      List<RunEffect> effects) {
    keepPropagated(effects);
    if (!effects.isEmpty() && gating()) {
      gate.add(List.copyOf(effects));
      events.terminations().retained(effects);
      project(start, cause);
      return;
    }
    Map<String, RunOpenStep> open = openByToken();
    List<EffectView> segment = start;
    String segmentCause = cause;
    for (int index = 0; index < effects.size(); index++) {
      RunEffect effect = effects.get(index);
      if (heldByAdHoc(effects.subList(index, effects.size()))) {
        project(segment, segmentCause);
        return;
      }
      if (effect instanceof RunEffect.MilestoneReached(var step, var name, var milestone)
          && input.milestones().contains(milestone)) {
        String activation = MILESTONE_PREFIX + (++milestones);
        String stepName = EffectViews.nameOr(name, step);
        segment.add(new EffectView.MilestoneReached(activation, step,
            stepName, milestone));
        if (parksMilestones()) {
          parked.add(new Parked(activation, milestone, step, stepName,
              segmentCause, List.copyOf(effects.subList(index + 1,
                  effects.size()))));
          project(segment, segmentCause);
          return;
        }
        project(segment, segmentCause);
        MilestoneAnswer answer = awaitAnswer(milestone);
        segment = new ArrayList<>(List.of(settled(activation, answer)));
        segmentCause = answer.eventId();
      } else {
        segment.addAll(viewsOf(effect, open, effects));
      }
    }
    project(segment, segmentCause);
  }

  /**
   * Se o fim do processo, o primeiro de {@code rest}, espera as tarefas
   * avulsas abertas (ADR 0043).
   */
  private boolean heldByAdHoc(List<RunEffect> rest) {
    if (!(rest.getFirst() instanceof RunEffect.ProcessFinished)
        || !events.adHoc().hold(rest)) {
      return false;
    }
    log.info("Fluxo terminado com atividade avulsa aberta; a execução espera"
        + " run={} avulsas={} operação={}", input.runId(),
        events.adHoc().activations().size(), operation);
    return true;
  }

  /** Guarda o erro que a filha sem captura entrega à mãe no resultado. */
  private void keepPropagated(List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ErrorPropagated(var code, var name, var values)) {
        propagated = new RunView.ErrorView(code, name, values);
      }
    }
  }

  /**
   * Se o resto do passo estaciona no marco; o resultado decide também para
   * onde vai a resposta que o sinal traz (a fila ou a espera dentro do
   * passo).
   */
  private boolean parksMilestones() {
    parking = Workflow.getVersion(MILESTONE_PARKING,
        Workflow.DEFAULT_VERSION,
        WITH_MILESTONE_PARKING) >= WITH_MILESTONE_PARKING;
    return parking;
  }

  /**
   * Aplica a resposta do {@code board} à espera mais antiga daquele marco e
   * projeta o marco resolvido e o resto do passo com o estado de agora: a
   * ficha que deixou de estar aberta durante a espera não é despachada, e um
   * marco no resto estaciona de novo.
   */
  private void settle(MilestoneAnswer answer) {
    Parked waiting = oldestParked(answer.milestone());
    if (waiting == null) {
      log.warn("Resposta de marco sem espera; o processo não muda run={}"
          + " marco={} evento={}", input.runId(), answer.milestone(),
          answer.eventId());
      return;
    }
    parked.remove(waiting);
    warnIfRefused(answer);
    projectEffects(new ArrayList<>(List.of(settled(waiting.activation(),
        answer))), answer.eventId(), waiting.rest());
  }

  /** A espera mais antiga do marco que ainda espera o {@code board}. */
  private Parked oldestParked(String milestone) {
    for (Parked waiting : parked) {
      if (waiting.milestone().equals(milestone)
          && !openIncidents.holds(waiting)) {
        return waiting;
      }
    }
    return null;
  }

  /**
   * Se o encerramento da execução está no resto estacionado (o marco no
   * Fim), no portão (o prazo que levou ao Fim na pausa) ou à espera das
   * tarefas avulsas: o laço segue até a resposta, a retomada ou a saída da
   * última, para projetá-lo.
   */
  private boolean closingParked() {
    if (events.adHoc().holdsTheEnd()) {
      return true;
    }
    for (Parked waiting : parked) {
      if (finishes(waiting.rest())) {
        return true;
      }
    }
    for (List<RunEffect> retained : gate) {
      if (finishes(retained)) {
        return true;
      }
    }
    return false;
  }

  private static boolean finishes(List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ProcessFinished) {
        return true;
      }
    }
    return false;
  }

  /**
   * O sinal que esperava na fila ou retido na pausa quando a execução foi
   * encerrada, por outro caminho ou pelo cancelamento, sai como recusa da
   * execução encerrada: o encerramento já fechou a espera.
   */
  private void rejectPendingSignals() {
    List<SignalInput> pending = new ArrayList<>(held);
    for (Pending waiting : queue) {
      if (waiting instanceof Signaled(var signal)) {
        pending.add(signal);
      }
    }
    held.clear();
    queue.removeIf(Signaled.class::isInstance);
    for (SignalInput signal : pending) {
      reject(signal, SignalInput.RUN_CLOSED);
    }
  }

  private void reject(SignalInput signal, String reason) {
    calls.rejectSignal(signal, reason);
  }

  /**
   * A execução que outro caminho encerrou deixa o resto estacionado sem
   * projeção: o encerramento já fechou as ativações e avisou o
   * {@code board}.
   */
  private void abandonParked() {
    for (Parked waiting : parked) {
      log.warn("Execução encerrada com o marco à espera; o resto do passo"
          + " fica sem projeção run={} marco={} ativação={} causa={}",
          input.runId(), waiting.milestone(), waiting.activation(),
          waiting.cause());
    }
    parked.clear();
  }

  private static EffectView settled(String activation,
      MilestoneAnswer answer) {
    return new EffectView.MilestoneSettled(activation, answer.milestone(),
        answer.result(), answer.columnId(), answer.reason());
  }

  /**
   * O que o efeito mostra na projeção do passo. A etapa aberta sem ficha
   * aberta, o marco sem coluna e os demais efeitos do interpretador não
   * aparecem nela.
   */
  private List<EffectView> viewsOf(RunEffect effect,
      Map<String, RunOpenStep> open, List<RunEffect> effects) {
    return switch (effect) {
      case RunEffect.StepOpened opened when open
          .containsKey(opened.token()) ->
        dispatch(open.get(opened.token()));
      case RunEffect.DecisionTaken taken -> List.of(
          new EffectView.DecisionTaken(null, taken.step(),
              EffectViews.nameOr(taken.name(), taken.step()),
              exitIds(taken.exits())));
      case RunEffect.ScopeTerminated ended when terminationsOn() ->
        endedByTermination(ended);
      case RunEffect.ProcessFinished(var outcome) ->
        List.of(events.terminations().finished(outcome));
      case RunEffect.ErrorThrown thrown ->
        List.of(EffectViews.errorThrown(thrown));
      case RunEffect.ErrorCaught caught ->
        List.of(EffectViews.errorCaught(caught,
            CaughtCode.isAny(plan, caught)));
      case RunEffect.ErrorPropagated raised -> endedByError(raised);
      case RunEffect.ErrorUnresolved unresolved when unresolved
          .origin() != RunEffect.ErrorOrigin.ACTIVITY ->
        unhandled(unresolved);
      case RunEffect.CycleStopped stopped -> cycleStopped(stopped);
      case RunEffect.ScriptStopped stopped -> scriptStopped(stopped);
      case RunEffect.StepResolved resolved when resolved
          .by() == RunEffect.ResolvedBy.ENGINE ->
        List.of(EffectViews.resolvedByEngine(resolved));
      case RunEffect.SignalThrown thrown when signalEventsOn() ->
        List.of(EffectViews.signalThrown(thrown));
      case RunEffect.SignalCaught caught when signalEventsOn() ->
        List.of(EffectViews.signalCaught(caught));
      case RunEffect.MessageEffect about when messageEventsOn() ->
        MessageViews.of(about);
      case RunEffect.CorrelationEffect about ->
        events.messages().reported(about);
      case RunEffect.BoundaryTriggered triggered ->
        events.clocks().reported(triggered);
      case RunEffect.NodeProblem problem -> events.clocks().stopped(problem,
          plan, interpreter.openSteps(plan, state), openIncidents);
      case RunEffect.EscalationThrown thrown when escalationsOn() ->
        List.of(EffectViews.escalationThrown(thrown));
      case RunEffect.EscalationCaught caught when escalationsOn() ->
        List.of(EffectViews.escalationCaught(caught,
            CaughtCode.isAny(plan, caught)));
      case RunEffect.EscalationUnresolved unresolved when escalationsOn() ->
        List.of(EffectViews.escalationUnresolved(unresolved));
      case RunEffect.EscalationPropagated raised when escalationsOn() ->
        List.of(new EffectView.EscalationPropagated(raised.escalationCode(),
            raised.escalationName()));
      case RunEffect.RepetitionEffect about when repetitionsOn() ->
        repeated(about);
      case RunEffect.ProcessStarted start -> RouteViews.started(start);
      case RunEffect.EventRaceDecided race when eventGatewaysOn() ->
        RouteViews.decided(race, effects);
      default -> List.of();
    };
  }

  /** O término da execução inteira leva também as tarefas avulsas abertas. */
  private List<EffectView> endedByTermination(RunEffect.ScopeTerminated ended) {
    List<EffectView> views = ended.scope() == null
        ? events.adHoc().terminate()
        : new ArrayList<>();
    views.add(events.terminations().reached(ended, plan, views.size()));
    return views;
  }

  /** O erro que encerra a filha interrompe também as tarefas avulsas dela. */
  private List<EffectView> endedByError(RunEffect.ErrorPropagated raised) {
    List<EffectView> views = events.adHoc().interrupt();
    views.add(new EffectView.ErrorPropagated(raised.errorCode(),
        raised.errorName()));
    return views;
  }

  /**
   * O erro que ninguém capturou para a ficha num incidente; a ficha que o
   * mesmo passo já tirou, por uma borda interruptiva, não abre nada.
   */
  private List<EffectView> unhandled(RunEffect.ErrorUnresolved error) {
    for (RunOpenStep failed : interpreter.openSteps(plan, state)) {
      if (failed.token().equals(error.token())) {
        String id = openIncidents.openOnStep(Incident.Cause.UNHANDLED_ERROR,
            failed);
        String origin = Incident.Cause.UNHANDLED_ERROR.value();
        Incidents.about(id, failed.token(),
            () -> log.warn("Erro sem captura; a etapa para num incidente"
                + " run={} ativação={} origem={} código={} erro={}"
                + " operação={}", input.runId(), failed.token(), origin,
                error.errorCode(), error.errorName(), operation));
        return List.of(EffectViews.unhandledErrorIncident(failed, id, error));
      }
    }
    log.info("Erro sem captura numa etapa que já saiu; nada muda run={}"
        + " etapa={} código={} operação={}", input.runId(), error.step(),
        error.errorCode(), operation);
    return List.of();
  }

  /**
   * O ciclo que passou do máximo de voltas para a ficha num incidente; a ficha
   * que o mesmo passo já tirou, por uma borda interruptiva, não abre nada.
   */
  private List<EffectView> cycleStopped(RunEffect.CycleStopped cycle) {
    for (RunOpenStep stopped : interpreter.openSteps(plan, state)) {
      if (stopped.token().equals(cycle.token())) {
        String id = openIncidents.openOnStep(Incident.Cause.CYCLE_LIMIT,
            stopped);
        String origin = Incident.Cause.CYCLE_LIMIT.value();
        log.warn("Ciclo passou do máximo de voltas; a execução para num"
            + " incidente run={} ativação={} origem={} etapa={} máximo={}"
            + " operação={}", input.runId(), stopped.token(), origin,
            cycle.step(), cycle.maxPasses(), operation);
        return List.of(EffectViews.cycleIncident(stopped, id,
            cycle.maxPasses()));
      }
    }
    return List.of();
  }

  /** O script que falhou para a ficha num incidente, como o ciclo. */
  private List<EffectView> scriptStopped(RunEffect.ScriptStopped script) {
    for (RunOpenStep stopped : interpreter.openSteps(plan, state)) {
      if (stopped.token().equals(script.token())) {
        return List.of(openIncidents.openOnStoppedScript(stopped, script));
      }
    }
    return List.of();
  }

  private List<EffectView> repeated(RunEffect.RepetitionEffect effect) {
    RepetitionViews.report(log, input.runId(), operation, effect);
    return RepetitionViews.of(effect, interpreter.openSteps(plan, state),
        openIncidents);
  }

  private List<EffectView> dispatch(RunOpenStep step) {
    if (step.waiting() == RunStep.Waiting.CHILD) {
      return startChild(step);
    }
    if (runsActivity(step)) {
      return startActivity(step);
    }
    List<EffectView> views = new ArrayList<>();
    views.add(briefed(step, waitFor(step)));
    calls.candidates().takeUnresolved(step).ifPresent(views::add);
    return views;
  }

  /**
   * A tarefa aberta com o que a pessoa lê para fazê-la; a expressão da
   * apresentação que não serviu deixa a tarefa no padrão e uma linha no log.
   */
  private EffectView briefed(RunOpenStep step, EffectView view) {
    if (!(view instanceof EffectView.StepOpened opened)) {
      return view;
    }
    CandidateViews.report(log, input.runId(), step, opened);
    Optional<TaskBrief> brief = TaskBriefViews.briefOf(plan, state, step);
    if (brief.isEmpty()) {
      return opened;
    }
    TaskBriefViews.report(log, input.runId(), step.step(), brief.get());
    return EffectViews.briefed(opened, brief.get());
  }

  /**
   * A etapa que passa a esperar o relógio, um sinal, uma mensagem ou uma
   * pessoa.
   */
  private EffectView waitFor(RunOpenStep step) {
    Instant timerDue = timerDueAt(step);
    if (timerDue != null) {
      events.stepClocks().arm(step, timerDue);
      dispatched.put(step.token(), new Dispatched(step, timerDue, Wait.TIMER));
      return EffectViews.timerStarted(step, timerDue);
    }
    ResumeEntry resumed = resumeAt(step);
    if (waitsForSignal(step)) {
      return waitForEvent(step, resumed != null
          ? resumed.dueAt()
          : EffectViews.dueAt(now(), step.times().deadline()));
    }
    Instant dueAt = resumed != null
        ? resumed.dueAt()
        : EffectViews.dueAt(now(), step.times().dueIn());
    dispatched.put(step.token(), new Dispatched(step, dueAt, Wait.TASK));
    if (resumed != null) {
      return CandidateViews.offered(EffectViews.reopened(step,
          EffectViews.assigneeOf(resumed.assignee(), input.cardAssignee()),
          dueAt), resumed.candidates(), input.cardAssignee());
    }
    if (openIncidents.isReassigned(step.token())) {
      return EffectViews.reopened(step,
          openIncidents.takeAssignee(step.token()),
          dueAt);
    }
    return calls.candidates().open(plan, state, step, dueAt);
  }

  /**
   * A etapa que espera o evento até o instante dado, que falta sem prazo: a
   * mensagem declarada, quando ela refere alguma, ou o sinal.
   */
  private EffectView waitForEvent(RunOpenStep step, Instant dueAt) {
    List<String> messages = MessageExchange.awaitedBy(step, plan, state);
    if (messages.isEmpty() || !messageEventsOn()) {
      dispatched.put(step.token(), new Dispatched(step, dueAt, Wait.SIGNAL));
      return EffectViews.signalWaitStarted(step, dueAt);
    }
    dispatched.put(step.token(), new Dispatched(step, dueAt, Wait.MESSAGE));
    return MessageViews.waitStarted(step, messages, dueAt);
  }

  /**
   * Inicia a execução filha da etapa (ADR 0043): grava a filha pela
   * atividade, antes de qualquer projeção que a cite, e inicia o workflow
   * filho no próprio escopo de cancelamento, com as opções da política do
   * bloco; o fim dela entra na fila da mãe. No workspace excluído a filha não
   * nasce, e a etapa fica aberta até o cancelamento da mãe.
   */
  private List<EffectView> startChild(RunOpenStep step) {
    RunStep drawn = plan.stepAt(step.step()).orElseThrow();
    CalledProcess called = drawn.child();
    CancelPropagation policy = drawn.cancelPropagation();
    String childRunId = RunId.childOf(new RunId(input.runId()),
        new ActivationId(step.token())).value();
    try {
      calls.recordChild(step.token(), childRunId, called);
    } catch (ActivityFailure refusal) {
      if (!isDeletedWorkspace(refusal)) {
        throw refusal;
      }
      return List.of();
    }
    RunWorkflow stub = Workflow.newChildWorkflowStub(RunWorkflow.class,
        childOptions(childRunId, policy));
    RunInput childInput = new RunInput(input.workspaceId(), childRunId,
        called.definitionId(), called.version(), List.of(),
        childRunId + CHILD_STARTED, input.correlationId(),
        input.cardAssignee(), input.levels() + 1, input.startedBy(), null,
        CaughtByCaller.around(plan, step.step()))
        .calledWith(state.data().get(step.step()));
    List<Promise<RunView>> started = new ArrayList<>(1);
    CancellationScope scope = Workflow.newCancellationScope(
        () -> started.add(Async.function(stub::run, childInput)));
    scope.run();
    Promise<RunView> result = started.get(0);
    String activation = step.token();
    result.handle((view, childFailure) -> queue
        .add(new ChildEnded(activation, view, childFailure)));
    children.put(activation, new OpenChild(activation, childRunId, step,
        policy, scope, result, stub));
    return List.of(new EffectView.ChildStarted(activation, step.step(),
        EffectViews.nameOr(step.name(), step.step()), childRunId,
        called.definitionId(), called.version()));
  }

  private static boolean isDeletedWorkspace(ActivityFailure failure) {
    return failure.getCause() instanceof ApplicationFailure refusal
        && EngineActivities.WORKSPACE_DELETED_FAILURE.equals(refusal.getType());
  }

  /**
   * A etapa executa a atividade do catálogo no worker Go: o bloco com a
   * atividade, na semântica a partir da 3; nas semânticas anteriores e no
   * histórico anterior ao {@link #ACTIVITIES}, ela abre como tarefa.
   */
  private boolean runsActivity(RunOpenStep step) {
    boolean drawn = stepOf(step)
        .map(found -> ActivityBlocks.runsActivity(found.node(),
            plan.semantics()))
        .orElse(false);
    return drawn && activitiesOn();
  }

  private static boolean activitiesOn() {
    return Workflow.getVersion(ACTIVITIES, Workflow.DEFAULT_VERSION,
        WITH_ACTIVITIES) >= WITH_ACTIVITIES;
  }

  /**
   * Agenda a atividade da etapa no worker Go (ADR 0044), com a entrada
   * calculada das expressões do bloco, a conexão lida no {@code process} e a
   * tentativa da etapa; a etapa passa a esperar numa ativação
   * {@code activity}, e o fim da atividade entra na fila do laço. A
   * atividade que não pode sair (fora do catálogo, entrada que não se
   * calcula, conexão que não existe mais) para a etapa num incidente.
   *
   * <p>
   * NOTE: a conexão é lida antes da projeção da etapa, porque o nome dela
   * vai para a linha do tempo, como a filha é gravada antes de começar.
   */
  private List<EffectView> startActivity(RunOpenStep step) {
    RunStep planned = plan.stepAt(step.step()).orElseThrow();
    Node node = planned.node();
    ActivityInput values = interpreter.activityInput(plan, state,
        step.step());
    Optional<Incident.Detail> refusal = calls.refusalOf(node, values);
    if (refusal.isPresent()) {
      return activityRefused(step, refusal.get());
    }
    ConnectionDocument connection = calls.loadConnection(node);
    if (connection == null) {
      return activityRefused(step, ActivityFailures.connectionMissing());
    }
    String activation = step.token();
    int attempt = openIncidents.attemptOf(activation);
    dispatched.put(activation, new Dispatched(step, null, Wait.ACTIVITY));
    calls.runActivity(planned, activation, attempt, connection, values)
        .handle((reply, error) -> queue.add(error == null
            ? new ActivityDone(activation, reply.values(), reply.summary())
            : new ActivityStopped(activation, ActivityFailures.causeOf(error),
                ActivityFailures.detailOf(error))));
    return List.of(EffectViews.activityStarted(step,
        node.data().text(NodeField.ACTIVITY_TYPE),
        ActivityCatalog.titleOf(node),
        EffectViews.nameOr(connection.name(), connection.connectionId()),
        calls.effectKey(activation, attempt)));
  }

  /**
   * A atividade que não sai do workflow para a etapa no incidente
   * {@code activity-failed}, com o motivo, na ativação dela; nas versões com
   * eventos de erro, a falha entra na fila, para a borda a ver antes do
   * incidente.
   */
  private List<EffectView> activityRefused(RunOpenStep step,
      Incident.Detail detail) {
    if (errorsOn()) {
      dispatched.put(step.token(), new Dispatched(step, null, Wait.ACTIVITY));
      queue.add(new ActivityStopped(step.token(),
          Incident.Cause.ACTIVITY_FAILED, detail));
      return List.of();
    }
    String id = openIncidents.openOnStep(Incident.Cause.ACTIVITY_FAILED,
        step);
    String code = detail.code().orElse(null);
    Incidents.about(id, step.token(),
        () -> log.warn("Atividade não saiu do workflow; a etapa para num"
            + " incidente run={} ativação={} código={} motivo={}",
            input.runId(), step.token(), code, detail.message()));
    return List.of(EffectViews.activityIncident(step, id,
        Incident.Cause.ACTIVITY_FAILED, detail, false));
  }

  /**
   * A atividade concluiu: a etapa segue com os valores da saída, como o
   * resultado da atividade no interpretador, e entra no que a execução
   * desfaz se for cancelada; a saída que o formulário do resultado recusa é
   * uma falha da atividade. O fim da atividade cuja etapa já saiu por outro
   * caminho não muda nada.
   */
  private void activityDone(String activation, Map<String, Object> output,
      String summary) {
    Dispatched sent = runningActivity(activation);
    if (sent == null) {
      return;
    }
    RunOpenStep step = sent.step();
    String cause = input.runId() + ACTIVITY_ENDED + activation;
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.ActivityResult(step.step(), step.token(), output));
    if (result instanceof InterpreterResult.Refused(var refused)) {
      activityStopped(activation, Incident.Cause.ACTIVITY_FAILED,
          ActivityFailures.invalidOutput(refused.message()));
      return;
    }
    dispatched.remove(activation);
    remember(step.step());
    InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) result;
    adopt(accepted);
    List<EffectView> start = new ArrayList<>();
    start.add(new EffectView.ActivityCompleted(activation, summary));
    start.addAll(closedSteps(accepted, null));
    projectEffects(start, cause, accepted.effects());
    reportPauseAtSafePoint();
  }

  /**
   * A atividade parou: a falha definitiva vira erro do processo quando há
   * quem o trate; senão a etapa para num incidente na mesma ativação, com a
   * origem e o motivo do worker (ADR 0044), e a ficha fica no interpretador
   * até a resolução.
   */
  private void activityStopped(String activation, Incident.Cause cause,
      Incident.Detail detail) {
    Dispatched sent = runningActivity(activation);
    if (sent == null) {
      return;
    }
    String ended = input.runId() + ACTIVITY_ENDED + activation;
    if (cause == Incident.Cause.ACTIVITY_FAILED
        && thrownToProcess(sent.step(), detail, ended)) {
      return;
    }
    dispatched.remove(activation);
    openActivityIncident(sent.step(), cause, detail, ended);
  }

  /**
   * A espera da atividade que terminou; {@code null} quando a etapa já saiu
   * por outro caminho, e o fim não muda nada.
   */
  private Dispatched runningActivity(String activation) {
    calls.activityEnded(activation);
    Dispatched sent = dispatched.get(activation);
    if (sent == null || sent.kind() != Wait.ACTIVITY) {
      log.info("Atividade encerrada depois de a etapa sair; nada muda run={}"
          + " ativação={}", input.runId(), activation);
      return null;
    }
    return sent;
  }

  /**
   * Lança no interpretador o erro da falha definitiva. Devolve {@code false},
   * sem mudar nada, quando a versão não tem eventos de erro ou nenhuma borda
   * (nem a mãe) o trata: aí a falha abre o incidente.
   */
  private boolean thrownToProcess(RunOpenStep step, Incident.Detail detail,
      String cause) {
    if (!errorsOn()) {
      return false;
    }
    InterpreterResult result = interpreter.apply(plan, state,
        new RunEvent.ActivityFailed(step.step(), step.token(),
            ActivityFailures.errorCodeOf(detail),
            ActivityFailures.errorValues(detail)));
    if (result instanceof InterpreterResult.Accepted accepted
        && handled(accepted)) {
      advance(accepted, cause, null);
      reportPauseAtSafePoint();
      return true;
    }
    return false;
  }

  private static boolean endsStep(ResolutionInput resolution) {
    return ResolutionInput.SKIP.equals(resolution.kind())
        || ResolutionInput.FAIL.equals(resolution.kind());
  }

  private static boolean handled(InterpreterResult.Accepted accepted) {
    return accepted.effects().stream()
        .noneMatch(RunEffect.ErrorUnresolved.class::isInstance);
  }

  private void openActivityIncident(RunOpenStep step, Incident.Cause cause,
      Incident.Detail detail, String projectionCause) {
    boolean acceptsFailure = cause == Incident.Cause.UNCERTAIN_EFFECT
        && errorsOn();
    String id = openIncidents.openOnStep(cause, step, acceptsFailure);
    String origin = cause.value();
    String code = detail.code().orElse(null);
    Incidents.about(id, step.token(),
        () -> log.warn("Atividade parou num incidente run={} ativação={}"
            + " origem={} código={} motivo={}", input.runId(), step.token(),
            origin, code, detail.message()));
    project(List.of(EffectViews.activityIncident(step, id, cause, detail,
        acceptsFailure)), projectionCause);
    reportPauseAtSafePoint();
  }

  /**
   * As opções do workflow filho pela política do bloco (ADR 0043): cancelar
   * junto pede o cancelamento e espera a filha fechar; deixar terminar a
   * abandona.
   */
  private ChildWorkflowOptions childOptions(String childRunId,
      CancelPropagation policy) {
    boolean cancels = policy == CancelPropagation.CANCEL;
    return ChildWorkflowOptions.newBuilder().setWorkflowId(childRunId)
        .setWorkflowIdReusePolicy(
            WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
        .setParentClosePolicy(cancels
            ? ParentClosePolicy.PARENT_CLOSE_POLICY_REQUEST_CANCEL
            : ParentClosePolicy.PARENT_CLOSE_POLICY_ABANDON)
        .setCancellationType(cancels
            ? ChildWorkflowCancellationType.WAIT_CANCELLATION_COMPLETED
            : ChildWorkflowCancellationType.ABANDON)
        .setTypedSearchAttributes(SearchAttributes.newBuilder()
            .set(WORKSPACE, input.workspaceId()).build())
        .build();
  }

  /**
   * A filha fechou: concluída, a etapa segue com as saídas calculadas do que
   * ela oferece; com falha ou cancelada, abre o incidente {@code child-failed}
   * na mesma ativação. A filha que a mãe já tinha largado (a etapa saiu por
   * outro caminho) não muda nada.
   */
  private void childEnded(String activation, RunView view,
      RuntimeException fault) {
    OpenChild open = children.get(activation);
    if (open != null) {
      escalateMissed(open, view);
    }
    OpenChild child = children.remove(activation);
    if (child == null) {
      log.info("Filha encerrada depois de a etapa sair; nada muda run={}"
          + " ativação={}", input.runId(), activation);
      return;
    }
    pausedChildren.remove(child.childRunId());
    String closing = closingOf(view, fault);
    String cause = input.runId() + CHILD_CLOSED + child.activation();
    EffectView.ChildClosed closed = new EffectView.ChildClosed(
        child.activation(), child.childRunId(), closing);
    if (RunView.COMPLETED.equals(closing)) {
      RunOpenStep step = child.step();
      InterpreterResult.Accepted accepted = (InterpreterResult.Accepted) interpreter
          .apply(plan, state, new RunEvent.ChildFinished(step.step(),
              step.token(), view.offered(), errorOf(view)));
      adopt(accepted);
      List<EffectView> start = new ArrayList<>();
      start.add(closed);
      start.addAll(closedSteps(accepted, null));
      projectEffects(start, cause, accepted.effects());
    } else {
      openChildIncident(child.step(), closed, cause);
    }
    reportPauseAtSafePoint();
  }

  /** O erro sem captura que a filha entrega, ou {@code null}. */
  private static RunError errorOf(RunView view) {
    RunView.ErrorView error = view.error();
    return error == null
        ? null
        : new RunError(error.code(), error.name(), error.values());
  }

  /** O incidente da filha que falhou ou foi cancelada (ADR 0043). */
  private void openChildIncident(RunOpenStep step,
      EffectView.ChildClosed closed, String cause) {
    String id = openIncidents.openOnFailedChild(step, closed.childRunId(),
        closed.cause());
    project(List.of(closed, EffectViews.childIncident(step, id)), cause);
  }

  /**
   * Como a filha fechou: concluída, com a visão de concluída; cancelada,
   * quando o workflow filho terminou cancelado ou a mãe mandou encerrá-la; com
   * falha, nos demais casos (a visão de falha, como a versão que falta, ou a
   * falha do workflow).
   */
  private static String closingOf(RunView view, RuntimeException failure) {
    if (failure == null) {
      String status = view.status();
      boolean settled = RunView.COMPLETED.equals(status)
          || RunView.CANCELLED.equals(status);
      return settled ? status : EngineResult.FAILED;
    }
    Throwable reason = failure instanceof ChildWorkflowFailure wrapped
        ? wrapped.getCause()
        : failure;
    return reason instanceof CanceledFailure
        ? EngineResult.CANCELLED
        : EngineResult.FAILED;
  }

  /**
   * No cancelamento da mãe (ADR 0043): espera o fim de cada filha (a de
   * {@code cancel} fecha cancelada; a de {@code let-finish} é largada na
   * hora) e projeta o fim das que fecharam junto, antes de a mãe gravar o
   * cancelamento.
   */
  private void closeChildrenOnCancel() {
    if (children.isEmpty()) {
      return;
    }
    Workflow.await(this::childrenSettled);
    List<EffectView> closed = new ArrayList<>();
    for (OpenChild child : children.values()) {
      if (child.policy() == CancelPropagation.CANCEL) {
        RuntimeException childFailure = child.result().getFailure();
        RunView view = childFailure == null ? child.result().get() : null;
        closed.add(new EffectView.ChildClosed(child.activation(),
            child.childRunId(), closingOf(view, childFailure)));
      }
    }
    children.clear();
    project(closed, input.runId() + CHILDREN_CANCELLED);
  }

  private boolean childrenSettled() {
    for (OpenChild child : children.values()) {
      if (!child.result().isCompleted()) {
        return false;
      }
    }
    return true;
  }

  /**
   * As filhas cuja etapa o passo tirou sem o fim delas (ADR 0043): a de
   * {@code cancel} é cancelada, a de {@code let-finish} segue sozinha, e a
   * espera sai da mãe, a não ser no passo que encerra a execução. No nível que
   * um Fim de término encerrou, a de {@code cancel} encerra sem compensar, e a
   * espera sai também no fim da execução, com o motivo.
   */
  private List<EffectView> withdrawnChildren(Set<String> alive,
      boolean ending, List<RunEffect> effects) {
    List<EffectView> withdrawn = new ArrayList<>();
    for (OpenChild child : List.copyOf(children.values())) {
      if (alive.contains(child.activation())) {
        continue;
      }
      children.remove(child.activation());
      pausedChildren.remove(child.childRunId());
      RunOpenStep step = child.step();
      String reason = endingOf(step, effects);
      boolean terminated = TERMINATED.equals(reason);
      if (terminated && terminationsOn()) {
        endChild(child);
      } else if (child.policy() == CancelPropagation.CANCEL) {
        child.scope().cancel();
      }
      if (!ending || terminated) {
        withdrawn.add(new EffectView.StepWithdrawn(child.activation(),
            step.step(), EffectViews.nameOr(step.name(), step.step()),
            reason));
      }
    }
    events.terminations().tellChildren();
    return withdrawn;
  }

  /**
   * A espera por evento espera o sinal ou a mensagem, sem tarefa, na semântica
   * a partir da 2; na semântica 1 e no histórico anterior ao {@link #SIGNALS},
   * ela abre como tarefa.
   */
  private boolean waitsForSignal(RunOpenStep step) {
    return step.waiting() == RunStep.Waiting.MESSAGE
        && plan.semantics().eventWaitsForSignal() && signalsOn();
  }

  private static boolean signalsOn() {
    return Workflow.getVersion(SIGNALS, Workflow.DEFAULT_VERSION,
        WITH_SIGNALS) >= WITH_SIGNALS;
  }

  /**
   * O instante em que vence o temporizador que espera o relógio, ou
   * {@code null} quando a etapa abre como tarefa: outra etapa, a semântica 1
   * ou o histórico anterior ao {@link #REAL_TIMERS}.
   *
   * <p>
   * NOTE: o temporizador sem duração nem data válidas, que a publicação não
   * deixa passar, e o tempo que não se calcula abrem como tarefa de pessoa,
   * para não esperar para sempre.
   */
  private Instant timerDueAt(RunOpenStep step) {
    boolean waitsByItself = step.waiting() == RunStep.Waiting.TIME
        && plan.semantics().timerWaitsByItself();
    if (!waitsByItself || !realTimersOn()) {
      return null;
    }
    ResumeEntry resumed = resumeAt(step);
    if (resumed != null) {
      return resumed.dueAt();
    }
    return StepClocks.dueAt(step, InterpreterWorkflow::intermediateTimersOn);
  }

  /**
   * A entrada da retomada, se ela reabre esta etapa aberta; sem retomada, ou
   * com a ficha de outra etapa, {@code null}.
   */
  private ResumeEntry resumeAt(RunOpenStep step) {
    ResumeEntry resumed = input.resume();
    return resumed != null && resumed.activationId().equals(step.token())
        ? resumed
        : null;
  }

  private static boolean realTimersOn() {
    return Workflow.getVersion(REAL_TIMERS, Workflow.DEFAULT_VERSION,
        WITH_REAL_TIMERS) >= WITH_REAL_TIMERS;
  }

  /**
   * As etapas abertas que o passo resolveu: a ficha que deixou a etapa não
   * volta. Cada caso (decisão, retirada, vencimento, temporizador e espera por
   * sinal ou mensagem) está em "Etapas fechadas pelo passo", no README do
   * {@code run-worker}.
   */
  private List<EffectView> closedSteps(InterpreterResult.Accepted accepted,
      DecisionInput decision) {
    Set<String> alive = aliveTokens(accepted.state());
    boolean ending = accepted.state().status() != RunState.Status.RUNNING;
    List<RunEffect> effects = accepted.effects();
    List<EffectView> closed = new ArrayList<>();
    List<String> gone = new ArrayList<>();
    for (Dispatched sent : dispatched.values()) {
      if (!alive.contains(sent.step().token())) {
        gone.add(sent.step().token());
        closed.addAll(events.terminations().cancel(calls, sent.step(), plan,
            effects, this::terminationsOn));
        closed.addAll(events.interrupted().cancel(calls, sent.step(), plan,
            effects, this::boundariesOn));
        closed.add(isDismissed(sent.step(), effects)
            ? RepetitionViews.dismissed(sent.step())
            : closedView(sent, effects, decision, ending));
      }
    }
    for (String token : gone) {
      dispatched.remove(token);
      events.stepClocks().disarm(token);
    }
    closed.addAll(openIncidents.withdrawn(accepted.state(), ending,
        step -> isDismissed(step, effects)
            ? RepetitionViews.COMPLETION_CONDITION
            : endingOf(step, effects)));
    closed.addAll(withdrawnChildren(alive, ending, effects));
    return closed;
  }

  private boolean isDismissed(RunOpenStep step, List<RunEffect> effects) {
    return RepetitionViews.dismisses(effects, step) && repetitionsOn();
  }

  private static Set<String> aliveTokens(RunState state) {
    Set<String> alive = new HashSet<>();
    for (RunToken token : state.tokens()) {
      alive.add(token.id());
    }
    return alive;
  }

  /**
   * O que a etapa despachada que o passo resolveu vira na projeção: a espera
   * por evento resolvida e o temporizador vencido, como a decisão da própria
   * ativação; a etapa da decisão (ou a que nenhuma borda interrompeu e nenhum
   * Fim de término tirou, no passo que encerra a execução), como a decisão
   * tomada; a atividade do worker Go, que ninguém decide, a espera que perdeu a
   * corrida de um gateway e as demais, como retiradas.
   */
  private EffectView closedView(Dispatched sent, List<RunEffect> effects,
      DecisionInput decision, boolean ending) {
    RunOpenStep step = sent.step();
    String name = EffectViews.nameOr(step.name(), step.step());
    String withdrawal = withdrawalOf(step, effects);
    boolean decided = decision != null
        && step.token().equals(decision.activationId());
    boolean expired = EXPIRED.equals(withdrawal);
    if (sent.kind() == Wait.ACTIVITY) {
      return new EffectView.StepWithdrawn(step.token(), step.step(), name,
          withdrawal);
    }
    RunEffect.StepResolved resolved = sent.kind().forEvent()
        ? resolutionOf(step, effects)
        : null;
    if (resolved != null) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          exitIds(resolved.exits()));
    }
    if (sent.kind() == Wait.TIMER && expired) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          List.of(), events.stepClocks().fired(step.token(), sent.dueAt()));
    }
    boolean closedByTheEnd = ending && !TERMINATED.equals(withdrawal)
        && !RouteViews.EVENT_RACE_LOST.equals(withdrawal)
        && Interruption.of(step.step(), effects).isEmpty();
    if (!expired && (decided || closedByTheEnd)) {
      return new EffectView.DecisionTaken(step.token(), step.step(), name,
          decided ? takenBy(decision) : List.of());
    }
    return new EffectView.StepWithdrawn(step.token(), step.step(), name,
        withdrawal);
  }

  /**
   * A resolução da espera por evento no passo: pelo sinal, pela mensagem ou
   * pelo prazo dela; {@code null} quando ela saiu por outro motivo.
   */
  private static RunEffect.StepResolved resolutionOf(RunOpenStep step,
      List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.StepResolved found
          && found.step().equals(step.step())
          && found.by() != RunEffect.ResolvedBy.PERSON) {
        return found;
      }
    }
    return null;
  }

  /**
   * Por que a etapa saiu sem decisão: o prazo dela venceu, e ela seguiu o
   * caminho de vencimento; ou, como as demais, pelo passo
   * ({@link #endingOf}).
   */
  static String withdrawalOf(RunOpenStep step, List<RunEffect> effects) {
    for (RunEffect effect : effects) {
      boolean expired = effect instanceof RunEffect.StepResolved resolved
          && resolved.by() == RunEffect.ResolvedBy.DEADLINE
          && resolved.step().equals(step.step());
      if (expired) {
        return EXPIRED;
      }
    }
    return endingOf(step, effects);
  }

  /**
   * Por que o passo tirou a etapa: o evento de outro caminho do gateway
   * aconteceu primeiro, um Fim de término encerrou o nível em que ela estava,
   * ou o que o passo fez com as demais ({@link #withdrawalOf(List)}).
   */
  private static String endingOf(RunOpenStep step, List<RunEffect> effects) {
    if (RouteViews.isLost(step, effects) && eventGatewaysOn()) {
      return RouteViews.EVENT_RACE_LOST;
    }
    return Terminations.of(step.step(), effects).isPresent()
        ? TERMINATED
        : withdrawalOf(effects);
  }

  /**
   * Por que as etapas saíram sem decisão: uma exceção interruptiva acionada no
   * passo (a da etapa ou o prazo de uma exceção vencido), uma escalação, um
   * sinal ou uma mensagem capturados por borda que interrompe, o tempo dela
   * vencido ou um erro capturado, ou entregue à mãe, as interrompeu; sem isso,
   * o caminho delas terminou.
   */
  static String withdrawalOf(List<RunEffect> effects) {
    return effects.stream().anyMatch(InterpreterWorkflow::interrupts)
        ? INTERRUPTED
        : PATH_ENDED;
  }

  private static boolean interrupts(RunEffect effect) {
    return switch (effect) {
      case RunEffect.ExceptionRaised raised -> raised.interrupting();
      case RunEffect.EscalationCaught caught -> caught.interrupting();
      case RunEffect.SignalCaught caught -> caught.interrupting();
      case RunEffect.MessageCaught caught -> caught.interrupting();
      case RunEffect.BoundaryTriggered triggered -> triggered.interrupting();
      case RunEffect.ErrorCaught caught -> true;
      case RunEffect.ErrorPropagated propagated -> true;
      default -> false;
    };
  }

  private static List<String> takenBy(DecisionInput decision) {
    if (DecisionInput.RAISE.equals(decision.action())) {
      return List.of(decision.exception());
    }
    if (DecisionInput.CHOOSE.equals(decision.action())) {
      return decision.exits();
    }
    return List.of();
  }

  private Map<String, RunOpenStep> openByToken() {
    Map<String, RunOpenStep> open = new LinkedHashMap<>();
    for (RunOpenStep step : interpreter.openSteps(plan, state)) {
      if (step.resolution() != null) {
        open.put(step.token(), step);
      }
    }
    return open;
  }

  private List<String> openSteps() {
    List<String> steps = new ArrayList<>();
    for (RunOpenStep step : interpreter.openSteps(plan, state)) {
      if (step.resolution() != null) {
        steps.add(step.step());
      }
    }
    steps.addAll(events.adHoc().activations());
    return steps;
  }

  private static List<String> exitIds(List<RunEffect.ExitTaken> exits) {
    List<String> ids = new ArrayList<>();
    for (RunEffect.ExitTaken exit : exits) {
      ids.add(exit.id());
    }
    return ids;
  }

  /**
   * Espera a resposta do {@code board} ao marco dentro do passo, no
   * histórico anterior ao {@link #MILESTONE_PARKING}.
   */
  private MilestoneAnswer awaitAnswer(String milestone) {
    Workflow.await(() -> answerFor(milestone) != null);
    MilestoneAnswer answer = answerFor(milestone);
    answers.remove(answer);
    warnIfRefused(answer);
    return answer;
  }

  /**
   * A recusa (coluna removida, cartão arquivado) também solta a espera, e o
   * processo segue, como no motor do navegador quando o marco não move o
   * cartão.
   */
  private void warnIfRefused(MilestoneAnswer answer) {
    if (MilestoneAnswer.REFUSED.equals(answer.result())) {
      log.warn("Marco recusado pelo board; o processo segue run={} marco={}"
          + " coluna={} motivo={}", input.runId(), answer.milestone(),
          answer.columnId(), answer.reason());
    }
  }

  private MilestoneAnswer answerFor(String milestone) {
    for (MilestoneAnswer answer : answers) {
      if (answer.milestone().equals(milestone)) {
        return answer;
      }
    }
    return null;
  }

  /**
   * Projeta os efeitos com o estado de cada etapa de agora; o {@code state}
   * só muda no laço principal, então o valor é o mesmo durante o passo. Com a
   * espera de mensagem gravada, procura a que chegou antes dela.
   */
  private void project(List<EffectView> effects, String cause) {
    List<EffectView> listening = events.messages().withListeners(
        withSubscriptions(effects), plan, state, this::messageEventsOn);
    List<EffectView> armed = events.clocks().withArmed(listening, plan, state,
        this::boundariesOn);
    calls.project(events.messages().withKeys(armed, state,
        this::correlationOn), cause, plan, state);
    events.messages().searchRetained(calls, plan, this::correlationOn);
  }

  /**
   * Junta aos efeitos a escuta de sinais do estado, quando ela mudou desde a
   * última projeção.
   */
  private List<EffectView> withSubscriptions(List<EffectView> effects) {
    List<RunSubscription> listening = RunSubscriptions.of(plan, state);
    if (listening.equals(subscribed) || !signalEventsOn()) {
      return effects;
    }
    subscribed = listening;
    List<EffectView> views = new ArrayList<>(effects);
    views.add(new EffectView.SignalSubscriptions(listening.stream()
        .map(one -> new SignalSubscription(one.step(), one.token(),
            one.signal()))
        .toList()));
    return views;
  }

  private boolean isRunning() {
    return state != null && state.status() == RunState.Status.RUNNING;
  }

  /** Se a execução segue: o fluxo ou só as tarefas avulsas que o seguram. */
  private boolean isActive() {
    return isRunning() || events.adHoc().holdsTheEnd();
  }

  private static ApplicationFailure refusal(String reason, String message) {
    return ApplicationFailure.newNonRetryableFailure(message, reason);
  }
}
