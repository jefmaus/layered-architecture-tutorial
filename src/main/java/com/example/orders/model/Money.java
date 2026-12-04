package com.example.orders.model;

import com.example.orders.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Capa: model (Java puro).
 *
 * <p>Una cantidad de dinero. Es inmutable: sumar o multiplicar devuelve un {@code Money} nuevo.
 * Se valida al construirse, así que no existe un {@code Money} negativo en ningún punto del
 * programa. Siempre tiene dos decimales: {@code 10} y {@code 10.00} son iguales.</p>
 */
public record Money(BigDecimal amount) {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private static final int SCALE = 2;

    public Money {
        Objects.requireNonNull(amount, "El monto no puede ser nulo");
        if (amount.signum() < 0) {
            throw new BusinessException("El dinero no puede ser negativo: " + amount);
        }
        amount = amount.setScale(SCALE, RoundingMode.HALF_EVEN);
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public static Money of(String amount) {
        return new Money(new BigDecimal(amount));
    }

    public Money add(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money multiply(int factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)));
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
