package interview.guide.common.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 用户实体
 *
 * 所有业务会话（面试 / 简历 / RAG）必须通过 user_id 与此表关联，
 * 实现数据库级 + 应用级双重隔离。
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_users_email", columnList = "email", unique = true),
    @Index(name = "idx_users_username", columnList = "username", unique = true)
})
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 对外标识，UUID，避免内部自增主键泄露 */
    @Column(nullable = false, unique = true, length = 36)
    private String externalId;

    @Column(nullable = false, unique = true, length = 128)
    private String email;

    @Column(nullable = false, unique = true, length = 64)
    private String username;

    /** BCrypt 加密后的密码 */
    @Column(nullable = false, length = 100)
    private String password;

    /** 显示名（昵称），可选 */
    @Column(length = 64)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Role role = Role.ROLE_USER;

    /** 是否启用；禁用的账户无法登录 */
    @Column(nullable = false)
    private boolean enabled = true;

    /** 密码最近一次修改时间；密码过期/强制改密时用 */
    private LocalDateTime passwordChangedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime lastLoginAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (externalId == null || externalId.isBlank()) {
            externalId = java.util.UUID.randomUUID().toString();
        }
    }
}
