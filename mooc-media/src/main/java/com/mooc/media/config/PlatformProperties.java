package com.mooc.media.config;

import com.mooc.media.enums.Platform;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mooc.platform")
public class PlatformProperties {
    private Platform file;
    private Platform media;
}
