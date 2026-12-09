import { useMemo } from 'react';
import type { ProcessCatalogAccess } from '@/shared/process/use-process-catalog';
import type { DocumentValidator } from './use-document-validation';
import type { ProcessSimulator } from './use-simulation';

export interface EditorServices {
  readonly validator?: DocumentValidator;
  readonly simulator?: ProcessSimulator;
}

export interface UseEditorServicesParams {
  readonly source: ProcessCatalogAccess['source'];
  /** O processo aberto no editor; sem ele, o editor não tem o que pedir ao serviço. */
  readonly processId: string | undefined;
}

/** O que o editor pede ao serviço sobre o processo aberto: validar o desenho a cada edição e simulá-lo. */
export function useEditorServices({
  source,
  processId,
}: Readonly<UseEditorServicesParams>): EditorServices {
  return useMemo(() => {
    if (source === null || processId === undefined) {
      return {};
    }
    const { api, workspaceId } = source;
    return {
      validator: (document) =>
        api.validateDocument({ workspaceId, processId, document }),
      simulator: (body) =>
        api.simulateProcess({ workspaceId, processId, ...body }),
    };
  }, [source, processId]);
}
