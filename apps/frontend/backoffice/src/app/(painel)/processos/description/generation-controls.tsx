import { CButton } from '@coreui/react';

import { useElapsedSeconds } from './use-elapsed-seconds';

export interface GenerationControlsProps {
  readonly stage: string;
  readonly paused: boolean;
  readonly stopping: boolean;
  /** Partes recebidas que a pausa ainda não mostrou. */
  readonly heldCount: number;
  readonly onPause: () => void;
  readonly onResume: () => void;
  readonly onStop: () => void;
  readonly onCancel: () => void;
}

/** A etapa, o tempo e os controles enquanto a proposta chega; pausar congela só a exibição. */
export function GenerationControls({
  stage,
  paused,
  stopping,
  heldCount,
  onPause,
  onResume,
  onStop,
  onCancel,
}: Readonly<GenerationControlsProps>) {
  const seconds = useElapsedSeconds(true);
  return (
    <div className="mb-2">
      <p className="small mb-1">
        {paused ? `Exibição pausada (${heldCount} em espera)` : stage}
        <span className="text-body-secondary">{` · ${seconds} s`}</span>
      </p>
      <div className="d-flex flex-wrap gap-2">
        <CButton
          type="button"
          size="sm"
          color="secondary"
          variant="outline"
          onClick={paused ? onResume : onPause}
        >
          {paused ? 'Retomar' : 'Pausar'}
        </CButton>
        {stopping ? null : (
          <CButton
            type="button"
            size="sm"
            color="secondary"
            variant="outline"
            onClick={onStop}
          >
            Parar e ficar com o que existe
          </CButton>
        )}
        <CButton
          type="button"
          size="sm"
          color="danger"
          variant="outline"
          onClick={onCancel}
        >
          Cancelar pedido
        </CButton>
      </div>
    </div>
  );
}
