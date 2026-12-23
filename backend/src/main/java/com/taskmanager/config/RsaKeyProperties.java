package com.taskmanager.config;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds RSA public/private keys and expected JWT issuer from application properties. */
@ConfigurationProperties(prefix = "app.jwt")
public record RsaKeyProperties(
        RSAPublicKey publicKey,
        RSAPrivateKey privateKey,
        String issuer) {
}
