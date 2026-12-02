package interview.guide.common.auth;

import com.nimbusds.jwt.JWTClaimsSet;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * 从 Authorization: Bearer xxx 提取 token → 验证签名 + claims →
 * 构造 UsernamePasswordAuthenticationToken → 挂到 SecurityContextHolder。
 *
 * 过滤器本身**不抛异常**：token 缺失/无效时静默跳过，交由后续 SecurityFilterChain
 * 的 authorizeHttpRequests 判定是放行还是返回 401。BusinessException 捕获在 SecurityConfig
 * 的异常处理链路里。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        String token = extractBearerToken(header);
        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        UserPrincipal principal = null;
        try {
            JWTClaimsSet claims = jwtService.parseAndVerify(token);
            String externalId = claims.getSubject();
            Role role = Role.valueOf((String) claims.getClaim("role"));

            // 查库确保用户仍然存在且启用（防止已禁用用户用旧 token 访问）
            principal = userRepository.findByExternalId(externalId)
                .filter(u -> u.isEnabled())
                .map(UserPrincipal::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "令牌对应的用户不可用"));
        } catch (BusinessException e) {
            // 静默跳过（SecurityFilterChain 会返回 401），但记录日志方便排查
            filterChain.doFilter(request, response);
            return;
        }

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
            principal,
            null,
            List.of(new SimpleGrantedAuthority(principal.role().name()))
        );
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);

        filterChain.doFilter(request, response);
    }

    private String extractBearerToken(String header) {
        if (header == null) return null;
        header = header.trim();
        if (!header.startsWith("Bearer ") && !header.startsWith("bearer ")) return null;
        return header.substring(7).trim();
    }
}
