package fr.ece.identity_service.configs.jpa;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active la planification Spring uniquement lorsque {@code aspen.session.scheduling-enabled=true}.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "aspen.session", name = "scheduling-enabled", havingValue = "true")
public class SchedulingConfig {}
