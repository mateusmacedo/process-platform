import { ServiceRefusal } from '../service-refusal';
import { originOf } from './connection-destination';
import type {
  ConnectionSettings,
  SecretChange,
  StoredConnection,
} from './connections';
import type { JsonObject } from './records';
import { refuseInput } from './request';

const BAD_REQUEST = 400;

/** A recusa do segredo: `400 invalid_input` com o campo `secret` em `fields`, como o serviço a escreve. */
function refuseSecret(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
    details: { fields: [{ name: 'secret', message }] },
  });
}

interface PairCheck {
  readonly settings: ConnectionSettings;
  readonly secretConfigured: boolean;
}

/** O segredo e o cabeçalho que o leva andam juntos, como no serviço: um sem o outro é `400 invalid_input`. */
export function checkSecretPair({
  settings,
  secretConfigured,
}: PairCheck): void {
  if (secretConfigured && settings.type !== 'http') {
    refuseInput('O segredo só vale para conexões HTTP.');
  }
  if (secretConfigured && settings.authHeader === null) {
    refuseInput('Informe o cabeçalho de autenticação que leva o segredo.');
  }
  if (!secretConfigured && settings.authHeader !== null) {
    refuseInput('Informe o segredo do cabeçalho de autenticação.');
  }
}

export function secretChangeOf(body: JsonObject): SecretChange {
  const { secret } = body;
  if (typeof secret !== 'string') {
    return { kind: 'keep' };
  }
  if (secret === '') {
    return { kind: 'remove' };
  }
  return { kind: 'replace', value: secret };
}

interface NewOriginCheck {
  readonly current: StoredConnection;
  readonly settings: ConnectionSettings;
  readonly secret: SecretChange;
}

/**
 * WHY: o segredo guardado não pode seguir para outro servidor sem a pessoa o ter digitado de novo (ou tirado): sem isso,
 * quem altera a conexão mandaria o segredo a um servidor dele, sem nunca o ter lido.
 */
export function checkSecretForNewOrigin({
  current,
  settings,
  secret,
}: NewOriginCheck): void {
  const keepsTheSecret = current.secretConfigured && secret.kind === 'keep';
  if (!keepsTheSecret) {
    return;
  }
  if (originOf(current.destination) !== originOf(settings.destination)) {
    refuseSecret(
      'Ao trocar o servidor do destino, informe o segredo de novo ou tire-o.',
    );
  }
}
