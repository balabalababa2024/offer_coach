package interview.guide.common.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与验证服务（RS256）
 *
 * 开发环境未配置密钥时，构造器会自动生成临时 RSA 2048 密钥对，避免本地启动受阻；
 * 生产环境必须通过环境变量 APP_AUTH_JWT_PRIVATE_KEY / APP_AUTH_JWT_PUBLIC_KEY 注入密钥。
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final RSASSASigner signer;
    private final RSASSAVerifier verifier;
    private final SecurityProperties.Jwt jwtProperties;

    public JwtService(SecurityProperties properties) {
        this.jwtProperties = properties.getJwt();
        KeyMaterial keys = resolveKeys();
        // nimbus-jose-jwt 9.37+ 中 RSASSASigner / RSASSAVerifier 构造器不再声明 checked 异常
        this.signer = keys.privateKey != null ? new RSASSASigner(keys.privateKey) : null;
        this.verifier = new RSASSAVerifier(keys.publicKey);
    }

    public SecurityProperties.Jwt getJwtProperties() {
        return jwtProperties;
    }

    private record KeyMaterial(RSAPublicKey publicKey, RSAPrivateKey privateKey) {}

    private KeyMaterial resolveKeys() {
        try {
            String priv = jwtProperties.getPrivateKey();
            String pub = jwtProperties.getPublicKey();

            if (priv != null && !priv.isBlank() && pub != null && !pub.isBlank()) {
                PublicKey parsedPub = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pub)));
                PrivateKey parsedPriv = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(priv)));
                if (!(parsedPub instanceof RSAPublicKey rsaPub) || !(parsedPriv instanceof RSAPrivateKey rsaPriv)) {
                    throw new IllegalStateException("配置的密钥不是 RSA 类型");
                }
                log.info("JWT 使用配置中的 RSA 2048 密钥对");
                return new KeyMaterial(rsaPub, rsaPriv);
            }

            log.warn("JWT 密钥未配置，自动生成临时 RSA 2048 密钥对（重启将失效），请在生产环境注入密钥");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048, new SecureRandom());
            KeyPair kp = generator.generateKeyPair();
            return new KeyMaterial((RSAPublicKey) kp.getPublic(), (RSAPrivateKey) kp.getPrivate());
        } catch (NoSuchAlgorithmException | java.security.spec.InvalidKeySpecException | IllegalArgumentException e) {
            throw new IllegalStateException("JWT 密钥解析失败：" + e.getMessage(), e);
        }
    }

    /**
     * 签发 Access Token
     */
    public String issueAccessToken(UserPrincipal principal) {
        return issue(principal, jwtProperties.getAccessTokenTtlMinutes(), ChronoUnit.MINUTES, "access");
    }

    /**
     * 签发 Refresh Token（claims 更精简，仅用于换发 Access）
     */
    public String issueRefreshToken(UserPrincipal principal) {
        return issue(principal, jwtProperties.getRefreshTokenTtlDays(), ChronoUnit.DAYS, "refresh");
    }

    private String issue(UserPrincipal principal, long ttl, ChronoUnit unit, String tokenType) {
        if (signer == null) {
            throw new IllegalStateException("JWT 私钥缺失，无法签发令牌");
        }
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .subject(principal.externalId())
            .issuer(jwtProperties.getIssuer())
            .audience(jwtProperties.getAudience())
            .jwtID(UUID.randomUUID().toString())
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plus(ttl, unit)))
            .claim("role", principal.role().name())
            .claim("email", principal.email())
            .claim("username", principal.username())
            .claim("token_type", tokenType)
            .build();

        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌签发失败：" + e.getMessage());
        }
        return jwt.serialize();
    }

    /**
     * 验证并解析令牌，成功时返回 claims；失败抛 BusinessException（401）
     */
    public JWTClaimsSet parseAndVerify(String token) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_MISSING, "缺少认证令牌");
        }
        SignedJWT signedJWT;
        try {
            signedJWT = SignedJWT.parse(token);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌格式无效");
        }

        try {
            if (!signedJWT.verify(verifier)) {
                throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌签名无效");
            }
        } catch (JOSEException e) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌签名验证失败：" + e.getMessage());
        }

        JWTClaimsSet claims;
        try {
            claims = signedJWT.getJWTClaimsSet();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌 claims 解析失败");
        }

        // 校验 iss + aud + exp
        try {
            if (!jwtProperties.getIssuer().equals(claims.getIssuer())) {
                throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌签发者不匹配");
            }
            if (claims.getAudience() == null
                || !claims.getAudience().contains(jwtProperties.getAudience())) {
                throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌受众不匹配");
            }
            if (claims.getExpirationTime() == null
                || claims.getExpirationTime().before(Date.from(Instant.now()))) {
                throw new BusinessException(ErrorCode.AUTH_TOKEN_EXPIRED, "令牌已过期");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌 claims 校验失败：" + e.getMessage());
        }

        return claims;
    }
}
