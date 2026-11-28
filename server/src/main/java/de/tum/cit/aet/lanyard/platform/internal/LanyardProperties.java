package de.tum.cit.aet.lanyard.platform.internal;

import de.tum.cit.aet.lanyard.platform.Settings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lanyard")
record LanyardProperties(@NotNull @Valid Access access, @NotNull @Valid Retention retention) implements Settings {}
