package com.batchtrace.repository;

import com.batchtrace.domain.DispatchEvent;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DispatchEventRepository extends JpaRepository<DispatchEvent, Long> {
    Optional<DispatchEvent> findByOrder_Id(Long orderId);

    List<DispatchEvent> findByOrder_IdIn(Collection<Long> orderIds);
}
