package org.example.feedablackhole.sync.config;

import org.example.feedablackhole.content.ContentManifest;
import org.example.feedablackhole.sync.service.ServerContentVersion;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 동기화 모듈의 설정.
 * 콘텐츠 버전 빈을 등록하고, 계정별 요청·로그 처리량 상한 설정({@link SyncRateLimitProperties})을 활성화한다.
 */
@Configuration
@EnableConfigurationProperties(SyncRateLimitProperties.class)
public class SyncConfig {

    /**
     * 서버가 시작할 때 읽어 검증한 콘텐츠 묶음 목차의 contentVersion(계약 1.3).
     * 클라이언트도 같은 묶음 바이트로 같은 값을 계산해 로그에 싣는다. 다르면 CONTENT_VERSION_MISMATCH다.
     */
    @Bean
    ServerContentVersion serverContentVersion(ContentManifest manifest) {
        String version = manifest.contentVersion();
        return () -> version;
    }

}
