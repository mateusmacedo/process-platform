# Guia: criar uma página no backoffice

Uma página nova no painel mexe em **três lugares**: a rota em `src/app/(painel)`, o item do menu em `src/layout/nav.ts` e o título do breadcrumb em `src/layout/routes.ts`. Todos os caminhos abaixo são relativos a `apps/frontend/backoffice/`.

O exemplo cria a tela "Clientes", em `/clientes`, liberada pela permissão `customers:read`.

## 1. A rota

Crie `src/app/(painel)/clientes/page.tsx`. Tudo dentro de `(painel)` já recebe o menu lateral, o cabeçalho e o rodapé. O parêntese só agrupa as rotas e **não** aparece na URL.

```tsx
import type { Metadata } from 'next';

import { CustomerList } from './customer-list';

export const metadata: Metadata = { title: 'Clientes' };

export default function CustomersPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Clientes</h1>
        <CustomerList />
      </div>
    </div>
  );
}
```

O `title` vira "Clientes · Backoffice" na aba, pelo `template` definido em `src/app/layout.tsx`.

**Idioma**: nomes de arquivo, de componente, de tipo e de variável ficam em **inglês** (`customer-list.tsx`, `CustomerList`); a **URL da rota** e os **textos da interface** ficam em PT-BR (`/clientes`, "Excluir cliente"). O nome da pasta da rota é a própria URL, por isso `clientes`.

A `page.tsx` fica como componente de servidor, porque é ela quem exporta `metadata`. Quem usa hooks (`useToast`, `useSession`, `useState`) precisa ser componente de cliente, com `'use client'` no topo: por isso a lista vai para um arquivo separado.

## 2. O item do menu

Em `src/layout/nav.ts`, acrescente ao array `navItems`. O ícone vem de `@coreui/icons` (por exemplo `cilPeople`) e é passado direto, sem `CIcon` aqui.

```ts
import { cilHome, cilPeople } from '@coreui/icons';

export const navItems: readonly NavItem[] = [
  { kind: 'link', name: 'Início', href: '/', icon: cilHome },
  { kind: 'title', name: 'Cadastros' },
  {
    kind: 'link',
    name: 'Clientes',
    href: '/clientes',
    icon: cilPeople,
    permission: 'customers:read',
  },
];
```

Os três formatos de `NavItem`:

| `kind`    | Para quê                          | Campos                                                 |
| --------- | --------------------------------- | ------------------------------------------------------ |
| `'link'`  | Um item que leva a uma rota.      | `name`, `href`, `permission`, `icon?`, `badge?`        |
| `'group'` | Submenu recolhível.               | `name`, `icon?`, `badge?`, `items` (lista de `'link'`) |
| `'title'` | Rótulo que separa seções do menu. | `name`                                                 |

### Rota filha: o grupo e os filhos

O menu é hierárquico. A rota nova que é **filha de outra** (`/clientes/segmentos`, abaixo de `/clientes`) entra como **filho do grupo do pai**, e não como link solto:

```ts
{
  kind: 'group',
  name: 'Clientes',
  icon: cilPeople,
  items: [
    {
      kind: 'link',
      name: 'Lista',
      href: '/clientes',
      permission: 'customers:read',
    },
    {
      kind: 'link',
      name: 'Segmentos',
      href: '/clientes/segmentos',
      permission: 'customers:read',
    },
  ],
},
```

- Se o pai ainda é um link solto, ele **vira o grupo**: o grupo fica com o nome, o ícone e o selo que o link tinha, e a rota do pai passa a ser o primeiro filho, com um nome que diz o que ela é ("Lista", "Editor").
- O grupo não tem endereço: o clique nele só abre e fecha o submenu. O ícone fica no grupo, e a permissão, em cada filho.
- Rota de detalhe com parâmetro (`/clientes/:id`) não entra no menu: ela só ganha o título do breadcrumb.
- No painel, "Processos" é o exemplo: o grupo tem os filhos "Editor" (`/processos`), "Execuções" (`/processos/execucao`), "Minhas tarefas" (`/processos/tarefas`) e "Intervenções" (`/processos/intervencoes`).

### Qual item fica ativo

Só **um** item fica ativo: entre os links que casam com a rota, o **mais específico**, que é o de endereço mais longo. Quem decide é a função `activeHref`, de `nav.ts`.

| Rota                  | Item ativo  | Por quê                                                             |
| --------------------- | ----------- | ------------------------------------------------------------------- |
| `/clientes`           | "Lista"     | É a própria rota do item.                                           |
| `/clientes/123`       | "Lista"     | É uma rota abaixo de `/clientes`, e nenhum outro item a cobre.      |
| `/clientes/segmentos` | "Segmentos" | "Lista" também casaria, mas o endereço de "Segmentos" é mais longo. |
| `/`                   | "Início"    | A raiz só fica ativa na raiz.                                       |

O grupo abre sozinho quando um filho está ativo. Para o leitor de tela, o link ativo sai com `aria-current="page"`, e o botão do grupo diz se ele está aberto com `aria-expanded`.

## 3. O título do breadcrumb

Em `src/layout/routes.ts`, uma entrada por rota. Segmentos que começam com `:` aceitam qualquer valor:

```ts
export const routeTitles: RouteTitles = {
  '/': 'Início',
  '/sem-acesso': 'Sem acesso',
  '/clientes': 'Clientes',
  '/clientes/:id': 'Detalhe do cliente',
};
```

A trilha mostra um passo por prefixo da URL que tenha título. Se uma rota fixa (`/clientes/novo`) e uma com parâmetro (`/clientes/:id`) casarem com o mesmo endereço, vale a fixa. Dois títulos iguais seguidos viram um só. Rota sem título não aparece na trilha.

## 4. A permissão

A sessão traz `permissions: ReadonlySet<string>`, as do workspace ativo, e o menu filtra por ela (quem administra a plataforma vê tudo):

- **`permission` é obrigatória** em todo item. O teste do menu (`src/layout/nav.spec.ts`) falha se um item ficar sem ela ou com um valor fora do catálogo do `access`.
- **Com uma permissão do catálogo**: o item aparece só se a sessão tiver a string exata (`customers:read`).
- **Com `ANY_SESSION`** (exportado de `src/layout/nav.ts`): o item aparece para qualquer sessão. Use só quando a página não mostra dado restrito, como "Início" e "Espaços de trabalho".
- Um **grupo** some quando nenhum filho sobra, e um **título** some quando nenhum item da seção sobra.

Siga o formato `<recurso>:<ação>` (`customers:read`, `customers:write`) para as permissões ficarem previsíveis. Permissão nova nasce no catálogo do `access` e entra na lista do teste do menu; o exemplo `customers:read` deste guia é ilustrativo.

Atenção a dois pontos:

- A `permission` do item vale também para a **rota**: quem digitar `/clientes` na barra de endereço sem `customers:read` vai para `/sem-acesso`, e o mesmo vale para as rotas abaixo dela (`/clientes/123`), pelo item ativo (`allowsRoute` em `src/layout/nav.ts`, conferido pelo `SessionGate` a cada troca de rota e de workspace). A rota que precisa de uma permissão sem ter item no menu confere `useSession().permissions` na própria tela e mostra o `ErrorState`.
- A proteção de verdade dos dados é do servidor que os entrega. Esconder um botão ou barrar a rota na interface não é autorização.

A sessão vem sempre do `backoffice-bff` (rule `login-required`), com as permissões do workspace ativo, que a pessoa troca pelo menu do usuário e vê no rodapé. Nos testes, passe a sessão em `value` ao `SessionProvider`.

Obrigações da página nova. As duas primeiras são por causa do espaço de trabalho:

- **Link entre telas do painel** usa `PanelLink` (`src/shared/ui/panel-link.tsx`) ou `usePanelHref`, que levam o espaço no endereço.
- **Formulário** que perde o preenchido se a tela sair se inscreve com `useFormGuard({ value })` (`src/core/session/use-form-guard.ts`); quando o valor gravado muda com o formulário montado, passe-o em `pristine`. O que grava a cada mudança, filtro e busca não se inscrevem.
- **Gravação na administração de acesso** (e toda rota que peça `Idempotency-Key`) usa `useIntentKey(pedido)` (`src/shared/hooks/use-intent-key.ts`): um hook por ação, com o pedido inteiro, alvo incluído; `current()` no envio e `renew()` só depois do sucesso.
- **Erro de acesso** não tem texto por tela: o `401`, o `403` e o `503 access_unavailable` já chegam com a mensagem pronta de `src/shared/api/access-failures.ts`; não a sobrescreva pelo status.

## 5. Estados, toast e modal

Os componentes de `src/shared/ui` cobrem os casos comuns de uma tela de dados. O exemplo abaixo junta todos, em `src/app/(painel)/clientes/customer-list.tsx`:

```tsx
'use client';

import { useState } from 'react';
import Link from 'next/link';
import { CButton } from '@coreui/react';

import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';

type Customer = { id: string; name: string };
type LoadState =
  | { status: 'loading' }
  | { status: 'error'; detail: string }
  | { status: 'ready'; customers: Customer[] };

export function CustomerList() {
  const toast = useToast();
  // Troque este estado inicial pela sua chamada de dados.
  const [state, setState] = useState<LoadState>({
    status: 'ready',
    customers: [],
  });
  const [toDelete, setToDelete] = useState<Customer | null>(null);
  const [deleting, setDeleting] = useState(false);

  const reload = () => setState({ status: 'loading' });

  const remove = async () => {
    setDeleting(true);
    try {
      // await api.deleteCustomer(toDelete.id);
      toast.success('Cliente excluído.');
    } catch {
      toast.danger('Não foi possível excluir o cliente.');
    } finally {
      setDeleting(false);
      setToDelete(null);
    }
  };

  if (state.status === 'loading') {
    return <LoadingState label="Carregando clientes…" />;
  }
  if (state.status === 'error') {
    return <ErrorState detail={state.detail} onRetry={reload} />;
  }
  if (state.customers.length === 0) {
    return (
      <EmptyState message="Nenhum cliente ainda.">
        <Link className="btn btn-primary" href="/clientes/novo">
          Novo cliente
        </Link>
      </EmptyState>
    );
  }

  return (
    <>
      <ul className="list-group">
        {state.customers.map((customer) => (
          <li
            className="list-group-item d-flex justify-content-between"
            key={customer.id}
          >
            {customer.name}
            <CButton
              color="danger"
              onClick={() => setToDelete(customer)}
              size="sm"
              variant="outline"
            >
              Excluir
            </CButton>
          </li>
        ))}
      </ul>
      <ConfirmModal
        busy={deleting}
        confirmColor="danger"
        confirmLabel="Excluir"
        onCancel={() => setToDelete(null)}
        onConfirm={remove}
        title="Excluir cliente"
        visible={toDelete !== null}
      >
        Excluir {toDelete?.name}? Esta ação não pode ser desfeita.
      </ConfirmModal>
    </>
  );
}
```

### Referência rápida dos componentes

| Componente / hook | Props e métodos                                                                                                                   | Use quando                                                 |
| ----------------- | --------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| `LoadingState`    | `rows` (5), `label` ("Carregando…")                                                                                               | A tela espera dados. Linhas piscando no lugar do conteúdo. |
| `EmptyState`      | `message`, `children` (a ação)                                                                                                    | A consulta voltou sem registros.                           |
| `ErrorState`      | `onRetry` (obrigatória), `message`, `detail`, `actionLabel` ("Tentar de novo"), `busy`                                            | A carga falhou e dá para tentar de novo.                   |
| `useToast()`      | `success`, `info`, `warning`, `danger` (cada um com `message` e `title?`), e `show(message, kind?, title?)`                       | Feedback curto de uma ação. Some sozinho em 5 segundos.    |
| `ConfirmModal`    | `visible`, `title`, `children`, `confirmLabel`, `cancelLabel`, `confirmColor`, `busy`, `confirmDisabled`, `onConfirm`, `onCancel` | Ação destrutiva ou irreversível.                           |

Sobre o `ConfirmModal`: a tela controla `visible`. Quem grava chama `onConfirm`, mostra `busy` enquanto grava e, no fim, fecha o modal passando `visible={false}`. Com `busy`, o modal trava os botões e o fechamento por teclado e fundo. `onConfirm` pode devolver uma promessa: enquanto ela não termina, um segundo clique é ignorado.

O `useToast()` só funciona dentro do `ToastProvider`, que já está na raiz (`src/app/providers.tsx`). Fora dele, o hook lança um erro.

## 6. Testes

- Regra de menu ou de breadcrumb nova: acrescente casos em `src/layout/nav.spec.ts` ou `src/layout/breadcrumbs.spec.ts`. Os arquivos `*.spec.ts` ficam ao lado do código e rodam no Vitest.
- Fluxo de tela: um teste de e2e em `apps/frontend/backoffice-e2e/src`.

Valide pela raiz do repositório:

```bash
pnpm format:check
pnpm nx lint backoffice
pnpm nx test backoffice
pnpm nx build backoffice
pnpm nx e2e backoffice-e2e
```

O `build` roda o `next build`, que também faz a checagem de tipos. O e2e simula o BFF e os serviços no navegador, sem mock no ar ([guia](./backoffice-api.md)): no CI, contra o painel do runner, sem Floci; na máquina, contra o painel do Floci ([ADR 0050](../adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).

## Checklist

- [ ] `page.tsx` em `src/app/(painel)/<rota>/`, com `metadata.title`.
- [ ] Componentes com hooks marcados com `'use client'`.
- [ ] Item em `navItems`, sempre com `permission` (do catálogo ou `ANY_SESSION`). Rota filha de outra: filho do grupo do pai.
- [ ] Tela que mostra dado que muda em outro lugar assina o canal de tempo real com `useRealtime` (recursos `board:<id>`, `card:<id>`, `run:<id>` ou `tasks:mine`), relê no `onChange` e no `onResync` e mostra o `RealtimeNote` ("Reconectando…") ([guia da API](./backoffice-api.md#tempo-real)).
- [ ] Título em `routeTitles` (e das rotas filhas, como `:id`).
- [ ] Estados de carregando, vazio e erro tratados.
- [ ] Teste do que for regra de negócio da tela.
- [ ] Nenhum segredo na configuração pública do painel e nenhuma variável `NEXT_PUBLIC_*`.
