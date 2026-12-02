package interview.guide.modules.voiceinterview.repository;

import interview.guide.modules.voiceinterview.model.WrongQuestionMarkEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WrongQuestionMarkRepository extends JpaRepository<WrongQuestionMarkEntity, Long> {

    List<WrongQuestionMarkEntity> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<WrongQuestionMarkEntity> findByUserIdAndSessionIdAndQuestionIndex(
        String userId, Long sessionId, Integer questionIndex);

    void deleteByUserIdAndSessionIdAndQuestionIndex(
        String userId, Long sessionId, Integer questionIndex);
}
