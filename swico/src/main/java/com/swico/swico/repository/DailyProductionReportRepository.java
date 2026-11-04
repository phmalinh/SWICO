package com.swico.swico.repository;

import com.swico.swico.entity.DailyProductionReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface DailyProductionReportRepository extends JpaRepository<DailyProductionReport, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from DailyProductionReport r where r.id = :id")
    java.util.Optional<DailyProductionReport> findForUpdate(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from DailyProductionReport r where r.id in :ids order by r.id")
    List<DailyProductionReport> findAllForUpdate(@Param("ids") List<Long> ids);

    boolean existsByLineId(Long lineId);
    boolean existsByShiftId(Long shiftId);
    boolean existsByProductId(Long productId);
    boolean existsByMachineCode(String machineCode);
    boolean existsByCreatedBy(String createdBy);
    boolean existsByDowntimeReasonContaining(String value);

    @Query("""
            select count(r) > 0
            from DailyProductionReport r
            where r.processIds = :processId
               or r.processIds like concat(:processId, ',%')
               or r.processIds like concat('%,', :processId)
               or r.processIds like concat('%,', :processId, ',%')
            """)
    boolean existsByProcessIdToken(@Param("processId") String processId);

    List<DailyProductionReport> findByReportDateOrderByCreatedAtDesc(LocalDate reportDate);

    List<DailyProductionReport> findByReportDateBetweenOrderByReportDateDescCreatedAtDesc(LocalDate from, LocalDate to);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"line", "shift", "product"})
    List<DailyProductionReport> findWithDetailsByReportDateBetweenOrderByReportDateDescCreatedAtDesc(LocalDate from, LocalDate to);

    List<DailyProductionReport> findByReportDateAndLine_LineCodeOrderByCreatedAtDesc(LocalDate reportDate, String lineCode);

    List<DailyProductionReport> findByCreatedByOrderByCreatedAtDesc(String createdBy);

    List<DailyProductionReport> findByCreatedByAndLine_LineCodeOrderByCreatedAtDesc(String createdBy, String lineCode);

    List<DailyProductionReport> findByCreatedByAndReportDateOrderByCreatedAtDesc(String createdBy, LocalDate reportDate);

    List<DailyProductionReport> findByCreatedByAndLine_LineCodeAndReportDateOrderByCreatedAtDesc(String createdBy, String lineCode, LocalDate reportDate);

    List<DailyProductionReport> findByCreatedByAndReportDateBetweenOrderByReportDateDescCreatedAtDesc(String createdBy, LocalDate from, LocalDate to);
}
