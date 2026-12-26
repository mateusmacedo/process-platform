package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anEmptyMap;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.adapters.out.rest.AccessClient;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.smallrye.mutiny.Uni;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class SimulationResourceTest extends ResourceTestBase {

  private static final String WITH_FIELDS = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Pedido","fields":[\
      {"id":"f-valor","label":"Valor","type":"number","required":true},\
      {"id":"f-tipo","label":"Tipo","type":"choice","options":["A","B"]}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_RULE = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Cadastro","fields":[\
      {"id":"f-tipo","label":"Tipo","type":"choice","required":true,\
      "options":["PF","PJ"]},\
      {"id":"f-cnpj","label":"CNPJ","type":"text","required":true,\
      "visibleWhen":"formulario.tipo == \\"PJ\\""}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_LIST = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Pedido","fields":[\
      {"id":"f-itens","label":"Itens","type":"list","itemType":"number",\
      "required":true}]}},\
      {"id":"d","type":"decision","position":{"x":0,"y":200},\
      "data":{"label":"Muitos itens?","automatic":true,\
      "defaultBranchId":"no","branches":[\
      {"id":"yes","label":"Sim","condition":"size(etapas.pedido.itens) > 2"},\
      {"id":"no","label":"Não"}]}},\
      {"id":"task-2","type":"task","position":{"x":0,"y":280},\
      "data":{"label":"Conferência","fields":[\
      {"id":"f-altos","label":"Altos","type":"list","itemType":"number",\
      "initial":"etapas.pedido.itens.filter(i, i > 15)"}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":360},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-d","source":"task-1","target":"d",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"d-yes","source":"d","target":"task-2",\
      "sourceHandle":"yes","targetHandle":"in"},\
      {"id":"d-no","source":"d","target":"end",\
      "sourceHandle":"no","targetHandle":"in"},\
      {"id":"task-2-end","source":"task-2","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_LOOP = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"l","type":"loop","position":{"x":0,"y":80},\
      "data":{"label":"Refazer","maxPasses":2}},\
      {"id":"t","type":"task","position":{"x":0,"y":160},\
      "data":{"label":"Conferir"}},\
      {"id":"d","type":"decision","position":{"x":0,"y":240},\
      "data":{"label":"De novo?","defaultBranchId":"done","branches":[\
      {"id":"again","label":"Sim"},{"id":"done","label":"Não"}]}},\
      {"id":"e","type":"end","position":{"x":0,"y":320},\
      "data":{"label":"Fim","outcome":"completed"}},\
      {"id":"x","type":"end","position":{"x":120,"y":320},\
      "data":{"label":"Limite","outcome":"rejected"}}],"edges":[\
      {"id":"start-l","source":"start","target":"l",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"l-t","source":"l","target":"t",\
      "sourceHandle":"next","targetHandle":"in"},\
      {"id":"l-x","source":"l","target":"x",\
      "sourceHandle":"exhausted","targetHandle":"in"},\
      {"id":"t-d","source":"t","target":"d",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"d-again","source":"d","target":"l",\
      "sourceHandle":"again","targetHandle":"in"},\
      {"id":"d-done","source":"d","target":"e",\
      "sourceHandle":"done","targetHandle":"in"}]}}""";

  private static final String WITH_FOR_EACH = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"pedido","type":"task","position":{"x":0,"y":80},\
      "data":{"label":"Pedido","fields":[{"id":"f-itens","label":"Itens",\
      "type":"list","itemType":"text"}]}},\
      {"id":"fe","type":"for-each","position":{"x":0,"y":160},\
      "data":{"label":"Cotar","source":"etapas.pedido.itens",\
      "maxConcurrency":2,"fields":[{"id":"f-nota","label":"Nota",\
      "type":"number"}]}},\
      {"id":"e","type":"end","position":{"x":0,"y":240},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-pedido","source":"start","target":"pedido",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"pedido-fe","source":"pedido","target":"fe",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"fe-e","source":"fe","target":"e",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_GROUP = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Cadastro","fields":[\
      {"id":"f-socios","label":"Sócios","type":"group","required":true,\
      "initial":"entrada.socios",\
      "fields":[{"id":"s-nome","label":"Nome","type":"text",\
      "required":true},{"id":"s-parte","label":"Parte",\
      "type":"number"}]}]}},\
      {"id":"d","type":"decision","position":{"x":0,"y":200},\
      "data":{"label":"Majoritário?","automatic":true,\
      "defaultBranchId":"no","branches":[\
      {"id":"yes","label":"Sim",\
      "condition":"etapas.cadastro.socios.exists(s, s.parte > 50)"},\
      {"id":"no","label":"Não"}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-d","source":"task-1","target":"d",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"d-yes","source":"d","target":"end",\
      "sourceHandle":"yes","targetHandle":"in"},\
      {"id":"d-no","source":"d","target":"end",\
      "sourceHandle":"no","targetHandle":"in"}]}}""";

  private static final String WITH_FILE = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Cadastro","fields":[\
      {"id":"f-contrato","label":"Contrato","type":"file","required":true,\
      "file":{"types":["pdf"],"maxBytes":2000}}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_CLOCK = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"task-1","type":"task","position":{"x":0,"y":120},\
      "data":{"label":"Pedido"}},\
      {"id":"late","type":"exception","parentId":"task-1",\
      "position":{"x":0,"y":160},\
      "data":{"label":"Atrasou","interrupting":true,"eventDefinitions":[\
      {"id":"prazo","type":"timer","timeDuration":"PT2H"}]}},\
      {"id":"end","type":"end","position":{"x":0,"y":280},\
      "data":{"label":"Fim","outcome":"completed"}},\
      {"id":"expired","type":"end","position":{"x":120,"y":280},\
      "data":{"label":"Vencido","outcome":"rejected"}}],"edges":[\
      {"id":"start-task-1","source":"start","target":"task-1",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"task-1-end","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"late-expired","source":"late","target":"expired",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static final String WITH_TERMINATE = """
      {"version":2,"lanes":[],"graph":{"nodes":[\
      {"id":"start","type":"start","position":{"x":0,"y":0},\
      "data":{"label":"Início","trigger":"manual"}},\
      {"id":"both","type":"parallel-split","position":{"x":0,"y":120},\
      "data":{"label":"Em paralelo","branches":[\
      {"id":"b-time","label":"Prazo"},{"id":"b-work","label":"Trabalho"}]}},\
      {"id":"limit","type":"timer","position":{"x":0,"y":240},\
      "data":{"label":"Esperar","eventDefinitions":[\
      {"id":"prazo","type":"timer","timeDuration":"PT2H"}]}},\
      {"id":"stop","type":"end","position":{"x":0,"y":360},\
      "data":{"label":"Encerrar tudo","outcome":"cancelled",\
      "eventDefinitions":[{"id":"fim-tudo","type":"terminate"}]}},\
      {"id":"task-1","type":"task","position":{"x":160,"y":240},\
      "data":{"label":"Pedido"}},\
      {"id":"end","type":"end","position":{"x":160,"y":360},\
      "data":{"label":"Fim","outcome":"completed"}}],"edges":[\
      {"id":"e1","source":"start","target":"both",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"e2","source":"both","target":"limit",\
      "sourceHandle":"b-time","targetHandle":"in"},\
      {"id":"e3","source":"both","target":"task-1",\
      "sourceHandle":"b-work","targetHandle":"in"},\
      {"id":"e4","source":"limit","target":"stop",\
      "sourceHandle":"out","targetHandle":"in"},\
      {"id":"e5","source":"task-1","target":"end",\
      "sourceHandle":"out","targetHandle":"in"}]}}""";

  private static Map<String, Object> pdf(int size) {
    return Map.of("fileId", "f-1", "taskId", "t-1", "name", "contrato.pdf",
        "mediaType", "application/pdf", "size", size);
  }

  private static Map<String, Object> choose(String step, String exit) {
    return Map.of("type", "choose", "step", step, "exits", List.of(exit));
  }

  private static Map<String, Object> request(String document,
      Object input, Object answers) {
    return Map.of("document", ProcessDocuments.toJson(document), "input",
        input, "answers", answers);
  }

  private static Map<String, Object> startingAt(Map<String, Object> start) {
    return Map.of("document", ProcessDocuments.toJson(Documents.VALID),
        "start", start);
  }

  private static Map<String, Object> complete(String step,
      Map<String, Object> values) {
    return Map.of("type", "complete", "step", step, "values", values, "note",
        "ok");
  }

  private ValidatableResponse simulate(String id, Object body) {
    return given().contentType(ContentType.JSON).body(body)
        .post(PROCESSES + "/" + id + "/simulations").then();
  }

  @Test
  void simulatesUpToTheFirstStepThatAsksForAPerson() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(200)
        .body("status", equalTo("running"))
        .body("finished", equalTo(false)).body("applied", equalTo(0))
        .body("trail.type", contains("process-started", "step-opened"))
        .body("trail[1].step", equalTo("task-1"))
        .body("trail[1].kind", equalTo("task"))
        .body("trail[1].waiting", equalTo("person"))
        .body("trail[1].token", notNullValue()).body("open", hasSize(1))
        .body("open[0].step", equalTo("task-1"))
        .body("open[0].state", equalTo("pending"))
        .body("open[0].resolution", equalTo("complete"))
        .body("open[0].fields", empty())
        .body("open[0].times.dueIn", nullValue())
        .body("states.start", equalTo("done"))
        .body("states.'task-1'", equalTo("active"))
        .body("takenExits", hasItem("start:out")).body("issues", empty());
  }

  @Test
  void writesTheAbsentPartsAsNullAndNotAsMissing() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(200).body("$", hasKey("outcome"))
        .body("outcome", nullValue());
  }

  @Test
  void replaysTheAnswersUpToTheEnd() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(),
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("status", equalTo("completed"))
        .body("finished", equalTo(true)).body("applied", equalTo(1))
        .body("outcome.kind", equalTo("completed"))
        .body("outcome.label", equalTo("Concluído"))
        .body("open", empty())
        .body("trail.type", hasItem("step-resolved"))
        .body("trail.type[-1]", equalTo("process-finished"))
        .body("trail.find { it.type == 'step-resolved' }.by",
            equalTo("person"))
        .body("trail.find { it.type == 'step-resolved' }.note",
            equalTo("ok"))
        .body("states.end", equalTo("done"));
  }

  @Test
  void keepsTheRefusedAnswerOutOfTheCountAndReportsItAsAnIssue() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.VALID, Map.of(),
        List.of(complete("task-1", Map.of()), complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(1))
        .body("status", equalTo("completed"))
        .body("issues", hasSize(1))
        .body("issues[0].answer", equalTo(1))
        .body("issues[0].step", equalTo("task-1"))
        .body("issues[0].nodeId", equalTo("task-1"))
        .body("issues[0].code", notNullValue())
        .body("issues[0].message", notNullValue());
  }

  @Test
  void usesTheSamplesAndWritesTheNumbersWithoutTheDecimalPart() {
    String id = createdId("Admissão");
    Map<String, Object> samples = Map.of("task-1",
        Map.of("f-valor", 1500, "f-tipo", "B"));

    simulate(id, request(WITH_FIELDS, samples,
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(1))
        .body("data.'task-1'.values.valor", equalTo(1500))
        .body("data.'task-1'.values.tipo", equalTo("B"))
        .body("data.'task-1'.note", equalTo("ok"))
        .body("issues", empty());
  }

  @Test
  void offersTheFieldsOfTheOpenStep() {
    String id = createdId("Admissão");

    simulate(id, request(WITH_FIELDS, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields.id", contains("f-valor", "f-tipo"))
        .body("open[0].fields[0].type", equalTo("number"))
        .body("open[0].fields[0].required", equalTo(true))
        .body("open[0].fields[0].key", equalTo("valor"))
        .body("open[0].fields[0]", not(hasKey("options")))
        .body("open[0].fields[1].options", contains("A", "B"))
        .body("open[0].initialValues", equalTo(Map.of()));
  }

  @Test
  void offersTheRuleOfAFieldAndChargesItOnlyWhenItIsShown() {
    String id = createdId("Cadastro");
    Map<String, Object> person = Map.of("f-tipo", "PF", "f-cnpj", "sobra");

    simulate(id, request(WITH_RULE, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields[0]", not(hasKey("visibleWhen")))
        .body("open[0].fields[1].visibleWhen",
            equalTo("formulario.tipo == \"PJ\""));
    simulate(id, request(WITH_RULE, Map.of(),
        List.of(complete("task-1", person)))).statusCode(200)
        .body("applied", equalTo(1)).body("issues", empty())
        .body("data.'task-1'.values", equalTo(Map.of("tipo", "PF")));
    simulate(id, request(WITH_RULE, Map.of(),
        List.of(complete("task-1", Map.of("f-tipo", "PJ"))))).statusCode(200)
        .body("applied", equalTo(0))
        .body("issues[0].code", equalTo("missing-fields"));
  }

  @Test
  void decidesAndStartsTheNextStepWithAListAnswer() {
    String id = createdId("Compras");

    simulate(id, request(WITH_LIST, Map.of(), List.of(complete("task-1",
        Map.of("f-itens", List.of(10, 20, 30)))))).statusCode(200)
        .body("applied", equalTo(1)).body("issues", empty())
        .body("data.'task-1'.values.itens", contains(10, 20, 30))
        .body("open[0].step", equalTo("task-2"))
        .body("open[0].fields[0].type", equalTo("list"))
        .body("open[0].fields[0].itemType", equalTo("number"))
        .body("open[0].initialValues.'f-altos'", contains("20", "30"));
  }

  @Test
  void refusesAListAnswerWithAnItemOutsideTheType() {
    String id = createdId("Compras");

    simulate(id, request(WITH_LIST, Map.of(), List.of(complete("task-1",
        Map.of("f-itens", List.of(10, "dez")))))).statusCode(200)
        .body("applied", equalTo(0))
        .body("issues[0].code", equalTo("invalid-fields"))
        .body("issues[0].message",
            equalTo("Corrija o valor dos campos: Itens."));
  }

  @Test
  void showsTheSubfieldsOfAGroupAndTakesItsRows() {
    String id = createdId("Sociedade");

    simulate(id, request(WITH_GROUP, Map.of(), List.of()))
        .statusCode(200).body("open[0].fields[0].type", equalTo("group"))
        .body("open[0].fields[0].fields.key", contains("nome", "parte"))
        .body("open[0].initialValues", anEmptyMap());
    simulate(id, request(WITH_GROUP, Map.of(), List.of(complete("task-1",
        Map.of("f-socios", List.of(Map.of("s-nome", "Ana", "s-parte", 60)))))))
        .statusCode(200).body("applied", equalTo(1))
        .body("data.'task-1'.values.socios[0].nome", equalTo("Ana"))
        .body("data.'task-1'.values.socios[0].parte", equalTo(60))
        .body("takenExits", hasItem("d:yes"));
    simulate(id, request(WITH_GROUP, Map.of(), List.of(complete("task-1",
        Map.of("f-socios", List.of(Map.of("s-parte", 60)))))))
        .statusCode(200).body("applied", equalTo(0))
        .body("issues[0].message", equalTo(
            "Preencha os campos obrigatórios: Sócios, linha 1: Nome."));
  }

  @Test
  void countsThePassesOfTheLoopAndLeavesByTheLimit() {
    String id = createdId("Retrabalho");
    Map<String, Object> redo = choose("d", "again");
    Map<String, Object> check = complete("t", Map.of());

    simulate(id, request(WITH_LOOP, Map.of(), List.of(check, redo)))
        .statusCode(200).body("progress.l.done", equalTo(2))
        .body("progress.l.total", equalTo(2))
        .body("trail.findAll { it.type == 'loop-passed' }.pass",
            contains(1, 2))
        .body("open[0].step", equalTo("t"));
    simulate(id, request(WITH_LOOP, Map.of(),
        List.of(check, redo, check, redo))).statusCode(200)
        .body("status", equalTo("completed"))
        .body("outcome.kind", equalTo("rejected"))
        .body("trail.findAll { it.type == 'loop-passed' }.exhausted",
            contains(false, false, true))
        .body("progress", equalTo(Map.of()));
  }

  @Test
  void opensTheItemsOfAForEachUpToTheLimitAndAlignsTheResult() {
    String id = createdId("Cotações");
    Map<String, Object> ordered = complete("pedido",
        Map.of("f-itens", List.of("a", "b", "c")));

    simulate(id, request(WITH_FOR_EACH, Map.of(), List.of(ordered)))
        .statusCode(200).body("open.step", contains("fe", "fe"))
        .body("open.item.index", contains(0, 1))
        .body("open.item.value", contains("a", "b"))
        .body("progress.fe.done", equalTo(0))
        .body("progress.fe.total", equalTo(3));
    simulate(id, request(WITH_FOR_EACH, Map.of(), List.of(ordered,
        complete("fe", Map.of("f-nota", 10)), complete("fe", Map.of()),
        complete("fe", Map.of("f-nota", 30))))).statusCode(200)
        .body("status", equalTo("completed"))
        .body("data.fe.values.nota", contains(10, null, 30))
        .body("progress", equalTo(Map.of()));
  }

  @Test
  void reportsTheRefusalOfTheFieldsAsAnIssueOfTheAnswer() {
    String id = createdId("Admissão");

    simulate(id, request(WITH_FIELDS, Map.of(),
        List.of(complete("task-1", Map.of()))))
        .statusCode(200).body("applied", equalTo(0))
        .body("status", equalTo("running"))
        .body("issues[0].code", equalTo("missing-fields"))
        .body("issues[0].answer", equalTo(0))
        .body("issues[0].message", equalTo(
            "Preencha os campos obrigatórios: Valor."));
  }

  @Test
  void reportsTheDrawingThatDoesNotStartWithoutFailing() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.INVALID, Map.of(), List.of()))
        .statusCode(200).body("status", equalTo("not-started"))
        .body("finished", equalTo(false)).body("trail", empty())
        .body("open", empty()).body("issues[0].code", equalTo("missing-start"))
        .body("issues[0].step", nullValue())
        .body("issues[0].answer", nullValue());
  }

  @Test
  void acceptsARequestWithOnlyTheDocument() {
    String id = createdId("Admissão");

    simulate(id, Map.of("document", ProcessDocuments.toJson(Documents.VALID)))
        .statusCode(200).body("status", equalTo("running"));
  }

  @Test
  void startsFromTheStartThatThePersonChose() {
    String id = createdId("Admissão");

    simulate(id, startingAt(Map.of("nodeId", "start"))).statusCode(200)
        .body("status", equalTo("running"))
        .body("trail[0].type", equalTo("process-started"))
        .body("trail[0].step", equalTo("start"));
  }

  @Test
  void saysThatTheChosenStartDoesNotWaitForTheEvent() {
    String id = createdId("Admissão");

    simulate(id,
        startingAt(Map.of("nodeId", "start", "definitionId", "nada")))
        .statusCode(200).body("status", equalTo("not-started"))
        .body("issues[0].code", equalTo("unknown-start-event"));
  }

  @Test
  void refusesAStartWithoutTheBlock() {
    String id = createdId("Admissão");

    simulate(id, startingAt(Map.of())).statusCode(400).body("error.message",
        equalTo(
            "O pedido de simulação não tem o formato esperado em start.nodeId."));
  }

  @Test
  void doesNotSaveAnythingInTheProcess() {
    String id = createdId("Admissão");

    simulate(id, request(Documents.RENAMED, Map.of(),
        List.of(complete("task-1", Map.of())))).statusCode(200);

    given().get(PROCESSES + "/" + id + "/draft").then().statusCode(200)
        .body("revision.number", equalTo(1));
  }

  @Test
  void refusesARequestThatIsNotShapedAsExpected() {
    String id = createdId("Admissão");

    simulate(id, Map.of("document", "texto")).statusCode(400);
    simulate(id, Map.of("other", 1)).statusCode(400);
    simulate(id, request(Documents.VALID, List.of(), List.of()))
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    simulate(id, request(Documents.VALID, Map.of(), Map.of()))
        .statusCode(400).body("error.code", equalTo("invalid_input"));
    simulate(id, request(Documents.VALID, Map.of(),
        List.of(Map.of("type", "cancel", "step", "task-1"))))
        .statusCode(400).body("error.code", equalTo("invalid_input"))
        .body("error.message", equalTo(
            "O pedido de simulação não tem o formato esperado em answers[0].type."));
  }

  @Test
  void answersForbiddenWithoutThePermissionToRead() {
    String id = createdId("Admissão");
    grant(List.of("processes:create", "processes:update"));

    simulate(id, request(Documents.VALID, Map.of(), List.of()))
        .statusCode(403).body("error.code", equalTo("forbidden"));
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    simulate("p-9", request(Documents.VALID, Map.of(), List.of()))
        .statusCode(404).body("error.code", equalTo("not_found"));
  }

  @Test
  void answersNotFoundForAProcessOfAnotherWorkspace() {
    String id = createdId("Admissão");
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana",
            List.of(new AccessClient.JoinedWorkspace("w-1", ALL),
                new AccessClient.JoinedWorkspace("w-2", ALL)))));

    given().contentType(ContentType.JSON)
        .body(request(Documents.VALID, Map.of(), List.of()))
        .post("/v1/workspaces/w-2/processes/" + id + "/simulations").then()
        .statusCode(404);
  }

  @Test
  void showsWhatAFileFieldAcceptsAndTakesItsReference() {
    String id = createdId("Contrato");

    simulate(id, request(WITH_FILE, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields[0].type", equalTo("file"))
        .body("open[0].fields[0].file.types", contains("pdf"))
        .body("open[0].fields[0].file.maxBytes", equalTo(2000));
    simulate(id, request(WITH_FILE, Map.of(),
        List.of(complete("task-1", Map.of("f-contrato", pdf(1500))))))
        .statusCode(200).body("status", equalTo("completed"))
        .body("data.'task-1'.values.contrato.name", equalTo("contrato.pdf"))
        .body("data.'task-1'.values.contrato.size", equalTo(1500));
    simulate(id, request(WITH_FILE, Map.of(),
        List.of(complete("task-1", Map.of("f-contrato", pdf(2001))))))
        .statusCode(200).body("applied", equalTo(0));
  }

  @Test
  void marksTheFieldThatTheSimulationDoesNotCheck() {
    String id = createdId("Cadastro conferido");
    String checked = WITH_FILE.replace("\"type\":\"file\"",
        "\"type\":\"text\",\"check\":{\"connectionId\":\"c-1\","
            + "\"path\":\"/cnpj/{valor}\",\"message\":\"Recusado\"}");

    simulate(id, request(checked, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields[0].unchecked", equalTo(true));
    simulate(id, request(WITH_FILE, Map.of(), List.of())).statusCode(200)
        .body("open[0].fields[0].unchecked", nullValue());
  }

  @Test
  void showsTheClockOfABoundaryAndFiresItOnlyByTheDeadline() {
    String id = createdId("Pedido com prazo");

    simulate(id, request(WITH_CLOCK, Map.of(), List.of())).statusCode(200)
        .body("trail.type", hasItem("boundary-timer-armed"))
        .body("open[0].boundaryTimers.id", contains("late"))
        .body("open[0].boundaryTimers[0].interrupting", equalTo(true))
        .body("open[0].boundaryTimers[0].timeDuration", equalTo("PT2H"))
        .body("open[0].boundaryTimers[0].timeDate", nullValue());
    simulate(id, request(WITH_CLOCK, Map.of(),
        List.of(Map.of("type", "raise", "step", "task-1", "exception",
            "late"))))
        .statusCode(200).body("applied", equalTo(0))
        .body("issues[0].code", equalTo("by-clock-only"));
    simulate(id, request(WITH_CLOCK, Map.of(),
        List.of(Map.of("type", "deadline", "step", "task-1", "exception",
            "late"))))
        .statusCode(200)
        .body("status", equalTo("completed"))
        .body("outcome.kind", equalTo("rejected"))
        .body("trail.find { it.type == 'boundary-triggered' }.trigger",
            equalTo("timer"));
  }

  @Test
  void passesOneOccurrenceOfTheCycleAtATimeAndSaysItsNumber() {
    String id = createdId("Pedido com aviso");
    String repeating = WITH_CLOCK
        .replace("\"interrupting\":true", "\"interrupting\":false")
        .replace("\"timeDuration\":\"PT2H\"", "\"timeCycle\":\"R2/PT2H\"");
    Map<String, Object> due = Map.of("type", "deadline", "step", "task-1",
        "exception", "late");

    simulate(id, request(repeating, Map.of(), List.of())).statusCode(200)
        .body("open[0].boundaryTimers[0].timeCycle", equalTo("R2/PT2H"))
        .body("open[0].boundaryTimers[0].occurrence", equalTo(1));
    simulate(id, request(repeating, Map.of(), List.of(due))).statusCode(200)
        .body("trail.find { it.type == 'boundary-triggered' }.occurrence",
            equalTo(1))
        .body("open[0].step", equalTo("task-1"))
        .body("open[0].boundaryTimers[0].occurrence", equalTo(2));
    simulate(id, request(repeating, Map.of(), List.of(due, due, due)))
        .statusCode(200).body("applied", equalTo(2))
        .body("open[0].boundaryTimers", empty())
        .body("issues[0].code", equalTo("timer-not-armed"));
  }

  @Test
  void showsTheTimeOfTheFlowAndWhatTheTerminateEndCloses() {
    String id = createdId("Pedido com limite");
    Map<String, Object> due = Map.of("type", "deadline", "step", "limit");

    simulate(id, request(WITH_TERMINATE, Map.of(), List.of())).statusCode(200)
        .body("open.step", contains("limit", "task-1"))
        .body("open[0].waiting", equalTo("time"))
        .body("open[0].times.timer.timeDuration", equalTo("PT2H"))
        .body("open[0].times.duration", nullValue())
        .body("open[1].times.timer", nullValue());
    simulate(id, request(WITH_TERMINATE, Map.of(), List.of(due)))
        .statusCode(200).body("status", equalTo("completed"))
        .body("outcome.kind", equalTo("cancelled")).body("open", empty())
        .body("trail.find { it.type == 'scope-terminated' }.step",
            equalTo("stop"))
        .body("trail.find { it.type == 'scope-terminated' }.scope",
            nullValue())
        .body("trail.find { it.type == 'scope-terminated' }.cancelledSteps",
            equalTo(1));
  }
}
