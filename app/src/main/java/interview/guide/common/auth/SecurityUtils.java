package interview.guide.common.auth;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 安全上下文工具。从 SecurityContextHolder 取出已认证用户主体。
 *
 * 业务 Service 层获取当前用户 userId 的唯一合法路径，
 * 禁止任何地方直接信任请求参数里的 userId 字段。
 */
public final class SecurityUtils {

    private SecurityUtils() {}

    public static UserPrincipal currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录");
        }
        Object principal = auth.getPrincipal();
        if (!(principal instanceof UserPrincipal userPrincipal)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "认证主体无效");
        }
        return userPrincipal;
    }

    public static Long currentUserId() {
        return currentUser().id();
    }

    public static String currentUserExternalId() {
        return currentUser().externalId();
    }

    public static boolean isAdmin() {
        return currentUser().role() == Role.ROLE_ADMIN;
    }
}
