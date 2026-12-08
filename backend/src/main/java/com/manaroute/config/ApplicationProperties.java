package com.manaroute.config;

import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("manaroute")
public record ApplicationProperties(ZoneId presentationZone) {
}
