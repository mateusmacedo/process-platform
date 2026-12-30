import { cilCloudUpload } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';
import {
  type ChangeEvent,
  type RefObject,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import { ErrorState } from '@/shared/ui/states';
import { ImportPreview } from './import-preview';
import type { ImportedStructure } from './imported-structure';
import {
  type ConversionState,
  useSchemaConversion,
} from './use-schema-conversion';

const BUTTON_TEXT = 'Importar JSON Schema';
const SCHEMA_FILES = '.json,application/json,application/schema+json';

/** O andamento que o leitor de tela anuncia; a recusa e a falha se anunciam sozinhas. */
const PROGRESS: Readonly<Record<ConversionState['status'], string>> = {
  idle: '',
  reading: 'Lendo o arquivo…',
  refused: '',
  failed: '',
  ready: 'Prévia pronta. Nada muda no item até você usar a estrutura.',
};

interface SchemaFileInputProps {
  readonly inputRef: RefObject<HTMLInputElement | null>;
  readonly onChoose: (file: File) => void;
}

/** NOTE: limpar o campo deixa a pessoa escolher o mesmo arquivo de novo depois de corrigi-lo. */
function SchemaFileInput({
  inputRef,
  onChoose,
}: Readonly<SchemaFileInputProps>) {
  const id = useId();

  function choose(event: ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget;
    const file = input.files?.[0];
    input.value = '';
    if (file) {
      onChoose(file);
    }
  }

  return (
    <CFormInput
      ref={inputRef}
      id={id}
      type="file"
      size="sm"
      accept={SCHEMA_FILES}
      label="Arquivo JSON Schema"
      onChange={choose}
    />
  );
}

export interface ImportTarget {
  /** Onde a estrutura entra, para o nome acessível do botão, como "em pedido". */
  readonly place: string;
  /** O item já tem uma estrutura, que a do arquivo troca. */
  readonly replaces: boolean;
  /** O item já tem um texto de documentação. */
  readonly documented: boolean;
  readonly onUse: (imported: ImportedStructure) => void;
}

interface ImportPanelProps extends ImportTarget {
  readonly onClose: () => void;
}

/** O arquivo, o andamento, a recusa ou a prévia; fechar o painel esquece o que foi lido. */
function ImportPanel(props: Readonly<ImportPanelProps>) {
  const { place, replaces, documented, onUse, onClose } = props;
  const inputRef = useRef<HTMLInputElement>(null);
  const { state, convertFile, retry } = useSchemaConversion();
  useFormGuard({ value: state.status !== 'idle', pristine: false });
  useEffect(() => {
    inputRef.current?.focus();
  }, []);

  function tryAgain(schema: string) {
    inputRef.current?.focus();
    void retry(schema);
  }

  return (
    <section
      aria-label={`${BUTTON_TEXT} ${place}`}
      className="border rounded p-3 mt-2"
    >
      <SchemaFileInput
        inputRef={inputRef}
        onChoose={(file) => void convertFile(file)}
      />
      <output className="d-block small text-body-secondary my-2">
        {PROGRESS[state.status]}
      </output>
      {state.status === 'refused' ? (
        <p role="alert" className="small text-danger mb-2">
          {state.message}
        </p>
      ) : null}
      {state.status === 'failed' ? (
        <ErrorState
          message={state.message}
          onRetry={() => tryAgain(state.schema)}
        />
      ) : null}
      {state.status === 'ready' ? (
        <ImportPreview
          converted={state.converted}
          replaces={replaces}
          documented={documented}
          onUse={onUse}
        />
      ) : null}
      <div>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          aria-label="Cancelar a importação"
          onClick={onClose}
        >
          Cancelar
        </CButton>
      </div>
    </section>
  );
}

/** O botão de importar e, aberto, o painel que lê um arquivo JSON Schema do computador e mostra a prévia. */
export function StructureImport(props: Readonly<ImportTarget>) {
  const { place, onUse } = props;
  const buttonRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);

  function close() {
    setOpen(false);
    buttonRef.current?.focus();
  }

  return (
    <div className="mb-2">
      <CButton
        ref={buttonRef}
        color="secondary"
        variant="outline"
        size="sm"
        aria-label={`${BUTTON_TEXT} ${place}`}
        aria-expanded={open}
        onClick={() => setOpen((current) => !current)}
      >
        <CIcon icon={cilCloudUpload} aria-hidden="true" className="me-1" />
        {BUTTON_TEXT}
      </CButton>
      {open ? (
        <ImportPanel
          {...props}
          onUse={(imported) => {
            onUse(imported);
            close();
          }}
          onClose={close}
        />
      ) : null}
    </div>
  );
}
