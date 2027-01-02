package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.AgentFixture.creation;
import static dev.processplatform.access.core.application.service.AgentFixture.registration;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.AgentStatus;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.ModelProvider;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.agent.profiles.domain.model.AgentAction;
import io.smallrye.mutiny.Uni;

class AgentRegistrationTest {

  private final AgentFixture agents = new AgentFixture();

  @Test
  void registersAnActiveAgentWithTheScopeInTheOrderOfTheProfile() {
    AgentRegistration asked = new AgentRegistration(" Triador ", BIA,
        SampleProfiles.NAME, 1, "openai", List.of("note", "reason"),
        List.of("evidence", "purpose"), List.of("complete", "contribute"));

    Agent agent = await(agents.creating(ANA, asked));

    assertEquals("Triador", agent.name());
    assertEquals(AgentStatus.ACTIVE, agent.status());
    assertEquals(ModelProvider.OPENAI, agent.provider());
    assertEquals("Triagem", agent.profile().title());
    assertEquals(List.of("reason", "note"), agent.reads());
    assertEquals(List.of("purpose", "evidence"), agent.writes());
    assertEquals(List.of(AgentAction.CONTRIBUTE, AgentAction.COMPLETE),
        agent.actions());
    assertEquals(1, agent.version());
  }

  @Test
  void marksTheSupervisorInTheSameWrite() {
    agents.created("Triador", BIA);

    assertNotNull(await(agents.legal.memberships.find(ID, BIA))
        .supervisionMark());
  }

  @Test
  void repeatsTheFirstAnswerForTheSameKey() {
    CommandKey key = fresh();
    CreateAgent.Command command = creation(ANA, registration("Triador", BIA));

    Replayable<SupervisedAgent> first = await(
        agents.create.execute(command, key));
    Replayable<SupervisedAgent> second = await(
        agents.create.execute(command, key));

    assertTrue(second.replayed());
    assertEquals(first.value(), second.value());
  }

  @Test
  void refusesWhoDoesNotAdministerTheWorkspace() {
    assertEquals(Code.FORBIDDEN, failureOf(
        agents.creating(BIA, registration("Triador", BIA))).code());
  }

  @Test
  void refusesASupervisorWhoIsNotAMember() {
    refusesField("supervisorId",
        agents.creating(ANA, registration("Triador", CAIO)));
  }

  @Test
  void refusesAnUnknownPersonAsSupervisor() {
    refusesField("supervisorId", agents.creating(ANA,
        registration("Triador", new PersonId("p-nobody"))));
  }

  @Test
  void refusesASupervisorWithAPendingInvitation() {
    await(agents.legal.memberships.save(Membership.invite(ID, CAIO,
        Set.of(READER), Instant.EPOCH)));

    refusesField("supervisorId",
        agents.creating(ANA, registration("Triador", CAIO)));
  }

  @Test
  void refusesASupervisorWithADeactivatedAccount() {
    await(agents.legal.people.changeActive(BIA, false));

    refusesField("supervisorId",
        agents.creating(ANA, registration("Triador", BIA)));
  }

  static Stream<Arguments> refusedRegistrations() {
    return Stream.of(
        refused("profile", "missing", 1, "anthropic", List.of("reason"),
            List.of("purpose"), List.of("contribute")),
        refused("profile", SampleProfiles.NAME, 2, "anthropic",
            List.of("reason"), List.of("purpose"), List.of("contribute")),
        refused("provider", SampleProfiles.NAME, 1, "local",
            List.of("reason"), List.of("purpose"), List.of("contribute")),
        refused("reads", SampleProfiles.NAME, 1, "anthropic", List.of(),
            List.of("purpose"), List.of("contribute")),
        refused("reads", SampleProfiles.NAME, 1, "anthropic",
            List.of("reason", "reason"), List.of("purpose"),
            List.of("contribute")),
        refused("reads", SampleProfiles.NAME, 1, "anthropic",
            List.of("salary"), List.of("purpose"), List.of("contribute")),
        refused("writes", SampleProfiles.NAME, 1, "anthropic",
            List.of("reason"), List.of(), List.of("contribute")),
        refused("writes", SampleProfiles.NAME, 1, "anthropic",
            List.of("reason"), List.of("reason"), List.of("contribute")),
        refused("writes", SampleProfiles.NAME, 1, "anthropic",
            List.of("note"), List.of("evidence"), List.of("contribute")),
        refused("actions", SampleProfiles.NAME, 1, "anthropic",
            List.of("reason"), List.of("purpose"), List.of()),
        refused("actions", SampleProfiles.NAME, 1, "anthropic",
            List.of("reason"), List.of("purpose"),
            List.of("request_review")));
  }

  @ParameterizedTest
  @MethodSource("refusedRegistrations")
  void namesTheRefusedField(String field, AgentRegistration asked) {
    refusesField(field, agents.creating(ANA, asked));
    assertEquals(List.of(), await(agents.list.execute(
        LegalWorkspace.actor(ANA), ID)));
  }

  @Test
  void refusesABlankName() {
    assertEquals(Code.INVALID_INPUT, failureOf(
        agents.creating(ANA, registration("  ", BIA))).code());
  }

  @Test
  void refusesTheNameOfAnotherAgentIgnoringCase() {
    agents.created("Triador", BIA);

    assertEquals(Code.AGENT_NAME_TAKEN, failureOf(
        agents.creating(ANA, registration("TRIADOR", BIA))).code());
  }

  private static Arguments refused(String field, String profile, int version,
      String provider, List<String> reads, List<String> writes,
      List<String> actions) {
    return Arguments.of(field, new AgentRegistration("Triador", BIA, profile,
        version, provider, reads, writes, actions));
  }

  private static void refusesField(String field, Uni<?> uni) {
    AccessError refusal = failureOf(uni);

    assertEquals(Code.INVALID_INPUT, refusal.code());
    assertEquals(Optional.of(field), refusal.field());
  }
}
