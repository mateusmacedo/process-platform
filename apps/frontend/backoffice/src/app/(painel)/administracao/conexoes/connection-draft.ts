import type {
  ConnectionChange,
  ConnectionCreation,
} from '@/shared/api/connection-api';
import {
  CONNECTION_CAPACITY_DEFAULT,
  CONNECTION_RATE_DEFAULT,
  CONNECTION_TYPES,
  type ConnectionData,
  type ConnectionType,
} from '@/shared/api/connection-contract';
import { knownOption } from '@/shared/process/stored-values';

/**
 * O que o formulário guarda enquanto a pessoa digita. Os nomes dos campos são os do corpo da API, para o motivo que o
 * serviço recusa chegar ao campo certo. A capacidade e as chamadas por minuto ficam como texto, o que o campo numérico
 * entrega, e os domínios dos destinatários como o texto da caixa, um por linha.
 */
export interface ConnectionDraft {
  readonly name: string;
  readonly type: ConnectionType;
  readonly destination: string;
  readonly capacity: string;
  readonly ratePerMinute: string;
  /** Só `email`. */
  readonly allowedRecipientDomains: string;
  readonly idempotencyHeader: string;
  readonly authHeader: string;
  /** Só de escrita: nasce vazio, até na edição, e nunca é preenchido com valor vindo da API. */
  readonly secret: string;
}

export type DraftField = keyof ConnectionDraft;

/** O motivo de cada campo recusado, por nome de campo. */
export type DraftProblems = Readonly<Partial<Record<DraftField, string>>>;

export function emptyDraft(): ConnectionDraft {
  return {
    name: '',
    type: 'http',
    destination: '',
    capacity: String(CONNECTION_CAPACITY_DEFAULT),
    ratePerMinute: String(CONNECTION_RATE_DEFAULT),
    allowedRecipientDomains: '',
    idempotencyHeader: '',
    authHeader: '',
    secret: '',
  };
}

/** O formulário de edição: os valores da conexão e o segredo vazio, porque a API nunca o devolve. */
export function draftOf(connection: ConnectionData): ConnectionDraft {
  return {
    name: connection.name,
    type: connection.type,
    destination: connection.destination,
    capacity: String(connection.capacity),
    ratePerMinute: String(connection.ratePerMinute),
    allowedRecipientDomains: connection.allowedRecipientDomains.join('\n'),
    idempotencyHeader: connection.idempotencyHeader ?? '',
    authHeader: connection.authHeader ?? '',
    secret: '',
  };
}

export interface FieldChange {
  readonly draft: ConnectionDraft;
  readonly field: DraftField;
  readonly value: string;
}

/** O formulário com o campo trocado; um tipo que não é de conexão deixa o formulário como estava. */
export function withField({
  draft,
  field,
  value,
}: FieldChange): ConnectionDraft {
  if (field !== 'type') {
    return { ...draft, [field]: value };
  }
  const type = knownOption({ value, options: CONNECTION_TYPES });
  return type === undefined ? draft : { ...draft, type };
}

function capacityOf(draft: ConnectionDraft): number {
  return Number(draft.capacity.trim());
}

function ratePerMinuteOf(draft: ConnectionDraft): number {
  return Number(draft.ratePerMinute.trim());
}

const DOMAIN_SEPARATORS = /[\s,;]+/;

/** Os domínios digitados: um por linha, aceitando também vírgula, ponto e vírgula e espaço entre eles. */
export function domainsOf(draft: ConnectionDraft): string[] {
  return draft.allowedRecipientDomains
    .split(DOMAIN_SEPARATORS)
    .filter((domain) => domain !== '');
}

function trimmedOrUndefined(value: string): string | undefined {
  const trimmed = value.trim();
  return trimmed === '' ? undefined : trimmed;
}

/** O segredo é enviado como foi digitado, sem aparar: espaço na ponta pode fazer parte dele. */
function secretOf(draft: ConnectionDraft): string | undefined {
  return draft.secret === '' ? undefined : draft.secret;
}

export interface CreationOfParams {
  readonly workspaceId: string;
  readonly draft: ConnectionDraft;
}

/**
 * O pedido de criação: os cabeçalhos e o segredo só vão em `http`, os domínios dos destinatários só em `email`, e o que
 * ficou vazio não é enviado.
 */
export function creationOf({
  workspaceId,
  draft,
}: CreationOfParams): Omit<ConnectionCreation, 'idempotencyKey'> {
  const base = {
    workspaceId,
    name: draft.name.trim(),
    type: draft.type,
    destination: draft.destination.trim(),
    capacity: capacityOf(draft),
    ratePerMinute: ratePerMinuteOf(draft),
  };
  if (draft.type !== 'http') {
    return { ...base, allowedRecipientDomains: domainsOf(draft) };
  }
  return {
    ...base,
    idempotencyHeader: trimmedOrUndefined(draft.idempotencyHeader),
    authHeader: trimmedOrUndefined(draft.authHeader),
    secret: secretOf(draft),
  };
}

export interface ChangeOfParams {
  readonly connection: ConnectionData;
  readonly draft: ConnectionDraft;
}

/**
 * O pedido de alteração: os domínios dos destinatários vão sempre em `email` (lista vazia aceita qualquer destinatário),
 * e um cabeçalho apagado vai como texto vazio, que o serviço entende como limpar. O segredo só
 * vai quando a pessoa digitou um novo (vazio mantém o atual), e, com o cabeçalho do segredo apagado e o segredo vazio
 * numa conexão que tem segredo, vai `secret: ''` para o serviço tirar os dois.
 */
export function changeOf({
  connection,
  draft,
}: ChangeOfParams): Omit<ConnectionChange, 'idempotencyKey'> {
  const base = {
    workspaceId: connection.workspaceId,
    connectionId: connection.connectionId,
    revision: connection.revision,
    name: draft.name.trim(),
    destination: draft.destination.trim(),
    capacity: capacityOf(draft),
    ratePerMinute: ratePerMinuteOf(draft),
  };
  if (connection.type !== 'http') {
    return { ...base, allowedRecipientDomains: domainsOf(draft) };
  }
  const authHeader = trimmedOrUndefined(draft.authHeader) ?? '';
  const removesSecret =
    connection.secretConfigured && authHeader === '' && draft.secret === '';
  return {
    ...base,
    idempotencyHeader: trimmedOrUndefined(draft.idempotencyHeader) ?? '',
    authHeader,
    secret: removesSecret ? '' : secretOf(draft),
  };
}
