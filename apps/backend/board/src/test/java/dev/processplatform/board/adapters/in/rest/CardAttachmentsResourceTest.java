package dev.processplatform.board.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.adapters.out.persistence.InMemoryAttachmentFiles;
import dev.processplatform.board.adapters.out.persistence.InMemoryAttachments;
import dev.processplatform.board.adapters.out.persistence.InMemoryBoards;
import dev.processplatform.board.adapters.out.persistence.InMemoryCards;
import dev.processplatform.board.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.board.adapters.out.rest.AccessClient;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class CardAttachmentsResourceTest {

  private static final WorkspaceId LEGAL = new WorkspaceId("w-legal");
  private static final BoardId PURCHASES = new BoardId("b-compras");
  private static final CardId COFFEE_ID = new CardId("card-7");
  private static final String ATTACHMENTS = "/v1/workspaces/w-legal/cards/card-7/attachments";
  private static final Instant NOON = Instant.parse("2026-12-05T12:00:00Z");
  private static final byte[] QUOTE = "orçamento do café"
      .getBytes(StandardCharsets.UTF_8);
  private static final String QUOTE_BASE64 = Base64.getEncoder()
      .encodeToString(QUOTE);

  @Inject
  InMemoryBoards boards;

  @Inject
  InMemoryCards cards;

  @Inject
  InMemoryAttachments attachments;

  @Inject
  InMemoryAttachmentFiles files;

  @Inject
  InMemoryReceipts receipts;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void storeTheCard() {
    boards.clear();
    cards.clear();
    attachments.clear();
    files.clear();
    receipts.clear();
    RestAssured.replaceFiltersWith(FreshKeys.FILTER);
    boards.put(new Board(PURCHASES, LEGAL, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), 8, 1,
        new Revision(1)));
    cards.put(LEGAL, new Card(COFFEE_ID, PURCHASES, new ColumnId("c-todo"), 7,
        Position.first(), "Comprar café", "", Optional.empty(),
        CardFieldValues.none(), List.of(), Optional.empty(), Checklist.none(),
        Optional.empty(), Optional.empty(), 0, new Revision(1)));
  }

  private void grantInLegal(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana",
        List.of(new AccessClient.JoinedWorkspace(LEGAL.value(),
            List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private Attachment storeFile(String id, String name, int secondsLater) {
    Attachment file = new Attachment(new AttachmentId(id), COFFEE_ID, name,
        new StoredFile("application/pdf", QUOTE.length), new PersonId("p-ana"),
        NOON.plusSeconds(secondsLater));
    attachments.put(LEGAL, file);
    files.put(LEGAL, file, QUOTE);
    return file;
  }

  private Attachment storeLink(String id, int secondsLater) {
    Attachment link = new Attachment(new AttachmentId(id), COFFEE_ID,
        "Contrato", new WebLink("https://exemplo.com/contrato"),
        new PersonId("p-ana"), NOON.plusSeconds(secondsLater));
    attachments.put(LEGAL, link);
    return link;
  }

  private List<String> types() {
    return receipts.facts().stream().map(DomainFact::type).toList();
  }

  private static RequestSpecification json(Object body) {
    return given().contentType(ContentType.JSON).body(body);
  }

  private static Map<String, Object> quote() {
    return Map.of("name", "orcamento.txt", "mediaType", "text/plain",
        "content", QUOTE_BASE64);
  }

  @Test
  void attachesTheFileOfThePerson() {
    grantInLegal("boards:update");

    String id = json(quote()).when().post(ATTACHMENTS).then().statusCode(201)
        .body("id", notNullValue()).body("cardId", is("card-7"))
        .body("name", is("orcamento.txt")).body("kind", is("file"))
        .body("mediaType", is("text/plain")).body("size", is(QUOTE.length))
        .body("url", nullValue()).body("addedBy", is("p-ana"))
        .body("addedAt", notNullValue()).extract().path("id");

    Attachment stored = attachments.get(LEGAL, new AttachmentId(id));
    assertTrue(files.has(LEGAL, stored));
    assertEquals(1, cards.get(LEGAL, COFFEE_ID).attachments());
    assertEquals(List.of("card.attachment-added.v1"), types());
  }

  @Test
  void repeatsTheAttachmentForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    String id = json(quote()).header(FreshKeys.HEADER, "key-1").when()
        .post(ATTACHMENTS).then().statusCode(201).extract().path("id");

    json(quote()).header(FreshKeys.HEADER, "key-1").when().post(ATTACHMENTS)
        .then().statusCode(201).body("id", is(id));
    assertEquals(List.of("card.attachment-added.v1"), types());
    assertEquals(1, cards.get(LEGAL, COFFEE_ID).attachments());
  }

  @Test
  void refusesAFileAboveTheLimitAsTooLarge() {
    grantInLegal("boards:update");
    String tooLarge = Base64.getEncoder()
        .encodeToString(new byte[AttachmentContent.MAX_BYTES + 1]);

    json(Map.of("name", "grande.bin", "content", tooLarge)).when()
        .post(ATTACHMENTS).then().statusCode(413)
        .body("error.code", is("attachment_too_large"))
        .body("error.message", is("O anexo tem no máximo 500 KB."));
    assertEquals(List.of(), types());
  }

  @Test
  void refusesContentThatIsNotBase64() {
    grantInLegal("boards:update");

    json(Map.of("name", "nota.txt", "content", "não é base64")).when()
        .post(ATTACHMENTS).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void refusesAFileWithoutName() {
    grantInLegal("boards:update");

    json(Map.of("content", QUOTE_BASE64)).when().post(ATTACHMENTS).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void refusesTheFileOfWhoCannotChangeTheBoard() {
    grantInLegal("boards:read");

    json(quote()).when().post(ATTACHMENTS).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void refusesTheFileWhenTheCardChangedSinceTheIfMatch() {
    grantInLegal("boards:update");

    json(quote()).header("If-Match", "\"9\"").when().post(ATTACHMENTS).then()
        .statusCode(412).body("error.code", is("precondition_failed"));
  }

  @Test
  void attachesALink() {
    grantInLegal("boards:update");

    json(Map.of("name", "Contrato", "url", "https://exemplo.com/contrato"))
        .when().post(ATTACHMENTS + "/links").then().statusCode(201)
        .body("kind", is("link"))
        .body("url", is("https://exemplo.com/contrato"))
        .body("mediaType", nullValue()).body("size", nullValue());
    assertEquals(List.of("card.attachment-added.v1"), types());
  }

  @Test
  void refusesALinkThatIsNotAWebAddress() {
    grantInLegal("boards:update");

    json(Map.of("name", "Contrato", "url", "javascript:alert(1)")).when()
        .post(ATTACHMENTS + "/links").then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void listsTheAttachmentsFromTheOldest() {
    grantInLegal("boards:read");
    storeLink("a-link", 60);
    storeFile("a-file", "orcamento.pdf", 0);

    given().when().get(ATTACHMENTS).then().statusCode(200)
        .body("items.id", contains("a-file", "a-link"))
        .body("items.kind", contains("file", "link"));
  }

  @Test
  void downloadsTheFileToSaveWithItsName() {
    grantInLegal("boards:read");
    storeFile("a-file", "orçamento \"final\".pdf", 0);

    Response response = given().when()
        .get(ATTACHMENTS + "/a-file/content");

    assertEquals(200, response.statusCode());
    assertEquals("application/octet-stream", response.contentType());
    assertEquals("attachment; filename=\"or_amento _final_.pdf\";"
        + " filename*=UTF-8''or%C3%A7amento%20%22final%22.pdf",
        response.header("Content-Disposition"));
    assertEquals("nosniff", response.header("X-Content-Type-Options"));
    assertEquals("no-store", response.header("Cache-Control"));
    assertArrayEquals(QUOTE, response.asByteArray());
  }

  @Test
  void answersNotFoundForTheFileOfALink() {
    grantInLegal("boards:read");
    storeLink("a-link", 0);

    given().when().get(ATTACHMENTS + "/a-link/content").then().statusCode(404)
        .contentType(ContentType.JSON).body("error.code", is("not_found"));
  }

  @Test
  void refusesTheDownloadOfWhoCannotReadTheBoard() {
    grantInLegal();
    storeFile("a-file", "orcamento.pdf", 0);

    given().when().get(ATTACHMENTS + "/a-file/content").then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void removesTheAttachmentAndItsFile() {
    grantInLegal("boards:update");
    Attachment file = storeFile("a-file", "orcamento.pdf", 0);
    Card coffee = cards.get(LEGAL, COFFEE_ID);
    cards.put(LEGAL, new Card(coffee.id(), coffee.board(), coffee.column(),
        coffee.number(), coffee.position(), coffee.title(),
        coffee.description(), coffee.type(), coffee.fields(), coffee.labels(),
        coffee.due(), coffee.checklist(), coffee.assignee(), coffee.parent(),
        coffee.blockers(), coffee.children(),
        1, coffee.revision()));

    given().when().delete(ATTACHMENTS + "/a-file").then().statusCode(204);

    assertNull(attachments.get(LEGAL, file.id()));
    assertFalse(files.has(LEGAL, file));
    assertEquals(0, cards.get(LEGAL, COFFEE_ID).attachments());
    assertEquals(List.of("card.attachment-removed.v1"), types());
  }

  @Test
  void repeatsTheRemovalForTheSameKeyWithoutWritingAgain() {
    grantInLegal("boards:update");
    storeLink("a-link", 0);
    given().header(FreshKeys.HEADER, "key-1").when()
        .delete(ATTACHMENTS + "/a-link").then().statusCode(204);

    given().header(FreshKeys.HEADER, "key-1").when()
        .delete(ATTACHMENTS + "/a-link").then().statusCode(204);
    assertEquals(List.of("card.attachment-removed.v1"), types());
  }

  @Test
  void answersNotFoundForAnAttachmentTheCardDoesNotHave() {
    grantInLegal("boards:update");

    given().when().delete(ATTACHMENTS + "/a-outro").then().statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  void countsTheAttachmentsInTheCard() {
    grantInLegal("boards:read", "boards:update");
    json(quote()).when().post(ATTACHMENTS).then().statusCode(201);

    given().when().get("/v1/workspaces/w-legal/cards/card-7").then()
        .statusCode(200).body("attachmentCount", is(1))
        .body("revision", is(2));
  }
}
