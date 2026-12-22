package dev.processplatform.board.core.domain.model;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.board.core.BoardError;

/**
 * Anexo de um cartão: um arquivo guardado pelo serviço ou um link, com o nome,
 * quem o anexou e quando.
 *
 * <p>
 * NOTE: os anexos ficam fora do item do cartão, que só os conta
 * ({@link Card#attach(Attachment, Authorship)}); o conteúdo do arquivo fica
 * no armazenamento de arquivos, e o anexo guarda só o tipo de mídia e o
 * tamanho (ADR 0036). O anexo não se edita.
 */
public record Attachment(AttachmentId id, CardId card, String name,
    Source source, PersonId addedBy, Instant addedAt) {

  public static final int NAME_MAX_LENGTH = 255;

  public Attachment {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(addedBy, "addedBy");
    Objects.requireNonNull(addedAt, "addedAt");
    name = Text.required(name, "O nome do anexo é obrigatório");
    if (name.length() > NAME_MAX_LENGTH) {
      throw BoardError.invalidInput(
          "O nome do anexo tem no máximo " + NAME_MAX_LENGTH + " caracteres");
    }
    if (name.chars().anyMatch(Character::isISOControl)) {
      throw BoardError
          .invalidInput("O nome do anexo não pode ter caractere de controle");
    }
  }

  /** O arquivo que a pessoa do pedido anexa, no instante dele. */
  public static Attachment storedFile(AttachmentId id, CardId card,
      String name, AttachmentContent content, Authorship by) {
    return new Attachment(id, card, name,
        new StoredFile(content.mediaType(), content.size()), personOf(by),
        by.at());
  }

  /** O link que a pessoa do pedido anexa, no instante dele. */
  public static Attachment webLink(AttachmentId id, CardId card, String name,
      String url, Authorship by) {
    return new Attachment(id, card, name, new WebLink(url), personOf(by),
        by.at());
  }

  public boolean isStoredFile() {
    return source instanceof StoredFile;
  }

  private static PersonId personOf(Authorship by) {
    return by.actor().person().orElseThrow(
        () -> new IllegalArgumentException("o anexo é de uma pessoa"));
  }

  /** De onde vem o anexo: um arquivo guardado ou um link. */
  public sealed interface Source permits StoredFile, WebLink {
  }

  /** O arquivo guardado pelo serviço: o tipo de mídia e o tamanho em bytes. */
  public record StoredFile(String mediaType, long size) implements Source {

    public StoredFile {
      Objects.requireNonNull(mediaType, "mediaType");
      if (size < 0 || size > AttachmentContent.MAX_BYTES) {
        throw new IllegalArgumentException(
            "o tamanho do arquivo está fora do teto: " + size);
      }
    }
  }

  /** O link para um endereço {@code http} ou {@code https} completo. */
  public record WebLink(String url) implements Source {

    public static final int URL_MAX_LENGTH = 2_000;
    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

    public WebLink {
      url = Text.required(url, "O endereço do link é obrigatório");
      if (url.length() > URL_MAX_LENGTH) {
        throw BoardError.invalidInput("O endereço do link tem no máximo "
            + URL_MAX_LENGTH + " caracteres");
      }
      if (!isWebAddress(url)) {
        throw BoardError.invalidInput(
            "O link precisa ser um endereço http ou https completo");
      }
    }

    private static boolean isWebAddress(String url) {
      try {
        URI address = new URI(url);
        String scheme = address.getScheme();
        return scheme != null
            && WEB_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))
            && address.getHost() != null;
      } catch (URISyntaxException malformed) {
        return false;
      }
    }
  }
}
