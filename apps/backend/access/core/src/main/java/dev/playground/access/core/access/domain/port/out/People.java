package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

/**
 * Porta do armazenamento de pessoas.
 *
 * <p>
 * NOTE: {@code findByIdentity} emite {@code null} quando a identidade ainda não
 * tem pessoa. {@code register} grava a pessoa e o vínculo de uma vez e emite
 * quem ficou vinculado à identidade: a pessoa recebida ou, se outra requisição
 * chegou antes, a que já estava lá. {@code find} emite {@code null} quando o id
 * não tem pessoa. {@code search} acha quem tem o texto no nome ou no e-mail,
 * sem diferenciar maiúsculas, e devolve até {@code limit} pessoas por página;
 * o cursor da página seguinte é {@code null} na última.
 */
public interface People {

  Uni<Person> find(PersonId id);

  Uni<Person> findByIdentity(ExternalIdentity identity);

  Uni<Person> register(Person person, ExternalIdentity identity);

  Uni<Person> updateProfile(Person person);

  Uni<Results> search(Search search);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Search(String text, String cursor, int limit) {

    public Search {
      Objects.requireNonNull(text, "text");
    }
  }

  record Results(List<Person> people, String nextCursor) {

    public Results {
      people = List.copyOf(people);
    }
  }
}
