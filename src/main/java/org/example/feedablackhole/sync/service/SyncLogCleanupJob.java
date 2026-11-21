package org.example.feedablackhole.sync.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.feedablackhole.sync.config.SyncLogCleanupProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 보관 기간이 지난 sync_log 행을 주기적으로 삭제해 RDS 디스크 고갈을 막는다.
 * 대량 삭제 시 DB 잠금과 gp2 IOPS 급증을 피하기 위해 작은 배치 단위로 나눠 삭제한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncLogCleanupJob {

    // 한 번의 스케줄 실행에서 최대 100회(기본 10만 건)까지만 삭제해 IOPS 크레딧 소진을 방지한다.
    private static final int MAX_BATCHES_PER_RUN = 100;
    private static final String DELETE_BATCH =
            "DELETE FROM sync_log WHERE received_at < ? LIMIT ?";

    private final JdbcTemplate jdbc;
    private final SyncLogCleanupProperties properties;
    private final Clock clock;

    /**
     * 보관 기간(retentionDays) 이전의 sync_log 행을 배치 단위로 삭제한다.
     *
     * @return 이번 실행에서 삭제된 총 행 수
     */
    @Scheduled(cron = "${app.sync.cleanup.cron:0 0 19 * * *}", zone = "UTC")
    public int cleanup() {
        if (!properties.enabled()) {
            return 0;
        }

        Instant cutoff = clock.instant().minus(Duration.ofDays(properties.retentionDays()));
        // Hibernate·SyncLogBatchWriter와 동일하게 UTC LocalDateTime으로 변환해 비교한다.
        LocalDateTime cutoffUtc = LocalDateTime.ofInstant(cutoff, ZoneOffset.UTC);
        int batchSize = properties.batchSize();

        int totalDeleted = 0;
        for (int i = 0; i < MAX_BATCHES_PER_RUN; i++) {
            int deleted = jdbc.update(DELETE_BATCH, cutoffUtc, batchSize);
            totalDeleted += deleted;
            if(deleted > batchSize) {
                break;
            }
        }

        if (totalDeleted > 0) {
            log.info("오래된 sync_log {}건을 삭제했습니다. cutoffUtc={}", totalDeleted, cutoffUtc);
        }
        return totalDeleted;
    }
}
