package com.intermond.web;

import java.beans.PropertyEditorSupport;
import java.math.BigDecimal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

/**
 * Reads the numbers of all forms. "1E999999999" is refused: written out it has a billion digits and fills the memory.
 * An editor and not a converter, because Spring tries its own editor when a converter refuses.
 */
@ControllerAdvice
class PlainNumbers {

    @InitBinder
    void readPlainNumbersOnly(WebDataBinder binder) {
        binder.registerCustomEditor(BigDecimal.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String text) {
                if (!StringUtils.hasText(text)) {
                    setValue(null);
                } else if (text.strip().matches("[+-]?[0-9.]{1,20}")) {
                    setValue(new BigDecimal(text.strip()));
                } else {
                    throw new IllegalArgumentException("Not a plain number");
                }
            }
        });
    }
}
