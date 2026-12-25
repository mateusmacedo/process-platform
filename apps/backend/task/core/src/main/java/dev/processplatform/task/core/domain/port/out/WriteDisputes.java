package dev.processplatform.task.core.domain.port.out;

import dev.processplatform.task.core.domain.model.WriteDispute;

/**
 * Quem registra a disputa de uma gravação. O núcleo avisa uma vez por comando
 * que precisou repetir a gravação, depois da última tentativa, e nada quando a
 * primeira valeu.
 *
 * <p>
 * WHY: {@link Tasks} a estende, porque cada comando que repete a gravação já
 * recebe as tarefas.
 */
public interface WriteDisputes {

  void disputeEnded(WriteDispute dispute);
}
