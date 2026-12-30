# Pedido ao arquiteto: ferramentas da IA, API e fila da base (#276, passos 1.4.5, 1.5 e 1.6)

Trabalhe em `.claude/worktrees/GH-276` (só leitura do código) e escreva nela o desenho, em `plans/backend/GH-275-levantamento/desenho-base-api.md`. Valem as `regras-comuns.md`, com essa pasta no lugar da `GH-322`.

Leia: `plans/backend/GH-275-operacao-assistida.md`, `GH-275-partes/01-base.md` inteiro, as entradas 19 e 56 a 77 do `GH-275-relatorio-de-decisoes.md`, o ADR 0065, o núcleo que já existe em `apps/backend/assistance/core` e a lib de inferência em `packages/`.

Critério: entre duas opções, vence a mais robusta, segura e completa. O que o mantenedor já decidiu não se reabre.

## 1. Ferramentas de leitura (1.4.5)

- O consumidor da fila não tem o token da pessoa, e a ferramenta precisa respeitar a permissão dela **no momento da consulta**, e não só na criação do pedido. Compare ao menos: executar as consultas antes de enfileirar; credencial de máquina que consulta a permissão da pessoa a cada chamada; e a ferramenta rodar dentro do pedido da pessoa. Diga o que acontece se a permissão for retirada, ou o espaço excluído, com a sugestão em andamento.
- Cada ferramenta decora um serviço de aplicação: diga a forma do decorador, quem registra, o esquema de entrada e de saída, os limites (chamadas por sugestão, tamanho da resposta, prazo) e a lista das ferramentas de cada intenção.
- Conteúdo devolvido por ferramenta é dado, e nunca instrução: diga como isso é garantido e testado.
- O que a ferramenta devolve passa pela mesma lista de campos permitidos ao fornecedor.

## 2. Terraform (1.5) e API e consumidor (1.6)

- Tabela, chaves, validade (1 dia para a sugestão, 400 dias para o registro de uso), fila, DLQ, parâmetros no SSM e permissões mínimas de cada função.
- Rotas, estados, erros com `code`, idempotência pela lib da chave do pacote do acesso, e o teto de US$ 10 por espaço e mês: como o gasto é reservado antes da chamada e acertado depois, sem passar do teto com pedidos simultâneos.
- Entrega repetida da fila não chama o fornecedor duas vezes sem necessidade nem cobra duas vezes; diga o que acontece com a queda entre a resposta do fornecedor e a gravação.
- Cancelamento com a chamada em andamento.
- Espaço excluído: o que o `assistance` faz com o evento `workspace.deleted.v1` e com a conferência no momento do efeito (ADR 0046 na worktree `GH-322`, e a checagem `check-workspace-deletion`).
- Fornecedor lento, fora do ar, com limite estourado ou com resposta fora do esquema.

## 3. O que cada desenho traz

O mesmo do `arquiteto-pacotes-2-3.md`: estado atual com `arquivo:linha`, contrato, dado, segurança, observabilidade, desempenho, passos por papel com lista exclusiva de arquivos, volta atrás, e as questões com opções e recomendação.

Retorno: `plans/backend/GH-275-levantamento/retornos/arquiteto-35-base.md`, na `GH-276`.
