package com.ems.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires, when present, a calendar date whose year is between 0001 and 9999. */
@Documented
@Constraint(validatedBy = FourDigitDateValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface FourDigitDate {
    String message() default "Date year must be a supported four-digit year from 0001 to 9999";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
