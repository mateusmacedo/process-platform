import { isFilledText, isRecord } from './stored-values';

/** O que fazer quando a API não responde: concluir registrando que não foi conferido, ou não deixar concluir. */
export const WHEN_UNAVAILABLE = ['allow', 'block'] as const;

export type WhenUnavailable = (typeof WHEN_UNAVAILABLE)[number];

/** A conferência de um campo de texto numa API, pela conexão HTTP do espaço (ADR 0054). */
export interface FieldCheck {
  readonly connectionId: string;
  /** Caminho com exatamente um `{valor}`. */
  readonly path: string;
  /** O que a pessoa vê quando a API recusa o valor. */
  readonly message: string;
  readonly whenUnavailable: WhenUnavailable;
}

export const MAX_CHECK_PATH = 200;
export const MAX_CHECK_MESSAGE = 200;
export const MAX_CHECK_VALUE = 200;
/** O máximo de campos com conferência numa etapa. */
export const MAX_CHECKED_FIELDS = 5;

/** O lugar do valor no caminho. */
export const VALUE_PLACEHOLDER = '{valor}';

/** A linha das telas que mostram o campo sem conferir na API: a prévia, a simulação e a resolução de incidente. */
export const NOT_CHECKED_HERE = 'Aqui o valor não é conferido na API.';

/** A marca do campo que foi concluído sem a conferência. */
export const UNCHECKED_MARK = 'Não conferido na API';

// WHY: o que o caminho não pode ter em parte nenhuma: controle, espaço, barra invertida, fragmento, escape e `..`.
const FORBIDDEN_IN_PATH = /[\s\\#%\p{Cc}]|\.\./u;
const BRACE = /[{}]/;

function isWholeSegment(segment: string): boolean {
  return segment === VALUE_PLACEHOLDER || !BRACE.test(segment);
}

function isWholeParameter(parameter: string): boolean {
  const separator = parameter.indexOf('=');
  if (separator < 0) {
    return !BRACE.test(parameter);
  }
  const name = parameter.slice(0, separator);
  const value = parameter.slice(separator + 1);
  if (BRACE.test(name)) {
    return false;
  }
  return value === VALUE_PLACEHOLDER ? name !== '' : !BRACE.test(value);
}

/**
 * O caminho que a conferência aceita: até 200 caracteres, começa com `/`, sem segmento vazio, host nem fragmento, com
 * exatamente um `{valor}`, que ocupa um segmento inteiro ou o valor inteiro de um parâmetro. Os casos são os de
 * `field-check-cases.json`.
 */
export function isCheckPath(path: string): boolean {
  if (
    path.length > MAX_CHECK_PATH ||
    !path.startsWith('/') ||
    FORBIDDEN_IN_PATH.test(path) ||
    path.split(VALUE_PLACEHOLDER).length !== 2
  ) {
    return false;
  }
  const [route, query, ...others] = path.split('?');
  if (others.length > 0) {
    return false;
  }
  const segments = route.slice(1).split('/');
  return (
    segments.every((segment) => segment !== '' && isWholeSegment(segment)) &&
    (query === undefined || query.split('&').every(isWholeParameter))
  );
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

/** A conferência como está no rascunho, mesmo pela metade: é a validação que aponta o que falta. */
export function toDraftCheck(value: unknown): FieldCheck | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  return {
    connectionId: textOf(value.connectionId),
    path: textOf(value.path),
    message: textOf(value.message),
    whenUnavailable: value.whenUnavailable === 'block' ? 'block' : 'allow',
  };
}

/** A conferência completa, como o serviço a entrega; `undefined` sem conexão, caminho ou mensagem. */
export function toFieldCheck(value: unknown): FieldCheck | undefined {
  const check = toDraftCheck(value);
  const complete =
    check !== undefined &&
    isFilledText(check.connectionId) &&
    isFilledText(check.path) &&
    isFilledText(check.message);
  return complete ? check : undefined;
}
