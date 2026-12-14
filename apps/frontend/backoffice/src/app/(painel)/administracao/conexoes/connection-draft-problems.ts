import {
  CONNECTION_CAPACITY_MAX,
  CONNECTION_CAPACITY_MIN,
  CONNECTION_DOMAINS_MAX,
  CONNECTION_NAME_MAX_LENGTH,
  CONNECTION_RATE_MAX,
  CONNECTION_RATE_MIN,
  type ConnectionData,
} from '@/shared/api/connection-contract';

import {
  type ConnectionDraft,
  type DraftField,
  type DraftProblems,
  domainsOf,
} from './connection-draft';
import { changesOrigin } from './connection-origin';

interface IntegerText {
  readonly text: string;
  readonly min: number;
  readonly max: number;
}

function isIntegerInRange({ text, min, max }: IntegerText): boolean {
  const value = Number(text.trim());
  return (
    text.trim() !== '' &&
    Number.isInteger(value) &&
    value >= min &&
    value <= max
  );
}

export interface ProblemsParams {
  readonly draft: ConnectionDraft;
  /** A conexão que está sendo editada; `null` na criação. */
  readonly connection: ConnectionData | null;
}

/**
 * O segredo e o cabeçalho que o leva andam juntos, como no serviço: um sem o outro é recusado. Numa conexão que já
 * tem segredo, o cabeçalho apagado com o segredo vazio é o pedido de tirar os dois, e não um problema.
 */
function secretPairProblems({
  draft,
  connection,
}: ProblemsParams): DraftProblems {
  if (draft.type !== 'http') {
    return {};
  }
  const secretConfigured = connection?.secretConfigured ?? false;
  const hasHeader = draft.authHeader.trim() !== '';
  const hasSecret = draft.secret !== '';
  if (hasHeader && !hasSecret && !secretConfigured) {
    return { secret: 'Informe o segredo que o cabeçalho vai levar.' };
  }
  if (!hasHeader && hasSecret) {
    return {
      authHeader: 'Informe o nome do cabeçalho que vai levar o segredo.',
    };
  }
  return {};
}

const NEW_ORIGIN_SECRET_PROBLEM =
  'Ao trocar o servidor do destino, digite o segredo de novo ou apague o cabeçalho do segredo para tirá-lo.';

/**
 * WHY: o segredo guardado não pode seguir para outro servidor sem a pessoa o ter digitado de novo (ou tirado): o serviço
 * recusa com `400` e `fields` `secret`, e o formulário avisa antes de enviar. Apagar o cabeçalho com o segredo vazio é o
 * pedido de tirar o segredo, que o serviço aceita.
 */
function newOriginSecretProblems({
  draft,
  connection,
}: ProblemsParams): DraftProblems {
  if (connection === null || !connection.secretConfigured) {
    return {};
  }
  const keepsTheSecret = draft.secret === '' && draft.authHeader.trim() !== '';
  const movesToAnotherServer = changesOrigin({
    saved: connection.destination,
    typed: draft.destination,
  });
  return keepsTheSecret && movesToAnotherServer
    ? { secret: NEW_ORIGIN_SECRET_PROBLEM }
    : {};
}

function recipientDomainsProblems(draft: ConnectionDraft): DraftProblems {
  if (
    draft.type !== 'email' ||
    domainsOf(draft).length <= CONNECTION_DOMAINS_MAX
  ) {
    return {};
  }
  return {
    allowedRecipientDomains: `Informe no máximo ${CONNECTION_DOMAINS_MAX} domínios.`,
  };
}

/** O que o formulário já sabe recusar sem perguntar ao serviço; o resto (destino válido, nome repetido) é dele. */
export function draftProblems(params: ProblemsParams): DraftProblems {
  const { draft } = params;
  const problems: Partial<Record<DraftField, string>> = {};
  const name = draft.name.trim();
  if (name === '') {
    problems.name = 'Informe o nome da conexão.';
  } else if (name.length > CONNECTION_NAME_MAX_LENGTH) {
    problems.name = `O nome tem no máximo ${CONNECTION_NAME_MAX_LENGTH} caracteres.`;
  }
  if (draft.destination.trim() === '') {
    problems.destination =
      draft.type === 'http'
        ? 'Informe a URL de destino.'
        : 'Informe o endereço para respostas.';
  }
  const capacity = {
    text: draft.capacity,
    min: CONNECTION_CAPACITY_MIN,
    max: CONNECTION_CAPACITY_MAX,
  };
  if (!isIntegerInRange(capacity)) {
    problems.capacity = `A capacidade vai de ${CONNECTION_CAPACITY_MIN} a ${CONNECTION_CAPACITY_MAX}.`;
  }
  const rate = {
    text: draft.ratePerMinute,
    min: CONNECTION_RATE_MIN,
    max: CONNECTION_RATE_MAX,
  };
  if (!isIntegerInRange(rate)) {
    problems.ratePerMinute = `As chamadas por minuto vão de ${CONNECTION_RATE_MIN} a ${CONNECTION_RATE_MAX}.`;
  }
  return {
    ...problems,
    ...recipientDomainsProblems(draft),
    ...secretPairProblems(params),
    ...newOriginSecretProblems(params),
  };
}
