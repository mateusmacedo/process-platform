package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.ParticipantProcess;

class GraphDocumentCollaborationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String COLLABORATION = "/declarations/collaboration";

  private static final String DOCUMENT = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[],
        "collaboration":{
         "id":"col-compra","name":"Compra com o fornecedor",
         "documentation":[{"text":"Quem participa da compra"}],
         "extensionElements":{"area":"compras"},
         "participants":[
          {"id":"p-loja","name":"Loja","processRef":{"self":true}},
          {"id":"p-fornecedor","name":"Fornecedor","outlined":false,
           "partnerEntityRefs":["pe-acme","pe-beta"],
           "partnerRoleRefs":["pr-fornecedor"],
           "documentation":[{"text":"Quem vende",
            "textFormat":"text/markdown"}],
           "extensionElements":{"nota":{"minima":7}}},
          {"id":"p-entrega",
           "processRef":{"definitionId":"process-7","name":"Entregar",
            "version":2}}],
         "messageFlows":[
          {"id":"mf-pedido","name":"Pedido",
           "sourceRef":{"participantRef":"p-loja",
            "elementRef":"compra/enviar"},
           "targetRef":{"participantRef":"p-fornecedor"},
           "documentation":[{"text":"O pedido fechado"}],
           "extensionElements":{"canal":"edi"}},
          {"id":"mf-aviso",
           "sourceRef":{"participantRef":"p-fornecedor"},
           "targetRef":{"participantRef":"p-loja","elementRef":"inicio"}}]}},
       "graph":{"nodes":[],"edges":[]}}
      """;

  private static final String ONLY_PARTICIPANTS = """
      {"version":2,"lanes":[],
       "declarations":{
        "typeLanguage":"https://json-schema.org/draft/2020-12/schema",
        "itemDefinitions":[],
        "errors":[],
        "eventDefinitions":[],
        "collaboration":{"id":"col",
         "participants":[{"id":"p","processRef":{"self":true}}]}},
       "graph":{"nodes":[],"edges":[]}}
      """;

  private static Collaboration read(String document) throws Exception {
    return GraphDocument.read(JSON.readTree(document)).graph().declarations()
        .collaboration().orElseThrow();
  }

  /** O documento com {@code value} no membro {@code name} do objeto. */
  private static JsonNode with(String pointer, String name, String value)
      throws Exception {
    JsonNode document = JSON.readTree(DOCUMENT);
    ((ObjectNode) document.at(COLLABORATION + pointer)).set(name,
        JSON.readTree(value));
    return document;
  }

  private static String refusalOf(JsonNode document) {
    return assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(document)).getMessage();
  }

  private static String refusalAt(String path) {
    return "O documento do processo não tem o formato esperado em "
        + "declarations.collaboration" + path + ".";
  }

  @Test
  void readsTheParticipantsAndTheirProcesses() throws Exception {
    Collaboration collaboration = read(DOCUMENT);

    assertEquals("col-compra", collaboration.id());
    assertEquals("Compra com o fornecedor", collaboration.name());
    assertEquals(
        List.of(new Documentation("Quem participa da compra", null)),
        collaboration.documentation());
    assertEquals(Map.of("area", "compras"),
        collaboration.extensionElements());
    assertEquals(
        Participant.of("p-loja", "Loja", new ParticipantProcess.Self()),
        collaboration.participants().get(0));
    assertEquals(
        new Participant("p-fornecedor", "Fornecedor", null, false,
            List.of("pe-acme", "pe-beta"), List.of("pr-fornecedor"),
            List.of(new Documentation("Quem vende", "text/markdown")),
            Map.of("nota", Map.of("minima", 7))),
        collaboration.participants().get(1));
    assertEquals(
        Participant.of("p-entrega", null,
            new ParticipantProcess.PublishedVersion("process-7", "Entregar",
                2)),
        collaboration.participants().get(2));
  }

  @Test
  void readsTheMessageFlowsAndTheirEnds() throws Exception {
    Collaboration collaboration = read(DOCUMENT);

    assertEquals(
        List.of(
            new MessageFlow("mf-pedido", "Pedido",
                new MessageFlow.End("p-loja", "compra/enviar"),
                MessageFlow.End.ofPool("p-fornecedor"),
                List.of(new Documentation("O pedido fechado", null)),
                Map.of("canal", "edi")),
            MessageFlow.of("mf-aviso", null,
                MessageFlow.End.ofPool("p-fornecedor"),
                new MessageFlow.End("p-loja", "inicio"))),
        collaboration.messageFlows());
  }

  @Test
  void writesTheSameCollaborationBack() throws Exception {
    for (String text : List.of(DOCUMENT, ONLY_PARTICIPANTS)) {
      JsonNode original = JSON.readTree(text);
      GraphDocument document = GraphDocument.read(original);

      assertEquals(original, document.toJson(document.graph()));
    }
  }

  @Test
  void keepsTheMemberOfAProcessThatOnlyDeclaresParticipants()
      throws Exception {
    GraphDocument document = GraphDocument
        .read(JSON.readTree(ONLY_PARTICIPANTS));

    ObjectNode created = GraphDocument.newDocument(document.graph());

    assertEquals(JSON.readTree(ONLY_PARTICIPANTS), created);
    assertEquals(document.graph(), GraphDocument.read(created).graph());
  }

  @Test
  void writesNoCollaborationForAProcessWithoutIt() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Declarations declared = document.graph().declarations();

    ObjectNode emptied = document.toJson(
        document.graph().withDeclarations(Declarations.empty()));
    ObjectNode renamed = GraphDocument.newDocument(document.graph()
        .withDeclarations(declared.withCollaboration(new Collaboration("c",
            "Só o nome", List.of(), List.of(), List.of(), Map.of()))));

    assertFalse(emptied.has("declarations"));
    assertEquals(JSON.readTree("{\"id\":\"c\",\"name\":\"Só o nome\"}"),
        renamed.at(COLLABORATION));
  }

  /** As outras definições ficam, e só o membro da colaboração sai. */
  @Test
  void removesOnlyTheCollaborationThatLeftTheModel() throws Exception {
    JsonNode source = JSON.readTree(DOCUMENT);
    ((ObjectNode) source.get("declarations")).set("errors",
        JSON.readTree("[{\"id\":\"e\",\"name\":\"Erro\"}]"));
    GraphDocument document = GraphDocument.read(source);
    Declarations errors = new Declarations(List.of(),
        document.graph().declarations().errors(), List.of());

    JsonNode written = document
        .toJson(document.graph().withDeclarations(errors));

    assertTrue(written.at("/declarations/errors/0").isObject());
    assertFalse(written.get("declarations").has("collaboration"));
  }

  @Test
  void updatesTheElementsFoundByTheirIds() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Participant blackBox = Participant.of("p-loja", null, null);
    MessageFlow moved = MessageFlow.of("mf-pedido", null,
        MessageFlow.End.ofPool("p-loja"),
        MessageFlow.End.ofPool("p-fornecedor"));

    JsonNode written = document.toJson(document.graph().withDeclarations(
        document.graph().declarations().withCollaboration(Collaboration
            .of("col-compra", List.of(blackBox), List.of(moved)))));

    assertEquals(JSON.readTree("""
        {"id":"col-compra",
         "participants":[{"id":"p-loja"}],
         "messageFlows":[{"id":"mf-pedido",
          "sourceRef":{"participantRef":"p-loja"},
          "targetRef":{"participantRef":"p-fornecedor"}}]}
        """), written.at(COLLABORATION));
  }

  @Test
  void clearsTheListsTheDocumentAlreadyBrought() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Participant alone = Participant.of("p-fornecedor", "Fornecedor", null);

    JsonNode written = document.toJson(document.graph().withDeclarations(
        document.graph().declarations().withCollaboration(
            Collaboration.of("col-compra", List.of(alone), List.of()))));

    assertEquals(JSON.readTree("""
        {"id":"p-fornecedor","name":"Fornecedor",
         "partnerEntityRefs":[],"partnerRoleRefs":[]}
        """), written.at(COLLABORATION + "/participants/0"));
    assertEquals(JSON.readTree("[]"),
        written.at(COLLABORATION + "/messageFlows"));
  }

  @Test
  void aCollaborationWithOnlyItsIdCountsAsNone() throws Exception {
    JsonNode document = JSON.readTree("""
        {"version":2,"lanes":[],
         "declarations":{"collaboration":{"id":"col"}},
         "graph":{"nodes":[],"edges":[]}}
        """);

    assertEquals(Optional.empty(), GraphDocument.read(document).graph()
        .declarations().collaboration());
    assertTrue(GraphDocument.read(document).graph().declarations().isEmpty());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "/                          | isClosed                | false",
      "/                          | correlationKeys         | []",
      "/                          | participantAssociations | []",
      "/                          | messageFlowAssociations | []",
      "/participants/1            | interfaceRefs           | []",
      "/participants/1            | endPointRefs            | []",
      "/participants/1            | participantMultiplicity | {}",
      "/participants/2/processRef | tenant                  | \"x\"",
      "/messageFlows/0            | messageRef              | \"msg\"",
      "/messageFlows/0/sourceRef  | id                      | \"x\""})
  void refusesAnUnknownMemberWithItsPath(String pointer, String name,
      String value) throws Exception {
    String at = "/".equals(pointer) ? "" : pointer;
    String path = at.replaceAll("/(\\d+)", "[$1]").replace('/', '.');

    assertEquals(refusalAt(path + "." + name),
        refusalOf(with(at, name, value)));
  }

  @Test
  void refusesAProcessThatIsBothItselfAndAnother() throws Exception {
    assertEquals(refusalAt(".participants[0].processRef.version"),
        refusalOf(with("/participants/0/processRef", "version", "2")));
    assertEquals(refusalAt(".participants[0].processRef.self"),
        refusalOf(with("/participants/0/processRef", "self", "false")));
    assertEquals(refusalAt(".participants[0].processRef"),
        refusalOf(with("/participants/0", "processRef", "\"process-7\"")));
  }

  @Test
  void refusesAFlowWithoutAnEnd() throws Exception {
    assertEquals(refusalAt(".messageFlows[0].targetRef"),
        refusalOf(with("/messageFlows/0", "targetRef", "null")));
    assertEquals(refusalAt(".messageFlows[0].targetRef.participantRef"),
        refusalOf(with("/messageFlows/0", "targetRef", "{}")));
  }

  @Test
  void refusesMembersOfAnotherType() throws Exception {
    assertEquals(refusalAt(".participants"),
        refusalOf(with("", "participants", "{}")));
    assertEquals(refusalAt(".messageFlows"),
        refusalOf(with("", "messageFlows", "{}")));
    assertEquals(refusalAt(".participants[1].outlined"),
        refusalOf(with("/participants/1", "outlined", "\"sim\"")));
    assertEquals(refusalAt(".participants[1].partnerEntityRefs[0]"),
        refusalOf(with("/participants/1", "partnerEntityRefs", "[1]")));
  }

  @Test
  void dropsTheOutlineThatIsTheDefault() throws Exception {
    GraphDocument document = GraphDocument
        .read(with("/participants/2", "outlined", "true"));

    assertFalse(document.toJson(document.graph())
        .at(COLLABORATION + "/participants/2").has("outlined"));
  }

  @Test
  void acceptsTheProcessWithoutParticipantsOrFlows() throws Exception {
    JsonNode document = JSON.readTree(DOCUMENT);
    ObjectNode collaboration = (ObjectNode) document.at(COLLABORATION);
    collaboration.remove("participants");
    collaboration.remove("messageFlows");

    Collaboration read = GraphDocument.read(document).graph().declarations()
        .collaboration().orElseThrow();

    assertEquals(List.of(), read.participants());
    assertEquals(List.of(), read.messageFlows());
  }
}
