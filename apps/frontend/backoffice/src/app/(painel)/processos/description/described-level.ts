import { arrangeLevel } from '../arrange-level';
import { type EditorDocument, levelGraph } from '../editor-document';
import type { ProcessPath } from '../model/subprocess';
import { type EditorChange, editorDocumentOf } from './use-apply-proposal';

/**
 * A proposta no editor, já organizada quando o nível estava vazio.
 *
 * WHY: enquanto a proposta chega, a prévia põe um bloco embaixo do outro, para nenhum mudar de lugar; num desenho com
 * ramos, essa coluna única deixa ligações atrás dos blocos. A prévia pronta, sem pergunta pendente, e o aplicar passam
 * por aqui, para o que se vê ser o que será aplicado. Com desenho já feito pela pessoa, nada dela se move.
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
