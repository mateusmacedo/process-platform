import { ServiceRefusal } from '../service-refusal';
import type { ConnectionSettings, ConnectionType } from './connections';
import { refuseInput } from './request';

const UNPROCESSABLE = 422;
const MAX_HTTP_DESTINATION_LENGTH = 2048;
const MAX_EMAIL_LENGTH = 254;
const WEB_PROTOCOLS = new Set(['http:', 'https:']);
const WEB_PORTS = new Set(['80', '443']);
const EMAIL_ADDRESS = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function refuseDestination(message: string): never {
  throw new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'invalid_destination',
    message,
  });
}

/** O endereço, ou `null` quando o texto não é uma URL. */
function parsedUrl(text: string): URL | null {
  try {
    return new URL(text);
  } catch {
    return null;
  }
}

function isHttpAddress(text: string): boolean {
  const address = parsedUrl(text);
  if (address === null || text.length > MAX_HTTP_DESTINATION_LENGTH) {
    return false;
  }
  const onlyHostAndPath =
    address.username === '' &&
    address.password === '' &&
    address.search === '' &&
    address.hash === '';
  return (
    WEB_PROTOCOLS.has(address.protocol) &&
    address.hostname !== '' &&
    onlyHostAndPath
  );
}

function isEmailAddress(text: string): boolean {
  return text.length <= MAX_EMAIL_LENGTH && EMAIL_ADDRESS.test(text);
}

interface DestinationCheck {
  readonly type: ConnectionType;
  readonly value: unknown;
}

/** O destino na forma do tipo, como o serviço confere; a recusa de faixas privadas é do worker. */
export function checkedDestination({ type, value }: DestinationCheck): string {
  const trimmed = typeof value === 'string' ? value.trim() : '';
  if (trimmed === '') {
    refuseInput('Informe o destino da conexão.');
  }
  if (type === 'http' && !isHttpAddress(trimmed)) {
    refuseDestination(
      'O destino da conexão HTTP é um endereço http:// ou https:// com o nome do servidor, sem usuário, consulta nem fragmento.',
    );
  }
  if (type === 'email' && !isEmailAddress(trimmed)) {
    refuseDestination(
      'O destino da conexão de e-mail é o endereço que recebe as respostas das mensagens.',
    );
  }
  return trimmed;
}

/** A origem de um destino HTTP já conferido: esquema, servidor e porta, sem a porta que é a padrão do esquema. */
export function originOf(destination: string): string {
  return new URL(destination).origin;
}

interface PolicyCheck {
  readonly settings: ConnectionSettings;
  readonly secretConfigured: boolean;
}

/**
 * A política do destino HTTP fora do ambiente local: só as portas 80 e 443 e, com segredo, só `https://`. O falso não
 * trata os destinos do ambiente local, que o serviço libera por configuração.
 */
export function checkDestinationPolicy({
  settings,
  secretConfigured,
}: PolicyCheck): void {
  if (settings.type !== 'http') {
    return;
  }
  const address = new URL(settings.destination);
  const customPort = address.port !== '' && !WEB_PORTS.has(address.port);
  if (customPort) {
    refuseDestination('O destino da conexão HTTP usa a porta 80 ou a 443.');
  }
  if (secretConfigured && address.protocol !== 'https:') {
    refuseDestination(
      'A conexão com segredo só aceita destino https://, para o segredo viajar cifrado.',
    );
  }
}
