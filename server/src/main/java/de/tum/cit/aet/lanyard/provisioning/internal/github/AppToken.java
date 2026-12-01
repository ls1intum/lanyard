package de.tum.cit.aet.lanyard.provisioning.internal.github;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

@Component
class AppToken {

    private final String clientId;

    private final PrivateKey key;

    private final Clock clock;

    AppToken(@Value("${lanyard.github.client-id}") String clientId, @Value("${github-app-private-key:}") String pem,
            Clock clock) {
        this.clientId = clientId;
        this.clock = clock;
        try {
            boolean pkcs1 = pem.contains("BEGIN RSA PRIVATE KEY");
            byte[] der = Base64.getDecoder().decode(pem.replaceAll("-----[^-]+-----|\\s", ""));
            this.key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs1 ? wrap(der) : der));
        }
        catch (GeneralSecurityException | IllegalArgumentException error) {
            throw new IllegalArgumentException("github-app-private-key must contain an RSA PEM key");
        }
    }

    String signed() {
        var now = clock.instant();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), new JWTClaimsSet.Builder().issuer(clientId)
                .issueTime(Date.from(now.minusSeconds(60))).expirationTime(Date.from(now.plusSeconds(540))).build());
        try {
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        }
        catch (JOSEException error) {
            throw new IllegalStateException("Could not sign the GitHub App token", error);
        }
    }

    private static byte[] wrap(byte[] pkcs1) {
        byte[] algorithm = { 0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01,
                0x01, 0x01, 0x05, 0x00 };
        byte[] version = { 0x02, 0x01, 0x00 };
        byte[] octets = der(4, pkcs1);
        var body = ByteBuffer.allocate(version.length + algorithm.length + octets.length);
        return der(0x30, body.put(version).put(algorithm).put(octets).array());
    }

    private static byte[] der(int tag, byte[] value) {
        int length = value.length;
        if (length > 65535) {
            throw new IllegalArgumentException("RSA key is too large");
        }
        var data = ByteBuffer.allocate(length + 4);
        data.put((byte) tag);
        if (length < 128) {
            data.put((byte) length);
        }
        else if (length < 256) {
            data.put((byte) 0x81).put((byte) length);
        }
        else {
            data.put((byte) 0x82).putShort((short) length);
        }
        data.put(value);
        return Arrays.copyOf(data.array(), data.position());
    }
}
