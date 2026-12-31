import { type ApiResult, succeeded } from '@/shared/api/api-result';
import { ATTACHMENT_MAX_BYTES } from '@/shared/api/card-extras-api';

import type { Board } from '../model/board';
import type { CardExtraIntent } from './board-intents';
import {
  acceptCard,
  type FollowUp,
  type IntentRequest,
  localRefusal,
  type Outcome,
} from './intent-acceptance';

/** As intenções sobre os comentários, os anexos e o processo do card (início à mão e delegação). */
export type CardExtraRequest = CardExtraIntent;

type AttachmentIntent = Extract<CardExtraIntent, { kind: 'add-attachment' }>;

const DATA_URL_PREFIX = 'data:';
const BASE64_MARKER = ';base64';
const PAYLOAD_TOO_LARGE = 413;
const BAD_REQUEST = 400;

interface FilePayload {
  /** `type/subtype`, sem parâmetros; ausente quando o arquivo não disse. */
  readonly mediaType?: string;
  /** O arquivo em base64. */
  readonly content: string;
}

/** O arquivo de uma `data:` URL em base64; `null` quando a URL não é base64. */
function filePayloadOf(url: string): FilePayload | null {
  const comma = url.indexOf(',');
  if (comma < 0) {
    return null;
  }
  const header = url.slice(DATA_URL_PREFIX.length, comma);
  if (!header.endsWith(BASE64_MARKER)) {
    return null;
  }
  const mediaType = header.slice(0, -BASE64_MARKER.length).split(';')[0];
  return {
    mediaType: mediaType === '' ? undefined : mediaType,
    content: url.slice(comma + 1),
  };
}

function paddingOf(base64: string): number {
  if (base64.endsWith('==')) {
    return 2;
  }
  return base64.endsWith('=') ? 1 : 0;
}

/** Os bytes que o base64 representa, sem decodificar. */
export function decodedSize(base64: string): number {
  return Math.floor((base64.length * 3) / 4) - paddingOf(base64);
}

interface UnchangedParams<T> {
  readonly sent: Promise<ApiResult<T>>;
  /** O id do que a intenção criou, lido da resposta. */
  readonly createdId?: (value: T) => string;
  /** O que reler depois, como o card cuja contagem de anexos mudou. */
  readonly followUp?: () => FollowUp;
}

interface Identified {
  readonly id: string;
}

function idOf(value: Identified): string {
  return value.id;
}

/** A resposta que não muda o quadro na tela: o comentário ou o anexo, com o id do que foi criado. */
async function acceptUnchanged<T>(params: UnchangedParams<T>): Outcome {
  const result = await params.sent;
  if (!result.ok) {
    return result;
  }
  const { createdId, followUp } = params;
  return succeeded({
    apply: (board: Board) => board,
    createdId: createdId ? createdId(result.value) : undefined,
    followUp: followUp ? () => followUp() : undefined,
  });
}

function sendAttachment(params: IntentRequest<AttachmentIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const onCard = {
    workspaceId: scope.workspaceId,
    cardId: intent.cardId,
    idempotencyKey,
    name: intent.name,
  };
  const followUp = () => ({ cards: [intent.cardId] });
  if (!intent.url.startsWith(DATA_URL_PREFIX)) {
    return acceptUnchanged({
      sent: scope.api.cards.attachLink({ ...onCard, url: intent.url }),
      createdId: idOf,
      followUp,
    });
  }
  const file = filePayloadOf(intent.url);
  if (file === null) {
    return Promise.resolve(
      localRefusal({ status: BAD_REQUEST, code: 'invalid_input' }),
    );
  }
  if (decodedSize(file.content) > ATTACHMENT_MAX_BYTES) {
    return Promise.resolve(
      localRefusal({ status: PAYLOAD_TOO_LARGE, code: 'attachment_too_large' }),
    );
  }
  return acceptUnchanged({
    sent: scope.api.cards.attachFile({ ...onCard, ...file }),
    createdId: idOf,
    followUp,
  });
}

/**
 * Envia a intenção sobre os comentários, os anexos ou o processo do card. O arquivo grande demais é recusado antes do
 * envio, com o mesmo texto do `413` do serviço.
 */
export function sendCardExtraIntent(
  params: IntentRequest<CardExtraIntent>,
): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const cards = scope.api.cards;
  const onCard = {
    workspaceId: scope.workspaceId,
    cardId: intent.cardId,
    idempotencyKey,
  };
  switch (intent.kind) {
    case 'add-comment':
      return acceptUnchanged({
        sent: cards.addComment({ ...onCard, text: intent.text }),
        createdId: idOf,
      });
    case 'remove-comment':
      return acceptUnchanged({
        sent: cards.removeComment({
          ...onCard,
          commentId: intent.commentId,
          revision: intent.revision,
        }),
      });
    case 'add-attachment':
      return sendAttachment({ scope, intent, idempotencyKey });
    case 'remove-attachment':
      return acceptUnchanged({
        sent: cards.removeAttachment({
          ...onCard,
          attachmentId: intent.attachmentId,
        }),
        followUp: () => ({ cards: [intent.cardId] }),
      });
    case 'start-run':
      return acceptCard({
        scope,
        sent: cards.startCardRun({ ...onCard, bindingKey: intent.bindingKey }),
      });
    case 'delegate-task':
      return acceptCard({
        scope,
        sent: cards.delegateTask({ ...onCard, taskId: intent.taskId }),
        placement: { kind: 'end' },
        created: true,
      });
  }
}
