package interview.guide.modules.auth;

import interview.guide.common.auth.SecurityUtils;
import interview.guide.common.result.Result;
import interview.guide.modules.auth.dto.AuthResponse;
import interview.guide.modules.auth.dto.LoginRequest;
import interview.guide.modules.auth.dto.RegisterRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户认证接口
 *
 * 公开接口：/api/auth/register、/api/auth/login、/api/auth/refresh
 * （已在 SecurityConfig 里 permitAll）
 *
 * 受保护接口：/api/auth/me 需要携带 Authorization 头
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "用户认证", description = "注册 / 登录 / 刷新令牌 / 当前用户")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public Result<AuthResponse> register(@Valid @RequestBody RegisterRequest req) {
        return Result.success(authService.register(req));
    }

    @PostMapping("/login")
    public Result<AuthResponse> login(@Valid @RequestBody LoginRequest req) {
        return Result.success(authService.login(req));
    }

    /**
     * 用 Refresh Token 换发新的 Access + Refresh Token（令牌轮转）。
     * 客户端拿到新的后应该覆盖本地存储，旧的 Refresh Token 在服务端不主动吊销（简化实现）。
     */
    @PostMapping("/refresh")
    public Result<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest req) {
        return Result.success(authService.refresh(req.refreshToken()));
    }

    /**
     * 获取当前登录用户信息。
     * 需要 Authorization 头，否则返回 401。
     */
    @GetMapping("/me")
    public Result<AuthResponse.CurrentUserDTO> me() {
        return Result.success(authService.currentUser(SecurityUtils.currentUserExternalId()));
    }

    /**
     * 登出（HTTP 层面：客户端清除本地令牌即可；服务端无状态不做吊销）。
     * 这个接口主要作为占位响应，未来如果要加 Token 黑名单（Redis Set）再扩展。
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.success(null);
    }

    public record RefreshTokenRequest(String refreshToken) {}
}
