import { useMemo } from 'react';
import type { ContractReader } from '@/shared/api/contract-reading-contract';
import type { ProcessCatalogAccess } from '@/shared/process/use-process-catalog';
import type { DocumentValidator } from './use-document-validation';
import type { SampleSetService } from './use-sample-sets';
import type { ProcessSimulator } from './use-simulation';

export interface EditorServices {
  readonly validator?: DocumentValidator;
  readonly simulator?: ProcessSimulator;
  readonly contractReader?: ContractReader;
  readonly samples?: SampleSetService;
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
    const on = { workspaceId, processId };
    return {
      samples: {
        list: () => api.listSampleSets(on),
        read: (sampleSetId) => api.readSampleSet({ ...on, sampleSetId }),
        create: (write) => api.createSampleSet({ ...on, ...write }),
        change: (write) => api.changeSampleSet({ ...on, ...write }),
        remove: (target) => api.removeSampleSet({ ...on, ...target }),
      },
      validator: (document) =>
        api.validateDocument({ workspaceId, processId, document }),
      simulator: (body) =>
        api.simulateProcess({ workspaceId, processId, ...body }),
      contractReader: (query) =>
        api.readContract({ workspaceId, processId, ...query }),
    };
  }, [source, processId]);
}
