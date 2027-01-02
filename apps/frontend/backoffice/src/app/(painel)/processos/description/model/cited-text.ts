/** Um trecho do valor de uma entrada: o texto escrito ou o dado de um bloco anterior. */
export type TextPiece =
  | { readonly kind: 'literal'; readonly text: string }
  | {
      readonly kind: 'data';
      readonly nodeId: string;
      readonly dataKey: string;
    };

const CITATION = /\{\{\s*([^{}.\s]+)\.([^{}\s]+)\s*\}\}/g;

/** O valor escrito pela proposta, com os dados citados como `{{bloco.chave}}` separados do texto. */
export function citedPieces(value: string): readonly TextPiece[] {
  const pieces: TextPiece[] = [];
  let end = 0;
  for (const found of value.matchAll(CITATION)) {
    const [whole, nodeId = '', dataKey = ''] = found;
    if (found.index > end) {
      pieces.push({ kind: 'literal', text: value.slice(end, found.index) });
    }
    pieces.push({ kind: 'data', nodeId, dataKey });
    end = found.index + whole.length;
  }
  if (end < value.length) {
    pieces.push({ kind: 'literal', text: value.slice(end) });
  }
  return pieces;
}
