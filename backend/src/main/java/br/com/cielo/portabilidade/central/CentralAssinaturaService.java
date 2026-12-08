package br.com.cielo.portabilidade.central;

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

    @Value("${central.mock.hmac-secret:chave-local-cielo-mock}")
    private String segredo;

    public String assinar(CentralSolicitacao solicitacao) {
        try {
            String conteudo = Stream.of(
                solicitacao.chaveIdempotencia(),
                solicitacao.beneficiarioId(),
                solicitacao.credorCessionario(),
                solicitacao.banco(),
                solicitacao.agencia(),
                solicitacao.conta()
            ).map(this::campo).collect(Collectors.joining())
                + solicitacao.parcelas().stream().map(this::campo).collect(Collectors.joining());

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

        if (assinatura == null) {
            return false;
        }

        String esperada = assinar(solicitacao);

        return MessageDigest.isEqual(
            esperada.getBytes(StandardCharsets.US_ASCII),
            assinatura.getBytes(StandardCharsets.US_ASCII)
        );
    }
}
