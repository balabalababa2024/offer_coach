package interview.guide.modules.auth;

import interview.guide.common.auth.JwtService;
import interview.guide.common.auth.Role;
import interview.guide.common.auth.UserEntity;
import interview.guide.common.auth.UserPrincipal;
import interview.guide.common.auth.UserRepository;
import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.modules.auth.dto.AuthResponse;
import interview.guide.modules.auth.dto.LoginRequest;
import interview.guide.modules.auth.dto.RegisterRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 用户认证服务：注册 / 登录 / 刷新令牌 / 当前用户
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        // 唯一性校验
        if (userRepository.existsByEmailOrUsername(req.email(), req.username())) {
            // 提示用更通用的"已存在"，避免信息泄露到底是邮箱还是用户名重复
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS, "邮箱或用户名已被占用");
        }

        UserEntity user = new UserEntity();
        user.setExternalId(UUID.randomUUID().toString());
        user.setEmail(req.email().toLowerCase().trim());
        user.setUsername(req.username().trim());
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setDisplayName(req.displayName() != null ? req.displayName() : req.username());
        user.setRole(Role.ROLE_USER);
        user.setEnabled(true);
        user.setPasswordChangedAt(LocalDateTime.now());

        user = userRepository.save(user);
        log.info("新用户注册: email={}, username={}", user.getEmail(), user.getUsername());

        UserPrincipal principal = UserPrincipal.from(user);
        return buildAuthResponse(principal);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        String identifier = req.identifier().trim();
        UserEntity user = userRepository.findByEmail(identifier)
            .orElseGet(() -> userRepository.findByUsername(identifier).orElse(null));

        if (user == null) {
            // 通用错误，避免枚举系统里的有效账号
            throw new BusinessException(ErrorCode.USER_PASSWORD_INVALID, "登录失败，账号或密码错误");
        }
        if (!user.isEnabled()) {
            throw new BusinessException(ErrorCode.USER_DISABLED, "账户已被禁用，请联系管理员");
        }
        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new BusinessException(ErrorCode.USER_PASSWORD_INVALID, "登录失败，账号或密码错误");
        }

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        log.info("用户登录成功: email={}", user.getEmail());
        UserPrincipal principal = UserPrincipal.from(user);
        return buildAuthResponse(principal);
    }

    public AuthResponse refresh(String refreshToken) {
        var claims = jwtService.parseAndVerify(refreshToken);
        Object tokenType = claims.getClaim("token_type");
        if (!"refresh".equals(tokenType)) {
            throw new BusinessException(ErrorCode.AUTH_TOKEN_INVALID, "仅 Refresh Token 可用于刷新");
        }

        String externalId = claims.getSubject();
        UserEntity user = userRepository.findByExternalId(externalId)
            .filter(u -> u.isEnabled())
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND, "令牌对应的用户不可用"));

        UserPrincipal principal = UserPrincipal.from(user);
        return buildAuthResponse(principal);
    }

    public AuthResponse.CurrentUserDTO currentUser(String externalId) {
        UserEntity user = userRepository.findByExternalId(externalId)
            .filter(u -> u.isEnabled())
            .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在或已禁用"));

        return new AuthResponse.CurrentUserDTO(
            user.getId(),
            user.getExternalId(),
            user.getEmail(),
            user.getUsername(),
            user.getDisplayName(),
            user.getRole().name()
        );
    }

    private AuthResponse buildAuthResponse(UserPrincipal principal) {
        return new AuthResponse(
            jwtService.issueAccessToken(principal),
            jwtService.issueRefreshToken(principal),
            jwtService.getJwtProperties().getAccessTokenTtlMinutes(),
            jwtService.getJwtProperties().getRefreshTokenTtlDays(),
            new AuthResponse.CurrentUserDTO(
                principal.id(),
                principal.externalId(),
                principal.email(),
                principal.username(),
                principal.displayName(),
                principal.role().name()
            )
        );
    }
}
