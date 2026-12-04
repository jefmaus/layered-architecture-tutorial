package com.example.orders.controller;

import com.example.orders.exception.BusinessException;
import com.example.orders.exception.ConcurrentOrderModificationException;
import com.example.orders.exception.InvalidOrderStateException;
import com.example.orders.exception.OrderNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Capa: controller.
 *
 * <p>Un solo sitio que convierte excepciones en respuestas HTTP. El model y el service lanzan
 * excepciones que hablan de negocio; aquí se decide el código:</p>
 *
 * <table>
 *   <tr><th>Excepción</th><th>HTTP</th><th>Quién la lanza</th></tr>
 *   <tr><td>Falta un campo del JSON</td><td>400</td><td>Bean Validation, antes de entrar al controller</td></tr>
 *   <tr><td>El id no es un UUID</td><td>400</td><td>Spring MVC</td></tr>
 *   <tr><td>OrderNotFoundException</td><td>404</td><td>OrderService</td></tr>
 *   <tr><td>InvalidOrderStateException</td><td>409</td><td>Order (model)</td></tr>
 *   <tr><td>ConcurrentOrderModificationException</td><td>409</td><td>JpaOrderRepository, por {@code @Version}: otra petición cambió la orden a la vez</td></tr>
 *   <tr><td>BusinessException</td><td>422</td><td>Order, OrderItem, Money (model)</td></tr>
 *   <tr><td>Cualquier otra</td><td>500</td><td>Algo que nadie esperaba</td></tr>
 * </table>
 *
 * <p>Todas las respuestas usan {@link ProblemDetail} (RFC 9457).</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OrderNotFoundException.class)
    public ProblemDetail handleNotFound(OrderNotFoundException ex) {
        log.warn("Orden no encontrada: {}", ex.getMessage());
        ProblemDetail problem = problem(HttpStatus.NOT_FOUND, "Orden no encontrada", ex.getMessage());
        problem.setProperty("orderId", ex.orderId());
        return problem;
    }

    @ExceptionHandler(InvalidOrderStateException.class)
    public ProblemDetail handleInvalidState(InvalidOrderStateException ex) {
        log.warn("Cambio de estado no permitido: {}", ex.getMessage());
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Cambio de estado no permitido", ex.getMessage());
        problem.setProperty("currentStatus", ex.currentStatus());
        problem.setProperty("targetStatus", ex.targetStatus());
        return problem;
    }

    /**
     * Dos peticiones cambiaron la misma orden a la vez y esta llegó segunda.
     *
     * <p>La lanza {@code JpaOrderRepository}, que traduce la excepción de Hibernate: gracias a
     * {@code @Version} en {@code OrderEntity}, el {@code UPDATE ... WHERE version = ?} no encontró la
     * versión que esta petición había leído porque la otra ya la había cambiado. La transacción ya
     * hizo rollback: no se guardó nada ni se avisó a nadie. Es un 409 porque el cliente puede volver
     * a consultar la orden y reintentar con su estado real.</p>
     */
    @ExceptionHandler(ConcurrentOrderModificationException.class)
    public ProblemDetail handleConcurrentChange(ConcurrentOrderModificationException ex) {
        log.warn("Cambio concurrente detectado: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "La orden cambió mientras se procesaba",
                "Otra petición modificó la orden al mismo tiempo. Vuelve a consultarla e inténtalo de nuevo.");
    }

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusinessRule(BusinessException ex) {
        log.warn("Regla de negocio violada: {}", ex.getMessage());
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Regla de negocio violada", ex.getMessage());
    }

    /** Red de seguridad: se registra la traza completa y al cliente le llega un mensaje genérico. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Error inesperado", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", "Ocurrió un error inesperado");
    }

    /** Falta algún campo del JSON: se devuelve cada campo con su error. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        log.warn("Petición inválida: {}", errors);
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "Uno o más campos no son válidos");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** El cuerpo no se puede leer: JSON roto, o un texto donde va un número. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        log.warn("Cuerpo ilegible: {}", ex.getMostSpecificCause().getMessage());
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "El cuerpo no es un JSON válido");
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** {@code /api/orders/abc}: el id no es un UUID. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex,
                                                        HttpHeaders headers,
                                                        HttpStatusCode status,
                                                        WebRequest request) {
        String field = ex.getPropertyName() != null ? ex.getPropertyName() : "valor";
        log.warn("Parámetro con formato inválido: {} = {}", field, ex.getValue());
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Petición inválida", "Uno o más campos no son válidos");
        problem.setProperty("errors", Map.of(field, "no es un identificador válido"));
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
