package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

@DynamoDbBean
public class PersonItem {

  private String pk;
  private String sk;
  private String personId;
  private String name;
  private String email;
  private Boolean active;
  private Boolean awaitingFirstLogin;

  static Key key(PersonId id) {
    return AccessTable.key(AccessTable.person(id), AccessTable.PROFILE);
  }

  static PersonItem of(Person person) {
    PersonItem item = keyed(person.id());
    item.personId = person.id().value();
    item.name = person.profile().name();
    item.email = person.profile().email();
    item.active = person.active();
    item.awaitingFirstLogin = person.awaitingFirstLogin() ? true : null;
    return item;
  }

  // WHY: só o perfil, sem o estado ativo: com `ignoreNulls`, a atualização
  // grava o nome e o e-mail e não desfaz uma desativação que aconteceu entre a
  // leitura da pessoa e a gravação.
  static PersonItem profileOf(Person person) {
    PersonItem item = keyed(person.id());
    item.personId = person.id().value();
    item.name = person.profile().name();
    item.email = person.profile().email();
    return item;
  }

  static PersonItem activeOf(PersonId id, boolean active) {
    PersonItem item = keyed(id);
    item.active = active;
    return item;
  }

  static PersonItem firstLoginDoneOf(PersonId id) {
    PersonItem item = keyed(id);
    item.awaitingFirstLogin = false;
    return item;
  }

  private static PersonItem keyed(PersonId id) {
    PersonItem item = new PersonItem();
    item.pk = AccessTable.person(id);
    item.sk = AccessTable.PROFILE;
    return item;
  }

  // NOTE: a pessoa gravada antes do estado ativo existir não tem o atributo, e
  // vale como ativa; sem o atributo da espera pelo primeiro acesso, a pessoa
  // não espera por ele.
  Person toPerson() {
    return new Person(new PersonId(personId), new Profile(name, email),
        active == null || active,
        awaitingFirstLogin != null && awaitingFirstLogin);
  }

  @DynamoDbPartitionKey
  public String getPk() {
    return pk;
  }

  public void setPk(String pk) {
    this.pk = pk;
  }

  @DynamoDbSortKey
  public String getSk() {
    return sk;
  }

  public void setSk(String sk) {
    this.sk = sk;
  }

  public String getPersonId() {
    return personId;
  }

  public void setPersonId(String personId) {
    this.personId = personId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public Boolean getActive() {
    return active;
  }

  public void setActive(Boolean active) {
    this.active = active;
  }

  public Boolean getAwaitingFirstLogin() {
    return awaitingFirstLogin;
  }

  public void setAwaitingFirstLogin(Boolean awaitingFirstLogin) {
    this.awaitingFirstLogin = awaitingFirstLogin;
  }
}
