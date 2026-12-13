package dev.playground.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * As atividades do workflow em memória: devolvem os documentos dados e
 * guardam, na ordem, o que o workflow mandou projetar.
 */
public final class FakeActivities implements RunActivities {

  private static final long WAIT_SECONDS = 10;

  private final VersionDocuments documents;
  private final List<VersionRequest> loads = new CopyOnWriteArrayList<>();
  private final BlockingQueue<Projection> projections = new LinkedBlockingQueue<>();
  private final BlockingQueue<EngineResult> results = new LinkedBlockingQueue<>();
  private final BlockingQueue<Rejection> rejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<SignalRejection> signalRejections = new LinkedBlockingQueue<>();
  private final BlockingQueue<ResolutionRejection> resolutionRejections = new LinkedBlockingQueue<>();
  private final List<Object> calls = new CopyOnWriteArrayList<>();
  private final Map<String, VersionDocuments> versions = new ConcurrentHashMap<>();
  private final List<ChildRecord> children = new CopyOnWriteArrayList<>();
  private final Map<String, BlockingQueue<Projection>> projectionsByRun = new ConcurrentHashMap<>();
  private final Map<String, BlockingQueue<EngineResult>> resultsByRun = new ConcurrentHashMap<>();
  private final Map<String, CountDownLatch> versionGates = new ConcurrentHashMap<>();
  private volatile CountDownLatch loadGate = new CountDownLatch(0);
  private volatile CountDownLatch resultGate = new CountDownLatch(0);
  private volatile CountDownLatch projectionGate = new CountDownLatch(0);
  private volatile CountDownLatch projectionHeld = new CountDownLatch(0);

  FakeActivities(VersionDocuments documents) {
    this.documents = documents;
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
  public void recordChild(ChildRecord record) {
    children.add(record);
    calls.add(record);
  }

  public List<ChildRecord> children() {
    return List.copyOf(children);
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
    projections.add(projection);
    queueOf(projectionsByRun, projection.runId()).add(projection);
    calls.add(projection);
  }

  @Override
  public void applyResult(EngineResult result) {
    awaitGate(resultGate);
    results.add(result);
    queueOf(resultsByRun, result.runId()).add(result);
    calls.add(result);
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
    rejections.add(rejection);
  }

  @Override
  public void rejectSignal(SignalRejection rejection) {
    signalRejections.add(rejection);
  }

  @Override
  public void rejectResolution(ResolutionRejection rejection) {
    resolutionRejections.add(rejection);
  }

  public ResolutionRejection nextResolutionRejection() {
    return next(resolutionRejections);
  }

  public List<VersionRequest> loads() {
    return List.copyOf(loads);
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
