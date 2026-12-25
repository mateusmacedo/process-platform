'use client';

import '../scss/styles.scss';

import { ClientEventsListener } from './client-events-listener';
import { ErrorScreen, type ErrorScreenProps } from './error-screen';

// WHY: este arquivo substitui o layout raiz quando ele mesmo falha, então traz o próprio <html>, <body> e estilos.
// WHY: a escuta do layout raiz também sai, e esta vem antes da tela para já estar ligada quando ela relatar o erro.
// NOTE: fica no tema claro, porque o script de tema do layout raiz não roda neste documento.
export default function GlobalError(props: Readonly<ErrorScreenProps>) {
  return (
    <html lang="pt-BR">
      <body>
        <ClientEventsListener />
        <ErrorScreen {...props} />
      </body>
    </html>
  );
}
