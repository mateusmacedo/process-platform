package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.integration.core.IntegrationError;

class WebhookUrlTest {

  @Test
  void acceptsAnHttpsUrlWithoutPort() {
    WebhookUrl url = WebhookUrl.parse("https://hooks.example.com/in", false);

    assertEquals("https://hooks.example.com/in", url.value());
  }

  @Test
  void acceptsTheStandardPorts() {
    assertEquals("https://a.example.com:443/x",
        WebhookUrl.parse("https://a.example.com:443/x", false).value());
    assertEquals("https://a.example.com:80/x",
        WebhookUrl.parse("https://a.example.com:80/x", false).value());
  }

  @Test
  void acceptsHttpOnlyWhenTheLocalStageAllowsIt() {
    assertEquals("http://localhost/in",
        WebhookUrl.parse("http://localhost/in", true).value());
  }

  @Test
  void acceptsAnyPortOnlyWhenTheLocalStageAllowsIt() {
    assertEquals("http://127.0.0.1:18080/in",
        WebhookUrl.parse("http://127.0.0.1:18080/in", true).value());
  }

  @Test
  void refusesAPortOutOfRangeEvenLocally() {
    assertRefused("http://127.0.0.1:70000/in", true,
        "A porta da URL precisa ser 80 ou 443, ou ficar vazia.");
  }

  @Test
  void refusesHttpOutsideTheLocalStage() {
    assertRefused("http://hooks.example.com/in", false,
        "Só o ambiente local aceita http; use https.");
  }

  @ParameterizedTest
  @ValueSource(strings = {"ftp://hooks.example.com/in",
      "hooks.example.com/in", "//hooks.example.com/in"})
  void refusesAnySchemeOtherThanHttps(String raw) {
    assertRefused(raw, true, "A URL precisa usar https.");
  }

  @Test
  void refusesUrlsWithoutHost() {
    assertRefused("https:///in", false, "A URL precisa ter um host.");
  }

  @Test
  void refusesEmbeddedCredentials() {
    assertRefused("https://user:secret@hooks.example.com/in", false,
        "A URL não pode ter credenciais.");
  }

  @Test
  void refusesPortsOtherThanEightyAndFourHundredFortyThree() {
    assertRefused("https://hooks.example.com:8443/in", false,
        "A porta da URL precisa ser 80 ou 443, ou ficar vazia.");
  }

  @Test
  void refusesUrlsTheParserRejects() {
    assertRefused("https://hooks example.com/in", false,
        "A URL não é válida.");
  }

  @Test
  void refusesBlankAndMissingUrls() {
    assertRefused(" ", false, "Informe a URL do destino.");
    assertRefused(null, false, "Informe a URL do destino.");
  }

  @Test
  void refusesUrlsOverTheLengthLimit() {
    String longPath = "a".repeat(WebhookUrl.MAX_LENGTH);

    assertRefused("https://hooks.example.com/" + longPath, false,
        "A URL tem no máximo 2048 caracteres.");
  }

  @Test
  void theRefusalNamesTheUrlField() {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> WebhookUrl.parse("ftp://hooks.example.com", false));

    assertEquals(IntegrationError.Code.INVALID_DESTINATION, error.code());
    assertEquals("url", error.fields().get(0).name());
  }

  @ParameterizedTest
  @MethodSource("uriWithoutHostOrSchemeCases")
  void refusesEveryUriWithoutAUsableHost(String raw, String message) {
    assertRefused(raw, true, message);
  }

  static Stream<Arguments> uriWithoutHostOrSchemeCases() {
    return Stream.of(
        Arguments.of("https://my_host.example/in",
            "A URL precisa ter um host."),
        Arguments.of("mailto:ops@example.com",
            "A URL precisa usar https."));
  }

  private static void assertRefused(String raw, boolean plainHttp,
      String message) {
    IntegrationError error = assertThrows(IntegrationError.class,
        () -> WebhookUrl.parse(raw, plainHttp));

    assertEquals(IntegrationError.Code.INVALID_DESTINATION, error.code());
    assertEquals(message, error.fields().get(0).message());
  }
}
