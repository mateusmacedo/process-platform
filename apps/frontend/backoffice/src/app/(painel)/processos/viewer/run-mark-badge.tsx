import {
  cilBolt,
  cilCheckAlt,
  cilLocationPin,
  cilMediaPause,
} from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import type { CSSProperties } from 'react';

import { MARK_TEXT, type RunMark } from './run-marks';

const MARK_ICON: Readonly<Record<RunMark, string[]>> = {
  active: cilLocationPin,
  waiting: cilMediaPause,
  done: cilCheckAlt,
  raised: cilBolt,
};

export interface RunMarkBadgeProps {
  readonly mark: RunMark;
  /** O tamanho da forma do bloco, para o selo ficar ao lado dela; na legenda, sem bloco, não há. */
  readonly style?: CSSProperties;
}

/** Selo da marca: o ícone e o nome dela, para a cor nunca ser o único sinal. */
export function RunMarkBadge({ mark, style }: Readonly<RunMarkBadgeProps>) {
  return (
    <span
      className={`process-run-badge process-run-badge--${mark}`}
      style={style}
    >
      <CIcon
        icon={MARK_ICON[mark]}
        aria-hidden="true"
        className="process-run-badge__icon"
      />
      {MARK_TEXT[mark]}
    </span>
  );
}
