package dev.processplatform.access.adapters.out.persistence;

import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

@DynamoDbBean
public class PersonIdentityItem {

  private String pk;
  private String sk;
  private String issuer;
  private String subject;

  static Key key(PersonId person) {
    return AccessTable.key(AccessTable.person(person), AccessTable.IDENTITY);
  }

  static PersonIdentityItem of(PersonId person, ExternalIdentity identity) {
    PersonIdentityItem item = new PersonIdentityItem();
    item.pk = AccessTable.person(person);
    item.sk = AccessTable.IDENTITY;
    item.issuer = identity.issuer();
    item.subject = identity.subject();
    return item;
  }

  ExternalIdentity identity() {
    return new ExternalIdentity(issuer, subject);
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

  public String getIssuer() {
    return issuer;
  }

  public void setIssuer(String issuer) {
    this.issuer = issuer;
  }

  public String getSubject() {
    return subject;
  }

  public void setSubject(String subject) {
    this.subject = subject;
  }
}
