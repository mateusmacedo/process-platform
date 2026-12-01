package dev.playground.access.adapters.out.persistence;

import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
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

  static Key key(PersonId id) {
    return AccessTable.key(AccessTable.person(id), AccessTable.PROFILE);
  }

  static PersonItem of(Person person) {
    PersonItem item = new PersonItem();
    item.pk = AccessTable.person(person.id());
    item.sk = AccessTable.PROFILE;
    item.personId = person.id().value();
    item.name = person.profile().name();
    item.email = person.profile().email();
    return item;
  }

  Person toPerson() {
    return new Person(new PersonId(personId), new Profile(name, email));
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
}
