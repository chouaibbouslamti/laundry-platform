package com.laundry.shared;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the application clock as a Spring bean.
 *
 * <p>Services take a {@link Clock} instead of calling {@code Instant.now()} directly, so time is
 * explicit and tests can substitute a fixed clock when they need to. Production uses the UTC system
 * clock; the database stores {@code timestamptz} in UTC as well.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
