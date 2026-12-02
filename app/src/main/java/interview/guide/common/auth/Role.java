package interview.guide.common.auth;

/**
 * 用户角色（RBAC）
 */
public enum Role {
    /** 普通用户：候选人、面试官，数据隔离到本人 */
    ROLE_USER,
    /** 管理员：管理 skill / 知识库 / API Key / 用户，可看所有数据 */
    ROLE_ADMIN
}
