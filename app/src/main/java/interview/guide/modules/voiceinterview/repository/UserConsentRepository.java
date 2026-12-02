package interview.guide.modules.voiceinterview.repository;

import interview.guide.modules.voiceinterview.model.UserConsentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserConsentRepository extends JpaRepository<UserConsentEntity, Long> {

    Optional<UserConsentEntity> findTopByUserIdAndConsentTypeOrderByConsentedAtDesc(
        String userId, String consentType);
}
