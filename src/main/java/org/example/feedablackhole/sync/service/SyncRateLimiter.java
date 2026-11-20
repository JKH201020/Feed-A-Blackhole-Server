package org.example.feedablackhole.sync.service;

import lombok.RequiredArgsConstructor;
import org.example.feedablackhole.common.exception.ApiException;
import org.example.feedablackhole.common.exception.ErrorCode;
import org.example.feedablackhole.sync.config.SyncRateLimitProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 계정별 동기화 요청 횟수 및 로그 처리량 상한을 토큰 버킷으로 제한한다.
 * 단일 서버(EC2 1대) 환경용 인메모리 구현이며, 앱 전체의 Clock 빈을 사용해 테스트에서 시간을 제어할 수 있다.
 * Nginx의 IP 기반 제한과 달리, 인증된 계정(accountId) 단위로 비정상적인 대량 로그 전송을 막는다.
 */
@Component
@RequiredArgsConstructor
public class SyncRateLimiter {
    private static final double MILLIS_PER_MINUTE = 60_000.0;

    private final SyncRateLimitProperties properties;
    private final Clock clock;
    // 계정 ID별 토큰 버킷. 동시 요청 시 버킷 생성 경합을 막기 위해 ConcurrentHashMap을 쓴다.
    private final ConcurrentHashMap<Long, AccountBucket> buckets = new ConcurrentHashMap<>();

    /**
     * 계정별 요청 횟수(1건)와 로그 수(logCount)가 한도 내인지 확인하고 토큰을 차감한다.
     * 둘 중 하나라도 한도를 넘으면 토큰을 차감하지 않고 429(TOO_MANY_REQUESTS) 예외를 던진다.
     *
     * @param accountId 인증된 계정 ID
     * @param logCount  이번 요청에 담긴 로그 개수(빈 배열이면 0, 요청 토큰 1개만 소모)
     */
    public void check(long accountId, int logCount) {
        if (!properties.enabled()) {
            return;
        }
        long nowMillis = clock.millis();
        AccountBucket bucket = buckets.computeIfAbsent(accountId,
                id -> new AccountBucket(properties.requestsPerMinute(), properties.logsPerMinute(), nowMillis));

        boolean allowed = bucket.tryConsume(
                logCount,
                properties.requestsPerMinute(),
                properties.logsPerMinute(),
                nowMillis
        );
        if (!allowed) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUEST, "계정별 동기화 요청 또는 로그 처리량 한도를 초과했습니다.");
        }
    }

    /**
     * 계정 하나의 요청·로그 토큰 버킷.
     * 같은 계정의 동시 요청이 토큰을 동시에 차감하지 않도록 tryConsume을 synchronized로 보호한다.
     */
    private static final class AccountBucket {

        private double requestTokens;
        private double logTokens;
        private long lastRefillMillis;

        private AccountBucket(double requestTokens, double logTokens, long nowMillis) {
            this.requestTokens = requestTokens;
            this.logTokens = logTokens;
            this.lastRefillMillis = nowMillis;
        }

        // 경과 시간만큼 토큰을 보충한 뒤, 요청 1건과 로그 logCount건을 모두 감당할 수 있을 때만 차감한다.
        private synchronized boolean tryConsume(
                int logCount, int maxRequests, int maxLogs, long nowMillis
        ) {
            refill(maxRequests, maxLogs, nowMillis);
            if (requestTokens < 1.0 || logTokens < logCount) {
                return false;
            }
            requestTokens -= 1.0;
            logTokens -= logCount;
            return true;
        }

        // 마지막 보충 시각 이후 흐른 시간(분)에 비례해 최대 용량(버스트 한도)까지 토큰을 채운다.
        private void refill(int maxRequests, int maxLogs, long nowMillis) {
            long elapsed = nowMillis - lastRefillMillis;
            if (elapsed <= 0) {
                return;
            }
            double minutes = elapsed / MILLIS_PER_MINUTE;
            requestTokens = Math.min(maxRequests, requestTokens + minutes * maxRequests);
            logTokens = Math.min(maxLogs, logTokens + minutes * maxLogs);
            lastRefillMillis = nowMillis;
        }
    }
}
