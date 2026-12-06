package fr.ece.identity_service.configs.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés descriptives du service ASPEN Identity. */
@ConfigurationProperties(prefix = "aspen.service")
public record AspenServiceProperties(String name, String version) {}
