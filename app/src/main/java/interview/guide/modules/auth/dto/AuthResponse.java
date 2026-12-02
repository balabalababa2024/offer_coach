package interview.guide.modules.auth.dto;

/**
 * 登录/注册/刷新后的令牌响应
 */
public record AuthResponse(
    String accessToken,
    String refreshToken,
    long accessTokenTtlMinutes,
    long refreshTokenTtlDays,
    CurrentUserDTO user
) {
    public record CurrentUserDTO(
        Long id,
        String externalId,
        String email,
        String username,
        String displayName,
        String role
    ) {}
}
