/** O texto de um arquivo de contrato, na codificação em que ele foi escrito. */

const DEFAULT_ENCODING = 'utf-8';
/** NOTE: a declaração do XML vem no começo do arquivo e cabe com folga aqui. */
const DECLARATION_BYTES = 200;
const DECLARED_ENCODING = /^<\?xml[^>]*?\sencoding\s*=\s*["']([\w.:-]+)["']/;

interface ByteOrderMark {
  readonly bytes: readonly number[];
  readonly encoding: string;
}

const BYTE_ORDER_MARKS: readonly ByteOrderMark[] = [
  { bytes: [0xef, 0xbb, 0xbf], encoding: DEFAULT_ENCODING },
  { bytes: [0xff, 0xfe], encoding: 'utf-16le' },
  { bytes: [0xfe, 0xff], encoding: 'utf-16be' },
];

function encodingOf(content: Uint8Array): string {
  const mark = BYTE_ORDER_MARKS.find(({ bytes }) =>
    bytes.every((byte, index) => content[index] === byte),
  );
  if (mark) {
    return mark.encoding;
  }
  const start = new TextDecoder('latin1').decode(
    content.subarray(0, DECLARATION_BYTES),
  );
  const declared = DECLARED_ENCODING.exec(start)?.[1] ?? DEFAULT_ENCODING;
  return isWide(declared) ? DEFAULT_ENCODING : declared;
}

/** WHY: quem declara UTF-16 num arquivo de um byte por letra copiou a declaração; o texto está em UTF-8. */
function isWide(encoding: string): boolean {
  return encoding.toLowerCase().startsWith('utf-16');
}

/**
 * WHY: o XML antigo costuma vir em ISO-8859-1 ou Windows-1252. Lido como UTF-8, o nome com acento chegaria trocado ao
 * serviço, e a chamada sairia com um elemento que não existe.
 *
 * NOTE: a codificação que o navegador não conhece lança `RangeError`.
 */
export function decodedText(content: Uint8Array): string {
  return new TextDecoder(encodingOf(content)).decode(content);
}
