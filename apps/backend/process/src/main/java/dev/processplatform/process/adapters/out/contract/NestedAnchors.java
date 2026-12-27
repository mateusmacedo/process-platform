package dev.processplatform.process.adapters.out.contract;

import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.OptionalInt;
import java.util.Set;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.events.AliasEvent;
import org.yaml.snakeyaml.events.CollectionEndEvent;
import org.yaml.snakeyaml.events.CollectionStartEvent;
import org.yaml.snakeyaml.events.Event;

/**
 * Acha, num texto em YAML, a repetição de um trecho que já traz outra repetição
 * dentro.
 *
 * <p>
 * WHY: o leitor de âncoras do Jackson não guarda o que ele mesmo abriu. Na
 * segunda repetição, o conteúdo de dentro sumiria sem nenhum aviso, e o
 * contrato seria lido errado.
 */
final class NestedAnchors {

  private static final String NO_ANCHOR = "";

  private final Deque<String> open = new ArrayDeque<>();
  private final Set<String> withRepetition = new HashSet<>();

  private NestedAnchors() {
  }

  /**
   * A primeira linha que repete um trecho assim, ou vazio.
   *
   * <p>
   * NOTE: o texto que não é YAML também volta vazio, porque quem diz o que há de
   * errado nele é a leitura da árvore, logo depois.
   */
  static OptionalInt firstLine(String yaml) {
    try {
      return new NestedAnchors().scan(yaml);
    } catch (YAMLException broken) {
      return OptionalInt.empty();
    }
  }

  private OptionalInt scan(String yaml) {
    for (Event event : eventsOf(yaml)) {
      if (losesContent(event)) {
        return OptionalInt.of(event.getStartMark().getLine() + 1);
      }
    }
    return OptionalInt.empty();
  }

  /** WHY: só os eventos interessam, e este construtor não cria classe alguma. */
  private static Iterable<Event> eventsOf(String yaml) {
    SafeConstructor onlyPlainValues = new SafeConstructor(new LoaderOptions());
    return new Yaml(onlyPlainValues).parse(new StringReader(yaml));
  }

  private boolean losesContent(Event event) {
    if (event instanceof CollectionStartEvent start) {
      open.push(start.getAnchor() == null ? NO_ANCHOR : start.getAnchor());
    } else if (event instanceof CollectionEndEvent) {
      open.pop();
    } else if (event instanceof AliasEvent alias) {
      withRepetition.addAll(open);
      return withRepetition.contains(alias.getAnchor());
    }
    return false;
  }
}
