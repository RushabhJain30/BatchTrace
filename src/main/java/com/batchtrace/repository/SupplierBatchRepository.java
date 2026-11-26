package com.batchtrace.repository;

import com.batchtrace.domain.SupplierBatch;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierBatchRepository extends JpaRepository<SupplierBatch, Long> {
    Optional<SupplierBatch> findByBatchCode(String batchCode);

    List<SupplierBatch> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select batch from SupplierBatch batch where batch.id = :id")
    Optional<SupplierBatch> findByIdForUpdate(@Param("id") Long id);
}
