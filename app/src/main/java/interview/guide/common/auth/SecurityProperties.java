package interview.guide.common.auth;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 用户认证与 JWT 配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.auth")
public class SecurityProperties {

    private Jwt jwt = new Jwt();
    private Password password = new Password();
    private boolean requireAuth = true;
    private String permitAll = "/api/auth/**,/swagger-ui/**,/v3/api-docs/**,/actuator/health,/actuator/info,/api/resumes/health,/api/resumes/rewrite-modes,/ws/**";
    private String adminPrefix = "/api/admin/**";

    public List<String> getPermitAllList() {
        return Arrays.stream(permitAll.split(","))
            .map(String::trim)
            .filter(s -> !s.isBlank())
            .toList();
    }

    @Data
    public static class Jwt {
        /** Base64 (PKCS#8) 的 RSA 私钥；启动时加载，空值时自动生成临时密钥对（仅开发环境） */
        private String privateKey;
        /** Base64 (SubjectPublicKeyInfo) 的 RSA 公钥 */
        private String publicKey;
        private String issuer = "ai-interview-platform";
        private String audience = "ai-interview-platform";
        /** Access Token 有效期（分钟） */
        private long accessTokenTtlMinutes = 60;
        /** Refresh Token 有效期（天） */
        private long refreshTokenTtlDays = 14;
    }

    @Data
    public static class Password {
        private int bcryptStrength = 10;
    }
}
