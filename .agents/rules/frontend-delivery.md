# Recurso operado por pessoas nasce com a tela

Definição do mantenedor (30/11/2026): a plataforma inteira é operada pelo frontend. A API existe para uso sistêmico (outro serviço, integração, fila), e não para uma pessoa operar a plataforma.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: todo recurso que uma pessoa precisa operar (criar, ver, alterar, remover, configurar, administrar) é entregue **com a tela dele no painel, na mesma entrega**: a API de domínio, a rota do BFF que leva o painel até ela e a página, com os testes de cada camada.
- **PROIBIDO**: entregar o recurso só com a API; deixar a tela para depois, para outra fase ou para outro item; dar a tarefa por concluída quando a única forma de usar o recurso é `curl`, script ou o console do provedor.
- **MOTIVO**: recurso sem tela não é operável por quem usa a plataforma. Em 30/11/2026, a autorização (`access`: workspaces, papéis e membros) foi entregue só com a API, e a gestão de acesso ficou sem nenhuma tela.

A única exceção é a **autorização explícita do mantenedor**, dada para aquele recurso. A autorização de um recurso não vale para o seguinte.

## Como aplicar

1. **Escopo**: a tela faz parte do pedido, mesmo quando ele só cita a API ou o serviço. Isso não contraria o "faça o que foi pedido" do `AGENTS.md` da raiz: a tela é parte do recurso.
2. **Plano**: toda proposta de recurso lista a tela junto da API e do BFF: rota, item de menu, permissão e os estados da página (carregando, vazio, erro). Plano sem a tela está incompleto e não vai para aprovação.
3. **Construção**: um recurso por vez, de ponta a ponta (API, BFF e tela). Não construa todas as APIs primeiro.
4. **Conclusão**: o recurso só está pronto depois de conferido pela tela, no navegador, e o relato diz por qual tela ele é usado. Essa conferência é a do fim da entrega, com o código já na `main` (rule `local-ci-first`). Preparar dados por script serve para teste, e não como forma de uso.
5. **Recurso que já existe só na API**: avise e trate a tela como pendência obrigatória, e não como melhoria opcional.

## O que fica fora

O que é só sistêmico não tem tela: fila, job, integração entre serviços, infraestrutura. Na dúvida se uma pessoa vai operar o recurso, pergunte antes de planejar.

## Onde cada parte mora

- API de domínio e BFF: rule `services-bff` de `apps/backend` (o BFF só faz sessão, tradução e composição).
- Página, menu e permissão: [`AGENTS.md`](../../apps/frontend/backoffice/AGENTS.md) do backoffice e o [guia de página nova](../../docs/guides/backoffice-nova-pagina.md).
