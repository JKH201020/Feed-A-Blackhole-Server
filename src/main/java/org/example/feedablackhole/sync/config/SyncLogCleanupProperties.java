package org.example.feedablackhole.sync.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 오래된 sync_log 정리 스케줄러 설정(application.properties의 app.sync.cleanup.*).
 *
 * @param enabled       정리 작업 활성화 여부
 * @param retentionDays 보관 기간(일). 이 기간보다 오래된 로그를 삭제한다
 * @param batchSize     한 번의 DELETE 쿼리로 지울 최대 행 수(RDS IOPS 급증 방지)
 * @param cron          실행 주기(UTC 기준 크론 표현식)
 */
@Validated
@ConfigurationProperties(prefix = "app.sync.cleanup")
public record SyncLogCleanupProperties(
        boolean enabled,
        @Min(1)
        int retentionDays,
        @Min(1)
        int batchSize,
        @NotBlank
        String cron) {
}
