package dev.processplatform.run.worker.config;

/**
 * Ordem dos observadores da partida e da parada (o menor vem antes). Na
 * partida, o motor sobe antes da fila e da agenda do reconciliador; na
 * parada, depois da prontidão (1, no {@code WorkerLifecycle}), a agenda deixa
 * de ser registrada, e a fila drena antes do motor, que as entregas dela
 * ainda usam.
 */
public final class LifecycleOrder {

  public static final int ENGINE_START = 10;
  public static final int INBOX_START = 20;
  public static final int RECONCILER_START = 30;
  public static final int RECONCILER_STOP = 5;
  public static final int INBOX_STOP = 10;
  public static final int ENGINE_STOP = 20;

  private LifecycleOrder() {
  }
}
