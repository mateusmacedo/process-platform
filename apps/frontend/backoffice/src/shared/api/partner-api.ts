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
import type { PartnerData, PartnerType } from './partner-contract';
import { toPartner, toPartnerPage } from './partner-contract-readers';

export interface PartnersListing extends InWorkspace {
  /** Só os parceiros deste tipo; sem ele, os dois tipos. */
  readonly type?: PartnerType;
}

/** Um parceiro novo; a descrição vazia não é enviada. */
export interface PartnerCreation extends InWorkspace {
  readonly type: PartnerType;
  readonly name: string;
  readonly description?: string;
}

/** Um parceiro do espaço, pelo id, com a revisão lida em `revision` (vai no `If-Match`). */
export interface PartnerRemoval extends InWorkspace {
  readonly partnerId: string;
  readonly revision: number;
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
  /** `409 conflict` quando outro parceiro do mesmo tipo já tem o nome. */
  readonly createPartner: (
    creation: PartnerCreation,
  ) => Promise<ApiResult<PartnerData>>;
  /** `409 conflict` quando outro parceiro do mesmo tipo já tem o nome. */
  readonly changePartner: (
    change: PartnerChange,
  ) => Promise<ApiResult<PartnerData>>;
  readonly removePartner: (removal: PartnerRemoval) => Promise<ApiResult<void>>;
}

function partnersPath(on: InWorkspace): string {
  return `${workspacePath(on)}/partners`;
}

function partnerPath(on: PartnerRemoval): string {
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
    createPartner: ({ workspaceId, type, name, description }) =>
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
        },
        read: nothing,
      }),
  };
}
