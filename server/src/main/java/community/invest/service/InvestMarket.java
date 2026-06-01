package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

import java.util.Locale;

public enum InvestMarket {
    KR,
    US;

    public static InvestMarket from(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "market은 KR 또는 US여야 합니다.");
        }
        try {
            return InvestMarket.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "market은 KR 또는 US여야 합니다.");
        }
    }
}
