package com.durako.comandas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class ComandasApplication {

    /** Toda la app trabaja con la hora de Lima, también en tu computadora. */
    public static final String ZONA = "America/Lima";

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZONA));
        SpringApplication.run(ComandasApplication.class, args);
    }
}
