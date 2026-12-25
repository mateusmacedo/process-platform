import { partnerUses } from '../process-collaboration-partners';
import type { ServiceAnswer } from '../service-types';
import type { PartnerFields, PartnerType, StoredPartner } from './partners';
import type { JsonObject } from './records';
import {
  bodyOf,
  expectPrecondition,
  expectRevision,
  type ProcessHandlers,
  type ProcessRequest,
  refuseConflict,
  refuseInput,
} from './request';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const MAX_NAME_LENGTH = 80;
const MAX_DESCRIPTION_LENGTH = 2_000;

function checkedType(value: unknown): PartnerType {
  if (value === 'entity' || value === 'role') {
    return value;
  }
  return refuseInput('O tipo do parceiro é entity ou role.');
}

function trimmedText(value: unknown): string {
  return typeof value === 'string' ? value.trim() : '';
}

function checkedName(value: unknown): string {
  const name = trimmedText(value);
  if (name === '') {
    refuseInput('Informe o nome do parceiro.');
  }
  if (name.length > MAX_NAME_LENGTH) {
    refuseInput(
      `O nome do parceiro tem no máximo ${MAX_NAME_LENGTH} caracteres.`,
    );
  }
  return name;
}

/** A descrição vazia ou nula não fica: o parceiro volta com `null`. */
function checkedDescription(value: unknown): string | null {
  const description = trimmedText(value);
  if (description.length > MAX_DESCRIPTION_LENGTH) {
    refuseInput(
      `A descrição do parceiro tem no máximo ${MAX_DESCRIPTION_LENGTH} caracteres.`,
    );
  }
  return description === '' ? null : description;
}

/** As extensões do corpo, que o contrato já conferiu ser um objeto ou `null`. */
function extensionsOf(value: unknown): JsonObject {
  return (value ?? {}) as JsonObject;
}

interface PartnerPatch {
  readonly body: JsonObject;
  readonly current: StoredPartner;
}

/** O `PATCH` conferido: o campo ausente fica como está, e o tipo, quando vem, precisa ser o do parceiro. */
function patchedFields({ body, current }: PartnerPatch): PartnerFields {
  const type = body.type ?? current.type;
  if (type !== current.type) {
    refuseInput('O tipo do parceiro não muda.');
  }
  return {
    type: current.type,
    name: checkedName(body.name ?? current.name),
    description:
      'description' in body
        ? checkedDescription(body.description)
        : current.description,
    extensionElements:
      'extensionElements' in body
        ? extensionsOf(body.extensionElements)
        : current.extensionElements,
  };
}

interface NameCheck {
  readonly request: ProcessRequest;
  readonly fields: PartnerFields;
  /** O parceiro que está sendo alterado, que não conta como dono do nome. */
  readonly own?: StoredPartner;
}

/** O nome é único por tipo, sem diferença de maiúsculas: o repetido recebe `409 conflict`. */
function checkNameFree({ request, fields, own }: NameCheck): void {
  const owner = request.world.partners.named(fields);
  if (owner !== undefined && owner.partnerId !== own?.partnerId) {
    refuseConflict(
      'conflict',
      'Outro parceiro do mesmo tipo já tem esse nome neste espaço de trabalho.',
    );
  }
}

/** O parceiro do caminho, depois do `If-Match` (`428`), da existência (`404`) e da revisão (`412`), nessa ordem. */
function partnerToChange(request: ProcessRequest): StoredPartner {
  expectPrecondition(request);
  const current = request.world.partners.get(request.params.partnerId);
  expectRevision({ request, current: current.revision });
  return current;
}

function answerWith(status: number, partner: StoredPartner): ServiceAnswer {
  return { status, body: partner, revision: partner.revision };
}

function listPartners({ world, query }: ProcessRequest): ServiceAnswer {
  const type = query.get('type');
  const items =
    type === null
      ? world.partners.list()
      : world.partners.list(checkedType(type));
  return { status: OK, body: { items } };
}

function createPartner(request: ProcessRequest): ServiceAnswer {
  const body = bodyOf(request);
  const fields: PartnerFields = {
    type: checkedType(body.type),
    name: checkedName(body.name),
    description: checkedDescription(body.description),
    extensionElements: extensionsOf(body.extensionElements),
  };
  checkNameFree({ request, fields });
  return answerWith(CREATED, request.world.partners.create(fields));
}

/** Só a leitura de um parceiro diz quem o usa: a lista, a criação e a alteração saem sem o membro. */
function viewPartner({ world, params }: ProcessRequest): ServiceAnswer {
  const partner = world.partners.get(params.partnerId);
  const { partnerId, revision } = partner;
  const usedBy = partnerUses({ processes: world.all(), partnerId });
  return { status: OK, body: { ...partner, usedBy }, revision };
}

function changePartner(request: ProcessRequest): ServiceAnswer {
  const current = partnerToChange(request);
  const fields = patchedFields({ body: bodyOf(request), current });
  checkNameFree({ request, fields, own: current });
  return answerWith(OK, request.world.partners.update({ current, fields }));
}

/** O parceiro que uma versão publicada cita não sai: `409 partner_in_use`, com os processos na mensagem. */
function removePartner(request: ProcessRequest): ServiceAnswer {
  const { world } = request;
  const { partnerId } = partnerToChange(request);
  const uses = partnerUses({ processes: world.all(), partnerId });
  if (uses.length > 0) {
    const names = uses.map(({ name }) => `"${name}"`).join(', ');
    refuseConflict(
      'partner_in_use',
      `O parceiro não pode sair, porque versões publicadas o usam. Processos: ${names}.`,
    );
  }
  world.partners.remove(partnerId);
  return { status: NO_CONTENT };
}

/** Os parceiros do workspace: lista (com o filtro por tipo), criação, leitura (com o uso), alteração e remoção. */
export const PARTNER_HANDLERS: ProcessHandlers = {
  'get /partners': listPartners,
  'post /partners': createPartner,
  'get /partners/{partnerId}': viewPartner,
  'patch /partners/{partnerId}': changePartner,
  'delete /partners/{partnerId}': removePartner,
};
