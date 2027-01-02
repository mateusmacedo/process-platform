package dev.processplatform.assistance.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

@QuarkusTest
@TestProfile(ExplanationOwnersTestBase.RealOwners.class)
class ActivityCatalogAdapterTest extends ExplanationOwnersTestBase {

  private static final String CATALOG_PATH = "/process/v1/workspaces/w-1/activity-types";
  private static final String CATALOG = """
      {"items":[
        {"name":"sala.reservar","version":2,"title":"Reservar sala",
         "description":"Reserva uma sala","connection":"agenda",
         "input":{"type":"object","required":["assunto"],"properties":{
           "assunto":{"type":"string","title":"Assunto"},
           "pessoas":{"type":"integer","title":"Pessoas"},
           "dia":{"type":"string","format":"date"},
           "video":{"type":"boolean","description":"Com chamada"},
           "andar":{"type":"string","enum":["1","2"]},
           "itens":{"type":"array"}}}},
        {"name":"servico.chamar","version":1,"title":"Chamar serviço",
         "contract":"openapi","input":{"type":"object"}}]}""";

  @Test
  void keepsOfEachActivityOnlyWhatTheProposalUses() {
    answers(CATALOG_PATH, CATALOG);

    String id = ask("catalogo-1").then().statusCode(202).extract()
        .path("id");

    List<CatalogActivity> kept = store.data()
        .stored(Scenario.WORKSPACE, new SuggestionId(id)).material()
        .activities();
    assertEquals(List.of(
        new CatalogActivity("sala.reservar.v2", "Reservar sala",
            "Reserva uma sala", false,
            List.of(input("assunto", "Assunto", "", "text", true),
                input("pessoas", "Pessoas", "", "number", false),
                input("dia", "dia", "", "date", false),
                input("video", "video", "Com chamada", "checkbox", false),
                new CatalogActivity.Input("andar", "andar", "", "choice",
                    false, List.of("1", "2")),
                input("itens", "itens", "", CatalogActivity.STRUCTURED,
                    false))),
        new CatalogActivity("servico.chamar.v1", "Chamar serviço", "", true,
            List.of())),
        kept);
    assertEquals(1, receivedAt(CATALOG_PATH).size());
    assertEveryCallCarriesTheCaller();
  }

  @ParameterizedTest
  @CsvSource({"403, 403, 1", "500, 503, 1", "503, 503, 2"})
  void refusesTheRequestWhenTheCatalogIsNotRead(int owner, int answered,
      int calls) {
    refuses(CATALOG_PATH, owner);

    ask("catalogo-" + owner).then().statusCode(answered);

    assertEquals(calls, receivedAt(CATALOG_PATH).size());
  }

  private static CatalogActivity.Input input(String key, String title,
      String description, String type, boolean required) {
    return new CatalogActivity.Input(key, title, description, type, required,
        List.of());
  }

  private static Response ask(String key) {
    Map<String, Object> body = new HashMap<>(request("Reserve a sala"));
    body.put("intent", "changeProcess");
    body.remove("selection");
    return given().header("Authorization", "Bearer " + token())
        .header("X-Request-Id", REQUEST_ID).header("Idempotency-Key", key)
        .contentType(ContentType.JSON).body(body).post(SUGGESTIONS);
  }
}
