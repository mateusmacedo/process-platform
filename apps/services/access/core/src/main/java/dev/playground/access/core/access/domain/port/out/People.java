package dev.playground.access.core.access.domain.port.out;

import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import io.smallrye.mutiny.Uni;

/**
 * Porta do armazenamento de pessoas.
 *
 * <p>
 * NOTE: {@code findByIdentity} emite {@code null} quando a identidade ainda não
 * tem pessoa. {@code register} grava a pessoa e o vínculo de uma vez e emite
 * quem ficou vinculado à identidade: a pessoa recebida ou, se outra requisição
 * chegou antes, a que já estava lá. {@code find} emite {@code null} quando o id
 * não tem pessoa.
 */
public interface People {

  Uni<Person> find(PersonId id);

  Uni<Person> findByIdentity(ExternalIdentity identity);

  Uni<Person> register(Person person, ExternalIdentity identity);

  Uni<Person> updateProfile(Person person);
}
