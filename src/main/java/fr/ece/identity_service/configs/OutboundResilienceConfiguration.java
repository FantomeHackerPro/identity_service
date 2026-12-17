package fr.ece.identity_service.configs;

import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.OutboundCallExecutorProvider;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuration de la résilience mutualisée des appels sortants interservices. */
@Configuration
public class OutboundResilienceConfiguration {

  @Bean
  public OutboundCallExecutor outboundCallExecutor(
      AspenOperationsProperties operationsProperties, Clock clock, MeterRegistry meterRegistry) {
    return new OutboundCallExecutorProvider(operationsProperties, clock, meterRegistry);
  }
}
