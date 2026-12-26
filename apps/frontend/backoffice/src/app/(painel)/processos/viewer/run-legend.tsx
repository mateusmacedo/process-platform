import {
  DataLinkLegend,
  DefaultFlowLegend,
} from '../edges/sequence-flow-marks';
import { FOCUS_WORDS, type FocusSide } from './run-graph';
import { RunMarkBadge } from './run-mark-badge';
import { type RunMark, TAKEN_TEXT } from './run-marks';

interface MarkMeaning {
  readonly mark: RunMark;
  readonly meaning: string;
}

const MARK_MEANINGS: readonly MarkMeaning[] = [
  { mark: 'active', meaning: 'onde a execução está agora' },
  { mark: 'waiting', meaning: 'aguarda os outros caminhos chegarem' },
  { mark: 'done', meaning: 'a execução já passou por ela' },
  { mark: 'raised', meaning: 'o evento de borda desviou a execução' },
];

const FOCUS_SIDES: readonly FocusSide[] = ['out', 'in'];

/**
 * Legenda do diagrama da execução: o que cada selo, o traço reforçado, a barra do caminho padrão, a linha pontilhada dos
 * dados e as etiquetas das conexões do bloco selecionado querem dizer.
 */
export function RunLegend() {
  return (
    <ul aria-label="Legenda do diagrama" className="process-run-legend">
      {MARK_MEANINGS.map(({ mark, meaning }) => (
        <li key={mark} className="process-run-legend__item">
          <RunMarkBadge mark={mark} />
          <span>{meaning}</span>
        </li>
      ))}
      <li className="process-run-legend__item">
        <span className="process-run-legend__taken" aria-hidden="true" />
        <strong>{TAKEN_TEXT}</strong>
        <span>conexão por onde a execução já passou</span>
      </li>
      <li className="process-run-legend__item">
        <DefaultFlowLegend />
      </li>
      <li className="process-run-legend__item">
        <DataLinkLegend />
      </li>
      <li className="process-run-legend__item">
        <strong>Sem selo</strong>
        <span>a execução ainda não chegou ao bloco</span>
      </li>
      {FOCUS_SIDES.map((side) => (
        <li key={side} className="process-run-legend__item">
          <span className={`process-run-legend__${side}`} aria-hidden="true" />
          <strong>{FOCUS_WORDS[side].tag}</strong>
          <span>{`conexão que ${FOCUS_WORDS[side].spoken}`}</span>
        </li>
      ))}
    </ul>
  );
}
