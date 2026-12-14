import {
  checkDestinationPolicy,
  checkedDestination,
} from './connection-destination';
import { checkedDomains } from './connection-domains';
import {
  checkSecretForNewOrigin,
  checkSecretPair,
  secretChangeOf,
} from './connection-secret';
import {
  type ConnectionCreation,
  type ConnectionSettings,
  type ConnectionType,
  DEFAULT_RATE_PER_MINUTE,
  type SecretChange,
  type StoredConnection,
  secretAfter,
} from './connections';
import type { JsonObject } from './records';
import { refuseInput } from './request';

const MAX_NAME_LENGTH = 80;
const MIN_CAPACITY = 1;
const MAX_CAPACITY = 100;
const DEFAULT_CAPACITY = 5;
const MIN_RATE = 1;
const MAX_RATE = 600;

function checkedName(value: unknown): string {
  const trimmed = typeof value === 'string' ? value.trim() : '';
  if (trimmed === '') {
    refuseInput('Informe o nome da conexão.');
  }
  if (trimmed.length > MAX_NAME_LENGTH) {
    refuseInput(
      `O nome da conexão tem no máximo ${MAX_NAME_LENGTH} caracteres.`,
    );
  }
  return trimmed;
}

function checkedType(value: unknown): ConnectionType {
  if (value === 'http' || value === 'email') {
    return value;
  }
  return refuseInput('O tipo da conexão é http ou email.');
}

interface BoundedInteger {
  readonly value: unknown;
  readonly min: number;
  readonly max: number;
  /** O valor de quando o corpo não traz o campo (ou traz `null`). */
  readonly fallback: number;
  readonly refusal: string;
}

function checkedInteger({
  value,
  min,
  max,
  fallback,
  refusal,
}: BoundedInteger): number {
  if (value === undefined || value === null) {
    return fallback;
  }
  const outOfRange =
    typeof value !== 'number' ||
    !Number.isInteger(value) ||
    value < min ||
    value > max;
  if (outOfRange) {
    refuseInput(refusal);
  }
  return value as number;
}

function checkedCapacity(value: unknown): number {
  return checkedInteger({
    value,
    min: MIN_CAPACITY,
    max: MAX_CAPACITY,
    fallback: DEFAULT_CAPACITY,
    refusal: `A capacidade da conexão vai de ${MIN_CAPACITY} a ${MAX_CAPACITY} chamadas simultâneas.`,
  });
}

function checkedRate(value: unknown): number {
  return checkedInteger({
    value,
    min: MIN_RATE,
    max: MAX_RATE,
    fallback: DEFAULT_RATE_PER_MINUTE,
    refusal: `As chamadas por minuto da conexão vão de ${MIN_RATE} a ${MAX_RATE}.`,
  });
}

interface HeaderCheck {
  readonly type: ConnectionType;
  readonly value: string | null;
}

function checkedHeader({ type, value }: HeaderCheck): string | null {
  if (value !== null && type !== 'http') {
    refuseInput('Os cabeçalhos só valem para conexões HTTP.');
  }
  return value;
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' && value !== '' ? value : null;
}

interface SettingsSource {
  readonly type: ConnectionType;
  readonly name: unknown;
  readonly destination: unknown;
  readonly capacity: unknown;
  readonly ratePerMinute: unknown;
  readonly allowedRecipientDomains: unknown;
  readonly idempotencyHeader: string | null;
  readonly authHeader: string | null;
}

function checkedSettings(source: SettingsSource): ConnectionSettings {
  const { type } = source;
  return {
    name: checkedName(source.name),
    type,
    destination: checkedDestination({ type, value: source.destination }),
    capacity: checkedCapacity(source.capacity),
    ratePerMinute: checkedRate(source.ratePerMinute),
    allowedRecipientDomains: checkedDomains({
      type,
      value: source.allowedRecipientDomains,
    }),
    idempotencyHeader: checkedHeader({
      type,
      value: source.idempotencyHeader,
    }),
    authHeader: checkedHeader({ type, value: source.authHeader }),
  };
}

/**
 * O corpo do `POST .../connections`, conferido: nome, tipo, destino, capacidade, chamadas por minuto, domínios dos
 * destinatários, cabeçalhos e o segredo.
 */
export function creationOf(body: JsonObject): ConnectionCreation {
  const settings = checkedSettings({
    type: checkedType(body.type),
    name: body.name,
    destination: body.destination,
    capacity: body.capacity,
    ratePerMinute: body.ratePerMinute,
    allowedRecipientDomains: body.allowedRecipientDomains,
    idempotencyHeader: textOrNull(body.idempotencyHeader),
    authHeader: textOrNull(body.authHeader),
  });
  const secret = typeof body.secret === 'string' ? body.secret : undefined;
  const secretConfigured = secret !== undefined;
  checkSecretPair({ settings, secretConfigured });
  checkDestinationPolicy({ settings, secretConfigured });
  return { settings, secret };
}

interface HeaderChange {
  readonly body: JsonObject;
  readonly key: 'idempotencyHeader' | 'authHeader';
  readonly current: string | null;
}

/** Cabeçalho ausente fica como está; `null` ou texto vazio o tiram; texto o troca. */
function changedHeader({ body, key, current }: HeaderChange): string | null {
  if (!(key in body)) {
    return current;
  }
  return textOrNull(body[key]);
}

interface KeptField {
  /** O valor do corpo do `PATCH`, ausente ou nulo quando fica como está. */
  readonly value: unknown;
  readonly current: unknown;
}

function keptOr({ value, current }: KeptField): unknown {
  return value === undefined || value === null ? current : value;
}

interface DomainsChange {
  readonly body: JsonObject;
  readonly current: readonly string[];
}

/** Lista ausente fica como está; `null` ou lista vazia a esvaziam; lista a troca. */
function changedDomains({ body, current }: DomainsChange): unknown {
  return 'allowedRecipientDomains' in body
    ? body.allowedRecipientDomains
    : current;
}

export interface ChangeOf {
  readonly current: StoredConnection;
  readonly body: JsonObject;
}

/** O `PATCH` conferido: as configurações que ficam e o destino do segredo. */
export interface CheckedChange {
  readonly settings: ConnectionSettings;
  readonly secret: SecretChange;
}

/**
 * As configurações depois do `PATCH`: o campo que falta fica como está, e o tipo não muda. As recusas seguem a ordem do
 * serviço: os campos, o segredo que a origem nova exige, o par do segredo e, por último, a política do destino.
 */
export function changeOf({ current, body }: ChangeOf): CheckedChange {
  const type = keptOr({ value: body.type, current: current.type });
  if (type !== current.type) {
    refuseInput('O tipo da conexão não muda.');
  }
  const settings = checkedSettings({
    type: current.type,
    name: keptOr({ value: body.name, current: current.name }),
    destination: keptOr({
      value: body.destination,
      current: current.destination,
    }),
    capacity: keptOr({ value: body.capacity, current: current.capacity }),
    ratePerMinute: keptOr({
      value: body.ratePerMinute,
      current: current.ratePerMinute,
    }),
    allowedRecipientDomains: changedDomains({
      body,
      current: current.allowedRecipientDomains,
    }),
    idempotencyHeader: changedHeader({
      body,
      key: 'idempotencyHeader',
      current: current.idempotencyHeader,
    }),
    authHeader: changedHeader({
      body,
      key: 'authHeader',
      current: current.authHeader,
    }),
  });
  const secret = secretChangeOf(body);
  checkSecretForNewOrigin({ current, settings, secret });
  const secretConfigured = secretAfter({ current, secret });
  checkSecretPair({ settings, secretConfigured });
  checkDestinationPolicy({ settings, secretConfigured });
  return { settings, secret };
}
