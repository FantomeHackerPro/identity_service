package fr.ece.security_service.configs.jpa;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuration transversale de l'horloge système en UTC. */
@Configuration
public class TimeConfig {

  @Bean
  public Clock utcClock() {
    return Clock.systemUTC();
  }
}
