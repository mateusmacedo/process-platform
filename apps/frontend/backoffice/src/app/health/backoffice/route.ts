/**
 * A mesma saúde de `/health`, num caminho com o nome do serviço.
 *
 * WHY: o BFF e os workers também respondem em `/health`, na mesma porta. O balanceador pede este caminho, e o endereço
 * de uma cópia que passou a ser de outro serviço deixa de contar como painel.
 */
export { GET } from '../route';
