package interview.guide.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录请求。支持 email 或 username 登录。
 */
public record LoginRequest(
    @NotBlank(message = "登录标识不能为空（邮箱或用户名）")
    String identifier,

    @NotBlank(message = "密码不能为空")
    String password
) {}
