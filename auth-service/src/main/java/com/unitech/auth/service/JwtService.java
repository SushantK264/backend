package com.unitech.auth.service;

import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.unitech.auth.entity.User;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private final SecretKey key;
    private final String issuer;
    private final long expiration;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer:unitech-auth-service}") String issuer,
            @Value("${app.jwt.expiration-ms}") long expiration) {

        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("JWT secret is missing");
        }
        if (expiration <= 0) {
            throw new IllegalArgumentException("JWT expiration must be positive");
        }

        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.issuer = issuer;
        this.expiration = expiration;
    }

    public String generateToken(User user) {
        Date issuedAt = new Date();
        Date expiryDate = new Date(issuedAt.getTime() + expiration);

        return Jwts.builder()
                .subject(user.getUsername())
                .issuer(issuer)
                .claim("userId", user.getId())
                .claim("role", user.getRole() != null ? user.getRole().name() : null)
                .claim("department", user.getDepartment() != null ? user.getDepartment().name() : "ALL")
                .claim("fullName", user.getFullName())
                .issuedAt(issuedAt)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
    }

    public String generateToken(String username) {
        Date issuedAt = new Date();
        Date expiryDate = new Date(issuedAt.getTime() + expiration);

        return Jwts.builder()
                .subject(username)
                .issuer(issuer)
                .issuedAt(issuedAt)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
    }

    public Instant computeExpiryInstant() {
        return Instant.now().plusMillis(expiration);
    }

    public String extractUsername(String token) {
        return getClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return getClaims(token).get("role", String.class);
    }

    public String extractDepartment(String token) {
        return getClaims(token).get("department", String.class);
    }

    public boolean isTokenValid(String token) {
        try {
            Claims claims = getClaims(token);
            boolean issuerValid = issuer == null || issuer.isBlank()
                    || claims.getIssuer() == null || issuer.equals(claims.getIssuer());
            return issuerValid
                    && claims.getSubject() != null
                    && !claims.getSubject().isBlank()
                    && claims.getExpiration() != null
                    && claims.getExpiration().after(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    private Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
