import {
  type BoardAnswer,
  type BoardRequest,
  bodyOf,
  type HandlerTable,
  newId,
  requiredText,
  textOf,
  workspaceOf,
} from './handler';
import type { AttachmentRecord, CardRecord } from './records';
import { attachmentView } from './views';
import { BoardRefusal } from './world';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const NOT_FOUND = 404;
const OCTET_STREAM = 'application/octet-stream';

function readCard(request: BoardRequest): CardRecord {
  return request.world.card(workspaceOf(request), request.params.cardId);
}

function listComments(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const items = request.world.comments.filter(
    (comment) => comment.cardId === card.id,
  );
  return {
    status: OK,
    body: { items: items.map((item) => ({ ...item })), nextCursor: null },
  };
}

function addComment(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const comment = {
    id: newId('comment'),
    cardId: card.id,
    authorId: request.world.actor,
    text: requiredText(bodyOf(request), 'text'),
    createdAt: new Date().toISOString(),
  };
  request.world.comments.push(comment);
  return { status: CREATED, body: { ...comment } };
}

function removeComment(request: BoardRequest): BoardAnswer {
  readCard(request);
  const kept = request.world.comments.filter(
    (comment) => comment.id !== request.params.commentId,
  );
  request.world.comments.splice(0, request.world.comments.length, ...kept);
  return { status: NO_CONTENT };
}

function attachmentsOf(
  request: BoardRequest,
  card: CardRecord,
): AttachmentRecord[] {
  return request.world.attachments.filter(
    (attachment) => attachment.cardId === card.id,
  );
}

function listAttachments(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  return {
    status: OK,
    body: { items: attachmentsOf(request, card).map(attachmentView) },
  };
}

function attach(
  request: BoardRequest,
  attachment: AttachmentRecord,
): BoardAnswer {
  request.world.attachments.push(attachment);
  const card = readCard(request);
  request.world.recordActivity({
    card,
    type: 'card.attachment-added.v1',
    body: { name: attachment.name },
  });
  return { status: CREATED, body: attachmentView(attachment) };
}

function attachFile(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const body = bodyOf(request);
  const content = Buffer.from(requiredText(body, 'content'), 'base64');
  return attach(request, {
    id: newId('attachment'),
    cardId: card.id,
    name: requiredText(body, 'name'),
    kind: 'file',
    mediaType: textOf(body, 'mediaType') ?? OCTET_STREAM,
    size: content.length,
    url: null,
    addedBy: request.world.actor,
    addedAt: new Date().toISOString(),
    content,
  });
}

function attachLink(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const body = bodyOf(request);
  return attach(request, {
    id: newId('attachment'),
    cardId: card.id,
    name: requiredText(body, 'name'),
    kind: 'link',
    mediaType: null,
    size: null,
    url: requiredText(body, 'url'),
    addedBy: request.world.actor,
    addedAt: new Date().toISOString(),
    content: null,
  });
}

function attachmentOf(request: BoardRequest): AttachmentRecord | undefined {
  const card = readCard(request);
  return attachmentsOf(request, card).find(
    (item) => item.id === request.params.attachmentId,
  );
}

function detach(request: BoardRequest): BoardAnswer {
  const attachment = attachmentOf(request);
  if (attachment !== undefined) {
    const kept = request.world.attachments.filter(
      (item) => item !== attachment,
    );
    request.world.attachments.splice(
      0,
      request.world.attachments.length,
      ...kept,
    );
    request.world.recordActivity({
      card: readCard(request),
      type: 'card.attachment-removed.v1',
      body: { name: attachment.name },
    });
  }
  return { status: NO_CONTENT };
}

function download(request: BoardRequest): BoardAnswer {
  const attachment = attachmentOf(request);
  if (attachment === undefined || attachment.content === null) {
    throw new BoardRefusal(NOT_FOUND, 'not_found', 'Anexo não encontrado.');
  }
  const binary = {
    content: attachment.content,
    mediaType: attachment.mediaType ?? OCTET_STREAM,
    name: attachment.name,
  };
  return { status: OK, binary };
}

function listActivity(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const items = request.world.activity.get(card.id) ?? [];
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
