# Agente `access` (#323 e #327, caso c)

Leia `construcao-comum.md` e `contrato-revisao.md` desta pasta, e a seção 6 de `../retornos/identidade.md`.

**Seus arquivos**: `apps/backend/access/**` (menos `scripts/`), a permissão da tabela em `infra/terraform/envs/local/access/main.tf` se a transação pedir, `docs/adr/0032-outbox-eventos-e-idempotencia.md` (adendo da revisão exigida, no formato dos dois de 30/12/2026) e `docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md` só se a regra do papel mudar algo ali.

1. **#323**: as rotas do `access` do contrato, do OpenAPI à persistência. Hoje a condição de gravação usa a versão lida no mesmo pedido. Leve a revisão esperada até a condição, sem uma segunda leitura que abra outra janela.
2. **#327 (c)**: papel atribuído entre a checagem e a exclusão. `DeleteRole` lê os membros e apaga, e atribuir não mexe no item do papel. Confirme a causa no código antes. A atribuição (`AssignMember`, convite e qualquer outro caminho que ponha papel em alguém) e a exclusão precisam se excluir na transação. Conferir o papel com `ConditionCheck` e reescrever o item são as duas formas; escolha com o porquê. Atenção: se atribuir um papel mudar a revisão dele, quem edita o papel passa a receber `412` sem ninguém ter mudado o papel, e isso não é aceitável.
3. Teste concorrente do caso (c) e um por família de rota da #323.
4. As três rotas dispensadas levam `x-revision-exempt`, no mesmo mecanismo do `x-idempotency-exempt`.

O cadastro do agente (#286) não é seu agora.
