package dev.processplatform.access.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.idempotency.NewReceipt;
import io.smallrye.mutiny.Uni;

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
 * o cursor da página seguinte é {@code null} na última. {@code identityOf}
 * emite a identidade externa a que a pessoa foi vinculada, ou {@code null}
 * quando o id não tem pessoa ou a pessoa não tem vínculo gravado.
 * {@code updateProfile} grava só o nome e o e-mail e deixa o estado ativo como
 * está. {@code changeActive} muda o estado ativo da pessoa de forma
 * condicional e emite {@code true} quando mudou, ou {@code false} quando ela
 * já estava no estado pedido. {@code findByEmail} emite a pessoa cujo e-mail é
 * este, sem diferenciar maiúsculas, ou {@code null}; a pessoa gravada antes de
 * a busca existir não é achada por ela. {@code confirmFirstLogin} tira da
 * pessoa a marca de quem ainda não entrou.
 */
public interface People {

  Uni<Person> find(PersonId id);

  /** NOTE: leitura que nunca devolve uma versão atrasada da pessoa. */
  Uni<Person> findLatest(PersonId id);

  Uni<Person> findByIdentity(ExternalIdentity identity);

  Uni<Person> findByEmail(String email);

  Uni<ExternalIdentity> identityOf(PersonId id);

  Uni<Person> register(Person person, ExternalIdentity identity);

  Uni<Person> updateProfile(Person person);

  Uni<Void> confirmFirstLogin(PersonId id);

  Uni<Results> search(Search search);

  /**
   * NOTE: as formas com {@link NewReceipt} gravam o recibo na mesma gravação
   * da mudança, ou nenhum dos dois: recibo já gravado ou transação disputada
   * falham com {@link ReceiptContended}.
   */
  Uni<Person> register(Person person, ExternalIdentity identity,
      NewReceipt receipt);

  Uni<Boolean> changeActive(PersonId id, boolean active,
      NewReceipt receipt);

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
