package interview.guide.common.auth;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Spring Security 框架内登录主体。
 * 由 JwtAuthenticationFilter 从 JWT 解析后构造，放入 SecurityContextHolder。
 * 禁止在 Controller 信任任何前端传入的 user_id，统一从此对象读取。
 */
public record UserPrincipal(
    Long id,
    String externalId,
    String email,
    String username,
    String displayName,
    Role role,
    boolean enabled
) implements UserDetails {

    public static UserPrincipal from(UserEntity user) {
        return new UserPrincipal(
            user.getId(),
            user.getExternalId(),
            user.getEmail(),
            user.getUsername(),
            user.getDisplayName() != null ? user.getDisplayName() : user.getUsername(),
            user.getRole(),
            user.isEnabled()
        );
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
    }

    @Override public String getPassword() { return null; }
    @Override public String getUsername() { return username; }
    @Override public boolean isAccountNonExpired() { return enabled; }
    @Override public boolean isAccountNonLocked() { return enabled; }
    @Override public boolean isCredentialsNonExpired() { return enabled; }
    @Override public boolean isEnabled() { return enabled; }
}
