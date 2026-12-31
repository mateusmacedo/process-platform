package dev.processplatform.agent.profiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentCapability;
import dev.processplatform.agent.profiles.domain.model.AgentData;
import dev.processplatform.agent.profiles.domain.model.AgentDataType;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;
import dev.processplatform.agent.profiles.domain.model.AgentReturnReason;
import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;

class ClasspathAgentProfilesTest {

  private static final String FIXTURES = "/catalogs/";

  @Test
  void readsTheCatalogThatTheBuildCopied() {
    AgentProfile triage = new ClasspathAgentProfiles()
        .find("purpose-triage", 1).orElseThrow();

    assertEquals("Triagem de finalidade", triage.title());
    assertEquals(AgentCapability.EXTRACTION, triage.capability());
    assertEquals(List.of("justification"),
        triage.reads().stream().map(AgentData::id).toList());
    assertEquals(List.of("purpose", "evidence"),
        triage.writes().stream().map(AgentData::id).toList());
    assertEquals(Optional.of("justification"),
        triage.writes().get(1).quotedFrom());
    assertEquals(List.of(AgentAction.CONTRIBUTE, AgentAction.REQUEST_REVIEW,
        AgentAction.COMPLETE), triage.actions());
  }

  @Test
  void keepsEveryFieldOfAnEntry() {
    AgentProfile sample = versions().find("sample", 1).orElseThrow();

    assertEquals("Perfil de teste.", sample.description());
    assertEquals("Testar.", sample.objective());
    assertEquals(List.of("Faça."), sample.instructions());
    assertEquals(AgentDataType.TEXT, sample.reads().get(0).type());
    assertEquals(Optional.empty(), sample.reads().get(0).quotedFrom());
    assertEquals(List.of(new AgentReturnReason("unclear", "Sem clareza")),
        sample.returnReasons());
  }

  @Test
  void listsEveryVersionInNameAndVersionOrder() {
    assertEquals(List.of("another.v1", "sample.v1", "sample.v2"),
        versions().all().stream().map(AgentProfile::key).toList());
  }

  @Test
  void findsNeitherAnUnknownProfileNorAnUnknownVersion() {
    assertTrue(versions().find("missing", 1).isEmpty());
    assertTrue(versions().find("sample", 3).isEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"misnamed", "unknown-capability", "unknown-type",
      "unknown-action", "unknown-source", "no-reads", "blank-title", "empty",
      "absent-entry", "nowhere"})
  void refusesABrokenCatalog(String catalog) {
    IllegalStateException refusal = assertThrows(IllegalStateException.class,
        () -> read(catalog));

    assertTrue(refusal.getMessage()
        .startsWith("catálogo de perfis de agente quebrado"));
  }

  @Test
  void refusesAnEntryThatLacksAField() {
    assertThrows(IllegalArgumentException.class, () -> read("no-objective"));
  }

  @Test
  void refusesAnEntryThatIsNotJson(@TempDir Path directory)
      throws IOException {
    Path catalog = Files.createDirectory(directory.resolve("catalog"));
    Files.writeString(catalog.resolve("index.txt"), "sample.v1.json\n");
    Files.writeString(catalog.resolve("sample.v1.json"), "{");

    try (URLClassLoader loader = new URLClassLoader(
        new URL[]{directory.toUri().toURL()}, null)) {
      assertThrows(UncheckedIOException.class,
          () -> new ClasspathAgentProfiles("catalog/",
              loader::getResourceAsStream));
    }
  }

  private static AgentProfiles versions() {
    return read("versions");
  }

  private static AgentProfiles read(String catalog) {
    return new ClasspathAgentProfiles(FIXTURES + catalog + "/");
  }
}
