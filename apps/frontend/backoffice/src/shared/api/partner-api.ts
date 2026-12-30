import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import {
  call,
  type InWorkspace,
  nothing,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient } from './http-client';
import type {
  PartnerData,
  PartnerDetails,
  PartnerType,
} from './partner-contract';
import {
  toPartner,
  toPartnerDetails,
  toPartnerPage,
} from './partner-contract-readers';

export interface PartnersListing extends InWorkspace {
  /** Só os parceiros deste tipo; sem ele, os dois tipos. */
  readonly type?: PartnerType;
}

/** Um parceiro novo; a descrição vazia não é enviada. */
export interface PartnerCreation extends InWorkspace {
  readonly type: PartnerType;
  readonly name: string;
  readonly description?: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** Um parceiro do espaço, pelo id. */
export interface OnPartner extends InWorkspace {
  readonly partnerId: string;
}

/** Um parceiro do espaço com a revisão lida em `revision` (vai no `If-Match`). */
export interface PartnerRemoval extends OnPartner {
  readonly revision: number;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/**
 * A alteração de um parceiro. O tipo não muda, a descrição vazia a tira, e os valores de extensão, que o painel não
 * manda, continuam como estão.
 */
export interface PartnerChange extends PartnerRemoval {
  readonly name: string;
  readonly description: string;
}

/** Os parceiros do espaço de trabalho no serviço `process`, pelo BFF. */
export interface PartnerApi {
  readonly listPartners: (
    listing: PartnersListing,
  ) => Promise<ApiResult<Page<PartnerData>>>;
  /** O parceiro com os processos que o usam, que a lista não traz. */
  readonly readPartner: (on: OnPartner) => Promise<ApiResult<PartnerDetails>>;
  /** `409 conflict` quando outro parceiro do mesmo tipo já tem o nome. */
  readonly createPartner: (
    creation: PartnerCreation,
  ) => Promise<ApiResult<PartnerData>>;
  /** `409 conflict` quando outro parceiro do mesmo tipo já tem o nome. */
  readonly changePartner: (
    change: PartnerChange,
  ) => Promise<ApiResult<PartnerData>>;
  /** `409 partner_in_use` quando uma versão publicada de processo cita o parceiro. */
  readonly removePartner: (removal: PartnerRemoval) => Promise<ApiResult<void>>;
}

function partnersPath(on: InWorkspace): string {
  return `${workspacePath(on)}/partners`;
}

function partnerPath(on: OnPartner): string {
  return `${partnersPath(on)}/${segment(on.partnerId)}`;
}

function listingPath({ workspaceId, type }: PartnersListing): string {
  const query = new URLSearchParams();
  if (type !== undefined) {
    query.set('type', type);
  }
  return withQuery({ path: partnersPath({ workspaceId }), query });
}

/** O cliente dos parceiros sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createPartnerApi(client: HttpClient): PartnerApi {
  return {
    listPartners: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toPartnerPage,
      }),
    readPartner: (on) =>
      call({
        client,
        request: { method: 'GET', path: partnerPath(on) },
        read: toPartnerDetails,
      }),
    createPartner: ({ workspaceId, type, name, description, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: partnersPath({ workspaceId }),
          body: {
            type,
            name,
            ...(description === undefined ? {} : { description }),
          },
          idempotencyKey,
        },
        read: toPartner,
      }),
    changePartner: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: partnerPath(change),
          body: { name: change.name, description: change.description },
          ifMatch: change.revision,
          idempotencyKey: change.idempotencyKey,
        },
        read: toPartner,
      }),
    removePartner: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: partnerPath(removal),
          ifMatch: removal.revision,
          idempotencyKey: removal.idempotencyKey,
        },
        read: nothing,
      }),
  };
}
