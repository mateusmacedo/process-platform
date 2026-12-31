package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.PersonId;
import io.smallrye.mutiny.Uni;

class AgentOperatorsTest {

  private final AgentFixture agents = new AgentFixture();

  @Test
  void startsOffAndUnsaved() {
    assertEquals(AgentOperators.neverSaved(),
        await(agents.viewOperators.execute(actor(BIA), ID)));
  }

  @Test
  void switchesOnAndOffKeepingTheAgents() {
    agents.created("Triador", BIA);

    AgentOperators on = await(switching(ANA, true, 0));
    AgentOperators off = await(switching(ANA, false, on.version()));

    assertEquals(new AgentOperators(true, 1), on);
    assertEquals(new AgentOperators(false, 2), off);
    assertEquals(1, await(agents.list.execute(actor(ANA), ID)).size());
  }

  @Test
  void registersAnAgentWhileTheSwitchIsOff() {
    assertEquals("Triador", agents.created("Triador", BIA).name());
  }

  @Test
  void refusesAStaleRevision() {
    await(switching(ANA, true, 0));

    assertFails(Code.PRECONDITION_FAILED, switching(ANA, false, 0));
  }

  @Test
  void refusesWhoDoesNotAdministerTheWorkspace() {
    assertFails(Code.FORBIDDEN, switching(BIA, true, 0));
  }

  @Test
  void repeatsTheFirstAnswerForTheSameKey() {
    SwitchAgentOperators.Command command = command(ANA, true, 0);
    CommandKey key = fresh();

    await(agents.switchOperators.execute(command, key));
    Replayable<AgentOperators> second = await(
        agents.switchOperators.execute(command, key));

    assertTrue(second.replayed());
    assertEquals(new AgentOperators(true, 1), second.value());
  }

  private Uni<AgentOperators> switching(PersonId author, boolean enabled,
      long revision) {
    return once(agents.switchOperators
        .execute(command(author, enabled, revision), fresh()));
  }

  private static SwitchAgentOperators.Command command(PersonId author,
      boolean enabled, long revision) {
    return new SwitchAgentOperators.Command(actor(author), ID, enabled,
        new ExpectedRevision(revision));
  }
}
