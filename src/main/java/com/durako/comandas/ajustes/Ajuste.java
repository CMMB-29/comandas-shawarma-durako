package com.durako.comandas.ajustes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Un ajuste del negocio: clave = valor. */
@Entity
@Table(name = "ajuste")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Ajuste {

    @Id
    @Column(length = 40)
    private String clave;

    @Column(nullable = false, length = 255)
    private String valor;
}
