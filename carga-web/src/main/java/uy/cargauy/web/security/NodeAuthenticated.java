package uy.cargauy.web.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import uy.cargauy.entity.PeripheralNodeType;

/**
 * El endpoint lo llama un nodo periférico, con "Authorization: Node <id>.<secreto>" (CU-14).
 * Indica de qué tipo tiene que ser el nodo. Un JWT de persona no sirve acá, y viceversa.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface NodeAuthenticated {
    PeripheralNodeType value();
}