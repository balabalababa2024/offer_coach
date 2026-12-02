package interview.guide.modules.resume.repository;

import interview.guide.modules.resume.model.ResumeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 简历Repository
 *
 * 所有查询强制携带 userId 参数，杜绝全库数据泄露路径。
 * 继承自 JpaRepository 的 findById / deleteById 等方法天然不带 userId，
 * 使用时必须在 Service 层先校验归属（findByUserIdAndId）再操作。
 */
@Repository
public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {

    /** 按 userId + 文件哈希查找简历（用户内去重） */
    Optional<ResumeEntity> findByUserIdAndFileHash(Long userId, String fileHash);

    /** 检查用户是否已上传同一文件 */
    boolean existsByUserIdAndFileHash(Long userId, String fileHash);

    /** 按 userId 拉取所有简历 */
    List<ResumeEntity> findByUserIdOrderByUploadedAtDesc(Long userId);

    /** 按 userId + id 查找（归属校验用） */
    Optional<ResumeEntity> findByUserIdAndId(Long userId, Long id);
}
