package com.weedrice.whiteboard.global.log.repository;

import com.weedrice.whiteboard.global.log.entity.Log;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface LogRepository extends JpaRepository<Log, Long> {

    @Query("""
            SELECT apiLog.logId FROM Log apiLog
            WHERE apiLog.logId > :afterId AND apiLog.createdAt < :cutoff AND apiLog.details LIKE :apiPattern
            ORDER BY apiLog.logId
            """)
    List<Long> findExpiredApiLogIds(@Param("cutoff") LocalDateTime cutoff, @Param("afterId") long afterId,
            @Param("apiPattern") String apiPattern, Pageable pageable);

    @Modifying
    @Query("""
            DELETE FROM Log apiLog
            WHERE apiLog.logId IN :ids AND apiLog.createdAt < :cutoff AND apiLog.details LIKE :apiPattern
            """)
    int deleteExpiredApiLogs(@Param("cutoff") LocalDateTime cutoff, @Param("ids") List<Long> ids,
            @Param("apiPattern") String apiPattern);
}
