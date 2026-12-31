import { notFound } from '../service-refusal';
import {
  type BoardAnswer,
  type BoardRequest,
  bodyOf,
  cardOfPath,
  expectRevision,
  type HandlerTable,
  newId,
} from './handler';
import type { AttachmentRecord, CommentRecord } from './records';
import { attachmentView } from './views';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const OCTET_STREAM = 'application/octet-stream';

/** WHY: o comentário não se edita, só se exclui; a revisão dele é sempre a primeira. */
const COMMENT_REVISION = 1;

function commentView(comment: CommentRecord) {
  return { ...comment, revision: COMMENT_REVISION };
}

function listComments(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  const items = request.world.comments.filter(
    (comment) => comment.cardId === card.id,
  );
  return {
    status: OK,
    body: { items: items.map(commentView), nextCursor: null },
  };
}

function addComment(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  const comment: CommentRecord = {
    id: newId('comment'),
    cardId: card.id,
    authorId: request.world.actor,
    text: bodyOf(request).requiredText('text'),
    createdAt: new Date().toISOString(),
  };
  request.world.addComment(comment);
  return { status: CREATED, body: commentView(comment) };
}

function removeComment(request: BoardRequest): BoardAnswer {
  cardOfPath(request);
  expectRevision({ request, current: COMMENT_REVISION });
  request.world.removeComment(request.params.commentId);
  return { status: NO_CONTENT };
}

function attachmentsOfCard(request: BoardRequest): AttachmentRecord[] {
  const card = cardOfPath(request);
  return request.world.attachments.filter(
    (attachment) => attachment.cardId === card.id,
  );
}

function listAttachments(request: BoardRequest): BoardAnswer {
  return {
    status: OK,
    body: { items: attachmentsOfCard(request).map(attachmentView) },
  };
}

interface NewAttachment {
  readonly request: BoardRequest;
  readonly attachment: AttachmentRecord;
}

function attach({ request, attachment }: NewAttachment): BoardAnswer {
  request.world.addAttachment(attachment);
  request.world.recordActivity({
    card: cardOfPath(request),
    type: 'card.attachment-added.v1',
    body: { name: attachment.name },
  });
  return { status: CREATED, body: attachmentView(attachment) };
}

function attachFile(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  const body = bodyOf(request);
  const content = Buffer.from(body.requiredText('content'), 'base64');
  return attach({
    request,
    attachment: {
      id: newId('attachment'),
      cardId: card.id,
      name: body.requiredText('name'),
      kind: 'file',
      mediaType: body.text('mediaType') ?? OCTET_STREAM,
      size: content.length,
      url: null,
      addedBy: request.world.actor,
      addedAt: new Date().toISOString(),
      content,
    },
  });
}

function attachLink(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  const body = bodyOf(request);
  return attach({
    request,
    attachment: {
      id: newId('attachment'),
      cardId: card.id,
      name: body.requiredText('name'),
      kind: 'link',
      mediaType: null,
      size: null,
      url: body.requiredText('url'),
      addedBy: request.world.actor,
      addedAt: new Date().toISOString(),
      content: null,
    },
  });
}

function attachmentOf(request: BoardRequest): AttachmentRecord | undefined {
  return attachmentsOfCard(request).find(
    (item) => item.id === request.params.attachmentId,
  );
}

function detach(request: BoardRequest): BoardAnswer {
  const attachment = attachmentOf(request);
  if (attachment !== undefined) {
    request.world.removeAttachment(attachment.id);
    request.world.recordActivity({
      card: cardOfPath(request),
      type: 'card.attachment-removed.v1',
      body: { name: attachment.name },
    });
  }
  return { status: NO_CONTENT };
}

function download(request: BoardRequest): BoardAnswer {
  const attachment = attachmentOf(request);
  if (attachment === undefined || attachment.content === null) {
    throw notFound('Anexo não encontrado.');
  }
  const binary = {
    content: attachment.content,
    mediaType: attachment.mediaType ?? OCTET_STREAM,
    name: attachment.name,
  };
  return { status: OK, binary };
}

function listActivity(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  const items = request.world.activityOf(card.id);
  return {
    status: OK,
    body: { items: items.map((item) => ({ ...item })), nextCursor: null },
  };
}

/** Os handlers dos comentários, dos anexos (arquivo, link e download) e do histórico do card. */
export const CARD_CONTENT_HANDLERS: HandlerTable = {
  'get /cards/{cardId}/comments': listComments,
  'post /cards/{cardId}/comments': addComment,
  'delete /cards/{cardId}/comments/{commentId}': removeComment,
  'get /cards/{cardId}/attachments': listAttachments,
  'post /cards/{cardId}/attachments': attachFile,
  'post /cards/{cardId}/attachments/links': attachLink,
  'delete /cards/{cardId}/attachments/{attachmentId}': detach,
  'get /cards/{cardId}/attachments/{attachmentId}/content': download,
  'get /cards/{cardId}/activity': listActivity,
};
