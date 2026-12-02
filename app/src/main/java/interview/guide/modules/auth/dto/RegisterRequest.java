package interview.guide.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册请求
 */
public record RegisterRequest(
    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 128, message = "邮箱长度不能超过 128 字符")
    String email,

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 64, message = "用户名长度 3-64 字符")
    String username,

    @NotBlank(message = "密码不能为空")
    @Size(min = 8, message = "密码至少 8 位")
    @Pattern(
        regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$",
        message = "密码需包含大小写字母和数字，至少 8 位"
    )
    String password,

    @Size(max = 64, message = "昵称长度不能超过 64 字符")
    String displayName
) {}
