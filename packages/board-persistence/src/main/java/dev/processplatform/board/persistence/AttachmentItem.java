package dev.processplatform.board.persistence;

import java.time.Instant;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.Attachment.StoredFile;
import dev.processplatform.board.core.domain.model.Attachment.WebLink;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o anexo fica na partição do cartão, em {@code ATTACHMENT#<id>}, e
 * guarda o nome, quem o anexou e quando; o arquivo guarda também o tipo de
 * mídia e o tamanho, e o link, o endereço. O conteúdo do arquivo não entra no
 * item (ADR 0036).
 */
@DynamoDbBean
public class AttachmentItem {

  static final String FILE = "file";
  static final String LINK = "link";

  private String pk;
  private String sk;
  private String attachmentId;
  private String cardId;
  private String name;
  private String kind;
  private String mediaType;
  private Long size;
  private String url;
  private String addedBy;
  private String addedAt;

  static AttachmentItem of(WorkspaceId workspace, Attachment attachment) {
    AttachmentItem item = new AttachmentItem();
    item.pk = BoardTable.card(workspace, attachment.card());
    item.sk = BoardTable.attachment(attachment.id());
    item.attachmentId = attachment.id().value();
    item.cardId = attachment.card().value();
    item.name = attachment.name();
    item.addedBy = attachment.addedBy().value();
    item.addedAt = attachment.addedAt().toString();
    if (attachment
        .source() instanceof StoredFile(String fileMediaType, long fileSize)) {
      item.kind = FILE;
      item.mediaType = fileMediaType;
      item.size = fileSize;
    }
    if (attachment.source() instanceof WebLink link) {
      item.kind = LINK;
      item.url = link.url();
    }
    return item;
  }

  Attachment toAttachment() {
    Attachment.Source source = FILE.equals(kind)
        ? new StoredFile(mediaType, size)
        : new WebLink(url);
    return new Attachment(new AttachmentId(attachmentId), new CardId(cardId),
        name, source, new PersonId(addedBy), Instant.parse(addedAt));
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

  public String getAttachmentId() {
    return attachmentId;
  }

  public void setAttachmentId(String attachmentId) {
    this.attachmentId = attachmentId;
  }

  public String getCardId() {
    return cardId;
  }

  public void setCardId(String cardId) {
    this.cardId = cardId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getKind() {
    return kind;
  }

  public void setKind(String kind) {
    this.kind = kind;
  }

  public String getMediaType() {
    return mediaType;
  }

  public void setMediaType(String mediaType) {
    this.mediaType = mediaType;
  }

  public Long getSize() {
    return size;
  }

  public void setSize(Long size) {
    this.size = size;
  }

  public String getUrl() {
    return url;
  }

  public void setUrl(String url) {
    this.url = url;
  }

  public String getAddedBy() {
    return addedBy;
  }

  public void setAddedBy(String addedBy) {
    this.addedBy = addedBy;
  }

  public String getAddedAt() {
    return addedAt;
  }

  public void setAddedAt(String addedAt) {
    this.addedAt = addedAt;
  }
}
