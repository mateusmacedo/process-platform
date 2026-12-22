package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * Os nomes dos processos do workspace, inclusive os arquivados, que podem
 * voltar: o nome de um processo é único entre eles, sem diferenciar
 * maiúsculas ({@code catalog-names.ts}). Quem lê os nomes é o caso de uso.
 */
public record ProcessNames(List<Taken> names) {

  /** O nome de um processo que já existe no workspace. */
  public record Taken(ProcessId id, String name, boolean archived) {

    public Taken {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
    }
  }

  public ProcessNames {
    names = List.copyOf(names);
  }

  public static ProcessNames none() {
    return new ProcessNames(List.of());
  }

  /**
   * Recusa o nome em branco com {@code invalid_input} e o nome de outro
   * processo com {@code name_taken}; {@code renamed} é o processo que está
   * sendo renomeado, cujo nome atual não conta, ou {@code null}.
   */
  public void requireAvailable(String name, ProcessId renamed) {
    String key = Names.key(name == null ? "" : name);
    if (key.isEmpty()) {
      throw ProcessError.invalidInput("Informe o nome do processo.");
    }
    Optional<Taken> other = holderOf(key, renamed);
    if (other.isEmpty()) {
      return;
    }
    String message = other.get().archived()
        ? "Já existe um processo arquivado com este nome."
        : "Já existe um processo com este nome.";
    throw ProcessError.nameTaken(message);
  }

  /**
   * Nome da cópia: {@code <nome> (cópia)} ou, com esse em uso,
   * {@code <nome> (cópia 2)}, {@code (cópia 3)} e assim por diante.
   */
  public String copyNameOf(String name) {
    String candidate = name + " (cópia)";
    int count = 2;
    while (holderOf(Names.key(candidate), null).isPresent()) {
      candidate = name + " (cópia " + count + ")";
      count++;
    }
    return candidate;
  }

  private Optional<Taken> holderOf(String key, ProcessId renamed) {
    for (Taken taken : names) {
      boolean self = taken.id().equals(renamed);
      if (!self && Names.key(taken.name()).equals(key)) {
        return Optional.of(taken);
      }
    }
    return Optional.empty();
  }
}
