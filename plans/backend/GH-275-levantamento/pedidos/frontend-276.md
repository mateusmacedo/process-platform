# Pedido ao frontend: passo 1.8, o painel da base da operação assistida

Leia antes: `regras-comuns.md`; `01-base.md` das partes (1.8 e os critérios); `desenho-base-api.md`, seções 3 inteira, 4.3, 5, 6 e a linha 8 da seção 8; as entradas 78, 95, 97 e 98 do relatório; o retorno `backend-276-bff.md`; o contrato `apps/backend/assistance/openapi/openapi.yaml`; e o `AGENTS.md` do backoffice com o guia de página nova.

O mantenedor definiu a experiência: o que a IA devolve aparece **aos poucos**, elemento a elemento, e nunca de uma vez. Nesta parte você entrega a base disso; a construção à vista no editor é da #278.

1. **Cliente da API** em `src/shared/api`: contrato, pedidos, erros e o falso em memória, no molde dos vizinhos; configuração do espaço (ler e trocar com `If-Match` e chave) e sugestões (pedir, ler, listar, cancelar, parar). Registre onde a `PanelApi` monta os clientes, sem quebrar os kits que já existem.
2. **O cartão "Operação assistida"** na página do espaço (`administracao/espacos/espaco/`), para quem administra o espaço: ligar e desligar, o teto do mês e o gasto comprometido, o que mais o contrato da configuração trouxer, com carregando, vazio, erro com nova tentativa, `412` (outra pessoa mudou), sem permissão (o cartão não aparece e nenhum pedido sai) e confirmação antes de desligar com pedidos em andamento, se o contrato os expõe. A alteração não gravada entra na guarda de troca de espaço, como os formulários vizinhos.
3. **Papéis**: as permissões novas do catálogo aparecem na tela de papéis com nome e explicação em PT-BR.
4. **Gancho da sugestão** (`useSuggestion` ou o nome do padrão do repositório), sem tela própria: pede, acompanha pelo canal de tempo real com releitura de reserva quando o canal cai, entrega as partes **em ordem e uma a uma**, com as etapas da seção 3.3, tolera parte repetida ou fora de ordem, cancela, para ficando com o que existe, e termina nos estados finais. Pausar congela só a exibição. Ao sair da tela, o acompanhamento para e nada vaza.
5. **Observabilidade do navegador**: o que a base registra sozinha e o que falta, pelo guia de recurso novo.
6. O README do painel, na parte do espaço.

Movimento e acessibilidade: seção 3.7, inclusive `prefers-reduced-motion` e anúncio único por etapa.

Fluxo vermelho, verde, refatoração, com specs seus: cada `it` afirma no próprio corpo; diga a mutação que derruba cada prova. Rode o Vitest de um arquivo por vez e o `biome check` dos seus arquivos, sempre pelo `~/.claude/bin/heavy-run`. O e2e, com o serviço simulado, é do qa, depois. Retorno: `../retornos/frontend-276.md`.
