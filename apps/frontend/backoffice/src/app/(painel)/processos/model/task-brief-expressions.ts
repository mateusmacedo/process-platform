import { TASK_PRIORITIES } from '@/shared/api/task-attributes-contract';

/**
 * O que escapa num texto entre aspas simples do CEL.
 *
 * WHY: a barra e a aspa mudam onde o texto termina, e o CEL não aceita a quebra de linha crua entre aspas simples.
 */
const ESCAPES: ReadonlyMap<string, string> = new Map([
  ['\\', String.raw`\\`],
  ["'", String.raw`\'`],
  ['\n', String.raw`\n`],
  ['\r', String.raw`\r`],
]);

/** O caractere de cada escape que a tela escreve, pela letra depois da barra. */
const ESCAPED: ReadonlyMap<string, string> = new Map([
  ['\\', '\\'],
  ["'", "'"],
  ['n', '\n'],
  ['r', '\r'],
]);

/** Um texto entre aspas simples, inteiro e sozinho, só com os escapes que a tela escreve. */
const TEXT_LITERAL = /^'((?:[^'\\\n\r]|\\['\\nr])*)'$/;
const ESCAPE_SEQUENCE = /\\(['\\nr])/g;

/** O texto comum como a expressão que o devolve: `Revisar o pedido` vira `'Revisar o pedido'`. */
export function toTextLiteral(text: string): string {
  let content = '';
  for (const character of text) {
    content += ESCAPES.get(character) ?? character;
  }
  return `'${content}'`;
}

/**
 * O texto comum que a expressão devolve; `undefined` quando ela calcula alguma coisa.
 *
 * NOTE: só reconhece a forma que a tela escreve. O texto entre aspas duplas ou com outro escape segue como expressão,
 * que a pessoa vê e altera do jeito que foi escrita.
 */
export function fromTextLiteral(expression: string): string | undefined {
  const content = TEXT_LITERAL.exec(expression.trim())?.[1];
  return content?.replace(
    ESCAPE_SEQUENCE,
    (_sequence, letter: string) => ESCAPED.get(letter) ?? letter,
  );
}

/** O nível que a expressão fixa, como `3`; `undefined` quando ela calcula a prioridade. */
export function fixedPriorityOf(expression: string): number | undefined {
  const written = expression.trim();
  return TASK_PRIORITIES.find((priority) => String(priority) === written);
}
