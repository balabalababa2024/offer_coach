package interview.guide.modules.voiceinterview.config;

import com.nimbusds.jwt.JWTClaimsSet;
import interview.guide.common.auth.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * WebSocket 握手鉴权。
 *
 * <p>浏览器 WebSocket API 不能设置 Authorization 头，因此握手时通过
 * {@code ?token=<access token>} 传递 JWT。校验通过后把用户 externalId
 * 放入 WebSocketSession attributes，供 handler 做会话归属校验。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements HandshakeInterceptor {

    public static final String USER_ID_ATTRIBUTE = "wsUserId";

    private final JwtService jwtService;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = UriComponentsBuilder.fromUri(request.getURI())
            .build()
            .getQueryParams()
            .getFirst("token");
        if (token == null || token.isBlank()) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        try {
            JWTClaimsSet claims = jwtService.parseAndVerify(token);
            attributes.put(USER_ID_ATTRIBUTE, claims.getSubject());
            return true;
        } catch (Exception e) {
            log.warn("WebSocket 握手鉴权失败: {}", e.getMessage());
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // no-op
    }
}
