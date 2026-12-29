import type { Operacao, Parcela, Solicitacao } from './api.ts'

const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const calendario = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'medium' })
const horario = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

export const moeda = (valor: number) => brl.format(valor)
export const dataParcela = (data: string) => calendario.format(new Date(`${data}T12:00:00`))
export const dataEvento = (data: string) => horario.format(new Date(data))

export function agendaFutura(parcelas: Parcela[], hoje = new Date()) {
  const local = [
    hoje.getFullYear(), String(hoje.getMonth() + 1).padStart(2, '0'),
    String(hoje.getDate()).padStart(2, '0'),
  ].join('-')
  return parcelas.filter(parcela => parcela.dataDesconto > local)
}

export function estadoDasParcelas(operacoes: Operacao[]) {
  const estados = new Map<string, 'Reservada' | 'Portada'>()
  for (const operacao of operacoes) {
    if (operacao.status === 'REJEITADA') continue
    for (const id of operacao.parcelas) {
      if (operacao.status === 'CONFIRMADA') estados.set(id, 'Portada')
      else if (!estados.has(id)) estados.set(id, 'Reservada')
    }
  }
  return estados
}

export function chavePara(pedido: Solicitacao, armazenamento: Pick<Storage, 'getItem' | 'setItem'>,
  gerarChave = () => crypto.randomUUID()) {
  const identificador = JSON.stringify([
    pedido.beneficiarioId, [...pedido.parcelas].sort(), pedido.credorCessionario,
    pedido.contaRecebimento.banco, pedido.contaRecebimento.agencia, pedido.contaRecebimento.conta,
  ])
  const item = `portfolio:portabilidade:${identificador}`
  const existente = armazenamento.getItem(item)
  if (existente) return existente
  const chave = gerarChave()
  armazenamento.setItem(item, chave)
  return chave
}

export function envioExclusivo<T>() {
  let emCurso: Promise<T> | undefined
  return (enviar: () => Promise<T>) => {
    if (emCurso) return emCurso
    emCurso = Promise.resolve().then(enviar).finally(() => { emCurso = undefined })
    return emCurso
  }
}

export function combinarOperacoes(atuais: Operacao[], novas: Operacao[]) {
  const porId = new Map(atuais.map(operacao => [operacao.operacaoId, operacao]))
  for (const operacao of novas) {
    const anterior = porId.get(operacao.operacaoId)
    // Uma resposta antiga ainda pode estar em trânsito quando outra já trouxe a transição.
    if (!anterior || (anterior.status === 'PENDENTE'
        && Date.parse(operacao.atualizadaEm) >= Date.parse(anterior.atualizadaEm))) {
      porId.set(operacao.operacaoId, operacao)
    }
  }
  return [...porId.values()].sort((a, b) => Date.parse(b.solicitadaEm) - Date.parse(a.solicitadaEm))
}
