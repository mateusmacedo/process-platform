import {
  isFilledText,
  isRecord,
  optionalText,
} from '@/shared/process/stored-values';

/** Campo recusado, com o motivo que o serviço deu. */
export interface ProblemField {
  readonly name: string;
  readonly message: string;
}

/** Erro que a API devolve em `application/problem+json`. */
export interface Problem {
  readonly type: string;
  readonly title: string;
  readonly status: number;
  readonly detail?: string;
  readonly instance?: string;
  /** Campos recusados, quando o serviço os lista (`invalid_input` e `invalid_card_fields`). */
  readonly fields?: readonly ProblemField[];
  /** Os problemas do grafo de um `422 invalid_graph`, como vieram; quem os lê é o cliente de processos. */
  readonly issues?: readonly unknown[];
  /** O que a pessoa pode fazer no lugar do movimento recusado (`409 card_guarded_column`), como veio do `board`. */
  readonly allowedActions?: readonly string[];
}

export interface ProblemSource {
  /** Corpo da resposta de erro, já lido como JSON. */
  readonly body: unknown;
  /** Status HTTP da resposta, que vale quando o corpo não traz o dele. */
  readonly status: number;
}

/** O tipo que o formato define para o problema que não informa o próprio. */
const UNTYPED_PROBLEM = 'about:blank';

/**
 * Lê o problema do corpo de uma resposta de erro; `null` quando o corpo não é um objeto com título. O tipo e o status
 * que faltarem saem do padrão do formato e do status da resposta, para um servidor fora do contrato não esconder o
 * título que mandou.
 */
export function parseProblem(source: ProblemSource): Problem | null {
  const { body, status } = source;
  if (!isRecord(body)) {
    return null;
  }
  if (!isFilledText(body.title)) {
    return serviceErrorAsProblem({ body: body.error, status });
  }
  const ownStatus = body.status;
  const hasOwnStatus =
    typeof ownStatus === 'number' && Number.isInteger(ownStatus);
  return {
    type: optionalText(body.type) ?? UNTYPED_PROBLEM,
    title: body.title,
    status: hasOwnStatus ? ownStatus : status,
    detail: optionalText(body.detail),
    instance: optionalText(body.instance),
  };
}

/**
 * WHY: os serviços que o BFF traduz (como o `access`) respondem `{"error":{"code","message"}}`, com a mensagem já
 * pronta para a tela; o `code` vira o tipo do problema e a mensagem, o título.
 */
function serviceErrorAsProblem(source: ProblemSource): Problem | null {
  const { body, status } = source;
  if (!isRecord(body) || !isFilledText(body.message)) {
    return null;
  }
  const fields = refusedFields(body.fields);
  const allowedActions = actionsOf(body.allowedActions);
  return {
    type: optionalText(body.code) ?? UNTYPED_PROBLEM,
    title: body.message,
    status,
    ...(fields.length > 0 ? { fields } : {}),
    ...(Array.isArray(body.issues) ? { issues: body.issues } : {}),
    ...(allowedActions.length > 0 ? { allowedActions } : {}),
  };
}

function actionsOf(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter(isFilledText);
}

/** Os campos recusados que vieram no formato do contrato; o que vier fora dele fica de fora. */
function refusedFields(value: unknown): ProblemField[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const fields: ProblemField[] = [];
  for (const entry of value) {
    if (isRecord(entry) && isFilledText(entry.name)) {
      fields.push({
        name: entry.name,
        message: optionalText(entry.message) ?? '',
      });
    }
  }
  return fields;
}
