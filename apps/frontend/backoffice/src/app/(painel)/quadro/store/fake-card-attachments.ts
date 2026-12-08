import { type ApiResult, succeeded } from '@/shared/api/api-result';
import {
  ATTACHMENT_MAX_BYTES,
  type CardExtrasApi,
} from '@/shared/api/card-extras-api';
import type { AttachmentData } from '@/shared/api/card-extras-contract';

import {
  CURRENT_PERSON_ID,
  type FakeAttachment,
  NOT_FOUND,
  refusal,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';

type AttachmentsApi = Pick<
  CardExtrasApi,
  | 'listAttachments'
  | 'attachFile'
  | 'attachLink'
  | 'removeAttachment'
  | 'downloadAttachment'
>;

interface AttachmentOfParams {
  readonly cardId: string;
  readonly attachment: FakeAttachment;
}

function attachmentOf({
  cardId,
  attachment,
}: AttachmentOfParams): AttachmentData {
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

interface AddAttachmentParams {
  readonly world: FakeWorld;
  readonly cardId: string;
  readonly attachment: FakeAttachment;
}

/** Guarda o anexo no card, sem mudar a revisão dele, e devolve o anexo como o serviço o mostra. */
function addAttachment({
  world,
  cardId,
  attachment,
}: AddAttachmentParams): ApiResult<AttachmentData> {
  world.changeCard({
    cardId,
    change: (card) => ({
      ...card,
      attachments: [...card.attachments, attachment],
    }),
  });
  return succeeded(attachmentOf({ cardId, attachment }));
}

interface DropAttachmentParams {
  readonly world: FakeWorld;
  readonly cardId: string;
  readonly attachmentId: string;
}

/** Tira o anexo do card, sem mudar a revisão dele. */
function dropAttachment({
  world,
  cardId,
  attachmentId,
}: DropAttachmentParams): void {
  world.changeCard({
    cardId,
    change: (card) => ({
      ...card,
      attachments: card.attachments.filter((one) => one.id !== attachmentId),
    }),
  });
}

function attachFileRoute(world: FakeWorld): CardExtrasApi['attachFile'] {
  return (attachment) =>
    world.handle({
      call: { method: 'attachFile', ...attachment },
      run: () =>
        world.onCard({
          cardId: attachment.cardId,
          run: ({ card }) => {
            if (atob(attachment.content).length > ATTACHMENT_MAX_BYTES) {
              return refusal({ status: 413, code: 'attachment_too_large' });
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
            return addAttachment({ world, cardId: card.id, attachment: file });
          },
        }),
    });
}

function attachLinkRoute(world: FakeWorld): CardExtrasApi['attachLink'] {
  return (attachment) =>
    world.handle({
      call: { method: 'attachLink', ...attachment },
      run: () =>
        world.onCard({
          cardId: attachment.cardId,
          run: ({ card }) => {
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
            return addAttachment({ world, cardId: card.id, attachment: link });
          },
        }),
    });
}

function removeAttachmentRoute(
  world: FakeWorld,
): CardExtrasApi['removeAttachment'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeAttachment', ...removal },
      run: () =>
        world.onCard({
          cardId: removal.cardId,
          run: ({ card }) => {
            const known = card.attachments.some(
              (one) => one.id === removal.attachmentId,
            );
            if (!known) {
              return refusal(NOT_FOUND);
            }
            dropAttachment({
              world,
              cardId: card.id,
              attachmentId: removal.attachmentId,
            });
            return succeeded(undefined);
          },
        }),
    });
}

function downloadAttachmentRoute(
  world: FakeWorld,
): CardExtrasApi['downloadAttachment'] {
  return (request) =>
    world.handle({
      call: { method: 'downloadAttachment' },
      run: () =>
        world.onCard({
          cardId: request.cardId,
          run: ({ card }) => {
            const file = card.attachments.find(
              (one) => one.id === request.attachmentId && one.kind === 'file',
            );
            if (!file) {
              return refusal(NOT_FOUND);
            }
            const blob = new Blob([atob(file.content)], {
              type: file.mediaType,
            });
            return succeeded({ blob, fileName: file.name });
          },
        }),
    });
}

export function createFakeAttachments(world: FakeWorld): AttachmentsApi {
  return {
    listAttachments: (query) =>
      world.handle({
        call: { method: 'listAttachments' },
        run: () =>
          world.onCard({
            cardId: query.cardId,
            run: ({ card }) =>
              succeeded(
                card.attachments.map((attachment) =>
                  attachmentOf({ cardId: card.id, attachment }),
                ),
              ),
          }),
      }),
    attachFile: attachFileRoute(world),
    attachLink: attachLinkRoute(world),
    removeAttachment: removeAttachmentRoute(world),
    downloadAttachment: downloadAttachmentRoute(world),
  };
}
