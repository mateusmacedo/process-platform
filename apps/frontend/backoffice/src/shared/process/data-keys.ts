/** Formato da chave: começa por letra minúscula e segue com letras minúsculas, dígitos e `_`. */
const KEY_PATTERN = /^[a-z][a-z0-9_]*$/;

/** Maior chave aceita; acima disso a expressão fica ilegível. */
export const DATA_KEY_LIMIT = 40;

/** Chave usada quando o nome não tem nenhuma letra nem dígito aproveitável. */
const FALLBACK_KEY = 'dado';

/**
 * Palavras que a linguagem de expressão reserva e, por isso, não podem ser lidas como `etapas.<chave>`.
 *
 * NOTE: lista da especificação do CEL (palavras reservadas da linguagem e das linguagens em que ela é embutida).
 */
const LANGUAGE_WORDS: ReadonlySet<string> = new Set([
  'as',
  'break',
  'const',
  'continue',
  'else',
  'false',
  'for',
  'function',
  'if',
  'import',
  'in',
  'let',
  'loop',
  'namespace',
  'null',
  'package',
  'return',
  'true',
  'var',
  'void',
  'while',
]);

/** Nome da saída por onde a etapa seguiu, lido como `etapas.<chave>.saida`. */
export const EXIT_DATA_KEY = 'saida';
/** Observação de quem agiu na etapa (o parecer da aprovação), lida como `etapas.<chave>.parecer`. */
export const NOTE_DATA_KEY = 'parecer';

/** Chaves que o motor preenche em toda etapa; um campo não pode usar o mesmo nome. */
export const STEP_DATA_KEYS: readonly string[] = [EXIT_DATA_KEY, NOTE_DATA_KEY];

/** Diz se o texto serve de chave numa expressão: formato certo, tamanho dentro do limite e fora das reservadas. */
export function isDataKey(value: unknown): value is string {
  return (
    typeof value === 'string' &&
    value.length <= DATA_KEY_LIMIT &&
    KEY_PATTERN.test(value) &&
    !LANGUAGE_WORDS.has(value)
  );
}

/** Tira os acentos, deixando a letra base: "ção" vira "cao". */
function withoutAccents(text: string): string {
  return text.normalize('NFD').replace(/[̀-ͯ]/g, '');
}

/** O que separa as palavras de um nome: tudo o que não é letra minúscula sem acento nem dígito. */
const WORD_SEPARATORS = /[^a-z0-9]+/;

const KEY_SEPARATOR = '_';

/** As palavras do texto, sem os separadores: "  a (b)! " dá `a` e `b`. */
function wordsOf(text: string): string[] {
  return text.split(WORD_SEPARATORS).filter((word) => word !== '');
}

/** A chave sem os `_` do fim, que sobram quando o corte no limite cai logo depois de um separador. */
function withoutTrailingSeparators(key: string): string {
  let end = key.length;
  while (end > 0 && key[end - 1] === KEY_SEPARATOR) {
    end -= 1;
  }
  return key.slice(0, end);
}

/**
 * Chave sugerida para um nome: sem acento, em minúsculas e com `_` no lugar do que não é letra nem dígito.
 * "Valor do pedido" vira `valor_do_pedido`.
 */
export function suggestDataKey(label: string): string {
  const plain = withoutAccents(label).toLowerCase();
  const joined = wordsOf(plain).join(KEY_SEPARATOR);
  const startsWithLetter = /^[a-z]/.test(joined);
  const named = startsWithLetter
    ? joined
    : `${FALLBACK_KEY}${KEY_SEPARATOR}${joined}`;
  const cut = withoutTrailingSeparators(named.slice(0, DATA_KEY_LIMIT));
  return isDataKey(cut) ? cut : FALLBACK_KEY;
}

export interface UniqueKeyParams {
  /** Chave desejada. */
  readonly base: string;
  /** Chaves já usadas no mesmo lugar. */
  readonly taken: ReadonlySet<string>;
}

/** A chave desejada ou, se já está em uso, ela com o primeiro número livre no fim: `valor`, `valor_2`, `valor_3`. */
export function uniqueDataKey(params: UniqueKeyParams): string {
  const { base, taken } = params;
  if (!taken.has(base)) {
    return base;
  }
  for (let count = 2; ; count += 1) {
    const suffix = `_${count}`;
    const candidate = `${base.slice(0, DATA_KEY_LIMIT - suffix.length)}${suffix}`;
    if (!taken.has(candidate)) {
      return candidate;
    }
  }
}
