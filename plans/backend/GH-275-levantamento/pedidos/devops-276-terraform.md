# Pedido ao devops: infraestrutura da operação assistida (#276, passo 1.5)

Leia antes `regras-comuns.md`, `infra/terraform/AGENTS.md`, `apps/backend/AGENTS.md`, os ADRs 0004, 0009, 0040 e 0065, as seções 4, 5, 6, 7 e 9 de `../desenho-base-api.md` e as entradas 65 a 90 de `plans/backend/GH-275-relatorio-de-decisoes.md`. Como o vizinho faz: o `integration` (tabela, duas filas, cliente de máquina, painel e alerta).

## O que construir, com o teste do módulo antes

1. Tabela das sugestões: `pk`/`sk`, validade por `expiresAt`, `gsi1` esparso com projeção `INCLUDE` só do que o desenho lista (o pedido, as partes e o texto da pessoa ficam fora, com teste que prove), criptografia, recuperação no tempo e proteção contra exclusão como as vizinhas.
2. Duas filas, cada uma com a DLQ: a de trabalho e a de entrada dos eventos do espaço excluído, com a regra do barramento, os prazos de visibilidade do desenho e o alarme de DLQ.
3. Parâmetros no SSM canônico de tudo o que o serviço lê, inclusive o cliente de máquina para consultar o `access`. Nenhum valor de segredo no Terraform: a chave do fornecedor é um segredo vazio, que só o mantenedor preenche.
4. Permissões mínimas de cada função (API e consumidor), pelo dono certo segundo o ADR 0004: o que é da Lambda fica no `serverless.yml`, e o `serverless.yml` do `assistance` entra neste passo só se o desenho o puser aqui.
5. Painel e alertas **não** entram agora: os nomes das medidas nascem no passo 1.9. Liste no retorno o que falta para eles.

## Limites

`terraform fmt`, `validate` e `test` do módulo podem, pelo caminho do guia do escopo e sem Floci. Nada de `apply`, Gradle, `nx` ou container.

Seus arquivos: `infra/terraform/**`, `infra/local/**` se o bootstrap precisar, e `docs/guides/ordem-de-implantacao.md` se a ordem mudar. Retorno: `../retornos/devops-276-terraform.md`, com decisões, o que cada teste prova, a ordem de implantação, como voltar atrás e o que depende dos outros papéis.
