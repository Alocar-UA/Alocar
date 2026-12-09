package pt.ua.tqs.alocar.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Runs the @Scheduled jobs, such as the deletion of old telemetry (SCRUM-362). */
@Configuration
@EnableScheduling
public class SchedulingConfiguration {}
