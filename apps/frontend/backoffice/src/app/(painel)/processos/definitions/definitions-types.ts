import type { DeclarationChange } from '../declaration-commands';
import type { Graph } from '../model/blocks';
import type { Declarations, DocumentationEntry } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { DataPick } from '../model/pinned-keys';

/** O que o diálogo pede ao editor; o estado do `useProcessEditor` já tem esse formato. */
export interface DefinitionsEditor {
  readonly changeDeclarations: (change: DeclarationChange) => void;
  readonly createId: () => string;
  /** Grava no desenho as chaves do dado copiado, para a expressão resistir à troca de nome do bloco e do campo. */
  readonly pinDataKeys: (pick: DataPick) => void;
  readonly canUndo: boolean;
  readonly canRedo: boolean;
  readonly undo: () => void;
  readonly redo: () => void;
}

export interface DefinitionsTabProps {
  readonly declarations: Declarations;
  /** O desenho principal, de onde sai onde cada definição é usada. */
  readonly graph: Graph;
  readonly issues: readonly ProcessIssue[];
  readonly editor: DefinitionsEditor;
  readonly readOnly: boolean;
}

/** O tamanho que o nome de uma propriedade e de uma chave de correlação aceita na tela. */
export const CORRELATION_NAME_LIMIT = 120;

/** O tamanho que o nome de uma interface de serviço e de uma operação aceita na tela. */
export const SERVICE_NAME_LIMIT = 120;

/** O motivo da recusa de remover o que ainda está em uso, com os três primeiros lugares. */
export function inUseMessage(usage: readonly string[]): string {
  const shown = usage.slice(0, 3).join(', ');
  const rest = usage.length > 3 ? ` e mais ${usage.length - 3}` : '';
  return `Não dá para remover: está em uso em ${shown}${rest}.`;
}

interface DocumentationParams {
  readonly documentation: readonly DocumentationEntry[] | undefined;
  readonly text: string;
}

/** A documentação com o primeiro texto trocado; vazio, ela some, e os demais textos ficam. */
export function withDocumentation({
  documentation = [],
  text,
}: DocumentationParams): readonly DocumentationEntry[] | undefined {
  const [first, ...others] = documentation;
  if (text === '') {
    return others.length === 0 ? undefined : others;
  }
  return [{ ...first, text }, ...others];
}
