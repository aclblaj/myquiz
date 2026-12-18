package com.unitbv.myquiz.auth.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class PublicErrorCatalog {
    private final MessageSource messageSource;

    public PublicErrorCatalog(@Qualifier("apiErrorMessageSource") MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String title(ApiErrorCode code, Locale locale) {
        return resolve(code.titleKey(), code.name(), locale);
    }

    public String detail(ApiErrorCode code, Locale locale) {
        return resolve(code.detailKey(), "An error occurred.", locale);
    }

    private String resolve(String key, String fallback, Locale locale) {
        String value = messageSource.getMessage(key, null, fallback, locale);
        return value == null || value.isBlank() ? fallback : value;
    }
}
