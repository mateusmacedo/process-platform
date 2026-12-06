import { succeeded } from '@/shared/api/api-result';
import type { CardExtrasApi } from '@/shared/api/card-extras-api';
import { ATTACHMENT_MAX_BYTES } from '@/shared/api/card-extras-api';
import type {
  AttachmentData,
  CommentData,
} from '@/shared/api/card-extras-contract';
import type { CardLegacyApi } from '@/shared/api/legacy-api';
import { isRecord } from '@/shared/process/stored-values';
import {
  CURRENT_PERSON_ID,
  type FakeAttachment,
  type FakeComment,
  pageOf,
  refusal,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { changedCard } from './fake-card-core';

function commentOf(cardId: string, comment: FakeComment): CommentData {
  return { ...comment, cardId };
}

function attachmentOf(
  cardId: string,
  attachment: FakeAttachment,
): AttachmentData {
  const isFile = attachment.kind === 'file';
  return {
    id: attachment.id,
    cardId,
    name: attachment.name,
    kind: attachment.kind,
    mediaType: isFile ? attachment.mediaType : null,
    size: isFile ? atob(attachment.content).length : null,
    url: attachment.url,
    addedBy: attachment.addedBy,
    addedAt: attachment.addedAt,
  };
}

/** Os comentários, os anexos, o histórico semeado e os campos de transição do card. */
export function createFakeCardExtras(
  world: FakeWorld,
): CardExtrasApi & CardLegacyApi {
  const { handle, onCard } = world;
  return {
    listComments: (listing) =>
      handle({ method: 'listComments' }, () =>
        onCard(listing.cardId, ({ card }) => {
          const page = pageOf(
            card.comments,
            listing.cursor,
            world.settings.pageSize,
          );
          const items = page.items.map((one) => commentOf(card.id, one));
          return succeeded({ items, nextCursor: page.nextCursor });
        }),
      ),
    addComment: (addition) =>
      handle({ method: 'addComment', ...addition }, () =>
        onCard(addition.cardId, ({ card }) => {
          const comment: FakeComment = {
            id: world.nextId('m'),
            authorId: CURRENT_PERSON_ID,
            text: addition.text,
            createdAt: world.now(),
          };
          card.comments.push(comment);
          return succeeded(commentOf(card.id, comment));
        }),
      ),
    removeComment: (removal) =>
      handle({ method: 'removeComment', ...removal }, () =>
        onCard(removal.cardId, ({ card }) => {
          const comment = card.comments.find(
            (one) => one.id === removal.commentId,
          );
          if (!comment) {
            return refusal(404, 'not_found');
          }
          if (comment.authorId !== CURRENT_PERSON_ID) {
            return refusal(403, 'forbidden');
          }
          card.comments = card.comments.filter((one) => one !== comment);
          return succeeded(undefined);
        }),
      ),
    listAttachments: (query) =>
      handle({ method: 'listAttachments' }, () =>
        onCard(query.cardId, ({ card }) =>
          succeeded(card.attachments.map((one) => attachmentOf(card.id, one))),
        ),
      ),
    attachFile: (attachment) =>
      handle({ method: 'attachFile', ...attachment }, () =>
        onCard(attachment.cardId, ({ card }) => {
          if (atob(attachment.content).length > ATTACHMENT_MAX_BYTES) {
            return refusal(413, 'attachment_too_large');
          }
          const file: FakeAttachment = {
            id: world.nextId('a'),
            name: attachment.name,
            kind: 'file',
            mediaType: attachment.mediaType ?? 'application/octet-stream',
            url: null,
            content: attachment.content,
            addedBy: CURRENT_PERSON_ID,
            addedAt: world.now(),
          };
          card.attachments.push(file);
          return succeeded(attachmentOf(card.id, file));
        }),
      ),
    attachLink: (attachment) =>
      handle({ method: 'attachLink', ...attachment }, () =>
        onCard(attachment.cardId, ({ card }) => {
          const link: FakeAttachment = {
            id: world.nextId('a'),
            name: attachment.name,
            kind: 'link',
            mediaType: '',
            url: attachment.url,
            content: '',
            addedBy: CURRENT_PERSON_ID,
            addedAt: world.now(),
          };
          card.attachments.push(link);
          return succeeded(attachmentOf(card.id, link));
        }),
      ),
    removeAttachment: (removal) =>
      handle({ method: 'removeAttachment', ...removal }, () =>
        onCard(removal.cardId, ({ card }) => {
          const known = card.attachments.some(
            (one) => one.id === removal.attachmentId,
          );
          if (!known) {
            return refusal(404, 'not_found');
          }
          card.attachments = card.attachments.filter(
            (one) => one.id !== removal.attachmentId,
          );
          return succeeded(undefined);
        }),
      ),
    downloadAttachment: (request) =>
      handle({ method: 'downloadAttachment' }, () =>
        onCard(request.cardId, ({ card }) => {
          const file = card.attachments.find(
            (one) => one.id === request.attachmentId && one.kind === 'file',
          );
          if (!file) {
            return refusal(404, 'not_found');
          }
          const blob = new Blob([atob(file.content)], {
            type: file.mediaType,
          });
          return succeeded({ blob, fileName: file.name });
        }),
      ),
    listActivity: (listing) =>
      handle({ method: 'listActivity' }, () =>
        onCard(listing.cardId, ({ card }) => {
          const entries = world.activity.get(card.id) ?? [];
          return succeeded(
            pageOf(entries, listing.cursor, world.settings.pageSize),
          );
        }),
      ),
    storeCardLegacy: (choice) =>
      handle({ method: 'storeCardLegacy', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const value = isRecord(choice.value) ? choice.value : null;
          if (choice.field === 'process') {
            found.card.legacyProcess = value;
          } else {
            found.card.legacyStepOf = value;
          }
          return changedCard(found);
        }),
      ),
  };
}
