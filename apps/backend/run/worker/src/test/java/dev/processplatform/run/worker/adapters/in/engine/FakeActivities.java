package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.failure.ApplicationFailure;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jboss.logging.Logger;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityExecutionContext;
import io.temporal.activity.ActivityInfo;
import io.temporal.client.ActivityCompletionClient;
import io.temporal.client.ActivityNotExistsException;

/**
 * As atividades do workflow em memória: devolvem os documentos dados e
 * guardam, na ordem, o que o workflow mandou projetar. O teste só recebe o
 * que uma atividade registrou depois de ela concluir no servidor
 * ({@link #concludeThenShow}).
 */
public final class FakeActivities implements RunActivities {

  private static final long WAIT_SECONDS = 10;
  private static final Logger LOG = Logger.getLogger(FakeActivities.class);

  private final VersionDocuments documents;
  private final ActivityCompletionClient completions;
  private final List<VersionRequest> loads = new CopyOnWriteArrayList<>();
  private final BlockingQueue<Projection> projections = new LinkedBlockingQueue<>();
  private final BlockingQueue<EngineResult> results = new LinkedBlockingQueue<>();
  private final BlockingQueue<Rejection> rejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<SignalRejection> signalRejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<MessageRejection> messageRejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<ResolutionRejection> resolutionRejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<AdHocRejection> adHocRejections = new LinkedBlockingQueue<>();
  private final List<Object> calls = new CopyOnWriteArrayList<>();
  private final Lock showing = new ReentrantLock();
  private final Map<String, VersionDocuments> versions = new ConcurrentHashMap<>();
  private final List<ChildRecord> children = new CopyOnWriteArrayList<>();
  private volatile boolean childrenRefused;
  private final Map<String, AppliedDelivery> archive = new ConcurrentHashMap<>();
  private final List<DeliveryArchiving> archivings = new CopyOnWriteArrayList<>();
  private final List<DeliveryLookup> deliveryLookups = new CopyOnWriteArrayList<>();
  private final AtomicInteger lookupFailures = new AtomicInteger();
  private volatile CountDownLatch lookupGate = new CountDownLatch(0);
  private volatile CountDownLatch archivingGate = new CountDownLatch(0);
  private final BlockingQueue<ChildRecord> refusedChildren = new LinkedBlockingQueue<>();
  private final Map<String, BlockingQueue<Projection>> projectionsByRun = new ConcurrentHashMap<>();
  private final Map<String, BlockingQueue<EngineResult>> resultsByRun = new ConcurrentHashMap<>();
  private final Map<String, CountDownLatch> versionGates = new ConcurrentHashMap<>();
  private final Map<String, ConnectionDocument> connections = new ConcurrentHashMap<>();
  private final List<ConnectionRequest> connectionReads = new CopyOnWriteArrayList<>();
  private final BlockingQueue<RetainedLookup> lookups = new LinkedBlockingQueue<>();
  private volatile Consumer<RetainedLookup> retained = lookup -> {
  };
  private final List<DirectoryLookup> directoryLookups = new CopyOnWriteArrayList<>();
  private final CountDownLatch directoryAsked = new CountDownLatch(1);
  private volatile Function<DirectoryLookup, DirectoryResolutions> directory = lookup -> new DirectoryResolutions(
      List.of());
  private volatile CountDownLatch loadGate = new CountDownLatch(0);
  private volatile CountDownLatch resultGate = new CountDownLatch(0);
  private volatile CountDownLatch projectionGate = new CountDownLatch(0);
  private volatile CountDownLatch projectionHeld = new CountDownLatch(0);

  FakeActivities(VersionDocuments documents,
      ActivityCompletionClient completions) {
    this.documents = documents;
    this.completions = completions;
  }

  @Override
  public VersionDocuments loadVersions(VersionRequest request) {
    loads.add(request);
    awaitGate(loadGate);
    String key = keyOf(request.processId(), request.version());
    awaitGate(versionGates.getOrDefault(key, new CountDownLatch(0)));
    return versions.getOrDefault(key, documents);
  }

  /** Segura só a carga da versão dada, até {@link #releaseLoadsOf}. */
  public void holdLoadsOf(String processId, int version) {
    versionGates.put(keyOf(processId, version), new CountDownLatch(1));
  }

  public void releaseLoadsOf(String processId, int version) {
    versionGates.get(keyOf(processId, version)).countDown();
  }

  /**
   * Os documentos de outra versão, que a execução filha carrega; sem
   * registro, toda versão carrega os documentos dados.
   */
  public void version(String processId, int version,
      VersionDocuments found) {
    versions.put(keyOf(processId, version), found);
  }

  private static String keyOf(String processId, int version) {
    return processId + "@" + version;
  }

  @Override
  public void archiveDeliveries(DeliveryArchiving archiving) {
    archivings.add(archiving);
    calls.add(archiving);
    held(archivingGate);
    archiving.deliveries().forEach(delivery -> archive
        .put(archivedAs(delivery.kind(), delivery.id()), delivery));
  }

  @Override
  public AppliedDelivery findDelivery(DeliveryLookup lookup) {
    deliveryLookups.add(lookup);
    calls.add(lookup);
    held(lookupGate);
    if (lookupFailures.getAndDecrement() > 0) {
      throw new IllegalStateException("arquivo fora do ar");
    }
    return archive.get(archivedAs(lookup.kind(), lookup.id()));
  }

  private static String archivedAs(AppliedDelivery.Kind kind, String id) {
    return kind + " " + id;
  }

  private static void held(CountDownLatch gate) {
    try {
      if (!gate.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
        throw new IllegalStateException("a porta não abriu");
      }
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  /** As chamadas que arquivaram entregas, na ordem. */
  public List<DeliveryArchiving> archivings() {
    return List.copyOf(archivings);
  }

  /** As entregas procuradas no arquivo, na ordem. */
  public List<DeliveryLookup> deliveryLookups() {
    return List.copyOf(deliveryLookups);
  }

  /** As próximas consultas ao arquivo falham, como com ele fora do ar. */
  public void failLookups(int times) {
    lookupFailures.set(times);
  }

  public void holdLookups() {
    lookupGate = new CountDownLatch(1);
  }

  public void releaseLookups() {
    lookupGate.countDown();
  }

  public void holdArchiving() {
    archivingGate = new CountDownLatch(1);
  }

  public void releaseArchiving() {
    archivingGate.countDown();
  }

  /** O registro de filha passa a recusar, como no workspace excluído. */
  public void refuseChildrenOfTheDeletedWorkspace() {
    childrenRefused = true;
  }

  @Override
  public void recordChild(ChildRecord child) {
    if (childrenRefused) {
      refuseBeforeTheTestSees();
      refusedChildren.add(child);
      return;
    }
    children.add(child);
    calls.add(child);
  }

  /** A próxima filha que o workspace excluído não deixou nascer. */
  public ChildRecord nextRefusedChild() {
    return next(refusedChildren);
  }

  public List<ChildRecord> children() {
    return List.copyOf(children);
  }

  /** A conexão do espaço; sem registro, ela não existe. */
  public void connection(ConnectionDocument connection) {
    connections.put(connection.connectionId(), connection);
  }

  public void removeConnection(String connectionId) {
    connections.remove(connectionId);
  }

  @Override
  public ConnectionDocument loadConnection(ConnectionRequest request) {
    connectionReads.add(request);
    return connections.get(request.connectionId());
  }

  public List<ConnectionRequest> connectionReads() {
    return List.copyOf(connectionReads);
  }

  /** O diretório do espaço, com uma resposta por referência, na ordem. */
  public void directory(Resolution... answers) {
    directory = lookup -> new DirectoryResolutions(List.of(answers));
  }

  /** O diretório fora do ar: toda consulta falha. */
  public void directoryFailing() {
    directory = lookup -> {
      throw new IllegalStateException("sem diretório");
    };
  }

  /** O diretório respondido como o teste mandar, a cada consulta. */
  public void directoryAnsweredBy(
      Function<DirectoryLookup, DirectoryResolutions> answer) {
    directory = answer;
  }

  /** Segura a consulta ao diretório até o portão abrir. */
  public void directoryHeldBy(CountDownLatch gate) {
    directory = lookup -> {
      awaitGate(gate);
      return new DirectoryResolutions(List.of());
    };
  }

  /** Espera o workflow perguntar ao diretório. */
  public void awaitDirectoryAsked() {
    awaitGate(directoryAsked);
  }

  /** Cada tentativa de consulta ao diretório, na ordem. */
  public List<DirectoryLookup> directoryLookups() {
    return List.copyOf(directoryLookups);
  }

  @Override
  public DirectoryResolutions resolveCandidates(DirectoryLookup lookup) {
    directoryLookups.add(lookup);
    directoryAsked.countDown();
    return directory.apply(lookup);
  }

  /** Faz o papel de quem guarda as mensagens, a cada espera que abre. */
  public void whenLookingForRetained(Consumer<RetainedLookup> delivery) {
    retained = delivery;
  }

  @Override
  public void deliverRetained(RetainedLookup lookup) {
    retained.accept(lookup);
    concludeThenShow(() -> lookups.add(lookup));
  }

  public RetainedLookup nextLookup() {
    return next(lookups);
  }

  /** A próxima projeção da execução dada, na ordem em que o workflow a pediu. */
  public Projection nextProjectionOf(String runId) {
    return next(queueOf(projectionsByRun, runId));
  }

  /** O próximo estado do motor da execução dada. */
  public EngineResult nextResultOf(String runId) {
    return next(queueOf(resultsByRun, runId));
  }

  private static <T> BlockingQueue<T> queueOf(
      Map<String, BlockingQueue<T>> byRun, String runId) {
    return byRun.computeIfAbsent(runId, key -> new LinkedBlockingQueue<>());
  }

  /** Segura a carga do grafo até {@link #releaseLoads()}. */
  public void holdLoads() {
    loadGate = new CountDownLatch(1);
  }

  public void releaseLoads() {
    loadGate.countDown();
  }

  /**
   * Segura o estado do motor ({@link #applyResult}) até
   * {@link #releaseResults()}, para o teste mandar algo enquanto o workflow
   * espera a atividade.
   */
  public void holdResults() {
    resultGate = new CountDownLatch(1);
  }

  public void releaseResults() {
    resultGate.countDown();
  }

  /**
   * Segura a projeção ({@link #project}) até {@link #releaseProjections()},
   * para o teste mandar algo enquanto o workflow espera a atividade.
   */
  public void holdProjections() {
    projectionHeld = new CountDownLatch(1);
    projectionGate = new CountDownLatch(1);
  }

  /** Espera o workflow chegar à projeção segurada. */
  public void awaitProjectionHeld() {
    awaitGate(projectionHeld);
  }

  public void releaseProjections() {
    projectionGate.countDown();
  }

  private static void awaitGate(CountDownLatch gate) {
    try {
      gate.await(WAIT_SECONDS, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  @Override
  public void project(Projection projection) {
    projectionHeld.countDown();
    awaitGate(projectionGate);
    calls.add(projection);
    concludeThenShow(() -> {
      projections.add(projection);
      queueOf(projectionsByRun, projection.runId()).add(projection);
    });
  }

  @Override
  public void applyResult(EngineResult result) {
    awaitGate(resultGate);
    calls.add(result);
    concludeThenShow(() -> {
      results.add(result);
      queueOf(resultsByRun, result.runId()).add(result);
    });
  }

  /**
   * Conclui a atividade em curso no servidor antes de o teste receber o que
   * ela registrou, como se a projeção só fosse vista depois de o motor
   * registrar a conclusão.
   *
   * <p>
   * WHY: o teste age assim que recebe o item (cancela, pausa, sinaliza). Com
   * a atividade ainda aberta, o cancelamento do workflow pede o cancelamento
   * dela; se ela conclui durante essa tarefa, o servidor real aceita (o evento
   * da conclusão fica no buffer), mas o servidor em memória do Temporal recusa
   * a tarefa com {@code ACTIVITY_UNKNOWN} e o workflow para, o que sob carga
   * fazia os testes falharem por tempo. A atividade que já não existe (o
   * workflow encerrou enquanto ela rodava) não tem o que concluir, e o item
   * segue para o teste como antes.
   *
   * <p>
   * INVARIANT: um item por vez. Concluída a atividade, o workflow já manda a
   * seguinte, que roda em outra thread e poderia chegar ao teste primeiro.
   */
  private void concludeThenShow(Runnable show) {
    showing.lock();
    try {
      concludeInTheServer();
      show.run();
    } finally {
      showing.unlock();
    }
  }

  private void concludeInTheServer() {
    ActivityExecutionContext context = Activity.getExecutionContext();
    context.doNotCompleteOnReturn();
    try {
      completions.complete(context.getTaskToken(), null);
    } catch (ActivityNotExistsException closed) {
      ActivityInfo info = context.getInfo();
      LOG.infof("Atividade sem conclusão: o workflow já encerrou; o item segue"
          + " para o teste workflow=%s atividade=%s", info.getWorkflowId(),
          info.getActivityType());
    }
  }

  /** Recusa a filha antes de o teste agir, pelo mesmo motivo da conclusão. */
  private void refuseBeforeTheTestSees() {
    ActivityExecutionContext context = Activity.getExecutionContext();
    context.doNotCompleteOnReturn();
    completions.completeExceptionally(context.getTaskToken(),
        ApplicationFailure.newNonRetryableFailure("workspace excluído",
            EngineActivities.WORKSPACE_DELETED_FAILURE));
  }

  /**
   * As projeções e os estados do motor, na ordem em que o workflow os mandou,
   * para o teste conferir o que veio antes do quê.
   */
  public List<Object> calls() {
    return List.copyOf(calls);
  }

  @Override
  public void rejectDecision(Rejection rejection) {
    concludeThenShow(() -> rejections.add(rejection));
  }

  @Override
  public void rejectSignal(SignalRejection rejection) {
    concludeThenShow(() -> signalRejections.add(rejection));
  }

  @Override
  public void rejectMessage(MessageRejection rejection) {
    concludeThenShow(() -> messageRejections.add(rejection));
  }

  public MessageRejection nextMessageRejection() {
    return next(messageRejections);
  }

  @Override
  public void rejectResolution(ResolutionRejection rejection) {
    concludeThenShow(() -> resolutionRejections.add(rejection));
  }

  public ResolutionRejection nextResolutionRejection() {
    return next(resolutionRejections);
  }

  @Override
  public void rejectAdHoc(AdHocRejection rejection) {
    concludeThenShow(() -> adHocRejections.add(rejection));
  }

  public AdHocRejection nextAdHocRejection() {
    return next(adHocRejections);
  }

  public List<VersionRequest> loads() {
    return List.copyOf(loads);
  }

  /** Quantas vezes a execução carregou as versões: uma em cada histórico. */
  int loadsOf(String runId) {
    return (int) loads.stream()
        .filter(request -> request.runId().equals(runId)).count();
  }

  public Projection nextProjection() {
    return next(projections);
  }

  public EngineResult nextResult() {
    return next(results);
  }

  public Rejection nextRejection() {
    return next(rejections);
  }

  public SignalRejection nextSignalRejection() {
    return next(signalRejections);
  }

  public boolean noSignalRejectionWaiting() {
    return signalRejections.isEmpty();
  }

  public boolean noProjectionWaiting() {
    return projections.isEmpty();
  }

  private static <T> T next(BlockingQueue<T> queue) {
    try {
      T item = queue.poll(WAIT_SECONDS, TimeUnit.SECONDS);
      assertNotNull(item, "o workflow não chamou a atividade a tempo");
      return item;
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }
}
