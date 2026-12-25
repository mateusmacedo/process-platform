package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.WriteDispute;

/**
 * Quem registra a disputa de uma gravação. O núcleo avisa uma vez por comando
 * que precisou repetir a gravação, depois da última tentativa, e nada quando a
 * primeira valeu.
 *
 * <p>
 * WHY: {@link Boards} e {@link Cards} a estendem, porque cada comando que
 * repete a gravação já recebe um dos dois.
 */
public interface WriteDisputes {

  void disputeEnded(WriteDispute dispute);
}
