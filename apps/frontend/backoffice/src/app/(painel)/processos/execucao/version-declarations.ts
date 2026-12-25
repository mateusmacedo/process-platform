import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import { parseDocument } from '../model/draft';

/** As definições da versão da execução; vazias quando o desenho dela não pode ser lido. */
export function versionDeclarations(documentText: string): Declarations {
  return (
    parseDocument(documentText)?.document.declarations ?? EMPTY_DECLARATIONS
  );
}
