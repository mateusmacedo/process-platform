import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';
import { type KeyboardEvent, type SubmitEvent, useRef, useState } from 'react';
import { flushSync } from 'react-dom';
import { useFormGuard } from '@/core/session/use-form-guard';
import { useAbandonReport } from '@/shared/hooks/use-abandon-report';

export interface InlineAddFormProps {
  /** Texto do botão que abre o campo. */
  readonly buttonLabel: string;
  /** Nome acessível do campo. */
  readonly inputLabel: string;
  /** Mantém o campo aberto depois de incluir, para a próxima inclusão. */
  readonly keepOpen?: boolean;
  /** O campo cria um cartão, e o abandono dele é contado. */
  readonly createsCard?: boolean;
  readonly onAdd: (title: string) => void;
}

/**
 * Botão que vira um campo de texto para incluir um item: Enter inclui e Esc ou "Cancelar" fecham.
 *
 * NOTE: dentro do painel de detalhes, o Esc fecha só o campo, não o painel.
 */
export function InlineAddForm({
  buttonLabel,
  inputLabel,
  keepOpen = false,
  createsCard = false,
  onAdd,
}: Readonly<InlineAddFormProps>) {
  const [open, setOpen] = useState(false);
  const [value, setValue] = useState('');
  useFormGuard({ value, pristine: '' });
  const tracking = useAbandonReport({
    action: 'create_card',
    value: createsCard ? value : '',
    pristine: '',
  });
  const inputRef = useRef<HTMLInputElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);

  function show() {
    flushSync(() => setOpen(true));
    inputRef.current?.focus();
  }

  function hide() {
    tracking.close();
    flushSync(() => {
      setOpen(false);
      setValue('');
    });
    buttonRef.current?.focus();
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!value.trim()) {
      inputRef.current?.focus();
      return;
    }
    onAdd(value);
    tracking.succeeded();
    if (keepOpen) {
      setValue('');
      inputRef.current?.focus();
      return;
    }
    hide();
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Escape') {
      event.preventDefault();
      event.stopPropagation();
      hide();
    }
  }

  if (!open) {
    return (
      <CButton
        ref={buttonRef}
        type="button"
        color="secondary"
        variant="ghost"
        size="sm"
        className="w-100 text-start"
        onClick={show}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        {buttonLabel}
      </CButton>
    );
  }

  return (
    <form className="d-grid gap-2" onSubmit={submit}>
      <CFormInput
        ref={inputRef}
        size="sm"
        aria-label={inputLabel}
        value={value}
        onChange={(event) => setValue(event.target.value)}
        onKeyDown={onKeyDown}
      />
      <div className="d-flex gap-2">
        <CButton type="submit" color="primary" size="sm">
          Adicionar
        </CButton>
        <CButton
          type="button"
          color="secondary"
          variant="ghost"
          size="sm"
          onClick={hide}
        >
          Cancelar
        </CButton>
      </div>
    </form>
  );
}
