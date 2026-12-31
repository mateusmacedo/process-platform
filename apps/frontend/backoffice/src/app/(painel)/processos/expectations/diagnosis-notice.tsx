import { CAlert, CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import type { DataCandidate, DataDiagnosis } from './model/diagnose-data';

export interface DiagnosisNoticeProps {
  readonly diagnosis: DataDiagnosis;
  readonly onConfirm?: (candidate: DataCandidate) => void;
}

/** O dado que não existe e o que pode tomar o lugar dele, só depois de a pessoa confirmar. */
export function DiagnosisNotice({
  diagnosis,
  onConfirm,
}: Readonly<DiagnosisNoticeProps>) {
  const selectId = useId();
  const [chosen, setChosen] = useState(0);
  const { candidates, message } = diagnosis;
  const candidate = candidates[chosen] ?? candidates[0];
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-1">{message}</p>
      {candidate && candidates.length === 1 ? (
        <p className="mb-2">{`Trocar pelo dado "${candidate.label}"?`}</p>
      ) : null}
      {candidates.length > 1 ? (
        <div className="mb-2">
          <label htmlFor={selectId}>Dado que toma o lugar</label>
          <CFormSelect
            id={selectId}
            size="sm"
            value={chosen}
            onChange={(event) => setChosen(Number(event.target.value))}
          >
            {candidates.map((item, index) => (
              <option key={`${item.nodeId}.${item.dataKey}`} value={index}>
                {item.label}
              </option>
            ))}
          </CFormSelect>
        </div>
      ) : null}
      {candidate && onConfirm ? (
        <CButton
          type="button"
          size="sm"
          color="primary"
          onClick={() => onConfirm(candidate)}
        >
          Confirmar
        </CButton>
      ) : null}
    </CAlert>
  );
}
