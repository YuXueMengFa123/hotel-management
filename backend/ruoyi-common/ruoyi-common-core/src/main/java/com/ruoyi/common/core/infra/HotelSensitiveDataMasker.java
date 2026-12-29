package com.ruoyi.common.core.infra;

import java.util.regex.Pattern;

/**
 * 日志与审计详情统一脱敏工具，不用于加密或数据库存储。
 */
public final class HotelSensitiveDataMasker
{
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)(\\d{6})\\d{8}(\\d{3}[\\dXx])(?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern BANK_CARD = Pattern.compile("(?<!\\d)(\\d{4})\\d{8,11}(\\d{4})(?!\\d)");

    private HotelSensitiveDataMasker()
    {
    }

    public static String mask(String text)
    {
        if (text == null || text.isEmpty())
        {
            return text;
        }
        String masked = ID_CARD.matcher(text).replaceAll("$1********$2");
        masked = PHONE.matcher(masked).replaceAll("$1****$2");
        masked = EMAIL.matcher(masked).replaceAll("$1***$2");
        return BANK_CARD.matcher(masked).replaceAll("$1********$2");
    }
}
