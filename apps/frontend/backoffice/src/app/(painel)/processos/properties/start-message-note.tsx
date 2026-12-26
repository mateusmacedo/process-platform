import type { Declarations } from '../model/declarations';
import { messageCriterion } from '../model/message-criterion';

const WITHOUT_KEY =
  'Cada mensagem que chega começa uma execução nova, a não ser que uma execução já espere por ela.';

const WITH_KEY =
  'A mensagem com a chave de uma execução aberta vai para ela. Sem execução com a mesma chave, começa uma nova, que guarda a chave da mensagem.';

export interface StartMessageNoteProps {
  readonly messageRef: string | undefined;
  readonly declarations: Declarations;
}

/** O que a mensagem que chega faz: começa uma execução ou segue para a que já tem a mesma chave. */
export function StartMessageNote({
  messageRef,
  declarations,
}: Readonly<StartMessageNoteProps>) {
  const message = declarations.messages.find(({ id }) => id === messageRef);
  if (message === undefined) {
    return null;
  }
  const { criterion } = messageCriterion({
    messageRef: message.id,
    declarations,
  });
  return (
    <p className="form-text">{criterion === 'name' ? WITHOUT_KEY : WITH_KEY}</p>
  );
}
