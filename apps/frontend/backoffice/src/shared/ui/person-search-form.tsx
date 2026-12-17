import { CButton, CFormInput, CFormLabel, CSpinner } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';

import type { PeopleSearchControl } from '@/shared/hooks/use-people-search';

export interface PersonSearchFormProps {
  readonly control: Pick<PeopleSearchControl, 'busy' | 'failure' | 'search'>;
  readonly className?: string;
}

/** O campo de busca de pessoas por nome ou e-mail; o resultado fica com quem chama. */
export function PersonSearchForm({
  control,
  className,
}: Readonly<PersonSearchFormProps>) {
  const inputId = useId();
  const [text, setText] = useState('');

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const query = text.trim();
    if (query === '' || control.busy) {
      return;
    }
    control.search(query);
  };

  return (
    <form className={className} onSubmit={submit}>
      <CFormLabel htmlFor={inputId}>
        Buscar pessoa por nome ou e-mail
      </CFormLabel>
      <div className="d-flex gap-2">
        <CFormInput
          id={inputId}
          onChange={(event) => setText(event.target.value)}
          type="search"
          value={text}
        />
        <CButton
          color="secondary"
          disabled={control.busy || text.trim() === ''}
          type="submit"
          variant="outline"
        >
          {control.busy && (
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
          )}
          Buscar
        </CButton>
      </div>
      {control.failure && (
        <div className="alert alert-danger mt-2 mb-0" role="alert">
          {control.failure}
        </div>
      )}
    </form>
  );
}
