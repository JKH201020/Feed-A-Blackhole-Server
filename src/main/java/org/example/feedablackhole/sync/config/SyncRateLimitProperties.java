package org.example.feedablackhole.sync.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 계정별 동기화 요청·로그 처리량 상한 설정(application.properties의 app.sync.rate-limit.*).
 *
 * @param enabled           제한 활성화 여부 (부하 테스트 시 false로 끌 수 있다)
 * @param requestsPerMinute 계정당 분당 허용 요청 수 (버스트 용량 겸용)
 * @param logsPerMinute     계정당 분당 허용 로그 수 (버스트 용량 겸용)
 */
@Validated
@ConfigurationProperties(prefix = "app.sync.rate-limit")
public record SyncRateLimitProperties(
        boolean enabled,
        @Min(1)
        int requestsPerMinute,
        @Min(1)
        int logsPerMinute
) {
}
