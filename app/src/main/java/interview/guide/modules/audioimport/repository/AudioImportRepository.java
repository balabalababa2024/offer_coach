package interview.guide.modules.audioimport.repository;

import interview.guide.modules.audioimport.model.AudioImportEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AudioImportRepository extends JpaRepository<AudioImportEntity, Long> {

    List<AudioImportEntity> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<AudioImportEntity> findByIdAndUserId(Long id, String userId);
}
