export type Conta = { banco: string; agencia: string; conta: string }
export type Identificacao = { beneficiarioId: string; convenioId: string }
export type Autorizacao = Identificacao & { autorizacaoId: string; status: string; criadaEm: string }
export type Parcela = {
  parcelaId: string
  convenioId: string
  valor: number
  dataDesconto: string
  status: string
  elegivel: boolean
}
export type Solicitacao = {
  beneficiarioId: string
  parcelas: string[]
  credorCessionario: string
  contaRecebimento: Conta
}
export type StatusOperacao = 'PENDENTE' | 'CONFIRMADA' | 'REJEITADA' | 'FALHA_INTEGRACAO'
export type Operacao = {
  operacaoId: string
  protocolo: string | null
  beneficiarioId: string
  parcelas: string[]
  status: StatusOperacao
  solicitadaEm: string
  atualizadaEm: string
  mensagem: string
  contaRecebimento: Conta | null
}
export type Evento = {
  eventoId: string
  tipo: string
  descricao: string
  retornoCentral: string | null
  ocorridoEm: string
}

export class ErroApi extends Error {
  readonly status: number

  constructor(status: number, mensagem: string) {
    super(mensagem)
    this.status = status
  }
}

function contemOperacao(dados: unknown): dados is Operacao {
  return typeof dados === 'object' && dados !== null && 'operacaoId' in dados
    && typeof dados.operacaoId === 'string' && 'status' in dados && 'mensagem' in dados
}

export function criarApi(base: string, enviar: typeof fetch = fetch) {
  const prefixo = base.replace(/\/+$/, '')
  const operacoes = '/operacoes-portabilidade'

  async function requisitar<T>(caminho: string, opcoes: RequestInit = {}, aceitaOperacao503 = false): Promise<T> {
    let resposta: Response
    const prazo = AbortSignal.timeout(10_000)
    const signal = opcoes.signal ? AbortSignal.any([opcoes.signal, prazo]) : prazo
    try {
      resposta = await enviar(prefixo + caminho, { ...opcoes, signal })
    } catch (erro) {
      if (opcoes.signal?.aborted) throw erro
      throw new ErroApi(0, prazo.aborted
        ? 'O servidor demorou para responder. Tente novamente.'
        : 'Não foi possível conectar ao servidor. Tente novamente.')
    }

    const dados = await resposta.json().catch(() => null)
    if (aceitaOperacao503 && resposta.status === 503 && contemOperacao(dados)) return dados as T
    if (!resposta.ok) {
      const detalhe = dados?.detail
      throw new ErroApi(resposta.status, typeof detalhe === 'string' && detalhe
        ? detalhe
        : 'O servidor não conseguiu concluir a solicitação. Tente novamente.')
    }
    if (dados === null) throw new ErroApi(resposta.status, 'O servidor devolveu uma resposta inesperada.')
    return dados as T
  }

  function json(dados: unknown, cabecalhos: Record<string, string> = {}): RequestInit {
    return {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...cabecalhos },
      body: JSON.stringify(dados),
    }
  }

  return {
    autorizar: (dados: Identificacao) => requisitar<Autorizacao>('/autorizacoes', json(dados)),
    agenda: (beneficiario: string) =>
      requisitar<Parcela[]>(`/beneficiarios/${encodeURIComponent(beneficiario)}/agenda`),
    solicitar: (dados: Solicitacao, chave: string) =>
      requisitar<Operacao>(operacoes, json(dados, { 'Idempotency-Key': chave }), true),
    listar: (signal?: AbortSignal) => requisitar<Operacao[]>(operacoes, { signal }),
    consultar: (id: string, signal?: AbortSignal) =>
      requisitar<Operacao>(`${operacoes}/${encodeURIComponent(id)}`, { signal }),
    historico: (id: string, signal?: AbortSignal) =>
      requisitar<Evento[]>(`${operacoes}/${encodeURIComponent(id)}/historico`, { signal }),
  }
}
