import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';
import type { PrintLevel } from './print-levels';
import {
  ORIENTATION_LABEL,
  ORIENTATIONS,
  type Orientation,
  PAPER_IDS,
  PAPERS,
  type PaperId,
  SCALE_PERCENTS,
  type SheetFormat,
} from './print-paper';

interface FormatFieldsProps {
  readonly format: SheetFormat;
  readonly disabled: boolean;
  readonly onChange: (format: SheetFormat) => void;
}

/** Papel, orientação e escala. */
function FormatFields({
  format,
  disabled,
  onChange,
}: Readonly<FormatFieldsProps>) {
  const baseId = useId();

  return (
    <div className="row g-2">
      <div className="col-sm-4">
        <CFormSelect
          id={`${baseId}-paper`}
          label="Papel"
          size="sm"
          value={format.paper}
          disabled={disabled}
          onChange={(event) =>
            onChange({ ...format, paper: event.target.value as PaperId })
          }
        >
          {PAPER_IDS.map((paper) => (
            <option key={paper} value={paper}>
              {PAPERS[paper].label}
            </option>
          ))}
        </CFormSelect>
      </div>
      <div className="col-sm-4">
        <CFormSelect
          id={`${baseId}-orientation`}
          label="Orientação"
          size="sm"
          value={format.orientation}
          disabled={disabled}
          onChange={(event) =>
            onChange({
              ...format,
              orientation: event.target.value as Orientation,
            })
          }
        >
          {ORIENTATIONS.map((orientation) => (
            <option key={orientation} value={orientation}>
              {ORIENTATION_LABEL[orientation]}
            </option>
          ))}
        </CFormSelect>
      </div>
      <div className="col-sm-4">
        <CFormSelect
          id={`${baseId}-scale`}
          label="Escala"
          size="sm"
          value={format.scalePercent}
          disabled={disabled}
          onChange={(event) =>
            onChange({ ...format, scalePercent: Number(event.target.value) })
          }
        >
          {SCALE_PERCENTS.map((percent) => (
            <option key={percent} value={percent}>
              {`${percent}%`}
            </option>
          ))}
        </CFormSelect>
      </div>
    </div>
  );
}

export interface LevelChoice {
  readonly key: string;
  readonly chosen: boolean;
}

export interface PrintOptionsProps extends FormatFieldsProps {
  readonly levels: readonly PrintLevel[];
  /** As chaves dos níveis marcados. */
  readonly chosen: ReadonlySet<string>;
  readonly onChooseLevel: (choice: LevelChoice) => void;
}

/** O que a pessoa escolhe antes de imprimir: o papel, a orientação, a escala e os níveis do processo. */
export function PrintOptions({
  levels,
  chosen,
  onChooseLevel,
  ...fields
}: Readonly<PrintOptionsProps>) {
  const baseId = useId();
  return (
    <div className="d-grid gap-3">
      <FormatFields {...fields} />
      <fieldset disabled={fields.disabled}>
        <legend className="fs-6 mb-1">Níveis</legend>
        {levels.map((level, index) => (
          <CheckField
            key={level.key}
            id={`${baseId}-level-${index}`}
            label={level.name}
            checked={chosen.has(level.key)}
            onChange={(checked) =>
              onChooseLevel({ key: level.key, chosen: checked })
            }
          />
        ))}
      </fieldset>
    </div>
  );
}
