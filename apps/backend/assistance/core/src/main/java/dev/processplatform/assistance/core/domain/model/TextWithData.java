package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * O texto que o modelo escreve para a entrada de uma atividade, com os dados
 * de blocos anteriores citados como <code>{{bloco.chave}}</code>.
 */
record TextWithData(List<Piece> pieces) {

  private static final String OPENING = "{{";
  private static final Pattern CITATION = Pattern
      .compile("\\{\\{\\s*([^{}.\\s]+)\\.([^{}\\s]+)\\s*}}");

  sealed interface Piece permits Literal, Citation {
  }

  record Literal(String text) implements Piece {
  }

  record Citation(String nodeId, String dataKey) implements Piece {
  }

  TextWithData {
    pieces = List.copyOf(pieces);
  }

  static TextWithData read(String written) {
    List<Piece> pieces = new ArrayList<>();
    Matcher citations = CITATION.matcher(written);
    int from = 0;
    while (citations.find()) {
      addLiteral(pieces, written.substring(from, citations.start()));
      pieces.add(new Citation(citations.group(1), citations.group(2)));
      from = citations.end();
    }
    addLiteral(pieces, written.substring(from));
    return new TextWithData(pieces);
  }

  private static void addLiteral(List<Piece> pieces, String text) {
    if (text.contains(OPENING)) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
    }
    if (!text.isEmpty()) {
      pieces.add(new Literal(text));
    }
  }

  List<Citation> citations() {
    return pieces.stream().filter(Citation.class::isInstance)
        .map(Citation.class::cast).toList();
  }

  /** O texto é um dado só, sem nada em volta. */
  boolean isOneCitation() {
    return pieces.size() == 1 && !citations().isEmpty();
  }
}
