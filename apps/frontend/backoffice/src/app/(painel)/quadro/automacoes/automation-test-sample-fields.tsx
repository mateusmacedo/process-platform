import { CFormInput, CFormLabel } from '@coreui/react';
import { type ChangeEvent, useId } from 'react';

import type { SampleExtras } from './automation-test-sample';

export interface SampleExtrasFieldsProps {
  readonly values: SampleExtras;
  readonly onChange: (values: SampleExtras) => void;
}

/** Os campos opcionais do teste a seco: título e irmãos do cartão, instante e causa do evento. */
export function SampleExtrasFields({
  values,
  onChange,
}: Readonly<SampleExtrasFieldsProps>) {
  const titleId = useId();
  const totalId = useId();
  const doneId = useId();
  const instantId = useId();
  const causeId = useId();

  const setField =
    (field: keyof SampleExtras) => (event: ChangeEvent<HTMLInputElement>) =>
      onChange({ ...values, [field]: event.target.value });

  return (
    <fieldset className="mt-3">
      <legend className="fs-6 fw-semibold">Campos opcionais do exemplo</legend>
      <div className="mb-3">
        <CFormLabel htmlFor={titleId}>Título do cartão</CFormLabel>
        <CFormInput
          id={titleId}
          onChange={setField('title')}
          type="text"
          value={values.title}
        />
      </div>
      <div className="row g-2 mb-3">
        <div className="col">
          <CFormLabel htmlFor={totalId}>
            Irmãos, com o próprio cartão
          </CFormLabel>
          <CFormInput
            id={totalId}
            min={0}
            onChange={setField('siblingsTotal')}
            type="number"
            value={values.siblingsTotal}
          />
        </div>
        <div className="col">
          <CFormLabel htmlFor={doneId}>Irmãos concluídos</CFormLabel>
          <CFormInput
            id={doneId}
            min={0}
            onChange={setField('siblingsDone')}
            type="number"
            value={values.siblingsDone}
          />
        </div>
      </div>
      <div className="mb-3">
        <CFormLabel htmlFor={instantId}>Instante do evento (agenda)</CFormLabel>
        <CFormInput
          id={instantId}
          onChange={setField('instant')}
          placeholder="2026-12-17T12:00:00Z"
          type="text"
          value={values.instant}
        />
        <div className="form-text">
          ISO-8601 em UTC. Só a agenda tem instante.
        </div>
      </div>
      <div className="mb-0">
        <CFormLabel htmlFor={causeId}>Causa do encerramento</CFormLabel>
        <CFormInput
          id={causeId}
          onChange={setField('cause')}
          placeholder="completed"
          type="text"
          value={values.cause}
        />
        <div className="form-text">
          Só o processo encerrado tem causa, como completed.
        </div>
      </div>
    </fieldset>
  );
}
