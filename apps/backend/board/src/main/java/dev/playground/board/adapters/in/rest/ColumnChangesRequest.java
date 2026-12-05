package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.WipLimit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;

/**
 * O que muda na coluna; o campo ausente fica como está. {@code index} é o
 * lugar na lista de colunas, contado sem a que muda. {@code wip} ausente
 * mantém o limite, {@code null} tira o limite, e o objeto define o limite.
 *
 * <p>
 * WHY: classe com setters, e não {@code record}, porque o Jackson só chama o
 * setter quando o campo vem no corpo, inclusive com {@code null}; no
 * {@code record}, o campo ausente e o enviado como {@code null} chegam iguais.
 */
public class ColumnChangesRequest {

  @Pattern(regexp = ".*\\S.*")
  @Size(max = Column.NAME_MAX_LENGTH)
  private String name;

  @Min(0)
  private Integer index;

  @Valid
  private WipRequest wip;

  private boolean wipSent;

  private Boolean hidden;

  private Boolean locked;

  public record WipRequest(@NotNull @Min(1) Integer limit, boolean strict) {

    WipLimit toLimit() {
      return new WipLimit(limit, strict);
    }
  }

  public void setName(String name) {
    this.name = name;
  }

  public void setIndex(Integer index) {
    this.index = index;
  }

  public void setWip(WipRequest wip) {
    this.wip = wip;
    this.wipSent = true;
  }

  public void setHidden(Boolean hidden) {
    this.hidden = hidden;
  }

  public void setLocked(Boolean locked) {
    this.locked = locked;
  }

  Optional<String> newName() {
    return Optional.ofNullable(name);
  }

  Optional<Integer> newIndex() {
    return Optional.ofNullable(index);
  }

  Optional<Optional<WipLimit>> newWip() {
    if (!wipSent) {
      return Optional.empty();
    }
    return Optional.of(Optional.ofNullable(wip).map(WipRequest::toLimit));
  }

  Optional<Boolean> newHidden() {
    return Optional.ofNullable(hidden);
  }

  Optional<Boolean> newLocked() {
    return Optional.ofNullable(locked);
  }
}
