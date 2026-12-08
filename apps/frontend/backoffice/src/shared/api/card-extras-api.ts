import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';
import {
  type Command,
  call,
  cardPath,
  commandHeaders,
  nothing,
  type OnCard,
  segment,
  withQuery,
} from './board-routes';
import {
  type ActivityEntryData,
  type AttachmentData,
  type CommentData,
  toActivityEntry,
  toAttachment,
  toAttachments,
  toComment,
} from './card-extras-contract';
import type { FileDownload, HttpClient } from './http-client';

/** WHY: o teto do serviço `board` para um arquivo anexado, depois de decodificado; acima dele, `413`. */
export const ATTACHMENT_MAX_BYTES = 512_000;

export interface CardPageListing extends OnCard {
  readonly cursor?: string;
}

export interface CommentAddition extends OnCard, Command {
  readonly text: string;
}

export interface CommentRemoval extends OnCard, Command {
  readonly commentId: string;
}

export interface FileAttachment extends OnCard, Command {
  readonly name: string;
  /** `type/subtype`, sem parâmetros; sem ele, o serviço guarda como `application/octet-stream`. */
  readonly mediaType?: string;
  /** O arquivo em base64. */
  readonly content: string;
}

export interface LinkAttachment extends OnCard, Command {
  readonly name: string;
  /** Endereço `http` ou `https` completo. */
  readonly url: string;
}

export interface AttachmentRef extends OnCard {
  readonly attachmentId: string;
}

export interface AttachmentRemoval extends AttachmentRef, Command {}

/** O que o cartão tem fora do item dele: comentários, anexos e histórico. */
export interface CardExtrasApi {
  /** Comentários do mais antigo ao mais recente, de 20 em 20. */
  readonly listComments: (
    listing: CardPageListing,
  ) => Promise<ApiResult<Page<CommentData>>>;
  readonly addComment: (
    addition: CommentAddition,
  ) => Promise<ApiResult<CommentData>>;
  readonly removeComment: (removal: CommentRemoval) => Promise<ApiResult<void>>;
  readonly listAttachments: (
    card: OnCard,
  ) => Promise<ApiResult<readonly AttachmentData[]>>;
  readonly attachFile: (
    attachment: FileAttachment,
  ) => Promise<ApiResult<AttachmentData>>;
  readonly attachLink: (
    attachment: LinkAttachment,
  ) => Promise<ApiResult<AttachmentData>>;
  readonly removeAttachment: (
    removal: AttachmentRemoval,
  ) => Promise<ApiResult<void>>;
  /** O arquivo do anexo, com o nome que o serviço deu a ele. */
  readonly downloadAttachment: (
    attachment: AttachmentRef,
  ) => Promise<ApiResult<FileDownload>>;
  /** Histórico do registro mais recente ao mais antigo, de 20 em 20. */
  readonly listActivity: (
    listing: CardPageListing,
  ) => Promise<ApiResult<Page<ActivityEntryData>>>;
}

interface PagePathParams {
  readonly listing: CardPageListing;
  /** A coleção do cartão, como `comments`. */
  readonly resource: string;
}

function pagePath({ listing, resource }: PagePathParams): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${cardPath(listing)}/${resource}`, query });
}

function attachmentPath(attachment: AttachmentRef): string {
  return `${cardPath(attachment)}/attachments/${segment(attachment.attachmentId)}`;
}

function readComments(body: unknown): Page<CommentData> | null {
  return toPage({ value: body, read: toComment });
}

function readActivity(body: unknown): Page<ActivityEntryData> | null {
  return toPage({ value: body, read: toActivityEntry });
}

type CommentRoutes = Pick<
  CardExtrasApi,
  'listComments' | 'addComment' | 'removeComment'
>;

function createCommentRoutes(client: HttpClient): CommentRoutes {
  return {
    listComments: (listing) =>
      call({
        client,
        request: {
          method: 'GET',
          path: pagePath({ listing, resource: 'comments' }),
        },
        read: readComments,
      }),
    addComment: (addition) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(addition)}/comments`,
          body: { text: addition.text },
          ...commandHeaders(addition),
        },
        read: toComment,
      }),
    removeComment: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `${cardPath(removal)}/comments/${segment(removal.commentId)}`,
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
  };
}

/** O cliente dos comentários, dos anexos e do histórico do cartão sobre o cliente da API do painel. */
export function createCardExtrasApi(client: HttpClient): CardExtrasApi {
  return {
    ...createCommentRoutes(client),
    listAttachments: (card) =>
      call({
        client,
        request: { method: 'GET', path: `${cardPath(card)}/attachments` },
        read: toAttachments,
      }),
    attachFile: (attachment) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(attachment)}/attachments`,
          body: {
            name: attachment.name,
            mediaType: attachment.mediaType,
            content: attachment.content,
          },
          ...commandHeaders(attachment),
        },
        read: toAttachment,
      }),
    attachLink: (attachment) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(attachment)}/attachments/links`,
          body: { name: attachment.name, url: attachment.url },
          ...commandHeaders(attachment),
        },
        read: toAttachment,
      }),
    removeAttachment: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: attachmentPath(removal),
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
    downloadAttachment: (attachment) =>
      client.download(`${attachmentPath(attachment)}/content`),
    listActivity: (listing) =>
      call({
        client,
        request: {
          method: 'GET',
          path: pagePath({ listing, resource: 'activity' }),
        },
        read: readActivity,
      }),
  };
}
