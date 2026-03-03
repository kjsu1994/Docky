package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

public enum InvestMarket {
    KR,
    US;

    public static InvestMarket from(String value) {
        try {
            return InvestMarket.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "market must be KR or US");
        }
    }
}
