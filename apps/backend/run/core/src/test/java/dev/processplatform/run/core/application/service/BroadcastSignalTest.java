package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import io.smallrye.mutiny.Uni;

class BroadcastSignalTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");

  private final List<RunId> delivered = new ArrayList<>();
  private final List<SignalBroadcast> broadcasts = new ArrayList<>();

  private BroadcastSignal broadcastTo(List<RunId> hearing,
      SignalDelivery delivery) {
    return new BroadcastSignal(
        (workspace, signal) -> Uni.createFrom().item(hearing), delivery);
  }

  private SignalDelivery recording() {
    return (run, broadcast) -> Uni.createFrom().item(() -> {
      delivered.add(run);
      broadcasts.add(broadcast);
      return null;
    });
  }

  private static BroadcastSignal.Command command(Optional<RunId> source) {
    return new BroadcastSignal.Command(WORKSPACE, source, "parada",
        Map.of("motivo", "chuva"), "evt-1");
  }

  @Test
  void deliversToEveryListenerButTheOneThatThrew() {
    BroadcastSignal useCase = broadcastTo(
        List.of(new RunId("r-1"), new RunId("r-2"), new RunId("r-3")),
        recording());

    int heard = useCase.execute(command(Optional.of(new RunId("r-2"))))
        .await().indefinitely();

    assertEquals(2, heard);
    assertEquals(List.of(new RunId("r-1"), new RunId("r-3")), delivered);
    assertEquals(new SignalBroadcast("evt-1", "parada",
        Map.of("motivo", "chuva")), broadcasts.get(0));
  }

  @Test
  void deliversAnOutsideSignalToAllListeners() {
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-1")),
        recording());

    int heard = useCase.execute(command(Optional.empty())).await()
        .indefinitely();

    assertEquals(1, heard);
  }

  @Test
  void theSignalWithoutListenersIsLost() {
    BroadcastSignal useCase = broadcastTo(List.of(), recording());

    int heard = useCase.execute(command(Optional.empty())).await()
        .indefinitely();

    assertEquals(0, heard);
    assertEquals(List.of(), delivered);
  }

  @Test
  void aFailedDeliveryFailsTheCommandForRedelivery() {
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-1")),
        (run, broadcast) -> Uni.createFrom()
            .failure(new IllegalStateException("motor fora")));

    assertThrows(IllegalStateException.class,
        () -> useCase.execute(command(Optional.empty())).await()
            .indefinitely());
  }
}
