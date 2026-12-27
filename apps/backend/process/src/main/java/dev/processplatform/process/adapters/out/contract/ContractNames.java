package dev.processplatform.process.adapters.out.contract;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.graph.domain.model.ServiceContract;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/**
 * Os nomes que o processo aceita, tirados dos nomes do arquivo; o que repete
 * ganha um número. Uma instância por conjunto em que os nomes não repetem.
 */
final class ContractNames {

  private static final int MAX_NAME = 120;
  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern NOT_WORD = Pattern.compile("[^A-Za-z0-9]+");
  private static final Pattern SPACES = Pattern.compile("\\s+");
  private static final String JOINT = "_";

  private final Set<String> taken = new HashSet<>();
  private final Map<String, Integer> repeated = new HashMap<>();

  /** Um nome para pessoas lerem, numa linha só. */
  String readable(String wanted) {
    String name = oneLine(wanted);
    return unique(name, number -> name + " " + number);
  }

  /** O nome de um campo da estrutura: o do arquivo, quando ele é aceito. */
  String field(String wanted) {
    String name = StructureLimits.acceptsName(wanted)
        ? wanted
        : fieldLike(wanted);
    return unique(name, number -> {
      String suffix = JOINT + number;
      return cut(name, StructureLimits.MAX_NAME - suffix.length()) + suffix;
    });
  }

  private String unique(String name, IntFunction<String> numbered) {
    String candidate = name;
    while (!taken.add(candidate)) {
      candidate = numbered
          .apply(repeated.merge(name, 1, Integer::sum) + 1);
    }
    return candidate;
  }

  private static String fieldLike(String wanted) {
    String name = cut(word(wanted), StructureLimits.MAX_NAME);
    return name.isEmpty() ? "campo" : name;
  }

  /**
   * O código de um erro: a operação e o que o serviço usa para dizer qual é
   * (o estado da resposta ou o nome do {@code Fault}), em minúsculas.
   */
  static String errorCode(String operation, String failure) {
    String name = word(operation).toLowerCase(Locale.ROOT);
    return (name.isEmpty() ? "operacao" : name) + JOINT
        + word(failure).toLowerCase(Locale.ROOT);
  }

  static String oneLine(String text) {
    return cut(SPACES.matcher(text).replaceAll(" ").strip(), MAX_NAME);
  }

  /** A origem do contrato; sem título no arquivo, vale o nome dele. */
  static ServiceContract.Source source(String format, ContractFile file,
      String title, String version) {
    String name = firstFilled("Contrato importado", title, file.name());
    boolean versioned = version != null && !version.isBlank();
    return new ServiceContract.Source(format, oneLine(name),
        versioned ? oneLine(version) : null);
  }

  /** O primeiro texto com conteúdo; sem nenhum, a reserva. */
  static String firstFilled(String reserve, String... texts) {
    for (String text : texts) {
      if (text != null && !text.isBlank()) {
        return text;
      }
    }
    return reserve;
  }

  /** Só letras sem acento, números e {@code _} entre as palavras. */
  private static String word(String text) {
    String plain = MARKS
        .matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
        .replaceAll("");
    String words = NOT_WORD.matcher(plain).replaceAll(" ").strip();
    return words.replace(" ", JOINT);
  }

  private static String cut(String text, int length) {
    return text.codePointCount(0, text.length()) > length
        ? text.substring(0, text.offsetByCodePoints(0, length))
        : text;
  }
}
