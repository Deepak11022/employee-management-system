package com.ems.common.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FourDigitDateValidatorTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsNullAndFourDigitYearBoundariesWithoutChangingCalendarValidity() {
        assertThat(violations(null)).isZero();
        assertThat(violations(LocalDate.of(1, 1, 1))).isZero();
        assertThat(violations(LocalDate.of(9999, 12, 31))).isZero();
        assertThat(violations(LocalDate.of(2000, 2, 29))).isZero();
    }

    @Test
    void rejectsExtendedYears() {
        assertThat(violations(LocalDate.of(10000, 1, 1))).isOne();
        assertThat(violations(LocalDate.of(222222, 1, 5))).isOne();
        assertThat(violations(LocalDate.of(275760, 1, 11))).isOne();
    }

    private int violations(LocalDate value) {
        return validator.validate(new DateHolder(value)).size();
    }

    private record DateHolder(@FourDigitDate LocalDate date) {
    }
}
