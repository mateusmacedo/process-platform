import { arrangeLevel } from '../arrange-level';
import { type EditorDocument, levelGraph } from '../editor-document';
import type { ProcessPath } from '../model/subprocess';
import { type EditorChange, editorDocumentOf } from './use-apply-proposal';

/**
 * A proposta no editor, já organizada quando o nível estava vazio.
 *
 * WHY: a prévia põe um bloco embaixo do outro, para nenhum mudar de lugar enquanto a proposta chega; num desenho com
 * ramos, essa coluna única deixa ligações atrás dos blocos. Com desenho já feito pela pessoa, nada dela se move.
 */
export function describedLevel(path: ProcessPath) {
  return (change: EditorChange): EditorDocument => {
    const document = editorDocumentOf(change);
    const before = levelGraph({ document: change.current, path });
    return before.nodes.length === 0
      ? arrangeLevel({ document, path })
      : document;
  };
}
