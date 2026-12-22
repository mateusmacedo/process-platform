package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

@DynamoDbBean
public class IdentityLinkItem {

  private String pk;
  private String sk;
  private String personId;

  static Key key(ExternalIdentity identity) {
    return AccessTable.key(AccessTable.identityKey(identity), AccessTable.LINK);
  }

  static IdentityLinkItem of(ExternalIdentity identity, PersonId person) {
    IdentityLinkItem item = new IdentityLinkItem();
    item.pk = AccessTable.identityKey(identity);
    item.sk = AccessTable.LINK;
    item.personId = person.value();
    return item;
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
