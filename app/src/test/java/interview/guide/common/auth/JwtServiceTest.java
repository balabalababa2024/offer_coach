package interview.guide.common.auth;

import com.nimbusds.jwt.JWTClaimsSet;
import interview.guide.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JWT 签发与验证")
class JwtServiceTest {

    private JwtService jwtService;
    private UserPrincipal principal;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties();
        properties.getJwt().setIssuer("test-issuer");
        properties.getJwt().setAudience("test-audience");
        jwtService = new JwtService(properties);
        principal = new UserPrincipal(
            1L, "user-external-id", "user@example.com",
            "tester", "Tester", Role.ROLE_USER, true);
    }

    @Test
    @DisplayName("签发的 Access Token 可以验签并解析出用户信息")
    void issueAndParseAccessToken() throws Exception {
        String token = jwtService.issueAccessToken(principal);

        JWTClaimsSet claims = jwtService.parseAndVerify(token);

        assertThat(claims.getSubject()).isEqualTo("user-external-id");
        assertThat(claims.getIssuer()).isEqualTo("test-issuer");
        assertThat(claims.getAudience()).containsExactly("test-audience");
        assertThat(claims.getStringClaim("username")).isEqualTo("tester");
        assertThat(claims.getStringClaim("role")).isEqualTo("ROLE_USER");
        assertThat(claims.getStringClaim("token_type")).isEqualTo("access");
    }

    @Test
    @DisplayName("Refresh Token 可以正常签发和验证")
    void issueAndParseRefreshToken() throws Exception {
        String token = jwtService.issueRefreshToken(principal);

        JWTClaimsSet claims = jwtService.parseAndVerify(token);

        assertThat(claims.getStringClaim("token_type")).isEqualTo("refresh");
        assertThat(claims.getSubject()).isEqualTo("user-external-id");
    }

    @Test
    @DisplayName("被篡改的 Token 验签失败")
    void tamperedTokenIsRejected() {
        String token = jwtService.issueAccessToken(principal);
        String tampered = token.substring(0, token.length() - 2) + "aa";

        assertThatThrownBy(() -> jwtService.parseAndVerify(tampered))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("空 Token 直接拒绝")
    void blankTokenIsRejected() {
        assertThatThrownBy(() -> jwtService.parseAndVerify(" "))
            .isInstanceOf(BusinessException.class);
    }
}
