package de.tum.cit.aet.lanyard.platform.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import de.tum.cit.aet.lanyard.platform.Settings;

@Validated
@ConfigurationProperties("lanyard")
record LanyardProperties(@NotNull @Valid Access access) implements Settings {
}
