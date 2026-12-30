# Pedido ao frontend: achados do Sonar no painel, PR #368

Leia antes `regras-comuns.md` e `sonar-368-lista.md` (só `apps/frontend/backoffice/src` fora dos `*.spec.*`).

- `S5332` em `panel-address.ts`: a base serve só para ler o endereço relativo; use uma que não seja `http`, ou a API que dispensa a base.
- `S1874` em `switch-guards.tsx`: `preventDefault()` é o caminho atual do `beforeunload`; confira na documentação (Context7 ou MDN) quais navegadores o painel atende ainda pedem o `returnValue` e diga a fonte.
- `S4123`, `S7503`, `S6754`, `S2871`: na causa. Nada de marcar nem suprimir.

Retorno: `../retornos/sonar-368-frontend.md`.
