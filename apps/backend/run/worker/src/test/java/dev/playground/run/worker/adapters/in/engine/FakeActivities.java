package dev.playground.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.concurrent.BlockingQueue;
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
  private volatile CountDownLatch loadGate = new CountDownLatch(0);
  private volatile CountDownLatch resultGate = new CountDownLatch(0);

  FakeActivities(VersionDocuments documents) {
    this.documents = documents;
  }

  @Override
  public VersionDocuments loadVersions(VersionRequest request) {
    loads.add(request);
    awaitGate(loadGate);
    return documents;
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
    projections.add(projection);
  }

  @Override
  public void applyResult(EngineResult result) {
    awaitGate(resultGate);
    results.add(result);
  }

  @Override
  public void rejectDecision(Rejection rejection) {
    rejections.add(rejection);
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
