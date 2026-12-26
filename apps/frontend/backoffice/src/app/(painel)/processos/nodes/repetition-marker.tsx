import { REPETITION_MODE_TEXT } from '@/shared/process/repetition-text';
import type { RepetitionMode } from '@/shared/process/step-instance';

/** As três linhas do BPMN: em pé para as instâncias que abrem juntas, deitadas para uma depois da outra. */
const LINES: Readonly<Record<RepetitionMode, string>> = {
  parallel: 'M2 1V9 M5 1V9 M8 1V9',
  sequential: 'M1 2H9 M1 5H9 M1 8H9',
};

export interface RepetitionMarkerProps {
  readonly mode: RepetitionMode;
}

/** O marcador da etapa que se repete, no centro da base da atividade, com o que ele quer dizer para o leitor de tela. */
export function RepetitionMarker({ mode }: Readonly<RepetitionMarkerProps>) {
  const meaning = `Etapa que se repete, ${REPETITION_MODE_TEXT[mode]}`;
  return (
    <span className="process-activity__markers" title={meaning}>
      <span className={`process-marker process-marker--repetition-${mode}`}>
        <svg aria-hidden="true" viewBox="0 0 10 10" width="1em" height="1em">
          <path d={LINES[mode]} stroke="currentColor" strokeWidth="1.5" />
        </svg>
      </span>
      <span className="visually-hidden">{meaning}</span>
    </span>
  );
}
