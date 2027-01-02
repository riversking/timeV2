package com.rivers.nba.repository;

import com.rivers.nba.entity.TransactionRecord;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 交易记录表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface TransactionRepository extends R2dbcPlusRepository<TransactionRecord> {

    @Modifying
    @Query("UPDATE transaction_record SET is_deleted = 1 WHERE is_deleted = 0 AND DATE(date) = :date")
    Mono<Long> logicDeleteByDate(String date);
}
