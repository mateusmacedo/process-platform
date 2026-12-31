package dev.processplatform.assistance.consumer.evaluation;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * O livro-caixa da avaliação paga, somado entre rodadas. Cada volta entra pelo
 * custo máximo antes de ser enviada; a que termina passa ao custo real.
 *
 * <p>
 * INVARIANT: o total nunca passa do teto por uma reserva. Sem o arquivo, sem
 * conseguir lê-lo ou com outra rodada segurando a trava, nada é gasto.
 */
final class SpendLedger implements AutoCloseable {

  static final long CEILING_MICROS = 20_000_000;

  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

  private final FileChannel channel;
  private final List<Turn> turns;

  private SpendLedger(FileChannel channel, List<Turn> turns) {
    this.channel = channel;
    this.turns = turns;
  }

  private record Turn(String at, String model, String caseId,
      Long reservedMicros, Long spentMicros) {

    long chargedMicros() {
      return spentMicros == null ? reservedMicros : spentMicros;
    }

    boolean sound() {
      return reservedMicros != null && reservedMicros >= 0
          && (spentMicros == null || spentMicros >= 0);
    }
  }

  private record Contents(List<Turn> turns) {
  }

  static SpendLedger open(Path file) {
    FileChannel channel = existing(file);
    try {
      lock(channel);
      return new SpendLedger(channel, read(channel));
    } catch (SpendRefused refused) {
      close(channel);
      throw refused;
    }
  }

  /** A posição da volta reservada, ou vazio quando ela passaria do teto. */
  OptionalInt reserve(String model, String caseId, long micros) {
    if (micros < 0 || micros > CEILING_MICROS - totalMicros()) {
      return OptionalInt.empty();
    }
    turns.add(new Turn(Instant.now().toString(), model, caseId, micros, null));
    write();
    return OptionalInt.of(turns.size() - 1);
  }

  /**
   * Volta sem custo informado continua valendo a reserva inteira. Devolve se o
   * custo real entrou no lugar dela.
   */
  boolean settle(int turn, long costMicros) {
    if (costMicros <= 0) {
      return false;
    }
    Turn reserved = turns.get(turn);
    turns.set(turn, new Turn(reserved.at(), reserved.model(),
        reserved.caseId(), reserved.reservedMicros(), costMicros));
    write();
    return true;
  }

  long totalMicros() {
    return turns.stream().mapToLong(Turn::chargedMicros).sum();
  }

  @Override
  public void close() {
    close(channel);
  }

  private static FileChannel existing(Path file) {
    try {
      return FileChannel.open(file, StandardOpenOption.READ,
          StandardOpenOption.WRITE);
    } catch (IOException absent) {
      throw new SpendRefused("o livro-caixa não existe ou não abre");
    }
  }

  private static void lock(FileChannel channel) {
    try {
      FileLock held = channel.tryLock();
      if (held == null) {
        throw new SpendRefused("outra rodada está com o livro-caixa");
      }
    } catch (OverlappingFileLockException taken) {
      throw new SpendRefused("outra rodada está com o livro-caixa");
    } catch (IOException failed) {
      throw new SpendRefused("o livro-caixa não aceita a trava");
    }
  }

  private static List<Turn> read(FileChannel channel) {
    try {
      Contents contents = JSON.readValue(
          Channels.newInputStream(channel).readAllBytes(), Contents.class);
      if (contents == null || contents.turns() == null
          || !contents.turns().stream().allMatch(
              turn -> Objects.nonNull(turn) && turn.sound())) {
        throw new SpendRefused("o livro-caixa está incompleto");
      }
      return new ArrayList<>(contents.turns());
    } catch (IOException unreadable) {
      throw new SpendRefused("o livro-caixa não pode ser lido");
    }
  }

  // WHY: escreve pelo canal que segura a trava: trocar o arquivo por outro a
  // soltaria. Escrita pela metade deixa o arquivo ilegível, e a rodada seguinte
  // recusa.
  private void write() {
    try {
      ByteBuffer content = ByteBuffer.wrap(JSON.writer(layout())
          .writeValueAsBytes(new Contents(turns)));
      long length = content.remaining();
      channel.position(0);
      while (content.hasRemaining()) {
        channel.write(content);
      }
      channel.truncate(length);
      channel.force(true);
    } catch (IOException failed) {
      throw new SpendRefused("o livro-caixa não pode ser gravado");
    }
  }

  private static DefaultPrettyPrinter layout() {
    DefaultIndenter lines = new DefaultIndenter("  ", "\n");
    DefaultPrettyPrinter layout = new DefaultPrettyPrinter()
        .withSeparators(Separators.createDefaultInstance()
            .withObjectFieldValueSpacing(Separators.Spacing.AFTER));
    layout.indentArraysWith(lines);
    layout.indentObjectsWith(lines);
    return layout;
  }

  private static void close(FileChannel channel) {
    try {
      channel.close();
    } catch (IOException failed) {
      throw new SpendRefused("o livro-caixa não fechou");
    }
  }
}
