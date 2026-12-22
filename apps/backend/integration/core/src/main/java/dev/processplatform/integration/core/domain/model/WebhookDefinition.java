package dev.processplatform.integration.core.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;

/**
 * A definição de uma inscrição que a pessoa escreve: nome, destino, eventos e
 * se está ligada. O PATCH leva a definição inteira.
 */
public record WebhookDefinition(String name, WebhookUrl url,
    Set<WebhookEvent> events, boolean enabled) {

  public static final int MAX_NAME_LENGTH = 80;

  public WebhookDefinition {
    EnumSet<WebhookEvent> copy = EnumSet.noneOf(WebhookEvent.class);
    copy.addAll(events);
    events = Collections.unmodifiableSet(copy);
  }

  public static WebhookDefinition of(String name, String url,
      List<String> events, Boolean enabled, boolean plainHttpAllowed) {
    List<FieldRefusal> refusals = new ArrayList<>();
    String cleanName = cleanName(name, refusals);
    Set<WebhookEvent> chosen = chosenEvents(events, refusals);
    if (enabled == null) {
      refusals.add(new FieldRefusal("enabled",
          "Informe se a inscrição está ligada."));
    }
    if (!refusals.isEmpty()) {
      throw IntegrationError.webhookInvalid(refusals);
    }
    WebhookUrl destination = WebhookUrl.parse(url, plainHttpAllowed);
    return new WebhookDefinition(cleanName, destination, chosen, enabled);
  }

  /**
   * O resumo que a {@code Idempotency-Key} guarda: a operação, o alvo e a
   * definição. Dois pedidos iguais geram o mesmo resumo.
   */
  public String fingerprint(String operation, String target) {
    return RequestFingerprint.of(operation, target, name, url.value(),
        events.toString(), Boolean.toString(enabled));
  }

  private static String cleanName(String raw, List<FieldRefusal> refusals) {
    String name = raw == null ? "" : raw.strip();
    if (name.isEmpty()) {
      refusals.add(new FieldRefusal("name", "Informe o nome da inscrição."));
      return name;
    }
    if (name.length() > MAX_NAME_LENGTH) {
      refusals.add(new FieldRefusal("name",
          "O nome tem no máximo " + MAX_NAME_LENGTH + " caracteres."));
    }
    if (name.chars().anyMatch(Character::isISOControl)) {
      refusals.add(new FieldRefusal("name",
          "O nome não aceita quebra de linha nem caractere de controle."));
    }
    return name;
  }

  private static Set<WebhookEvent> chosenEvents(List<String> raw,
      List<FieldRefusal> refusals) {
    EnumSet<WebhookEvent> chosen = EnumSet.noneOf(WebhookEvent.class);
    if (raw == null || raw.isEmpty()) {
      refusals.add(new FieldRefusal("events", "Escolha ao menos um evento."));
      return chosen;
    }
    for (String text : raw) {
      Optional<WebhookEvent> event = WebhookEvent.of(text);
      if (event.isPresent()) {
        chosen.add(event.get());
      } else {
        refusals.add(new FieldRefusal("events",
            "Evento desconhecido: " + text + "."));
      }
    }
    return chosen;
  }
}
