'use client';

import '@xyflow/react/dist/style.css';

import { useMemo } from 'react';

import type { OperationInUse } from '@/shared/api/process-contract';
import type { StepStates } from '@/shared/process/step-marks';
import { parseDocument } from '../model/draft';
import { RunLevels } from './run-levels';
import type { StepDetails } from './step-details';

const NO_DETAILS: ReadonlyMap<string, StepDetails> = new Map();
const NO_OPERATIONS: readonly OperationInUse[] = [];

export interface ProcessRunViewerProps extends StepStates {
  /** Desenho da versão em execução, no texto em que o editor o publica. */
  readonly documentText: string;
  /** O que a execução guardou de cada etapa, para o painel do bloco selecionado; sem isso, o painel só situa o bloco. */
  readonly details?: ReadonlyMap<string, StepDetails>;
  /** As operações de serviço que valem nos blocos da versão; sem isso, o painel não fala delas. */
  readonly operations?: readonly OperationInUse[];
  /** Oferece a impressão do diagrama. Por padrão, não: quem já o mostra dentro de uma janela abriria outra por cima. */
  readonly printable?: boolean;
}

/**
 * Diagrama da execução: o desenho do processo com a etapa atual, as em espera, as concluídas e os caminhos percorridos
 * em destaque, a navegação para dentro dos subprocessos e o painel com os dados do bloco selecionado. Os blocos podem
 * ser arrastados e as raias redimensionadas para ler melhor, sem mudar a versão publicada. Desenho ilegível vira estado
 * de erro.
 *
 * WHY: a arrumação da tela é do desenho em que foi feita; outro desenho começa do que está publicado.
 */
export function ProcessRunViewer({
  documentText,
  states,
  takenExits,
  progress,
  details = NO_DETAILS,
  operations = NO_OPERATIONS,
  printable = false,
}: Readonly<ProcessRunViewerProps>) {
  const reading = useMemo(() => parseDocument(documentText), [documentText]);
  if (reading === null) {
    return (
      <div role="alert" className="text-center py-5">
        <p className="mb-1">Não foi possível ler o desenho deste processo.</p>
        <p className="small text-body-secondary mb-0">
          O desenho desta versão, como o serviço o guardou, está ilegível.
        </p>
      </div>
    );
  }
  return (
    <RunLevels
      key={documentText}
      document={reading.document}
      states={states}
      takenExits={takenExits}
      progress={progress}
      details={details}
      operations={operations}
      printable={printable}
    />
  );
}
