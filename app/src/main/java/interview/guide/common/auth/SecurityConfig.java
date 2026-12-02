package interview.guide.common.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import interview.guide.common.exception.ErrorCode;
import interview.guide.common.result.Result;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Spring Security 配置（JWT + 无状态）
 *
 * 放行规则全部通过 SecurityProperties 的 permit-all / admin-prefix 配置，
 * 生产环境设置 require-auth=false 可在不删除本配置的前提下临时关闭强制认证。
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final SecurityProperties securityProperties;
    private final ObjectMapper objectMapper;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(securityProperties.getPassword().getBcryptStrength());
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        List<RequestMatcher> permitAllMatchers = securityProperties.getPermitAllList().stream()
            .map(SecurityConfig::toPathMatcher)
            .toList();

        RequestMatcher adminMatcher = toPathMatcher(securityProperties.getAdminPrefix());

        if (!securityProperties.isRequireAuth()) {
            http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(r -> r.requestCache(new NullRequestCache()))
                .securityContext(sc -> sc.requireExplicitSave(false))
                .headers(h -> h.frameOptions(frame -> frame.sameOrigin()))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
            return http.build();
        }

        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(r -> r.requestCache(new NullRequestCache()))
            .securityContext(sc -> sc.requireExplicitSave(false))
            .headers(h -> h.frameOptions(frame -> frame.sameOrigin()))

            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, resp, authException) -> writeJson(resp, Result.error(
                    ErrorCode.UNAUTHORIZED.getCode(), ErrorCode.UNAUTHORIZED.getMessage())))
                .accessDeniedHandler((req, resp, accessDeniedException) -> writeJson(resp, Result.error(
                    ErrorCode.FORBIDDEN.getCode(), ErrorCode.FORBIDDEN.getMessage())))
            )

            .authorizeHttpRequests(auth -> {
                permitAllMatchers.forEach(matcher -> auth.requestMatchers(matcher).permitAll());
                auth.requestMatchers(adminMatcher).hasRole("ADMIN");
                auth.anyRequest().authenticated();
            })

            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * 将 glob 模式字符串（如 "/api/auth/login", "/swagger-ui/**"）转为 RequestMatcher。
     * Spring Security 6+（Boot 4 基线）移除了 AntPathRequestMatcher，
     * 改用 PatternRequestMatcher 或 SimpleUrlRequestMatcher。
     */
    private static RequestMatcher toPathMatcher(String pattern) {
        // PatternRequestMatcher 在 Security 6.3+ 提供，支持 "/foo/**" 这类 Ant 风格 glob
        try {
            return Class.forName("org.springframework.security.web.util.matcher.PatternRequestMatcher")
                .getConstructor(String.class)
                .newInstance(pattern) instanceof RequestMatcher rm ? rm : new SimpleGlobMatcher(pattern);
        } catch (Exception e) {
            return new SimpleGlobMatcher(pattern);
        }
    }

    /**
     * 极简 glob 匹配（仅支持 ** / * / 字面量），作为 PatternRequestMatcher 缺失时的兜底。
     * Spring Boot 4.1 / Spring Security 6.4 应已提供 PatternRequestMatcher，
     * 此分支仅用于兼容性保险。
     */
    private static final class SimpleGlobMatcher implements RequestMatcher {
        private final String pattern;
        private final String regex;

        SimpleGlobMatcher(String pattern) {
            this.pattern = pattern;
            // ** → .*  ； * → [^/]*  ；其他 → 转义字面
            StringBuilder sb = new StringBuilder("^");
            int i = 0;
            while (i < pattern.length()) {
                if (i + 1 < pattern.length() && pattern.charAt(i) == '*' && pattern.charAt(i + 1) == '*') {
                    sb.append(".*");
                    i += 2;
                } else if (pattern.charAt(i) == '*') {
                    sb.append("[^/]*");
                    i++;
                } else if (".+?[](){}|^$\\".indexOf(pattern.charAt(i)) >= 0) {
                    sb.append('\\').append(pattern.charAt(i));
                    i++;
                } else {
                    sb.append(pattern.charAt(i));
                    i++;
                }
            }
            sb.append("$");
            this.regex = sb.toString();
        }

        @Override
        public boolean matches(jakarta.servlet.http.HttpServletRequest request) {
            String uri = request.getRequestURI();
            // 去掉 context path（如果有）
            String contextPath = request.getContextPath();
            if (contextPath != null && !contextPath.isBlank()) {
                uri = uri.substring(contextPath.length());
            }
            return uri.matches(regex);
        }

        @Override
        public String toString() {
            return "SimpleGlobMatcher(" + pattern + ")";
        }
    }

    private void writeJson(HttpServletResponse response, Result<?> result) {
        try {
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(objectMapper.writeValueAsString(result));
        } catch (Exception ignored) {
        }
    }
}
