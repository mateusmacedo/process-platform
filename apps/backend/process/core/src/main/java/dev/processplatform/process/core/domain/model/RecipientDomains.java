package dev.processplatform.process.core.domain.model;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import dev.processplatform.process.core.ProcessError;

/**
 * Os domínios para os quais a conexão de e-mail pode enviar (ADR 0044), até
 * 20, cada um em minúsculas e sem repetição. A lista vazia aceita qualquer
 * destinatário: é a escolha de quem administra o workspace.
 *
 * <p>
 * NOTE: o domínio é um nome com dois ou mais rótulos (letras, dígitos e
 * hífen, sem hífen nas pontas), o último começando por letra; domínio com
 * acento vem em punycode, e não há curinga. Quem compara o destinatário com a
 * lista é o worker que envia.
 */
public record RecipientDomains(List<String> values) {

  static final int MAX_DOMAINS = 20;
  private static final int MAX_DOMAIN_LENGTH = 253;
  private static final int MIN_LABELS = 2;
  private static final Pattern LABEL = Pattern
      .compile("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$");
  private static final String INVALID_DOMAIN = "Cada domínio de "
      + "destinatário precisa ser um nome de domínio, como exemplo.com.br.";

  public RecipientDomains {
    values = normalized(values);
  }

  public static RecipientDomains none() {
    return new RecipientDomains(List.of());
  }

  /** Os domínios informados, ou nenhum quando a lista não veio. */
  public static RecipientDomains of(List<String> values) {
    if (values == null) {
      return none();
    }
    return new RecipientDomains(values);
  }

  public boolean isEmpty() {
    return values.isEmpty();
  }

  private static List<String> normalized(List<String> values) {
    if (values == null) {
      throw new IllegalArgumentException("a lista de domínios falta");
    }
    if (values.size() > MAX_DOMAINS) {
      throw ProcessError.invalidInput("A conexão de e-mail aceita até "
          + MAX_DOMAINS + " domínios de destinatário.");
    }
    Set<String> distinct = new LinkedHashSet<>();
    for (String value : values) {
      distinct.add(requireDomain(value));
    }
    return List.copyOf(distinct);
  }

  private static String requireDomain(String value) {
    if (value == null) {
      throw ProcessError.invalidInput(INVALID_DOMAIN);
    }
    String domain = value.strip().toLowerCase(Locale.ROOT);
    if (!isDomainName(domain)) {
      throw ProcessError.invalidInput(INVALID_DOMAIN);
    }
    return domain;
  }

  private static boolean isDomainName(String domain) {
    if (domain.length() > MAX_DOMAIN_LENGTH) {
      return false;
    }
    String[] labels = domain.split("\\.", -1);
    if (labels.length < MIN_LABELS) {
      return false;
    }
    for (String label : labels) {
      if (!LABEL.matcher(label).matches()) {
        return false;
      }
    }
    String topLevel = labels[labels.length - 1];
    return Character.isLetter(topLevel.charAt(0));
  }
}
