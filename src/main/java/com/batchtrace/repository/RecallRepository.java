package com.batchtrace.repository;

import com.batchtrace.domain.Recall;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecallRepository extends JpaRepository<Recall, Long> {
    Optional<Recall> findByBatch_Id(Long batchId);
}
