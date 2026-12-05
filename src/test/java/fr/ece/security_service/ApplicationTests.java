package fr.ece.security_service;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.security_service.support.AbstractPostgresIntegrationTest;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ApplicationTests extends AbstractPostgresIntegrationTest {

  @Autowired private Clock clock;

  @Test
  void contextLoadsWithUtcClock() {
    assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
  }
}
