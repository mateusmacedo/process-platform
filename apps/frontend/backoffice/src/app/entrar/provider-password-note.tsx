import { signInRouteUrl } from '@/core/session/session-routes';

/** Com o login pela página do provedor, é lá que a senha é cuidada. */
export function ProviderPasswordNote() {
  return (
    <>
      <p className="text-body-secondary">
        A senha é cuidada na página do provedor de identidade.
      </p>
      <a className="btn btn-primary" href={signInRouteUrl(null)}>
        Abrir a página do provedor de identidade
      </a>
    </>
  );
}
