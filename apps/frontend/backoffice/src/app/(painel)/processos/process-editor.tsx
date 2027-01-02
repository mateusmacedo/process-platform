'use client';

import '@xyflow/react/dist/style.css';
import {
  ReactFlowProvider,
  useInternalNode,
  useReactFlow,
} from '@xyflow/react';
import { type Ref, useEffect, useRef, useState } from 'react';
import type { ContractReader } from '@/shared/api/contract-reading-contract';
import { useIsClient } from '@/shared/hooks/use-is-client';
import { type BlockCatalog, LOCAL_BLOCK_CATALOG } from './block-catalog';
import { BlockCatalogProvider } from './block-catalog-context';
import {
  CallableProcessesProvider,
  NO_CALLABLE_PROCESSES,
} from './callable-processes';
import type { DescriptionSession } from './description/description-session';
import { EditorLayout } from './editor-layout';
import { openEditor } from './editor-opening';
import type { Graph } from './model/blocks';
import type { EditorPublication } from './publication';
import type { DocumentValidator } from './use-document-validation';
import type { DraftStore } from './use-draft';
import type { SampleSetService } from './use-sample-sets';
import type { ProcessSimulator } from './use-simulation';

/** O que a tela em volta do editor precisa saber antes de trocar de processo. */
export interface EditorGuard {
  readonly hasChanges: boolean;
  /** Grava o rascunho; devolve `true` quando a gravação deu certo. */
  readonly save: () => Promise<boolean>;
}

export interface ProcessEditorProps {
  /** Processo de exemplo, aberto quando não há rascunho salvo. */
  readonly initial: Graph;
  /** Onde o rascunho é guardado: o serviço, pelo `ApiDraftStore`. */
  readonly store: DraftStore;
  /** Publicação do processo do catálogo; sem ela, o editor só salva o rascunho. */
  readonly publication?: EditorPublication;
  /** Recebe o estado do rascunho, para a tela confirmar a troca de processo com alteração não salva. */
  readonly guardRef?: Ref<EditorGuard>;
  /** Valida o desenho a cada edição pelo serviço; sem ele, o editor não mostra problemas. */
  readonly validator?: DocumentValidator;
  /** Os blocos que a biblioteca oferece, lidos do serviço; por padrão, os que o painel conhece. */
  readonly catalog?: BlockCatalog;
  /** Simula o desenho pelo serviço; sem ele, o editor não oferece a simulação. */
  readonly simulator?: ProcessSimulator;
  readonly samples?: SampleSetService;
  readonly onShowHistory?: () => void;
  /** Lê o arquivo de um contrato; sem ele, o editor não oferece a importação. */
  readonly contractReader?: ContractReader;
  /**
   * A pessoa pode gravar o rascunho (`processes:update`). Sem isso o editor não oferece "Salvar rascunho" e avisa que
   * o que se muda na tela não é gravado. Por padrão, pode.
   */
  readonly canSave?: boolean;
  /** O nome do processo aberto, que o participante dele recebe na colaboração. */
  readonly processName?: string;
  /** A descrição em curso neste processo, quando ele nasceu por "Descrever processo". */
  readonly description?: DescriptionSession;
  /** Abre a assistência; ausente para quem não pode usá-la. */
  readonly onAssist?: () => void;
  /** O bloco que o editor abre já selecionado. */
  readonly focusStepId?: string;
}

interface OpeningSelectionProps {
  readonly stepId: string;
}

// WHY: o documento de abertura descarta a seleção. Aqui ela entra como mudança do canvas, que não grava no rascunho nem
// no histórico, e vale uma vez, para não tirar a pessoa do que ela selecionar depois.
function OpeningSelection({ stepId }: Readonly<OpeningSelectionProps>) {
  const { updateNode } = useReactFlow();
  const drawn = useInternalNode(stepId) !== undefined;
  const done = useRef(false);
  useEffect(() => {
    if (drawn && !done.current) {
      done.current = true;
      updateNode(stepId, { selected: true });
    }
  }, [drawn, updateNode, stepId]);
  return null;
}

function OpenedEditor({
  initial,
  store,
  publication,
  guardRef,
  validator,
  catalog,
  simulator,
  samples,
  onShowHistory,
  contractReader,
  canSave,
  processName,
  description,
  onAssist,
  focusStepId,
}: Readonly<ProcessEditorProps>) {
  const [opening] = useState(() => openEditor({ store, sample: initial }));
  return (
    <ReactFlowProvider>
      <CallableProcessesProvider
        value={publication?.callable ?? NO_CALLABLE_PROCESSES}
      >
        <BlockCatalogProvider value={catalog ?? LOCAL_BLOCK_CATALOG}>
          <EditorLayout
            opening={opening}
            store={store}
            publication={publication}
            guardRef={guardRef}
            validator={validator}
            simulator={simulator}
            samples={samples}
            onShowHistory={onShowHistory}
            contractReader={contractReader}
            canSave={canSave}
            processName={processName}
            description={description}
            onAssist={onAssist}
          />
          {focusStepId === undefined ? null : (
            <OpeningSelection stepId={focusStepId} />
          )}
        </BlockCatalogProvider>
      </CallableProcessesProvider>
    </ReactFlowProvider>
  );
}

/**
 * Editor visual de processos. O canvas mede o navegador, então o editor só monta no cliente: o servidor e a hidratação
 * mostram o aviso de carregamento, e o HTML dos dois lados é o mesmo.
 */
export function ProcessEditor(props: Readonly<ProcessEditorProps>) {
  const isClient = useIsClient();
  if (!isClient) {
    return (
      <output className="d-block small text-body-secondary mb-3">
        Carregando o editor…
      </output>
    );
  }
  return <OpenedEditor {...props} />;
}
