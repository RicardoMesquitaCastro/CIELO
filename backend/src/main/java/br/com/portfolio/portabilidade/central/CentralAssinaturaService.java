package br.com.portfolio.portabilidade.central;

import br.com.portfolio.portabilidade.operacao.domain.StatusOperacao;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class CentralAssinaturaService {

    @Value("${central.mock.hmac-secret:chave-local-portfolio-mock}")
    private String segredo;

    public String assinar(CentralSolicitacao solicitacao) {
        String conteudo = Stream.of(
            solicitacao.chaveIdempotencia(),
            solicitacao.beneficiarioId(),
            solicitacao.credorCessionario(),
            solicitacao.banco(),
            solicitacao.agencia(),
            solicitacao.conta()
        ).map(this::campo).collect(Collectors.joining())
            + solicitacao.parcelas().stream().map(this::campo).collect(Collectors.joining());
        return calcularMac(conteudo);
    }

    public String assinarConsulta(String protocolo) {
        return calcularMac("consulta:" + campo(protocolo));
    }

    public boolean verificarConsulta(String protocolo, String assinatura) {
        return iguais(assinarConsulta(protocolo), assinatura);
    }

    public CentralResposta assinarResposta(String protocolo, StatusOperacao status) {
        return new CentralResposta(protocolo, status, macResposta(protocolo, status));
    }

    public boolean verificarResposta(CentralResposta resposta) {
        return resposta != null && resposta.protocolo() != null && resposta.status() != null
            && iguais(macResposta(resposta.protocolo(), resposta.status()), resposta.assinatura());
    }

    private String macResposta(String protocolo, StatusOperacao status) {
        return calcularMac("resposta:" + campo(protocolo) + campo(status.name()));
    }

    private String calcularMac(String conteudo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                segredo.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
            ));

            return HexFormat.of().formatHex(
                mac.doFinal(conteudo.getBytes(StandardCharsets.UTF_8))
            );

        } catch (Exception e) {
            throw new IllegalStateException(
                "Falha ao gerar assinatura da mensagem.", e
            );
        }
    }

    private String campo(String valor) {
        return valor.length() + ":" + valor;
    }

    public boolean verificar(
            CentralSolicitacao solicitacao,
            String assinatura) {
        return iguais(assinar(solicitacao), assinatura);
    }

    private boolean iguais(String esperada, String assinatura) {

        if (assinatura == null) {
            return false;
        }


        return MessageDigest.isEqual(
            esperada.getBytes(StandardCharsets.US_ASCII),
            assinatura.getBytes(StandardCharsets.US_ASCII)
        );
    }
}
