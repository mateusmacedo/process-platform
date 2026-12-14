import type { ConnectionType } from './connections';
import { refuseInput } from './request';

const MAX_DOMAINS = 20;
const DOMAIN_NAME =
  /^(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]([a-z0-9-]{0,61}[a-z0-9])?$/;

interface DomainsCheck {
  readonly type: ConnectionType;
  readonly value: unknown;
}

/**
 * Os domínios que os destinatários podem ter: cada nome aparado e em minúsculas, o repetido sai e fica o primeiro. Sem
 * lista (ausente ou `null`) é vazia, que aceita qualquer destinatário; só a conexão de e-mail leva domínios.
 */
export function checkedDomains({
  type,
  value,
}: DomainsCheck): readonly string[] {
  if (value === undefined || value === null) {
    return [];
  }
  if (!Array.isArray(value)) {
    refuseInput('Os domínios permitidos são uma lista de nomes de domínio.');
  }
  if (value.length > MAX_DOMAINS) {
    refuseInput(
      `A lista de domínios permitidos tem no máximo ${MAX_DOMAINS} itens.`,
    );
  }
  const names: string[] = [];
  for (const item of value) {
    const name = typeof item === 'string' ? item.trim().toLowerCase() : '';
    if (!DOMAIN_NAME.test(name)) {
      refuseInput(
        'Cada domínio permitido é um nome de domínio, como exemplo.com.',
      );
    }
    if (!names.includes(name)) {
      names.push(name);
    }
  }
  if (type !== 'email' && names.length > 0) {
    refuseInput('Os domínios permitidos só valem para conexões de e-mail.');
  }
  return names;
}
