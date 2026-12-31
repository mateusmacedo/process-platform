# Pedido D4: desenho das partes 4 e 5 (#279 e #280, arquiteto)

Leia inteiros: `regras-comuns.md`; `../../GH-275-partes/04-regras-de-condicao-e-formulario.md` e `05-diagnostico-e-teste-comparativo.md`; o ADR 0065 e o 0019; `../desenho-descrever-processo.md` (é o modelo de formato e o recurso que estas partes estendem); as entradas 99, 101, 106, 109 a 122 de `../../GH-275-relatorio-de-decisoes.md`. Confira tudo no código desta worktree, com arquivo e linha.

## Entregar

`../desenho-regras-e-teste.md`, com:

1. O que já existe e se reaproveita: operações da proposta, contrato, ferramentas de leitura, prévia, "antes e depois", aplicar, desfecho, construtor de condições (`visibleWhen`, ramos), catálogo de dados, validação e simulação do `process`, conjuntos de exemplo (#353) e a exceção da conferência (#352).
2. Parte 4: a intenção nova do pedido (elemento selecionado), as instruções, as operações que faltam (condição de ramo, regra e obrigatoriedade de campo e **`setDeadline`**, que a entrada 121 deixou obrigatória aqui), a normalização de dinheiro no servidor, o ajuste localizado que muda só o operador, a recusa de dado inexistente e de expressão fora do dialeto, o aviso de etapa que pode não ter rodado, e a tela nas propriedades do ramo, do campo e do bloco. Cada critério de aceite com o teste que o prova.
3. Parte 5: a tabela de expectativas, o antes e depois da fronteira, o diagnóstico do dado inexistente, a invalidação do resultado e a medida do tempo até a primeira simulação correta. Diga o que é só do painel e o que pede API.
4. Resposta por partes: nada aparece de uma vez na tela (ADR 0065).
5. Permissão e autorização por rota; o que vai e o que não vai ao modelo; injeção de instrução.
6. Observabilidade por camada: o que a base registra e o que se escreve.
7. Convivência, desligamento e como voltar atrás.
8. Passos de construção em TDD, cada um com lista exclusiva de arquivos, papel (backend, frontend, qa, devops), pronto quando, e o que pode andar em paralelo.
9. Decisões, cada uma com opções, o que ganha e perde, a escolhida (a de maior maturidade) e a fonte. O que só o mantenedor define vai separado, com a recomendada adotada.

Retorno: o próprio desenho; na mensagem, até 40 linhas com o caminho, as decisões em uma linha cada e o que não foi conferido.
