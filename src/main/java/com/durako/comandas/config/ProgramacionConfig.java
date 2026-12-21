package com.durako.comandas.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas (el respaldo de cada noche). */
@Configuration
@EnableScheduling
public class ProgramacionConfig {
}
