package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ActivityCategory;
import dev.processplatform.process.core.domain.model.ActivityType;
import dev.processplatform.process.core.domain.model.ConnectionType;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.port.out.ActivityCatalog;

class ActivityTypesTest {

  private final Scenario scenario = new Scenario();

  private static ActivityType request(int version) {
    return new ActivityType("http.request", version, "Requisição HTTP",
        "Chama um endereço.", ActivityCategory.REQUEST, ConnectionType.HTTP,
        "standard", false, 30, 10, new ActivityType.Retry(1, 2.0, 60, 5),
        Map.of("type", "object"), Map.of("type", "object"));
  }

  @Test
  void listsEachVersionOfAnActivityAsItsOwnEntry() {
    ActivityCatalog catalog = () -> List.of(request(1), request(2));

    List<ActivityType> listed = await(new ListActivityTypes(scenario.grants,
        catalog).execute(new ListActivityTypes.Command(WS)));

    assertEquals(List.of("http.request.v1", "http.request.v2"),
        listed.stream().map(ActivityType::key).toList());
  }

  @Test
  void refusesWhoCannotReadProcesses() {
    scenario.grants.allow(WS, ProcessPermission.MANAGE_WORKSPACE);
    ActivityCatalog catalog = () -> List.of(request(1));

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(new ListActivityTypes(scenario.grants, catalog)
            .execute(new ListActivityTypes.Command(WS))));
  }

  @Test
  void refusesAVersionBeforeTheFirst() {
    assertThrows(IllegalArgumentException.class, () -> request(0));
  }

  @Test
  void knowsEachCategoryByItsCode() {
    assertEquals(ActivityCategory.MESSAGE,
        ActivityCategory.of("message").orElseThrow());
    assertTrue(ActivityCategory.of("query").isEmpty());
  }
}
