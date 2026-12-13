package com.ems.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDate;

public final class FourDigitDateValidator implements ConstraintValidator<FourDigitDate, LocalDate> {
    static final int MIN_YEAR = 1;
    static final int MAX_YEAR = 9999;

    @Override
    public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
        return value == null || (value.getYear() >= MIN_YEAR && value.getYear() <= MAX_YEAR);
    }
}
