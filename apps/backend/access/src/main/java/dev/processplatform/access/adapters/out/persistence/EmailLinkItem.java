package dev.processplatform.access.adapters.out.persistence;

import java.util.Locale;

import dev.processplatform.access.core.domain.model.PersonId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o caminho do e-mail à pessoa, em {@code EMAIL#<e-mail em minúsculas>} /
 * {@code LINK}. O e-mail mudado deixa o item antigo para trás, e quem lê
 * confere o e-mail atual da pessoa.
 */
@DynamoDbBean
public class EmailLinkItem {

  private String pk;
  private String sk;
  private String personId;

  static Key key(String email) {
    return AccessTable.key(AccessTable.email(email), AccessTable.LINK);
  }

  static EmailLinkItem of(String email, PersonId person) {
    EmailLinkItem item = new EmailLinkItem();
    item.pk = AccessTable.email(email);
    item.sk = AccessTable.LINK;
    item.personId = person.value();
    return item;
  }

  static String normalized(String email) {
    return email.strip().toLowerCase(Locale.ROOT);
  }

  PersonId person() {
    return new PersonId(personId);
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
}
