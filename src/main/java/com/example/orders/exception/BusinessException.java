package com.example.orders.exception;

/**
 * Capa: exception (Java puro).
 *
 * <p>Se lanza cuando se rompe una regla de negocio: una cantidad en cero, una orden sin líneas,
 * dinero negativo... La lanza el model, que no sabe nada de HTTP. Es
 * {@code GlobalExceptionHandler}, en la capa controller, quien decide que esto es un
 * {@code 422 Unprocessable Content}.</p>
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
